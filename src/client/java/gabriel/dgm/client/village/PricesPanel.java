package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import com.google.gson.JsonObject;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.ScrollList;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.PriceCategories;
import gabriel.dgm.village.TavernMenu;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Prices tab (phase 34d): every item of every mod plus the tavern menu, with search, a mod filter and "only priced".
 * Each item gets a reference price (in the smallest coin) and a market category. No price = NPCs never buy it.
 */
final class PricesPanel {
	private static final String K = "screen.dungeonmanager.prices.";
	private static String search = "";
	private static String mod = "";
	private static boolean onlyPriced;
	private static String selected = "";
	private static int catIndex = -1;

	private final NpcManagementScreen screen;
	private final int x, y, w, h;
	private final ScrollList<String> list;
	private TextFieldWidget searchField;
	private TextFieldWidget priceField;
	private final List<String> mods = new ArrayList<>();

	PricesPanel(NpcManagementScreen screen, int x, int y, int w, int h) {
		this.screen = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		TreeSet<String> ns = new TreeSet<>();
		for (Identifier id : Registries.ITEM.getIds()) {
			ns.add(id.getNamespace());
		}
		mods.add("");
		mods.add("tavern");
		mods.addAll(ns);
		int listW = w * 58 / 100;
		list = new ScrollList<>((ctx, key, rx, ry, rw, sel, hov) -> {
			ItemStack icon = icon(key);
			ctx.getMatrices().push();
			ctx.getMatrices().translate(rx + 2, ry - 1, 0);
			ctx.getMatrices().scale(0.75F, 0.75F, 1.0F);
			ctx.drawItem(icon, 0, 0);
			ctx.getMatrices().pop();
			long p = price(key);
			long a = p < 0 ? auto(key) : -1L;
			String ps = p >= 0 ? CoinDisplay.compact(p) : a > 0 ? "≈" + CoinDisplay.compact(a) : "—";
			int pw = screen.font().getWidth(ps);
			UiTheme.drawTrimmed(ctx, screen.font(), name(key), rx + 18, ry + 3, rw - 24 - pw, sel ? UiTheme.TEXT : 0xFFC8CBD2);
			ctx.drawText(screen.font(), ps, rx + rw - pw - 4, ry + 3, p >= 0 ? UiTheme.ACCENT : a > 0 ? UiTheme.TEXT_DIM : UiTheme.TEXT_DISABLED, false);
		}, key -> key.equals(selected), key -> {
			selected = key;
			catIndex = -1;
			screen.reinit();
		}, Text.translatable(K + "none"));
		list.setBounds(x, y + 20, listW, h - 22);
		list.setItems(filtered());

		searchField = new TextFieldWidget(screen.font(), x + 1, y + 2, 120, 12, Text.empty());
		searchField.setText(search);
		searchField.setPlaceholder(Text.translatable(K + "search"));
		searchField.setChangedListener(s -> {
			search = s;
			list.setItems(filtered());
			list.resetScroll();
		});
		screen.add(searchField);
		Text modLabel = mod.isEmpty() ? Text.translatable(K + "all_mods") : mod.equals("tavern") ? Text.translatable(K + "tavern") : Text.literal(mod);
		screen.add(new FlatButton(x + 124, y + 1, 90, 14, modLabel, b -> {
			mod = mods.get((mods.indexOf(mod) + 1) % mods.size());
			screen.reinit();
		}, FlatButton.Style.NORMAL));
		FlatButton only = screen.add(new FlatButton(x + 216, y + 1, 70, 14, Text.translatable(K + "only_priced"), b -> {
			onlyPriced = !onlyPriced;
			screen.reinit();
		}, FlatButton.Style.NORMAL));
		only.setHighlighted(onlyPriced);
		screen.add(new FlatButton(x + w - 110, y + 1, 54, 14, Text.translatable(K + "export"), b -> VillageClientState.send("export_prices"),
			FlatButton.Style.NORMAL));
		screen.add(new FlatButton(x + w - 54, y + 1, 54, 14, Text.translatable(K + "import"), b -> VillageClientState.send("import_prices"),
			FlatButton.Style.NORMAL));

		if (!selected.isEmpty()) {
			int dx = x + listW + 8;
			int dw = w - listW - 8;
			priceField = new TextFieldWidget(screen.font(), dx + 1, y + 60, 70, 12, Text.empty());
			long p = price(selected);
			priceField.setText(p < 0 ? "" : Long.toString(p));
			priceField.setMaxLength(10);
			screen.add(priceField);
			screen.add(new FlatButton(dx + 74, y + 59, 50, 14, Text.translatable("screen.dungeonmanager.npcs.save"), b -> {
				try {
					long v = Long.parseLong(priceField.getText().trim());
					VillageClientState.send("set_price", "item", selected, "price", Math.max(0L, v));
				} catch (NumberFormatException e) {
					VillageClientState.send("set_price", "item", selected, "price", -1L);
				}
			}, FlatButton.Style.PRIMARY));
			screen.add(new FlatButton(dx + 126, y + 59, Math.max(40, dw - 126), 14, Text.translatable(K + "remove"),
				b -> VillageClientState.send("set_price", "item", selected, "price", -1L), FlatButton.Style.DANGER));
			if (!selected.startsWith("tavern:")) {
				String cat = category(selected);
				if (catIndex < 0) {
					catIndex = PriceCategories.ALL.indexOf(cat);
				}
				String shown = PriceCategories.ALL.get(Math.max(0, catIndex));
				screen.add(new FlatButton(dx, y + 96, 100, 14, Text.translatable("village.dungeonmanager.category." + shown), b -> {
					catIndex = (Math.max(0, catIndex) + 1) % PriceCategories.ALL.size();
					screen.reinit();
				}, FlatButton.Style.NORMAL));
				screen.add(new FlatButton(dx + 102, y + 96, 50, 14, Text.translatable("screen.dungeonmanager.npcs.save"),
					b -> VillageClientState.send("set_category", "item", selected, "category", PriceCategories.ALL.get(Math.max(0, catIndex))),
					FlatButton.Style.PRIMARY));
			}
		}
	}

