package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.estate.EstateNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/**
 * Estate board (phase 35c): the building plots of the village. A free plot shows how many houses of each class fit
 * and their price, with a button per class; a bought one shows its owner, the build progress and the rent.
 */
public class EstateScreen extends Screen {
	private static final String K = "screen.dungeonmanager.estate.";
	private static final String[] TIERS = {"LOW", "MIDDLE", "HIGH"};
	private static final int ROW = 34;
	private static final int TOP = 58;
	private static int scroll;

	record Plot(String id, int sx, int sz, boolean sold, String owner, String tier, int houses, long rent, long paid, int progress,
			long msLeft, int[] capacity) {
	}

	private final BlockPos pos;
	private final String village;
	private final Text message;
	private final boolean ok;
	private final long[] costs;
	private final double payback;
	private final double buildHours;
	private final List<Plot> plots;
	private int px, py, pw, ph, visible;

	EstateScreen(BlockPos pos, String village, Text message, boolean ok, long[] costs, double payback, double buildHours, List<Plot> plots) {
		super(Text.translatable("block.dungeonmanager.estate_board"));
		this.pos = pos;
		this.village = village;
		this.message = message;
		this.ok = ok;
		this.costs = costs;
		this.payback = payback;
		this.buildHours = buildHours;
		this.plots = plots;
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(EstateNetworking.OPEN, (client, handler, buf, sender) -> {
			BlockPos pos = buf.readBlockPos();
			String village = buf.readString(64);
			Text message = buf.readText();
			boolean ok = buf.readBoolean();
			long[] costs = new long[3];
			for (int i = 0; i < 3; i++) {
				costs[i] = buf.readVarLong();
			}
			double payback = buf.readDouble();
			double hours = buf.readDouble();
			int n = Math.min(buf.readVarInt(), EstateNetworking.MAX_PLOTS);
			List<Plot> plots = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				String id = buf.readString(32);
				int sx = buf.readVarInt();
				int sz = buf.readVarInt();
				if (buf.readBoolean()) {
					plots.add(new Plot(id, sx, sz, true, buf.readString(64), buf.readString(8), buf.readVarInt(), buf.readVarLong(),
						buf.readVarLong(), buf.readVarInt(), buf.readVarLong(), new int[3]));
				} else {
					int[] cap = {buf.readVarInt(), buf.readVarInt(), buf.readVarInt()};
					plots.add(new Plot(id, sx, sz, false, "", "", 0, 0L, 0L, 0, 0L, cap));
				}
			}
			client.execute(() -> {
				if (!(client.currentScreen instanceof EstateScreen)) {
					scroll = 0;
				}
				client.setScreen(new EstateScreen(pos, village, message, ok, costs, payback, hours, plots));
			});
		});
	}

	private void buy(String plot, String tier) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBlockPos(pos);
		buf.writeString(plot, 32);
		buf.writeString(tier, 8);
		ClientPlayNetworking.send(EstateNetworking.ACTION, buf);
	}

	@Override
	protected void init() {
		pw = Math.min(width - 16, 600);
		ph = Math.min(height - 16, TOP + Math.max(1, plots.size()) * ROW + 24);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		visible = Math.max(1, (ph - TOP - 24) / ROW);
		scroll = Math.max(0, Math.min(scroll, plots.size() - visible));
		addDrawableChild(new FlatButton(px + pw - 22, py + 4, 18, 18, Text.literal("✕"), b -> close(), FlatButton.Style.GHOST));
		for (int i = 0; i < visible && scroll + i < plots.size(); i++) {
			Plot p = plots.get(scroll + i);
			if (p.sold()) {
				continue;
			}
			int by = py + TOP + i * ROW + 8;
			int x = px + pw - 10;
			for (int t = 2; t >= 0; t--) {
				final String tier = TIERS[t];
				int n = p.capacity()[t];
				x -= 112;
				FlatButton b = addDrawableChild(new FlatButton(x, by, 108, 18,
					Text.translatable(K + "buy", n, Text.translatable("village.dungeonmanager.tier." + tier.toLowerCase())),
					btn -> buy(p.id(), tier), FlatButton.Style.PRIMARY));
				b.active = n > 0;
			}
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		int next = Math.max(0, Math.min(Math.max(0, plots.size() - visible), scroll - (int) Math.signum(amount)));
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
		ctx.drawText(textRenderer, title.copy().append(" · " + village), px + 10, py + 9, UiTheme.ACCENT, false);
		Text prices = Text.translatable(K + "prices", CoinDisplay.compact(costs[0]), CoinDisplay.compact(costs[1]), CoinDisplay.compact(costs[2]),
			fmt(payback), fmt(buildHours));
		UiTheme.drawTrimmed(ctx, textRenderer, prices, px + 10, py + 26, pw - 40, UiTheme.TEXT_DIM);
		UiTheme.drawTrimmed(ctx, textRenderer, Text.translatable(K + "hint"), px + 10, py + 38, pw - 20, UiTheme.TEXT_DIM);
		if (plots.isEmpty()) {
			ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable(K + "none"), px + pw / 2, py + TOP + 10, UiTheme.TEXT_DIM);
		}
		for (int i = 0; i < visible && scroll + i < plots.size(); i++) {
			Plot p = plots.get(scroll + i);
			int y = py + TOP + i * ROW;
			ctx.fill(px + 4, y, px + pw - 4, y + ROW - 2, i % 2 == 0 ? 0x18FFFFFF : 0x0CFFFFFF);
			Text name = Text.translatable(K + "plot", p.id(), p.sx(), p.sz());
			int textW = p.sold() ? pw - 20 : pw - 20 - 3 * 112;
			UiTheme.drawTrimmed(ctx, textRenderer, name, px + 10, y + 5, textW, UiTheme.TEXT);
			Text sub;
			if (!p.sold()) {
				sub = Text.translatable(K + "free");
			} else if (p.progress() < 100) {
				sub = Text.translatable(K + "building", p.owner(), p.houses(), Text.translatable("village.dungeonmanager.tier." + p.tier().toLowerCase()),
					p.progress(), fmt(p.msLeft() / 3_600_000.0D));
			} else {
				sub = Text.translatable(K + "built", p.owner(), p.houses(), Text.translatable("village.dungeonmanager.tier." + p.tier().toLowerCase()),
					CoinDisplay.compact(p.rent()), CoinDisplay.compact(p.paid()));
			}
			UiTheme.drawTrimmed(ctx, textRenderer, sub, px + 10, y + 18, textW, p.sold() ? UiTheme.ACCENT : UiTheme.TEXT_DIM);
		}
		if (message != null && !message.getString().isEmpty()) {
			UiTheme.drawTrimmed(ctx, textRenderer, message, px + 10, py + ph - 16, pw - 20, ok ? UiTheme.SUCCESS : UiTheme.ERROR);
		}
		super.render(ctx, mouseX, mouseY, delta);
	}

	private static String fmt(double v) {
		return v == Math.rint(v) ? Long.toString((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
