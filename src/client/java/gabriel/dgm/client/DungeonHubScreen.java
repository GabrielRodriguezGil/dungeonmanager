package gabriel.dgm.client;

import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.client.village.NpcManagementScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/**
 * Menu of /dungeon (phase 34): two big buttons far apart, each with its own icon and colour, so the dungeon and the
 * village never get mixed up. /dungeon dungeon and /dungeon npcs open each side directly.
 */
public class DungeonHubScreen extends Screen {
	private static final int CARD_W = 150;
	private static final int CARD_H = 110;
	private static final int GAP = 60;

	public DungeonHubScreen() {
		super(Text.translatable("screen.dungeonmanager.hub.title"));
	}

	@Override
	protected void init() {
		int total = CARD_W * 2 + GAP;
		int x = (width - total) / 2;
		int y = (height - CARD_H) / 2 + 6;
		addDrawableChild(new Card(x, y, Text.translatable("screen.dungeonmanager.hub.dungeon"),
			Text.translatable("screen.dungeonmanager.hub.dungeon_desc"), new ItemStack(Items.IRON_SWORD), 0xFFE0A84A, 0xFF3A2A12,
			b -> client.setScreen(new DungeonManagementScreen())));
		addDrawableChild(new Card(x + CARD_W + GAP, y, Text.translatable("screen.dungeonmanager.hub.village"),
			Text.translatable("screen.dungeonmanager.hub.village_desc"), new ItemStack(Items.BELL), 0xFF5BC07A, 0xFF143A22,
			b -> client.setScreen(new NpcManagementScreen())));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		context.fill(0, 0, width, height, UiTheme.BACKDROP);
		int total = CARD_W * 2 + GAP;
		int x = (width - total) / 2;
		int y = (height - CARD_H) / 2 + 6;
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, y - 24, UiTheme.TEXT);
		// Divider between the two worlds.
		context.fill(width / 2, y + 8, width / 2 + 1, y + CARD_H - 8, UiTheme.BORDER_LIGHT);
		super.render(context, mouseX, mouseY, delta);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	private final class Card extends ButtonWidget {
		private final Text desc;
		private final ItemStack icon;
		private final int accent;
		private final int fill;

		Card(int x, int y, Text title, Text desc, ItemStack icon, int accent, int fill, PressAction action) {
			super(x, y, CARD_W, CARD_H, title, action, DEFAULT_NARRATION_SUPPLIER);
			this.desc = desc;
			this.icon = icon;
			this.accent = accent;
			this.fill = fill;
		}

		@Override
		public void renderButton(DrawContext context, int mouseX, int mouseY, float delta) {
			boolean hover = isHovered();
			int x = getX();
			int y = getY();
			context.fill(x, y, x + width, y + height, hover ? (fill | 0x00202020) : fill);
			context.drawBorder(x, y, width, height, hover ? 0xFFFFFFFF : accent);
			context.fill(x, y, x + width, y + 3, accent);
			context.getMatrices().push();
			context.getMatrices().translate(x + width / 2.0F - 16, y + 14, 0);
			context.getMatrices().scale(2.0F, 2.0F, 1.0F);
			context.drawItem(icon, 0, 0);
			context.getMatrices().pop();
			context.drawCenteredTextWithShadow(textRenderer, getMessage(), x + width / 2, y + 56, accent);
			int lineY = y + 72;
			for (var line : textRenderer.wrapLines(desc, width - 16)) {
				context.drawText(textRenderer, line, x + (width - textRenderer.getWidth(line)) / 2, lineY, UiTheme.TEXT_DIM, false);
				lineY += 10;
			}
		}
	}
}
