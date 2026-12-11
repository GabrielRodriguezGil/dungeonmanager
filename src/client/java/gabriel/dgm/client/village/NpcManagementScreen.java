package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.LinkedHashMap;

import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.ScrollList;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.VillageManager;
import gabriel.dgm.village.VillageWand;
import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.NpcDesigns;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * /dungeon npcs (phase 34): villages, population, pool and, from 34d/34e, prices and economy. Nothing of the dungeon
 * is here. Every action goes to the server, which checks it and answers with the new state.
 */
public class NpcManagementScreen extends Screen {
	private static final String K = "screen.dungeonmanager.npcs.";
	private static final int MAX_W = 470;
	private static final int MAX_H = 290;
	private static final int TITLE_H = 20;
	private static final int STATUS_H = 16;
	private static final int ROW = 16;

	public enum Tab { VILLAGES, POPULATION, POOL, PRICES, ECONOMY, GUILD }

	private static Tab tab = Tab.VILLAGES;
	private static String selectedVillage = "";
	private static String selectedRow = "";
	private static int zoneTypeIndex;
	private static final String[] ZONE_TYPES = {Zone.CHURCH, Zone.CONVENT, Zone.TAVERN, Zone.SHOP, Zone.PLOT};

	private int px, py, pw, ph, bodyY, bodyBottom, sideW, detailX, detailW;
	private int seenVersion = -1;
	private ScrollList<Village> villageList;
	private ScrollList<Row> rowList;
	private final List<TextFieldWidget> fields = new ArrayList<>();
	private TextFieldWidget newVillageName;
	private TextFieldWidget zoneId;
	private TextFieldWidget zoneOwner;
	private TextFieldWidget rowName;
	private TextFieldWidget rowNick;
	private TextFieldWidget priestField;
	private final Map<String, TextFieldWidget> popFields = new LinkedHashMap<>();
	private boolean confirmDelete;
	private final PanelHost host = new PanelHost();

	/** A line of the village tree: a house, an area, a spot or a resident. */
	public record Row(String kind, String id, Text text, int color) {
	}

	public NpcManagementScreen() {
		super(Text.translatable(K + "title"));
	}

	public static void openTab(Tab t) {
		tab = t;
	}

	private Village village() {
		for (Village v : VillageClientState.villages) {
			if (v.name.equalsIgnoreCase(selectedVillage)) {
				return v;
			}
		}
		return null;
	}

	private int villageIndex() {
		for (int i = 0; i < VillageClientState.villages.size(); i++) {
			if (VillageClientState.villages.get(i).name.equalsIgnoreCase(selectedVillage)) {
				return i;
			}
		}
		return -1;
	}

	@Override
	protected void init() {
		fields.clear();
		popFields.clear();
		pw = Math.min(width - 16, MAX_W);
		ph = Math.min(height - 16, MAX_H);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		bodyY = py + TITLE_H + 2;
		bodyBottom = py + ph - STATUS_H;
		sideW = Math.max(100, Math.min(130, pw * 27 / 100));
		detailX = px + sideW + 6;
		detailW = pw - sideW - 10;

		// Tabs
		int tx = px + 4;
		for (Tab t : Tab.values()) {
			Text label = Text.translatable(K + "tab." + t.name().toLowerCase());
			int w = textRenderer.getWidth(label) + 12;
			FlatButton b = addDrawableChild(new FlatButton(tx, py + 3, w, 14, label, x -> {
				tab = t;
				clearAndInit();
			}, FlatButton.Style.NORMAL));
			b.setHighlighted(t == tab);
			tx += w + 2;
		}
		addDrawableChild(new FlatButton(px + pw - 16, py + 3, 14, 14, Text.literal("✕"), b -> close(), FlatButton.Style.GHOST));
		addDrawableChild(new FlatButton(px + pw - 32, py + 3, 14, 14, Text.literal("↻"),
			b -> VillageClientState.send("refresh"), FlatButton.Style.GHOST));

		initSidebar();
		switch (tab) {
			case VILLAGES -> initVillages();
			case POPULATION -> initPopulation();
			case POOL -> {
			}
			case PRICES, ECONOMY, GUILD -> host.init(this, tab, detailX - sideW - 6, bodyY, pw - 8, bodyBottom - bodyY);
		}
		if (seenVersion < 0) {
			VillageClientState.send("refresh");
		}
		seenVersion = VillageClientState.version;
	}

