package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Guild tab (phase 35a): base price and target stock of every item the guild trades, and its stock. Price 0 = the
 * guild does not buy it. A new mod item can be added by id.
 */
final class GuildPanel {
	private static final String K = "screen.dungeonmanager.guild_tab.";
	private static final int ROW = 18;
	private static final int HEAD = 40;
	private static int scroll;
	private final NpcManagementScreen screen;
	private final int x, y, w, h;
	private final List<TextFieldWidget> fields = new ArrayList<>();
	private final List<Map.Entry<String, JsonElement>> rows = new ArrayList<>();
	private final int visible;

	GuildPanel(NpcManagementScreen screen, int x, int y, int w, int h) {
		this.screen = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		JsonObject root = VillageClientState.extra;
		if (root != null && root.has("guild") && root.get("guild").isJsonObject()) {
			rows.addAll(root.getAsJsonObject("guild").entrySet());
		}
		visible = Math.max(1, (h - HEAD - 4) / ROW);
		scroll = Math.max(0, Math.min(scroll, rows.size() - visible));

		TextFieldWidget newId = field(x + 2, y + 20, 160, "", 128);
		newId.setPlaceholder(Text.translatable(K + "new_id"));
		TextFieldWidget newPrice = field(x + 166, y + 20, 70, "", 12);
		newPrice.setPlaceholder(Text.translatable(K + "price"));
		screen.add(new FlatButton(x + 240, y + 19, 60, 14, Text.translatable(K + "add"),
			b -> VillageClientState.send("guild_set_price", "item", newId.getText().trim(), "price", parse(newPrice.getText())),
			FlatButton.Style.PRIMARY));
		screen.add(new FlatButton(x + w - 110, y + 2, 108, 14, Text.translatable(K + "reset_all"), b -> VillageClientState.send("guild_reset_all"),
			FlatButton.Style.DANGER));

		for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
			Map.Entry<String, JsonElement> e = rows.get(scroll + i);
			String id = e.getKey();
			JsonObject o = e.getValue().getAsJsonObject();
			int ry = y + HEAD + i * ROW;
			int cx = x + w - 20;
			if (o.get("custom").getAsBoolean()) {
				screen.add(new FlatButton(cx, ry, 18, 14, Text.literal("↺"), b -> VillageClientState.send("guild_reset_item", "item", id),
					FlatButton.Style.GHOST));
			}
			cx -= 120;
			TextFieldWidget target = field(cx, ry + 1, 50, Long.toString(o.get("target").getAsLong()), 7);
			screen.add(new FlatButton(cx + 52, ry, 14, 14, Text.literal("✓"),
				b -> VillageClientState.send("guild_set_target", "item", id, "target", parse(target.getText())), FlatButton.Style.NORMAL));
			cx -= 110;
			TextFieldWidget price = field(cx, ry + 1, 76, Long.toString(o.get("base").getAsLong()), 12);
			screen.add(new FlatButton(cx + 78, ry, 14, 14, Text.literal("✓"),
				b -> VillageClientState.send("guild_set_price", "item", id, "price", parse(price.getText())), FlatButton.Style.PRIMARY));
		}
	}

	private TextFieldWidget field(int fx, int fy, int fw, String value, int max) {
		TextFieldWidget f = new TextFieldWidget(screen.font(), fx, fy, fw, 12, Text.empty());
		f.setMaxLength(max);
		f.setText(value);
		fields.add(f);
		screen.add(f);
		return f;
	}

	private static long parse(String s) {
		try {
			return Math.max(0L, Long.parseLong(s.trim().replace(".", "").replace(" ", "")));
		} catch (NumberFormatException e) {
			return -1L;
		}
	}

	void tick() {
		fields.forEach(TextFieldWidget::tick);
	}

	boolean mouseScrolled(double mx, double my, double amount) {
		if (mx < x || mx > x + w || my < y || my > y + h) {
			return false;
		}
		int next = Math.max(0, Math.min(Math.max(0, rows.size() - visible), scroll - (int) Math.signum(amount)));
		if (next != scroll) {
			scroll = next;
			screen.reinit();
		}
		return true;
	}

	void render(DrawContext ctx, int mouseX, int mouseY) {
		ctx.drawText(screen.font(), Text.translatable(K + "title"), x + 2, y + 5, UiTheme.ACCENT, false);
		int hy = y + HEAD - 10;
		ctx.drawText(screen.font(), Text.translatable(K + "col_item"), x + 22, hy, UiTheme.TEXT_DIM, false);
		ctx.drawText(screen.font(), Text.translatable(K + "col_price"), x + w - 20 - 120 - 110, hy, UiTheme.TEXT_DIM, false);
		ctx.drawText(screen.font(), Text.translatable(K + "col_target"), x + w - 20 - 120, hy, UiTheme.TEXT_DIM, false);
		ctx.drawText(screen.font(), Text.translatable(K + "col_stock"), x + w - 20 - 120 - 110 - 70, hy, UiTheme.TEXT_DIM, false);
		for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
			Map.Entry<String, JsonElement> e = rows.get(scroll + i);
			JsonObject o = e.getValue().getAsJsonObject();
			int ry = y + HEAD + i * ROW;
			if (i % 2 == 0) {
				ctx.fill(x, ry - 1, x + w, ry + ROW - 3, 0x10FFFFFF);
			}
			Identifier id = Identifier.tryParse(e.getKey());
			ItemStack stack = id == null ? ItemStack.EMPTY : new ItemStack(Registries.ITEM.get(id));
			ctx.getMatrices().push();
			ctx.getMatrices().translate(x + 2, ry - 1, 0);
			ctx.getMatrices().scale(0.9F, 0.9F, 1.0F);
			ctx.drawItem(stack, 0, 0);
			ctx.getMatrices().pop();
			long base = o.get("base").getAsLong();
			Text name = stack.getName().copy().append(base <= 0L ? Text.translatable(K + "not_bought") : Text.literal(" · " + CoinDisplay.compact(base)));
			UiTheme.drawTrimmed(ctx, screen.font(), name, x + 22, ry + 3, w - 20 - 120 - 110 - 70 - 30, o.get("custom").getAsBoolean() ? UiTheme.ACCENT : UiTheme.TEXT);
			ctx.drawText(screen.font(), Integer.toString(o.get("stock").getAsInt()), x + w - 20 - 120 - 110 - 70, ry + 3, UiTheme.TEXT, false);
		}
		if (rows.size() > visible) {
			String s = (scroll + 1) + "–" + Math.min(rows.size(), scroll + visible) + " / " + rows.size();
			ctx.drawText(screen.font(), s, x + w - 116 - screen.font().getWidth(s), y + 5, UiTheme.TEXT_DIM, false);
		}
	}
}
