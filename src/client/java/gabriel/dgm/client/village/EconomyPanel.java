package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.VillageEconomy;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * Economy tab (phase 34e, numbers fixed in 35b): the market numbers grouped by section (market, budgets, adventurers,
 * demand, upgrade factors) in four columns, and what each village spent today against its cap. Each value is saved
 * with its ✓.
 */
final class EconomyPanel {
	private static final String K = "screen.dungeonmanager.economy.";
	private static final int COLS = 4;
	private static final int LINE = 13;
	private static final int TOP = 20;
	private final NpcManagementScreen screen;
	private final int x, y, w, h;
	private final List<TextFieldWidget> fields = new ArrayList<>();
	/** Layout lines: a section title ("#section") or a key. */
	private final List<String> lines = new ArrayList<>();
	private final int perCol;

	private EconomyPanel(NpcManagementScreen screen, int x, int y, int w, int h) {
		this.screen = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		String last = "";
		for (String key : VillageEconomy.DEFAULTS.keySet()) {
			String section = section(key);
			if (!section.equals(last)) {
				lines.add("#" + section);
				last = section;
			}
			lines.add(key);
		}
		perCol = (lines.size() + COLS - 1) / COLS;
		JsonObject eco = obj("economy");
		int colW = (w - 4) / COLS;
		for (int i = 0; i < lines.size(); i++) {
			String key = lines.get(i);
			if (key.startsWith("#")) {
				continue;
			}
			int cx = x + (i / perCol) * colW;
			int cy = y + TOP + (i % perCol) * LINE;
			double v = eco.has(key) ? eco.get(key).getAsDouble() : VillageEconomy.DEFAULTS.get(key);
			TextFieldWidget f = new TextFieldWidget(screen.font(), cx + colW - 70, cy, 52, 11, Text.empty());
			f.setMaxLength(12);
			f.setText(v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v));
			fields.add(f);
			screen.add(f);
			screen.add(new FlatButton(cx + colW - 16, cy - 1, 12, 13, Text.literal("✓"), b -> {
				try {
					VillageClientState.send("set_economy", "key", key, "value", Double.parseDouble(f.getText().trim().replace(',', '.')));
				} catch (NumberFormatException e) {
					// ignored: the field keeps the wrong text so it can be fixed
				}
			}, FlatButton.Style.PRIMARY));
		}
		screen.add(new FlatButton(x + w - 110, y + 2, 108, 14, Text.translatable(K + "reset"), b -> VillageClientState.send("reset_economy"),
			FlatButton.Style.DANGER));
	}

	private static String section(String key) {
		if (key.startsWith("budget.")) {
			return "budgets";
		}
		if (key.startsWith("adventurer")) {
			return "adventurers";
		}
		if (key.startsWith("demand.")) {
			return "demand";
		}
		if (key.startsWith("gear_level.") || key.equals("enchant_factor")) {
			return "upgrades";
		}
		if (key.startsWith("estate.")) {
			return "estates";
		}
		return "market";
	}

	static Object create(NpcManagementScreen screen, int x, int y, int w, int h) {
		return new EconomyPanel(screen, x, y, w, h);
	}

	private static JsonObject obj(String key) {
		JsonObject root = VillageClientState.extra;
		return root != null && root.has(key) && root.get(key).isJsonObject() ? root.getAsJsonObject(key) : new JsonObject();
	}

	void tick() {
		fields.forEach(TextFieldWidget::tick);
	}

	void render(DrawContext ctx, int mouseX, int mouseY) {
		ctx.drawText(screen.font(), Text.translatable(K + "title"), x + 2, y + 5, UiTheme.ACCENT, false);
		int colW = (w - 4) / COLS;
		for (int i = 0; i < lines.size(); i++) {
			String key = lines.get(i);
			int cx = x + (i / perCol) * colW;
			int cy = y + TOP + (i % perCol) * LINE + 2;
			if (key.startsWith("#")) {
				ctx.drawText(screen.font(), Text.translatable(K + "section." + key.substring(1)), cx + 2, cy, UiTheme.ACCENT, false);
			} else {
				Text label = key.startsWith("gear_level.") ? Text.translatable(K + "gear_level", levelName(key.substring(11)))
					: Text.translatable(K + "key." + key);
				UiTheme.drawTrimmed(ctx, screen.font(), label, cx + 6, cy, colW - 80, UiTheme.TEXT);
			}
		}
		int ty = y + TOP + perCol * LINE + 6;
		if (ty > y + h - 10) {
			return;
		}
		ctx.drawText(screen.font(), Text.translatable(K + "today"), x + 2, ty, UiTheme.TEXT_DIM, false);
		ty += 11;
		JsonObject market = obj("market");
		JsonObject eco = obj("economy");
		long cap = eco.has("daily_cap") ? eco.get("daily_cap").getAsLong() : 0L;
		for (Map.Entry<String, JsonElement> e : market.entrySet()) {
			if (ty > y + h - 10) {
				break;
			}
			JsonObject d = e.getValue().getAsJsonObject();
			StringBuilder used = new StringBuilder();
			d.getAsJsonObject("demand").entrySet().forEach(u -> used.append(" ").append(u.getKey()).append("=").append(u.getValue().getAsInt()));
			Text line = Text.translatable(K + "today_row", e.getKey(), d.get("day").getAsLong(), CoinDisplay.compact(d.get("spent").getAsLong()),
				CoinDisplay.compact(cap), d.get("exported").getAsInt(), used.toString().trim());
			UiTheme.drawTrimmed(ctx, screen.font(), line, x + 2, ty, w - 4, UiTheme.TEXT);
			ty += 10;
		}
	}

	private static String levelName(String n) {
		int level = Integer.parseInt(n);
		if (level <= 10) {
			return "+" + level;
		}
		return Text.translatable("gear.dungeonmanager.level." + level).getString();
	}
}