	public <T extends net.minecraft.client.gui.Element & net.minecraft.client.gui.Drawable & net.minecraft.client.gui.Selectable> T add(T widget) {
		return addDrawableChild(widget);
	}

	public void reinit() {
		clearAndInit();
	}

	public net.minecraft.client.font.TextRenderer font() {
		return textRenderer;
	}

	private boolean sidebarVisible() {
		return tab == Tab.VILLAGES || tab == Tab.POPULATION;
	}

	private void initSidebar() {
		if (!sidebarVisible()) {
			return;
		}
		villageList = new ScrollList<>((ctx, v, x, y, w, sel, hov) -> {
			UiTheme.drawTrimmed(ctx, textRenderer, Text.literal(v.name), x + 6, y + 3, w - 30, sel ? UiTheme.TEXT : 0xFFC8CBD2);
			String n = Integer.toString(v.residents().size());
			ctx.drawText(textRenderer, n, x + w - textRenderer.getWidth(n) - 4, y + 3, UiTheme.TEXT_DIM, false);
		}, v -> v.name.equalsIgnoreCase(selectedVillage), v -> {
			selectedVillage = v.name;
			selectedRow = "";
			confirmDelete = false;
			clearAndInit();
		}, Text.translatable(K + "no_villages"));
		int listBottom = tab == Tab.VILLAGES ? bodyBottom - 64 : bodyBottom - 4;
		villageList.setBounds(px + 4, bodyY + 14, sideW - 4, listBottom - bodyY - 14);
		villageList.setItems(VillageClientState.villages);
		if (tab == Tab.VILLAGES) {
			newVillageName = field(px + 4, bodyBottom - 60, sideW - 4, "", 32);
			newVillageName.setPlaceholder(Text.translatable(K + "village_name"));
			addDrawableChild(new FlatButton(px + 4, bodyBottom - 42, sideW - 4, 14, Text.translatable(K + "create_village"),
				b -> VillageClientState.send("create_village", "name", newVillageName.getText().trim()), FlatButton.Style.PRIMARY));
			addDrawableChild(new FlatButton(px + 4, bodyBottom - 24, sideW - 4, 14, Text.translatable(K + "wand_corners"),
				b -> VillageClientState.send("wand_mode", "mode", "CORNERS"), FlatButton.Style.NORMAL));
		}
	}

	private TextFieldWidget field(int x, int y, int w, String value, int max) {
		TextFieldWidget f = new TextFieldWidget(textRenderer, x + 1, y + 1, w - 2, 12, Text.empty());
		f.setMaxLength(max);
		f.setText(value);
		f.setDrawsBackground(true);
		fields.add(f);
		return addDrawableChild(f);
	}

	private FlatButton button(int x, int y, int w, Text text, Runnable action, FlatButton.Style style) {
		return addDrawableChild(new FlatButton(x, y, w, 14, text, b -> action.run(), style));
	}

