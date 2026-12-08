package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;

import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.VillageEconomy;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * Economy tab (phase 34e): the market numbers (all provisional until the economy phase) and what each village bought
 * today. Each value is saved with its ✓.
 */
final class EconomyPanel {
	private static final String K = "screen.dungeonmanager.economy.";
	private static final int ROWS = 10;
	private final NpcManagementScreen screen;
	private final int x, y, w, h;
	private final List<TextFieldWidget> fields = new ArrayList<>();

	private EconomyPanel(NpcManagementScreen screen, int x, int y, int w, int h) {
		this.screen = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		JsonObject eco = obj("economy");
		int colW = (w - 4) / 3;
		int i = 0;
		for (String key : VillageEconomy.DEFAULTS.keySet()) {
			int cx = x + (i / ROWS) * colW;
			int cy = y + 22 + (i % ROWS) * 15;
			double v = eco.has(key) ? eco.get(key).getAsDouble() : VillageEconomy.DEFAULTS.get(key);
			TextFieldWidget f = new TextFieldWidget(screen.font(), cx + colW - 62, cy, 44, 12, Text.empty());
			f.setMaxLength(12);
			f.setText(v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v));
			fields.add(f);
			screen.add(f);
			screen.add(new FlatButton(cx + colW - 16, cy - 1, 12, 14, Text.literal("✓"), b -> {
				try {
					VillageClientState.send("set_economy", "key", key, "value", Double.parseDouble(f.getText().trim().replace(',', '.')));
				} catch (NumberFormatException e) {
					// ignored: the field keeps the wrong text so it can be fixed
				}
			}, FlatButton.Style.PRIMARY));
			i++;
		}
		screen.add(new FlatButton(x + w - 110, y + 2, 108, 14, Text.translatable(K + "reset"), b -> VillageClientState.send("reset_economy"),
			FlatButton.Style.DANGER));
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
		ctx.drawText(screen.font(), Text.translatable(K + "provisional"), x + 2, y + 5, UiTheme.ACCENT, false);
		int colW = (w - 4) / 3;
		int i = 0;
		for (String key : VillageEconomy.DEFAULTS.keySet()) {
			int cx = x + (i / ROWS) * colW;
			int cy = y + 24 + (i % ROWS) * 15;
			UiTheme.drawTrimmed(ctx, screen.font(), Text.translatable(K + "key." + key), cx + 2, cy, colW - 66, UiTheme.TEXT);
			i++;
		}
		int ty = y + 26 + ROWS * 15;
		ctx.drawText(screen.font(), Text.translatable(K + "today"), x + 2, ty, UiTheme.TEXT_DIM, false);
		ty += 11;
		JsonObject market = obj("market");
		JsonObject eco = obj("economy");
		long cap = eco.has("daily_cap") ? eco.get("daily_cap").getAsLong() : 0L;
		for (Map.Entry<String, com.google.gson.JsonElement> e : market.entrySet()) {
			if (ty > y + h - 10) {
				break;
			}
			JsonObject d = e.getValue().getAsJsonObject();
			StringBuilder used = new StringBuilder();
			d.getAsJsonObject("demand").entrySet().forEach(u -> used.append(" ").append(u.getKey()).append("=").append(u.getValue().getAsInt()));
			Text line = Text.translatable(K + "today_row", e.getKey(), d.get("day").getAsLong(), d.get("spent").getAsLong(), cap,
				d.get("exported").getAsInt(), used.toString().trim());
			UiTheme.drawTrimmed(ctx, screen.font(), line, x + 2, ty, w - 4, UiTheme.TEXT);
			ty += 10;
		}
	}
}
