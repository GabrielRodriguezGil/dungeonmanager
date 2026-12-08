package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.client.CoinDisplay;
import gabriel.dgm.client.ui.FlatButton;
import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.shop.ShopKind;
import gabriel.dgm.village.shop.ShopNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Buy from a shop display, or manage it as its owner (phase 34c). */
public class ShopScreen extends Screen {
	private static final String K = "screen.dungeonmanager.shop.";
	private static final int ROW = 34;
	private static final int TOP = 58;
	private static final int BTN = 20;
	private int controlsLeft;

	record OfferView(ItemStack item, long price, int stock, long reference) {
	}

	private final BlockPos pos;
	private final boolean manage;
	private final ShopKind kind;
	private final String owner;
	private final long earnings;
	private final Text message;
	private final boolean ok;
	private final List<OfferView> offers;
	private final List<TextFieldWidget> fields = new ArrayList<>();
	private int px, py, pw, ph;

	ShopScreen(BlockPos pos, boolean manage, ShopKind kind, String owner, long earnings, Text message, boolean ok, List<OfferView> offers) {
		super(Text.translatable("block.dungeonmanager.shop_" + kind.id));
		this.pos = pos;
		this.manage = manage;
		this.kind = kind;
		this.owner = owner;
		this.earnings = earnings;
		this.message = message;
		this.ok = ok;
		this.offers = offers;
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ShopNetworking.OPEN, (client, handler, buf, sender) -> {
			BlockPos pos = buf.readBlockPos();
			boolean manage = buf.readBoolean();
			int kind = buf.readVarInt();
			String owner = buf.readString(64);
			long earnings = buf.readVarLong();
			Text message = buf.readText();
			boolean ok = buf.readBoolean();
			int n = Math.min(buf.readVarInt(), 9);
			List<OfferView> offers = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				offers.add(new OfferView(buf.readItemStack(), buf.readVarLong(), buf.readVarInt(), buf.readLong()));
			}
			ShopKind k = ShopKind.values()[Math.max(0, Math.min(kind, ShopKind.values().length - 1))];
			client.execute(() -> client.setScreen(new ShopScreen(pos, manage, k, owner, earnings, message, ok, offers)));
		});
	}

	private void send(String action, int slot, long value) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBlockPos(pos);
		buf.writeString(action, 16);
		buf.writeVarInt(slot);
		buf.writeVarLong(value);
		ClientPlayNetworking.send(ShopNetworking.ACTION, buf);
	}

	@Override
	protected void init() {
		fields.clear();
		pw = Math.min(width - 16, manage ? 580 : 440);
		ph = Math.min(height - 16, TOP + offers.size() * ROW + 26);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		addDrawableChild(new FlatButton(px + pw - 22, py + 4, 18, 18, Text.literal("✕"), b -> close(), FlatButton.Style.GHOST));
		if (manage) {
			addDrawableChild(new FlatButton(px + pw - 132, py + 28, 120, 20, Text.translatable(K + "withdraw"), b -> send("withdraw", 0, 0),
				FlatButton.Style.PRIMARY));
		}
		for (int i = 0; i < offers.size(); i++) {
			final int slot = i;
			OfferView o = offers.get(i);
			int y = py + TOP + i * ROW;
			int by = y + (ROW - 2 - BTN) / 2;
			int right = px + pw - 10;
			if (!manage) {
				FlatButton buy = addDrawableChild(new FlatButton(right - 90, by, 90, BTN, Text.translatable(K + "buy"), b -> send("buy", slot, 0),
					FlatButton.Style.PRIMARY));
				buy.active = !o.item().isEmpty() && o.stock() > 0 && o.price() > 0;
				continue;
			}
			int x = right - 28;
			addDrawableChild(new FlatButton(x, by, 28, BTN, Text.literal("✕"), b -> send("clear", slot, 0), FlatButton.Style.DANGER));
			x -= 4 + 58;
			addDrawableChild(new FlatButton(x, by, 58, BTN, Text.translatable(K + "take"), b -> send("take_stock", slot, 0), FlatButton.Style.NORMAL));
			x -= 4 + 58;
			addDrawableChild(new FlatButton(x, by, 58, BTN, Text.translatable(K + "add"), b -> send("add_stock", slot, 0), FlatButton.Style.NORMAL));
			x -= 8 + 18;
			int priceOk = x;
			x -= 2 + 76;
			TextFieldWidget price = field(x, by + 1, 76, Long.toString(o.price()));
			addDrawableChild(new FlatButton(priceOk, by, 18, BTN, Text.literal("✓"), b -> send("set_price", slot, parse(price.getText())),
				FlatButton.Style.PRIMARY));
			x -= 8 + 18;
			int countOk = x;
			x -= 2 + 34;
			TextFieldWidget count = field(x, by + 1, 34, Integer.toString(Math.max(1, o.item().getCount())));
			addDrawableChild(new FlatButton(countOk, by, 18, BTN, Text.literal("✓"), b -> send("set_count", slot, parse(count.getText())),
				FlatButton.Style.NORMAL));
			controlsLeft = x;
			addDrawableChild(new FlatButton(px + 10, by, 24, BTN, Text.literal("✋"), b -> send("set_item", slot, 0), FlatButton.Style.NORMAL));
		}
	}

	private TextFieldWidget field(int x, int y, int w, String value) {
		TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, BTN - 2, Text.empty());
		f.setMaxLength(10);
		f.setText(value);
		fields.add(f);
		return addDrawableChild(f);
	}

	private static long parse(String s) {
		try {
			return Math.max(0L, Long.parseLong(s.trim()));
		} catch (NumberFormatException e) {
			return 0L;
		}
	}

	@Override
	public void tick() {
		fields.forEach(TextFieldWidget::tick);
	}

	private Text hint(OfferView o) {
		if (o.reference() <= 0L) {
			return Text.translatable(K + "hint.no_reference");
		}
		double r = (double) o.price() / o.reference();
		String key = r <= 0.8D ? "cheap" : r <= 1.2D ? "fair" : r < 3.0D ? "dear" : "none";
		return Text.translatable(K + "hint." + key, CoinDisplay.compact(o.reference()));
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, UiTheme.BACKDROP);
		UiTheme.panel(ctx, px, py, pw, ph, UiTheme.PANEL, UiTheme.BORDER);
		ctx.drawText(textRenderer, title.copy().append(" · ").append(Text.translatable(K + "owner", owner)), px + 10, py + 9, UiTheme.ACCENT, false);
		if (manage) {
			ctx.drawText(textRenderer, Text.translatable(K + "earnings", CoinDisplay.compact(earnings)), px + 10, py + 28, UiTheme.SUCCESS, false);
			ctx.drawText(textRenderer, Text.translatable(K + "manage_hint"), px + 10, py + 40, UiTheme.TEXT_DIM, false);
		} else {
			ctx.drawText(textRenderer, Text.translatable(K + "buy_hint"), px + 10, py + 32, UiTheme.TEXT_DIM, false);
		}
		for (int i = 0; i < offers.size(); i++) {
			OfferView o = offers.get(i);
			int y = py + TOP + i * ROW;
			ctx.fill(px + 4, y, px + pw - 4, y + ROW - 2, i % 2 == 0 ? 0x18FFFFFF : 0x0CFFFFFF);
			int x = px + (manage ? 40 : 10);
			if (o.item().isEmpty()) {
				Text empty = kind == ShopKind.MANNEQUIN ? Text.translatable(K + "slot." + ShopKind.ARMOR_SLOTS[i].getName()) : Text.translatable(K + "empty");
				ctx.drawText(textRenderer, empty, x + 32, y + 12, UiTheme.TEXT_DISABLED, false);
				continue;
			}
			// Item 1.5x bigger.
			ctx.getMatrices().push();
			ctx.getMatrices().translate(x, y + 4, 0);
			ctx.getMatrices().scale(1.5F, 1.5F, 1.0F);
			ctx.drawItem(o.item(), 0, 0);
			ctx.drawItemInSlot(textRenderer, o.item(), 0, 0);
			ctx.getMatrices().pop();
			int textW = (manage ? controlsLeft : px + pw - 210) - (x + 32) - 6;
			UiTheme.drawTrimmed(ctx, textRenderer, o.item().getName(), x + 32, y + 6, textW, UiTheme.TEXT);
			Text sub = Text.translatable(K + "stock", o.stock());
			if (manage) {
				sub = sub.copy().append(" · ").append(hint(o));
			}
			UiTheme.drawTrimmed(ctx, textRenderer, sub, x + 32, y + 18, textW, UiTheme.TEXT_DIM);
			if (!manage) {
				String p = CoinDisplay.compact(o.price());
				int pxr = px + pw - 110 - textRenderer.getWidth(p);
				ctx.drawText(textRenderer, p, pxr, y + 12, UiTheme.ACCENT, false);
				ctx.drawItem(CoinDisplay.icon(o.price()), pxr - 20, y + 8);
			}
		}
		if (message != null && !message.getString().isEmpty()) {
			UiTheme.drawTrimmed(ctx, textRenderer, message, px + 10, py + ph - 16, pw - 20, ok ? UiTheme.SUCCESS : UiTheme.ERROR);
		}
		super.render(ctx, mouseX, mouseY, delta);
	}

	@Override
	public void close() {
		if (manage) {
			send("close", 0, 0);
		}
		super.close();
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