	private void initVillages() {
		Village v = village();
		if (v == null) {
			return;
		}
		int x = detailX;
		int y = bodyY + 14;
		button(x + detailW - 112, bodyY, 56, Text.translatable(K + (VillageOutlineRenderer.highlight ? "highlight_on" : "highlight")),
			() -> {
				VillageOutlineRenderer.highlight = !VillageOutlineRenderer.highlight;
				clearAndInit();
			}, FlatButton.Style.NORMAL).setHighlighted(VillageOutlineRenderer.highlight);
		button(x + detailW - 54, bodyY, 54, Text.translatable(K + (confirmDelete ? "sure" : "delete")), () -> {
			if (confirmDelete) {
				VillageClientState.send("delete_village", "village", v.name);
				selectedVillage = "";
				confirmDelete = false;
			} else {
				confirmDelete = true;
			}
			clearAndInit();
		}, FlatButton.Style.DANGER);

		// Wand row
		y += 12;
		VillageWand.State w = VillageClientState.wand;
		Text modeName = Text.translatable("village.dungeonmanager.wand.mode." + w.mode.name().toLowerCase());
		button(x, y, 120, Text.translatable(K + "wand", modeName), () -> {
			VillageWand.Mode[] modes = VillageWand.Mode.values();
			VillageClientState.send("wand_mode", "mode", modes[(w.mode.ordinal() + 1) % modes.length].name());
		}, FlatButton.Style.PRIMARY);
		if (w.mode == VillageWand.Mode.JOB) {
			button(x + 124, y, 100, Text.translatable("village.dungeonmanager.job." + w.jobType), () -> {
				int i = VillageWand.JOB_TYPES.indexOf(w.jobType);
				VillageClientState.send("wand_mode", "mode", "JOB", "job", VillageWand.JOB_TYPES.get((i + 1) % VillageWand.JOB_TYPES.size()));
			}, FlatButton.Style.NORMAL);
		} else if (w.mode == VillageWand.Mode.POI) {
			button(x + 124, y, 100, Text.translatable("village.dungeonmanager.poi." + w.poiType), () -> {
				int i = VillageWand.POI_TYPES.indexOf(w.poiType);
				VillageClientState.send("wand_mode", "mode", "POI", "poi", VillageWand.POI_TYPES.get((i + 1) % VillageWand.POI_TYPES.size()));
			}, FlatButton.Style.NORMAL);
		}

		// New zone row (uses the wand corners)
		y += 18;
		String type = ZONE_TYPES[zoneTypeIndex];
		button(x, y, 70, Text.translatable("village.dungeonmanager.zone." + type.toLowerCase()), () -> {
			zoneTypeIndex = (zoneTypeIndex + 1) % ZONE_TYPES.length;
			clearAndInit();
		}, FlatButton.Style.NORMAL);
		zoneId = field(x + 72, y + 1, 70, "", 32);
		zoneId.setPlaceholder(Text.translatable(K + "zone_id"));
		int bx = x + 144;
		if (type.equals(Zone.SHOP)) {
			zoneOwner = field(bx, y + 1, 70, "", 16);
			zoneOwner.setPlaceholder(Text.translatable(K + "owner"));
			bx += 72;
		}
		button(bx, y, 70, Text.translatable(K + "create_zone"), () -> VillageClientState.send("create_zone", "village", v.name,
			"type", type, "id", zoneId.getText().trim(), "owner", zoneOwner == null ? "" : zoneOwner.getText().trim()),
			FlatButton.Style.PRIMARY);

		// Tree of what the village has
		y += 18;
		int actionsH = 36;
		rowList = new ScrollList<>((ctx, row, rx, ry, rw, sel, hov) ->
			UiTheme.drawTrimmed(ctx, textRenderer, row.text(), rx + 4, ry + 3, rw - 8, row.color()),
			row -> (row.kind() + ":" + row.id()).equals(selectedRow), row -> {
				selectedRow = row.kind() + ":" + row.id();
				clearAndInit();
			}, Text.translatable(K + "empty_village"));
		rowList.setBounds(x, y, detailW, bodyBottom - y - actionsH);
		rowList.setItems(rows(v));

		// Actions of the selected row
		int ay = bodyBottom - actionsH + 4;
		String[] sel = selectedRow.split(":", 2);
		if (sel.length == 2) {
			String kind = sel[0];
			String id = sel[1];
			switch (kind) {
				case "house" -> {
					button(x, ay, 110, Text.translatable(K + "select_house"), () -> VillageClientState.send("select_house", "village", v.name, "house", id), FlatButton.Style.NORMAL);
					button(x + 114, ay, 60, Text.translatable(K + "delete"), () -> VillageClientState.send("delete_house", "village", v.name, "house", id), FlatButton.Style.DANGER);
				}
				case "zone" -> {
					Zone z = v.zone(id).orElse(null);
					if (z != null && z.type.equals(Zone.SHOP)) {
						zoneOwner = field(x, ay + 1, 90, z.ownerName, 16);
						button(x + 92, ay, 60, Text.translatable(K + "save"), () -> VillageClientState.send("zone_owner", "village", v.name, "zone", id, "owner", zoneOwner.getText().trim()), FlatButton.Style.PRIMARY);
					}
					button(x + detailW - 60, ay, 60, Text.translatable(K + "delete"), () -> VillageClientState.send("delete_zone", "village", v.name, "zone", id), FlatButton.Style.DANGER);
				}
				case "spot" -> button(x, ay, 60, Text.translatable(K + "delete"), () -> VillageClientState.send("delete_spot", "village", v.name, "spot", id), FlatButton.Style.DANGER);
				case "resident" -> {
					Resident r = v.resident(id).orElse(null);
					if (r != null) {
						rowName = field(x, ay + 1, 80, r.name, 32);
						rowNick = field(x + 82, ay + 1, 80, r.customNick, 32);
						rowNick.setPlaceholder(Text.translatable(K + "nick"));
						button(x + 164, ay, 44, Text.translatable(K + "save"), () -> VillageClientState.send("rename_resident", "village", v.name, "resident", id, "name", rowName.getText(), "nick", rowNick.getText()), FlatButton.Style.PRIMARY);
						button(x + 210, ay, 30, Text.translatable(K + "goto"), () -> VillageClientState.send("tp_to_resident", "village", v.name, "resident", id), FlatButton.Style.NORMAL);
						button(x + 242, ay, 34, Text.translatable(K + "bring"), () -> VillageClientState.send("bring_resident", "village", v.name, "resident", id), FlatButton.Style.NORMAL);
						button(x + detailW - 46, ay, 46, Text.translatable(K + "remove"), () -> VillageClientState.send("remove_resident", "village", v.name, "resident", id), FlatButton.Style.DANGER);
					}
				}
				default -> {
				}
			}
		} else {
			priestField = field(x, ay + 1, 100, v.priest, 16);
			priestField.setPlaceholder(Text.translatable(K + "priest"));
			button(x + 104, ay, 70, Text.translatable(K + "save_priest"), () -> VillageClientState.send("set_priest", "village", v.name, "name", priestField.getText().trim()), FlatButton.Style.NORMAL);
		}
	}

