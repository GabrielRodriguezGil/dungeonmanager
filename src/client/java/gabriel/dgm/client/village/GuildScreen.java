package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.guild.GuildNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/**
 * Adventurers' guild counter (phase 35a): one row per item the player carries or the guild holds. Sell 1 / sell all,
 * buy 1 / buy 16. Prices are those of the next unit; selling or buying many moves them unit by unit.
 */
public class GuildScreen extends Screen {
	private static final String K = "screen.dungeonmanager.guild.";
	private static final int ROW = 30;
	private static final int TOP = 44;
	private static final int BTN = 18;
	private static int scroll;

	record Row(String id, ItemStack item, int held, int stock, long pay, long ask) {
	}

	private final BlockPos pos;
	private final Text message;
	private final boolean ok;
	private final List<Row> rows;
	private int px, py, pw, ph, visible;

	GuildScreen(BlockPos pos, Text message, boolean ok, List<Row> rows) {
		super(Text.translatable("block.dungeonmanager.guild_counter"));
		this.pos = pos;
		this.message = message;
		this.ok = ok;
		this.rows = rows;
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(GuildNetworking.OPEN, (client, handler, buf, sender) -> {
			BlockPos pos = buf.readBlockPos();
			Text message = buf.readText();
			boolean ok = buf.readBoolean();
			int n = Math.min(buf.readVarInt(), GuildNetworking.MAX_ROWS);
			List<Row> rows = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				rows.add(new Row(buf.readString(128), buf.readItemStack(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong()));
			}
			client.execute(() -> {
				if (!(client.currentScreen instanceof GuildScreen)) {
					scroll = 0;
				}
				client.setScreen(new GuildScreen(pos, message, ok, rows));
			});
		});
	}

	private void send(String action, String id, int count) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBlockPos(pos);
		buf.writeString(action, 8);
		buf.writeString(id, 128);
		buf.writeVarInt(count);
		ClientPlayNetworking.send(GuildNetworking.ACTION, buf);
	}

	@Override
	protected void init() {
		pw = Math.min(width - 16, 560);
		ph = Math.min(height - 16, TOP + Math.max(1, rows.size()) * ROW + 24);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		visible = Math.max(1, (ph - TOP - 24) / ROW);
		scroll = Math.max(0, Math.min(scroll, rows.size() - visible));
		addDrawableChild(new FlatButton(px + pw - 22, py + 4, 18, 18, Text.literal("✕"), b -> close(), FlatButton.Style.GHOST));
		for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
			Row r = rows.get(scroll + i);
			int by = py + TOP + i * ROW + (ROW - 2 - BTN) / 2;
			int x = px + pw - 10;
			x -= 54;
			FlatButton buy16 = addDrawableChild(new FlatButton(x, by, 54, BTN, Text.translatable(K + "buy_n", 16), b -> send("buy", r.id(), 16),
				FlatButton.Style.NORMAL));
			buy16.active = r.stock() > 1;
			x -= 4 + 54;
			FlatButton buy1 = addDrawableChild(new FlatButton(x, by, 54, BTN, Text.translatable(K + "buy_n", 1), b -> send("buy", r.id(), 1),
				FlatButton.Style.PRIMARY));
			buy1.active = r.stock() > 0;
			x -= 14 + 64;
			FlatButton sellAll = addDrawableChild(new FlatButton(x, by, 64, BTN, Text.translatable(K + "sell_all"), b -> send("sell", r.id(), -1),
				FlatButton.Style.NORMAL));
			sellAll.active = r.held() > 0;
			x -= 4 + 54;
			FlatButton sell1 = addDrawableChild(new FlatButton(x, by, 54, BTN, Text.translatable(K + "sell_n", 1), b -> send("sell", r.id(), 1),
				FlatButton.Style.PRIMARY));
			sell1.active = r.held() > 0;
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		int max = Math.max(0, rows.size() - visible);
		int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(amount)));
		if (next != scroll) {
			scroll = next;
			clearAndInit();
		}
		return true;
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, UiTheme.BACKDROP);
		UiTheme.panel(ctx, px, py, pw, ph, UiTheme.PANEL, UiTheme.BORDER);
		ctx.drawText(textRenderer, title, px + 10, py + 9, UiTheme.ACCENT, false);
		ctx.drawText(textRenderer, Text.translatable(K + "hint"), px + 10, py + 24, UiTheme.TEXT_DIM, false);
		if (rows.isEmpty()) {
			ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable(K + "empty"), px + pw / 2, py + TOP + 10, UiTheme.TEXT_DIM);
		}
		int textRight = px + pw - 10 - 54 - 4 - 54 - 14 - 64 - 4 - 54 - 8;
		for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
			Row r = rows.get(scroll + i);
			int y = py + TOP + i * ROW;
			ctx.fill(px + 4, y, px + pw - 4, y + ROW - 2, i % 2 == 0 ? 0x18FFFFFF : 0x0CFFFFFF);
			ctx.drawItem(r.item(), px + 10, y + 6);
			int tx = px + 32;
			int tw = textRight - tx;
			UiTheme.drawTrimmed(ctx, textRenderer, r.item().getName(), tx, y + 4, tw, UiTheme.TEXT);
			Text sub = Text.translatable(K + "row", r.held(), r.stock(), CoinDisplay.compact(r.pay()),
				r.stock() > 0 ? CoinDisplay.compact(r.ask()) : "—");
			UiTheme.drawTrimmed(ctx, textRenderer, sub, tx, y + 16, tw, UiTheme.TEXT_DIM);
		}
		if (rows.size() > visible) {
			String s = (scroll + 1) + "–" + Math.min(rows.size(), scroll + visible) + " / " + rows.size();
			ctx.drawText(textRenderer, s, px + pw - 10 - textRenderer.getWidth(s), py + 24, UiTheme.TEXT_DIM, false);
		}
		if (message != null && !message.getString().isEmpty()) {
			UiTheme.drawTrimmed(ctx, textRenderer, message, px + 10, py + ph - 16, pw - 20, ok ? UiTheme.SUCCESS : UiTheme.ERROR);
		}
		super.render(ctx, mouseX, mouseY, delta);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