	private static JsonObject obj(String key) {
		JsonObject root = VillageClientState.extra;
		return root != null && root.has(key) && root.get(key).isJsonObject() ? root.getAsJsonObject(key) : new JsonObject();
	}

	static long price(String key) {
		JsonObject prices = obj("prices");
		if (prices.has(key)) {
			return prices.get(key).getAsLong();
		}
		if (key.startsWith("tavern:")) {
			for (TavernMenu.Dish d : TavernMenu.MENU) {
				if (d.priceKey().equals(key)) {
					return d.defaultPrice();
				}
			}
		}
		return -1L;
	}

	/** Automatic price (35b) of an item without a price set by hand, or -1. */
	static long auto(String key) {
		if (key.startsWith("tavern:")) {
			return -1L;
		}
		Identifier id = Identifier.tryParse(key);
		if (id == null || !Registries.ITEM.containsId(id)) {
			return -1L;
		}
		java.util.Map<String, Long> forge = new java.util.HashMap<>();
		obj("forge_costs").entrySet().forEach(e -> forge.put(e.getKey(), e.getValue().getAsLong()));
		return gabriel.dgm.village.AutoPrices.of(new ItemStack(Registries.ITEM.get(id)), forge);
	}

	private static String category(String key) {
		JsonObject cats = obj("categories");
		if (cats.has(key)) {
			return cats.get(key).getAsString();
		}
		Item item = Registries.ITEM.get(Identifier.tryParse(key));
		return PriceCategories.guess(item);
	}

	private static ItemStack icon(String key) {
		if (key.startsWith("tavern:")) {
			for (TavernMenu.Dish d : TavernMenu.MENU) {
				if (d.priceKey().equals(key)) {
					return d.stack();
				}
			}
			return ItemStack.EMPTY;
		}
		Identifier id = Identifier.tryParse(key);
		return id == null ? ItemStack.EMPTY : new ItemStack(Registries.ITEM.get(id));
	}

	private static Text name(String key) {
		if (key.startsWith("tavern:")) {
			return Text.translatable("village.dungeonmanager.dish." + key.substring(7));
		}
		return icon(key).getName();
	}

	private List<String> filtered() {
		String q = search.trim().toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		JsonObject prices = obj("prices");
		if (mod.isEmpty() || mod.equals("tavern")) {
			for (TavernMenu.Dish d : TavernMenu.MENU) {
				String key = d.priceKey();
				if (q.isEmpty() || key.contains(q) || name(key).getString().toLowerCase(Locale.ROOT).contains(q)) {
					out.add(key);
				}
			}
		}
		if (mod.equals("tavern")) {
			return out;
		}
		for (Item item : Registries.ITEM) {
			Identifier id = Registries.ITEM.getId(item);
			String key = id.toString();
			if (!mod.isEmpty() && !id.getNamespace().equals(mod)) {
				continue;
			}
			if (onlyPriced && !prices.has(key) && auto(key) < 0) {
				continue;
			}
			if (!q.isEmpty() && !key.contains(q) && !item.getName().getString().toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			if (item == net.minecraft.item.Items.AIR) {
				continue;
			}
			out.add(key);
		}
		return out;
	}

	void tick() {
		searchField.tick();
		if (priceField != null) {
			priceField.tick();
		}
	}

	void render(DrawContext ctx, int mouseX, int mouseY) {
		list.render(ctx, screen.font(), mouseX, mouseY);
		if (selected.isEmpty()) {
			return;
		}
		int listW = w * 58 / 100;
		int dx = x + listW + 8;
		int dw = w - listW - 8;
		ctx.getMatrices().push();
		ctx.getMatrices().translate(dx, y + 20, 0);
		ctx.getMatrices().scale(1.5F, 1.5F, 1.0F);
		ctx.drawItem(icon(selected), 0, 0);
		ctx.getMatrices().pop();
		UiTheme.drawTrimmed(ctx, screen.font(), name(selected), dx + 28, y + 22, dw - 28, UiTheme.TEXT);
		UiTheme.drawTrimmed(ctx, screen.font(), Text.literal(selected), dx + 28, y + 32, dw - 28, UiTheme.TEXT_DIM);
		ctx.drawText(screen.font(), Text.translatable(K + "price"), dx, y + 50, UiTheme.TEXT_DIM, false);
		long auto = auto(selected);
		if (auto > 0) {
			Text at = Text.translatable(K + "auto", CoinDisplay.compact(auto));
			ctx.drawText(screen.font(), at, dx + dw - screen.font().getWidth(at), y + 50, UiTheme.TEXT_DIM, false);
		}
		if (!selected.startsWith("tavern:")) {
			ctx.drawText(screen.font(), Text.translatable(K + "category"), dx, y + 86, UiTheme.TEXT_DIM, false);
		}
		int ly = y + 118;
		for (var line : screen.font().wrapLines(Text.translatable(K + "help"), dw)) {
			ctx.drawText(screen.font(), line, dx, ly, UiTheme.TEXT_DIM, false);
			ly += 10;
		}
	}

	boolean mouseClicked(double mx, double my, int button) {
		return list.mouseClicked(mx, my);
	}

	boolean mouseScrolled(double mx, double my, double amount) {
		return list.mouseScrolled(mx, my, amount);
	}
}