	private List<Row> rows(Village v) {
		List<Row> rows = new ArrayList<>();
		for (House h : v.houses()) {
			long used = v.residents().stream().filter(r -> r.bed != null && h.beds.contains(r.bed)).count();
			rows.add(new Row("house", h.id, Text.translatable(K + "row.house", Text.translatable("village.dungeonmanager.tier." + h.tier.toLowerCase()),
				h.door.toString(), used, h.beds.size()), h.beds.isEmpty() ? UiTheme.ERROR : 0xFFB8E0B8));
		}
		for (Zone z : v.zones()) {
			Text extra = switch (z.type) {
				case Zone.CHURCH -> Text.translatable(K + (z.altar == null ? "row.no_altar" : "row.altar"));
				case Zone.CONVENT -> Text.translatable(K + "row.beds", z.beds().size());
				case Zone.TAVERN -> Text.translatable(K + "row.tavern", z.bar == null ? "✗" : "✓", z.tables().size(), z.beds().size());
				default -> Text.literal(z.ownerName);
			};
			rows.add(new Row("zone", z.id, Text.translatable("village.dungeonmanager.zone." + z.type.toLowerCase())
				.append(" " + z.id + " · ").append(extra), 0xFF9AD0F0));
		}
		for (Spot s : v.spots()) {
			Text name = switch (s.kind) {
				case Spot.JOB -> Text.translatable("village.dungeonmanager.job." + s.type);
				case Spot.POI -> Text.translatable("village.dungeonmanager.poi." + s.type);
				default -> Text.translatable("village.dungeonmanager.wand.mode.entrance");
			};
			String worker = v.residents().stream().filter(r -> r.job.equals(s.id)).map(r -> " · " + r.name).findFirst().orElse("");
			rows.add(new Row("spot", s.id, Text.literal(s.kind.equals(Spot.JOB) ? "⚒ " : s.kind.equals(Spot.POI) ? "✦ " : "➜ ")
				.append(name).append(" (" + s.pos + ")" + worker), 0xFFE8D890));
		}
		int vi = villageIndex();
		List<Boolean> loaded = vi >= 0 && vi < VillageClientState.loadedByVillage.size() ? VillageClientState.loadedByVillage.get(vi) : List.of();
		for (int i = 0; i < v.residents().size(); i++) {
			Resident r = v.residents().get(i);
			boolean isLoaded = i < loaded.size() && loaded.get(i);
			Text t = Text.literal((isLoaded ? "● " : "○ ") + r.name + " ")
				.append(Text.translatable("village.dungeonmanager.group." + r.group));
			if (r.bed == null && !r.group.equals("adventurer")) {
				t = t.copy().append(" · ").append(Text.translatable(K + "no_bed"));
			}
			rows.add(new Row("resident", r.id, t, r.bed == null && !r.group.equals("adventurer") ? UiTheme.ERROR : UiTheme.TEXT));
		}
		return rows;
	}

