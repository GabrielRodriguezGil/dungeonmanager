package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.VillageWand;
import gabriel.dgm.village.VillageWand.Mode;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Mode selector of the village wand (sneak + right-click): every mode grouped, with an icon, and its description when
 * hovered. Picking one sends {@code wand_mode}; the server checks the op level as always.
 */
public class WandModeScreen extends Screen {
	private static final String K = "village.dungeonmanager.wand.";
	private static final int BTN_H = 20;
	private static final int COL_W = 160;

	private record Entry(Mode mode, String type, Text label, Text desc) {
	}

	private record Section(String key, List<Entry> entries, int perRow) {
	}

	private final List<Section> sections = new ArrayList<>();
	private final List<int[]> titles = new ArrayList<>();
	private final List<Text> titleTexts = new ArrayList<>();
	private Text hovered = Text.empty();
	private int px, py, pw, ph;

	public WandModeScreen() {
		super(Text.translatable(K + "selector.title"));
		sections.add(new Section("zone", List.of(entry(Mode.CORNERS, "▣")), 1));
		sections.add(new Section("houses", List.of(entry(Mode.HOUSE_LOW, "⌂"), entry(Mode.HOUSE_MIDDLE, "⌂"), entry(Mode.HOUSE_HIGH, "⌂"),
			entry(Mode.BED, "☾")), 1));
		sections.add(new Section("church", List.of(entry(Mode.ALTAR, "✝")), 1));
		sections.add(new Section("tavern", List.of(entry(Mode.BAR, "🍺"), entry(Mode.KITCHEN, "♨"), entry(Mode.TABLE, "▤"), entry(Mode.SEAT, "⑁")), 1));
		sections.add(new Section("tools", List.of(entry(Mode.ENTRANCE, "➜"), entry(Mode.ERASE, "✕")), 1));
		List<Entry> jobs = new ArrayList<>();
		for (String job : VillageWand.JOB_TYPES) {
			jobs.add(new Entry(Mode.JOB, job, Text.literal("⚒ ").append(Text.translatable("village.dungeonmanager.job." + job)),
				Text.translatable(K + "desc.job")));
		}
		sections.add(new Section("jobs", jobs, 2));
		List<Entry> pois = new ArrayList<>();
		for (String poi : VillageWand.POI_TYPES) {
			pois.add(new Entry(Mode.POI, poi, Text.literal("✦ ").append(Text.translatable("village.dungeonmanager.poi." + poi)),
				Text.translatable(K + "desc.poi")));
		}
		sections.add(new Section("poi", pois, 2));
	}

	private static Entry entry(Mode mode, String icon) {
		String m = mode.name().toLowerCase();
		return new Entry(mode, "", Text.literal(icon + " ").append(Text.translatable(K + "mode." + m)), Text.translatable(K + "desc." + m));
	}

	@Override
	protected void init() {
		titles.clear();
		titleTexts.clear();
		// Three columns: zone + houses + church · tavern + tools · jobs + points of interest.
		int[][] columns = {{0, 1, 2}, {3, 4}, {5, 6}};
		int[] widths = {COL_W, COL_W, COL_W + 40};
		int gap = 10;
		pw = Math.min(width - 8, widths[0] + widths[1] + widths[2] + gap * 4);
		int colH = 0;
		for (int[] col : columns) {
			int h = 0;
			for (int si : col) {
				Section s = sections.get(si);
				h += 14 + ((s.entries().size() + s.perRow() - 1) / s.perRow()) * (BTN_H + 2) + 4;
			}
			colH = Math.max(colH, h);
		}
		ph = Math.min(height - 8, 30 + colH + 34);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		addDrawableChild(new FlatButton(px + pw - 22, py + 4, 18, 18, Text.literal("✕"), b -> close(), FlatButton.Style.GHOST));
		int x = px + gap;
		VillageWand.State w = VillageClientState.wand;
		for (int c = 0; c < columns.length; c++) {
			int y = py + 28;
			int colW = Math.min(widths[c], (pw - gap * 4) / 3 + (c == 2 ? 40 : 0));
			for (int si : columns[c]) {
				Section s = sections.get(si);
				titles.add(new int[] {x, y});
				titleTexts.add(Text.translatable(K + "selector." + s.key()));
				y += 14;
				int bw = (colW - (s.perRow() - 1) * 2) / s.perRow();
				for (int i = 0; i < s.entries().size(); i++) {
					Entry e = s.entries().get(i);
					int bx = x + (i % s.perRow()) * (bw + 2);
					int by = y + (i / s.perRow()) * (BTN_H + 2);
					boolean current = w.mode == e.mode() && (e.type().isEmpty()
						|| (e.mode() == Mode.JOB ? e.type().equals(w.jobType) : e.type().equals(w.poiType)));
					FlatButton b = new FlatButton(bx, by, bw, BTN_H, e.label(), btn -> pick(e),
						current ? FlatButton.Style.PRIMARY : FlatButton.Style.NORMAL) {
						@Override
						public void renderButton(DrawContext ctx, int mx, int my, float delta) {
							super.renderButton(ctx, mx, my, delta);
							if (isHovered()) {
								WandModeScreen.this.hovered = e.desc();
							}
						}
					};
					addDrawableChild(b);
				}
				y += ((s.entries().size() + s.perRow() - 1) / s.perRow()) * (BTN_H + 2) + 4;
			}
			x += colW + gap;
		}
	}

	private void pick(Entry e) {
		if (e.mode() == Mode.JOB) {
			VillageClientState.send("wand_mode", "mode", "JOB", "job", e.type());
		} else if (e.mode() == Mode.POI) {
			VillageClientState.send("wand_mode", "mode", "POI", "poi", e.type());
		} else {
			VillageClientState.send("wand_mode", "mode", e.mode().name());
		}
		close();
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, UiTheme.BACKDROP);
		UiTheme.panel(ctx, px, py, pw, ph, UiTheme.PANEL, UiTheme.BORDER);
		ctx.drawText(textRenderer, title, px + 10, py + 9, UiTheme.ACCENT, false);
		for (int i = 0; i < titles.size(); i++) {
			ctx.drawText(textRenderer, titleTexts.get(i), titles.get(i)[0], titles.get(i)[1] + 3, UiTheme.TEXT_DIM, false);
		}
		hovered = Text.empty();
		super.render(ctx, mouseX, mouseY, delta);
		Text bottom = hovered.getString().isEmpty() ? Text.translatable(K + "selector.help") : hovered;
		UiTheme.drawTrimmed(ctx, textRenderer, bottom, px + 10, py + ph - 26, pw - 20, UiTheme.TEXT);
		UiTheme.drawTrimmed(ctx, textRenderer, Text.translatable(K + "hud.controls"), px + 10, py + ph - 14, pw - 20, UiTheme.TEXT_DIM);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
