package gabriel.dgm.client;

import java.util.List;

import gabriel.dgm.blocks.ForgeRecipe;
import gabriel.dgm.blocks.ManaForgeBlockEntity;
import gabriel.dgm.blocks.ManaForgeScreenHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Screen of the mana forge: recipe list on the left, the counters of the selected recipe (stored / needed, green
 * when complete) in the middle, the deposit and result slots on the right, and the Infuse and Withdraw buttons.
 * Every action goes to the server as a vanilla button click; the counters come from the forge block entity.
 */
public class ManaForgeScreen extends HandledScreen<ManaForgeScreenHandler> {
	private static final int WIDTH = 248;
	private static final int HEIGHT = 222;
	private static final int LIST_X = 8;
	private static final int LIST_Y = 18;
	private static final int LIST_W = 76;
	private static final int ROW_H = 20;
	private static final int VISIBLE_ROWS = 5;
	private static final int COUNTERS_X = 90;
	private static final int COUNTERS_Y = 20;
	private static final int COUNTER_W = 62;
	private static final int COUNTER_H = 18;
	private static final int BG = 0xFF2A2630;
	private static final int PANEL = 0xFF1B1820;
	private static final int BORDER = 0xFF5C4A6E;
	private static final int SLOT_BG = 0xFF111015;
	private static final int ROW_SELECTED = 0xFF3A5A66;
	private static final int ROW_HOVER = 0xFF3A3442;
	private static final int GREEN = 0x55FF55;
	private static final int RED = 0xFF6655;
	private static final int MANA = 0xFF6CEBFF;

	private ButtonWidget infuseButton;
	private ButtonWidget withdrawButton;
	private int scroll;

	public ManaForgeScreen(ManaForgeScreenHandler handler, PlayerInventory inventory, Text title) {
		super(handler, inventory, title);
		backgroundWidth = WIDTH;
		backgroundHeight = HEIGHT;
		playerInventoryTitleX = ManaForgeScreenHandler.INVENTORY_X;
		playerInventoryTitleY = ManaForgeScreenHandler.INVENTORY_Y - 11;
	}