	private void initPopulation() {
		Village v = village();
		if (v == null) {
			return;
		}
		int x = detailX;
		int y = bodyY + 40;
		for (String g : List.of("monk", "nun", "peasant", "middle", "upper")) {
			TextFieldWidget f = field(x + 120, y, 40, "0", 2);
			popFields.put(g, f);
			y += ROW + 2;
		}
		button(x, y + 6, 110, Text.translatable(K + "generate"), () -> {
			List<Object> args = new ArrayList<>(List.of("village", v.name));
			popFields.forEach((g, f) -> {
				args.add(g);
				args.add(parse(f.getText()));
			});
			VillageClientState.send("generate", args.toArray());
		}, FlatButton.Style.PRIMARY);
		button(x + 114, y + 6, 110, Text.translatable(K + "reassign"), () -> VillageClientState.send("reassign_beds", "village", v.name), FlatButton.Style.NORMAL);
	}

	private static int parse(String s) {
		try {
			return Math.max(0, Integer.parseInt(s.trim()));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	@Override
	public void tick() {
		super.tick();
		fields.forEach(TextFieldWidget::tick);
		if (seenVersion != VillageClientState.version) {
			seenVersion = VillageClientState.version;
			if (getFocused() == null || !(getFocused() instanceof TextFieldWidget)) {
				clearAndInit();
			}
		}
		host.tick();
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, UiTheme.BACKDROP);
		UiTheme.panel(ctx, px, py, pw, ph, UiTheme.PANEL, UiTheme.BORDER);
		ctx.fill(px + 1, py + 1, px + pw - 1, py + TITLE_H, UiTheme.PANEL_DARK);
		ctx.fill(px + 1, bodyBottom, px + pw - 1, py + ph - 1, UiTheme.PANEL_DARK);
		UiTheme.drawTrimmed(ctx, textRenderer, VillageClientState.message, px + 6, bodyBottom + 4, pw - 12,
			VillageClientState.success ? UiTheme.SUCCESS : UiTheme.ERROR);
		if (sidebarVisible()) {
			ctx.fill(px + sideW + 2, bodyY, px + sideW + 3, bodyBottom, UiTheme.BORDER);
			UiTheme.caption(ctx, textRenderer, Text.translatable(K + "villages", VillageClientState.villages.size()), px + 6, bodyY + 2);
			villageList.render(ctx, textRenderer, mouseX, mouseY);
		}
		Village v = village();
		switch (tab) {
			case VILLAGES -> {
				if (v == null) {
					drawHelp(ctx, Text.translatable(K + "help_villages"));
				} else {
					String size = (v.max.x - v.min.x + 1) + "×" + (v.max.z - v.min.z + 1);
					ctx.drawText(textRenderer, Text.literal(v.name).append(" · " + size + " · ").append(Text.translatable(K + "residents", v.residents().size())),
						detailX, bodyY + 3, UiTheme.ACCENT, false);
					int vi = villageIndex();
					boolean act = vi >= 0 && vi < VillageClientState.activeByVillage.size() && VillageClientState.activeByVillage.get(vi);
					ctx.drawText(textRenderer, Text.translatable(K + (act ? "active" : "frozen")), detailX, bodyY + 14,
						act ? UiTheme.SUCCESS : UiTheme.TEXT_DIM, false);
					rowList.render(ctx, textRenderer, mouseX, mouseY);
				}
			}
			case POPULATION -> {
				if (v == null) {
					drawHelp(ctx, Text.translatable(K + "select_village"));
				} else {
					ctx.drawText(textRenderer, Text.translatable(K + "population_title", v.name), detailX, bodyY + 3, UiTheme.ACCENT, false);
					ctx.drawText(textRenderer, Text.translatable(K + "population_hint"), detailX, bodyY + 16, UiTheme.TEXT_DIM, false);
					int y = bodyY + 43;
					Set<String> used = usedDesigns();
					for (String g : popFields.keySet()) {
						ctx.drawText(textRenderer, Text.translatable("village.dungeonmanager.group." + g), detailX, y, UiTheme.TEXT, false);
						int beds = VillageManager.bedsFor(v, g).size();
						long taken = v.residents().stream().filter(r -> r.group.equals(g) && r.bed != null).count();
						long freeDesigns = NpcDesigns.free(g, used).size();
						ctx.drawText(textRenderer, Text.translatable(K + "pop_info", beds - taken, beds, freeDesigns),
							detailX + 166, y, UiTheme.TEXT_DIM, false);
						y += ROW + 2;
					}
				}
			}
			case POOL -> renderPool(ctx);
			default -> host.render(ctx, mouseX, mouseY);
		}
		super.render(ctx, mouseX, mouseY, delta);
	}

	private void drawHelp(DrawContext ctx, Text text) {
		int y = bodyY + 20;
		for (var line : textRenderer.wrapLines(text, detailW - 8)) {
			ctx.drawText(textRenderer, line, detailX + 4, y, UiTheme.TEXT_DIM, false);
			y += 10;
		}
	}

	private static Set<String> usedDesigns() {
		Set<String> used = new HashSet<>();
		for (Village v : VillageClientState.villages) {
			v.residents().forEach(r -> used.add(r.design));
		}
		return used;
	}

	private void renderPool(DrawContext ctx) {
		Set<String> used = usedDesigns();
		int x = px + 12;
		int y = bodyY + 8;
		ctx.drawText(textRenderer, Text.translatable(K + "pool_title"), x, y, UiTheme.ACCENT, false);
		y += 16;
		for (String g : NpcDesigns.GROUPS) {
			List<NpcDesigns.Design> all = NpcDesigns.group(g);
			long u = all.stream().filter(d -> used.contains(d.id)).count();
			long free = all.size() - u;
			ctx.drawText(textRenderer, Text.translatable("village.dungeonmanager.group." + g), x, y, UiTheme.TEXT, false);
			ctx.drawText(textRenderer, Text.translatable(K + "pool_row", all.size(), u, free), x + 120, y,
				free == 0 ? UiTheme.ERROR : UiTheme.TEXT_DIM, false);
			if (free == 0) {
				ctx.drawText(textRenderer, Text.translatable(K + "pool_empty"), x + 260, y, UiTheme.ERROR, false);
			}
			y += 14;
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (super.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		if (sidebarVisible() && villageList.mouseClicked(mouseX, mouseY)) {
			return true;
		}
		if (tab == Tab.VILLAGES && rowList != null && village() != null && rowList.mouseClicked(mouseX, mouseY)) {
			return true;
		}
		return host.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (sidebarVisible() && villageList.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		if (tab == Tab.VILLAGES && rowList != null && village() != null && rowList.mouseScrolled(mouseX, mouseY, amount)) {
			return true;
		}
		return host.mouseScrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	/** Holds the Prices and Economy panels (phases 34d and 34e). */
	public static final class PanelHost {
		private Object panel;

		void init(NpcManagementScreen screen, Tab tab, int x, int y, int w, int h) {
			panel = NpcPanels.create(screen, tab, x, y, w, h);
		}

		void tick() {
			NpcPanels.tick(panel);
		}

		void render(DrawContext ctx, int mouseX, int mouseY) {
			NpcPanels.render(panel, ctx, mouseX, mouseY);
		}

		boolean mouseClicked(double x, double y, int button) {
			return NpcPanels.mouseClicked(panel, x, y, button);
		}

		boolean mouseScrolled(double x, double y, double amount) {
			return NpcPanels.mouseScrolled(panel, x, y, amount);
		}
	}
}
