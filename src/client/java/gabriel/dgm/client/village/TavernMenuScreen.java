package gabriel.dgm.client.village;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.TavernMenu;
import gabriel.dgm.village.TavernNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

/** The tavern menu (phase 34b2): click a dish to order it; it is paid now and eaten or drunk when it arrives. */
public class TavernMenuScreen extends Screen {
	private static final int ROW = 20;
	private final int entityId;
	private final long[] prices;
	private int px, py, pw, ph;

	public TavernMenuScreen(int entityId, String tavern, long[] prices) {
		super(Text.translatable("screen.dungeonmanager.tavern.title", tavern));
		this.entityId = entityId;
		this.prices = prices;
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TavernNetworking.MENU, (client, handler, buf, sender) -> {
			int id = buf.readVarInt();
			String tavern = buf.readString(64);
			int n = Math.min(buf.readVarInt(), 64);
			long[] prices = new long[n];
			for (int i = 0; i < n; i++) {
				prices[i] = buf.readVarLong();
			}
			client.execute(() -> client.setScreen(new TavernMenuScreen(id, tavern, prices)));
		});
	}

	@Override
	protected void init() {
		int half = (TavernMenu.MENU.size() + 1) / 2;
		pw = Math.min(width - 16, 440);
		ph = Math.min(height - 16, 40 + half * ROW + 10);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
	}

	private int indexAt(double mx, double my) {
		int half = (TavernMenu.MENU.size() + 1) / 2;
		int colW = (pw - 16) / 2;
		int col = (int) ((mx - px - 8) / colW);
		int row = (int) ((my - py - 36) / ROW);
		if (mx < px + 8 || my < py + 36 || col < 0 || col > 1 || row < 0 || row >= half) {
			return -1;
		}
		int i = col * half + row;
		return i < TavernMenu.MENU.size() ? i : -1;
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, UiTheme.BACKDROP);
		UiTheme.panel(ctx, px, py, pw, ph, 0xF02A1E14, 0xFF8C6528);
		ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, py + 8, UiTheme.ACCENT);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.dungeonmanager.tavern.hint"), width / 2, py + 20, UiTheme.TEXT_DIM);
		int half = (TavernMenu.MENU.size() + 1) / 2;
		int colW = (pw - 16) / 2;
		int hover = indexAt(mouseX, mouseY);
		for (int i = 0; i < TavernMenu.MENU.size(); i++) {
			TavernMenu.Dish d = TavernMenu.MENU.get(i);
			int x = px + 8 + (i / half) * colW;
			int y = py + 36 + (i % half) * ROW;
			if (i == hover) {
				ctx.fill(x, y, x + colW - 4, y + ROW - 2, UiTheme.ROW_HOVER);
			}
			ctx.drawItem(d.stack(), x + 2, y + 1);
			long price = i < prices.length ? prices[i] : d.defaultPrice();
			String p = CoinDisplay.compact(price);
			int pwid = textRenderer.getWidth(p);
			UiTheme.drawTrimmed(ctx, textRenderer, Text.translatable("village.dungeonmanager.dish." + d.id()), x + 22, y + 2, colW - 50 - pwid, UiTheme.TEXT);
			UiTheme.drawTrimmed(ctx, textRenderer, Text.translatable("village.dungeonmanager.dish." + d.id() + ".desc"), x + 22, y + 11, colW - 30, UiTheme.TEXT_DIM);
			ctx.drawText(textRenderer, p, x + colW - 22 - pwid, y + 5, UiTheme.ACCENT, false);
			ctx.getMatrices().push();
			ctx.getMatrices().translate(x + colW - 20, y + 2, 0);
			ctx.getMatrices().scale(0.75F, 0.75F, 1.0F);
			ctx.drawItem(CoinDisplay.icon(price), 0, 0);
			ctx.getMatrices().pop();
		}
		super.render(ctx, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int i = indexAt(mouseX, mouseY);
		if (i >= 0 && button == 0) {
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeVarInt(entityId);
			buf.writeVarInt(i);
			ClientPlayNetworking.send(TavernNetworking.ORDER, buf);
			close();
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