	@Override
	protected void init() {
		super.init();
		infuseButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_forge.infuse"),
			button -> click(ManaForgeScreenHandler.BUTTON_INFUSE)).dimensions(x + COUNTERS_X, y + 114, 60, 20).build());
		withdrawButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_forge.withdraw"),
			button -> click(ManaForgeScreenHandler.BUTTON_WITHDRAW)).dimensions(x + COUNTERS_X + 64, y + 114, 60, 20)
			.tooltip(net.minecraft.client.gui.tooltip.Tooltip.of(
				Text.translatable("screen.dungeonmanager.mana_forge.withdraw.tooltip"))).build());
	}

	private void click(int id) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.interactionManager != null) {
			client.interactionManager.clickButton(handler.syncId, id);
		}
	}

	private ManaForgeBlockEntity forge() {
		MinecraftClient client = MinecraftClient.getInstance();
		return client.world != null && client.world.getBlockEntity(handler.getPos()) instanceof ManaForgeBlockEntity forge
			? forge : null;
	}

	private ForgeRecipe selected(ManaForgeBlockEntity forge) {
		Identifier id = forge == null ? null : forge.getSelectedRecipe();
		for (ForgeRecipe recipe : handler.getRecipes()) {
			if (recipe.id().equals(id)) {
				return recipe;
			}
		}
		return null;
	}

	@Override
	protected void handledScreenTick() {
		super.handledScreenTick();
		ManaForgeBlockEntity forge = forge();
		ForgeRecipe recipe = selected(forge);
		infuseButton.active = forge != null && recipe != null && !forge.isInfusing() && forge.isComplete(recipe);
		withdrawButton.active = forge != null && !forge.isInfusing();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		renderBackground(context);
		super.render(context, mouseX, mouseY, delta);
		drawMouseoverTooltip(context, mouseX, mouseY);
		renderHoverTooltips(context, mouseX, mouseY);
	}

	@Override
	protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
		context.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, BORDER);
		context.fill(x, y, x + WIDTH, y + HEIGHT, BG);
		context.fill(x + LIST_X - 1, y + LIST_Y - 1, x + LIST_X + LIST_W + 1, y + LIST_Y + VISIBLE_ROWS * ROW_H + 1, PANEL);
		context.fill(x + COUNTERS_X - 1, y + COUNTERS_Y - 3, x + COUNTERS_X + 2 * COUNTER_W + 1,
			y + COUNTERS_Y + 5 * COUNTER_H + 1, PANEL);
		slotBg(context, ManaForgeScreenHandler.DEPOSIT_X, ManaForgeScreenHandler.DEPOSIT_Y);
		slotBg(context, ManaForgeScreenHandler.RESULT_X, ManaForgeScreenHandler.RESULT_Y);
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				slotBg(context, ManaForgeScreenHandler.INVENTORY_X + col * 18, ManaForgeScreenHandler.INVENTORY_Y + row * 18);
			}
		}
		for (int col = 0; col < 9; col++) {
			slotBg(context, ManaForgeScreenHandler.INVENTORY_X + col * 18, ManaForgeScreenHandler.INVENTORY_Y + 58);
		}

		ManaForgeBlockEntity forge = forge();
		ForgeRecipe selected = selected(forge);
		List<ForgeRecipe> recipes = handler.getRecipes();
		scroll = MathHelper.clamp(scroll, 0, Math.max(0, recipes.size() - VISIBLE_ROWS));
		for (int i = 0; i < VISIBLE_ROWS && scroll + i < recipes.size(); i++) {
			ForgeRecipe recipe = recipes.get(scroll + i);
			int rx = x + LIST_X;
			int ry = y + LIST_Y + i * ROW_H;
			boolean hover = isIn(mouseX, mouseY, rx, ry, LIST_W, ROW_H);
			if (recipe == selected) {
				context.fill(rx, ry, rx + LIST_W, ry + ROW_H, ROW_SELECTED);
			} else if (hover) {
				context.fill(rx, ry, rx + LIST_W, ry + ROW_H, ROW_HOVER);
			}
			ItemStack result = new ItemStack(Registries.ITEM.get(recipe.result()));
			context.drawItem(result, rx + 2, ry + 2);
			context.drawText(textRenderer, textRenderer.trimToWidth(result.getName(), LIST_W - 22).getString(),
				rx + 20, ry + 6, 0xFFFFFF, false);
		}
		if (recipes.isEmpty()) {
			context.drawText(textRenderer, Text.translatable("screen.dungeonmanager.mana_forge.no_recipes"),
				x + LIST_X + 2, y + LIST_Y + 4, RED, false);
		}

		if (selected != null) {
			List<ForgeRecipe.Ingredient> ingredients = selected.ingredients();
			for (int i = 0; i < ingredients.size(); i++) {
				ForgeRecipe.Ingredient ingredient = ingredients.get(i);
				int cx = x + COUNTERS_X + (i / 5) * COUNTER_W;
				int cy = y + COUNTERS_Y + (i % 5) * COUNTER_H;
				context.drawItem(new ItemStack(Registries.ITEM.get(ingredient.item())), cx, cy);
				int stored = forge.getStored(ingredient.item());
				int need = selected.required(ingredient.item());
				context.drawText(textRenderer, Math.min(stored, need) + "/" + need, cx + 18, cy + 4,
					stored >= need ? GREEN : RED, true);
			}
		} else {
			context.drawText(textRenderer, Text.translatable("screen.dungeonmanager.mana_forge.pick"),
				x + COUNTERS_X + 2, y + COUNTERS_Y + 4, 0xAAAAAA, false);
		}

		// Infusion bar between the deposit and the result slot.
		int barX = x + ManaForgeScreenHandler.DEPOSIT_X + 5;
		int barTop = y + ManaForgeScreenHandler.DEPOSIT_Y + 22;
		int barBottom = y + ManaForgeScreenHandler.RESULT_Y - 4;
		context.fill(barX, barTop, barX + 6, barBottom, SLOT_BG);
		if (forge != null && forge.isInfusing() && client != null && client.world != null) {
			float progress = forge.getClientProgress(client.world.getTime());
			int filled = (int) ((barBottom - barTop) * progress);
			context.fill(barX + 1, barTop + 1, barX + 5, barTop + 1 + Math.max(0, filled - 2), MANA);
		}
	}

	private void slotBg(DrawContext context, int sx, int sy) {
		context.fill(x + sx - 1, y + sy - 1, x + sx + 17, y + sy + 17, SLOT_BG);
	}

	@Override
	protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
		context.drawText(textRenderer, title, 8, 6, 0xE0D0FF, false);
		context.drawText(textRenderer, playerInventoryTitle, playerInventoryTitleX, playerInventoryTitleY, 0xC0C0C0, false);
		ForgeRecipe selected = selected(forge());
		if (selected != null) {
			Item item = Registries.ITEM.get(selected.result());
			context.drawText(textRenderer, textRenderer.trimToWidth(item.getName(), 2 * COUNTER_W).getString(),
				COUNTERS_X, 6, 0xFFD87A, false);
		}
	}

	private void renderHoverTooltips(DrawContext context, int mouseX, int mouseY) {
		ManaForgeBlockEntity forge = forge();
		ForgeRecipe selected = selected(forge);
		if (selected != null) {
			List<ForgeRecipe.Ingredient> ingredients = selected.ingredients();
			for (int i = 0; i < ingredients.size(); i++) {
				int cx = x + COUNTERS_X + (i / 5) * COUNTER_W;
				int cy = y + COUNTERS_Y + (i % 5) * COUNTER_H;
				if (isIn(mouseX, mouseY, cx, cy, COUNTER_W, COUNTER_H)) {
					context.drawItemTooltip(textRenderer, new ItemStack(Registries.ITEM.get(ingredients.get(i).item())),
						mouseX, mouseY);
				}
			}
		}
		List<ForgeRecipe> recipes = handler.getRecipes();
		for (int i = 0; i < VISIBLE_ROWS && scroll + i < recipes.size(); i++) {
			if (isIn(mouseX, mouseY, x + LIST_X, y + LIST_Y + i * ROW_H, LIST_W, ROW_H)) {
				context.drawItemTooltip(textRenderer, new ItemStack(Registries.ITEM.get(recipes.get(scroll + i).result())),
					mouseX, mouseY);
			}
		}
		if (isIn(mouseX, mouseY, x + ManaForgeScreenHandler.DEPOSIT_X, y + ManaForgeScreenHandler.DEPOSIT_Y, 16, 16)
				&& !handler.slots.get(ManaForgeBlockEntity.DEPOSIT_SLOT).hasStack()) {
			context.drawTooltip(textRenderer, Text.translatable("screen.dungeonmanager.mana_forge.deposit"), mouseX, mouseY);
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		List<ForgeRecipe> recipes = handler.getRecipes();
		for (int i = 0; i < VISIBLE_ROWS && scroll + i < recipes.size(); i++) {
			if (isIn(mouseX, mouseY, x + LIST_X, y + LIST_Y + i * ROW_H, LIST_W, ROW_H)) {
				click(scroll + i);
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (isIn(mouseX, mouseY, x + LIST_X, y + LIST_Y, LIST_W, VISIBLE_ROWS * ROW_H)) {
			scroll = MathHelper.clamp(scroll - (int) Math.signum(amount), 0,
				Math.max(0, handler.getRecipes().size() - VISIBLE_ROWS));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	private static boolean isIn(double mx, double my, int rx, int ry, int w, int h) {
		return mx >= rx && mx < rx + w && my >= ry && my < ry + h;
	}
}
