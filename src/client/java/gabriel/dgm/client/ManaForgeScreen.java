package gabriel.dgm.client;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.blocks.ForgeRecipe;
import gabriel.dgm.blocks.ManaForgeBlockEntity;
import gabriel.dgm.blocks.ManaForgeScreenHandler;
import gabriel.dgm.blocks.PlayerMaterials;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Screen of the mana forge: recipe list on the left, the counters of the selected recipe in the middle (stored /
 * needed, green when complete, and under each one how many the player carries: green if that is enough), the
 * infusion bar and the result slot on the right, the coin price under the recipe list (what the player carries /
 * price, charged when the infusion starts), and the Deposit, Infuse and Withdraw buttons. Every action goes to
 * the server as a vanilla button click; the counters come from the forge block entity.
 */
public class ManaForgeScreen extends HandledScreen<ManaForgeScreenHandler> {
	private static final int WIDTH = 256;
	private static final int HEIGHT = 222;
	private static final int LIST_X = 8;
	private static final int LIST_Y = 18;
	private static final int LIST_W = 76;
	private static final int ROW_H = 20;
	private static final int VISIBLE_ROWS = 4;
	/** Coin price of the selected recipe, under the recipe list. */
	private static final int COINS_Y = LIST_Y + VISIBLE_ROWS * ROW_H + 4;
	private static final int COINS_H = 18;
	private static final int COUNTERS_X = 90;
	private static final int COUNTERS_Y = 20;
	private static final int COUNTER_W = 62;
	private static final int COUNTER_H = 18;
	private static final int BUTTON_W = 54;
	private static final int BUTTON_Y = 114;
	private static final int BG = 0xFF2A2630;
	private static final int PANEL = 0xFF1B1820;
	private static final int BORDER = 0xFF5C4A6E;
	private static final int SLOT_BG = 0xFF111015;
	private static final int ROW_SELECTED = 0xFF3A5A66;
	private static final int ROW_HOVER = 0xFF3A3442;
	private static final int GREEN = 0x55FF55;
	private static final int RED = 0xFF6655;
	private static final int GREY = 0xC0C0C0;
	private static final int MANA = 0xFF6CEBFF;

	private ButtonWidget depositButton;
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
		int bx = x + COUNTERS_X - 2;
		depositButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_forge.deposit_all"),
			button -> click(ManaForgeScreenHandler.BUTTON_DEPOSIT)).dimensions(bx, y + BUTTON_Y, BUTTON_W, 20)
			.tooltip(Tooltip.of(Text.translatable("screen.dungeonmanager.mana_forge.deposit_all.tooltip"))).build());
		infuseButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_forge.infuse"),
			button -> click(ManaForgeScreenHandler.BUTTON_INFUSE))
			.dimensions(bx + BUTTON_W + 2, y + BUTTON_Y, BUTTON_W, 20).build());
		withdrawButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_forge.withdraw"),
			button -> click(ManaForgeScreenHandler.BUTTON_WITHDRAW))
			.dimensions(bx + 2 * (BUTTON_W + 2), y + BUTTON_Y, BUTTON_W, 20)
			.tooltip(Tooltip.of(Text.translatable("screen.dungeonmanager.mana_forge.withdraw.tooltip"))).build());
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

	/** How many of this item the player carries (the screen keeps the player inventory synced). */
	private int carried(Identifier item) {
		return client == null || client.player == null ? 0 : PlayerMaterials.count(client.player.getInventory(), item);
	}

	/** Coin value the player carries (only the 36 main slots, like the server). */
	private long carriedCoins() {
		return client == null || client.player == null ? 0L : PlayerMaterials.coinValue(client.player.getInventory());
	}

	/** Whether the Deposit button would move anything: some ingredient is missing and the player carries it. */
	private boolean canDeposit(ManaForgeBlockEntity forge, ForgeRecipe recipe) {
		for (ForgeRecipe.Ingredient ingredient : recipe.ingredients()) {
			if (forge.getStored(ingredient.item()) < recipe.required(ingredient.item()) && carried(ingredient.item()) > 0) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected void handledScreenTick() {
		super.handledScreenTick();
		ManaForgeBlockEntity forge = forge();
		ForgeRecipe recipe = selected(forge);
		depositButton.active = forge != null && recipe != null && canDeposit(forge, recipe);
		infuseButton.active = forge != null && recipe != null && !forge.isInfusing() && forge.isComplete(recipe)
			&& carriedCoins() >= ManaForgeBlockEntity.coinPrice(recipe);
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
			long price = ManaForgeBlockEntity.coinPrice(selected);
			if (price > 0L) {
				int cx = x + LIST_X;
				int cy = y + COINS_Y;
				context.fill(cx - 1, cy - 1, cx + LIST_W + 1, cy + COINS_H + 1, PANEL);
				context.drawItem(CoinDisplay.icon(price), cx + 1, cy + 1);
				long have = carriedCoins();
				context.drawText(textRenderer, CoinDisplay.compact(Math.min(have, price)) + "/" + CoinDisplay.compact(price),
					cx + 19, cy + 5, have >= price ? GREEN : RED, true);
			}
			List<ForgeRecipe.Ingredient> ingredients = selected.ingredients();
			for (int i = 0; i < ingredients.size(); i++) {
				ForgeRecipe.Ingredient ingredient = ingredients.get(i);
				int cx = x + COUNTERS_X + (i / 5) * COUNTER_W;
				int cy = y + COUNTERS_Y + (i % 5) * COUNTER_H;
				context.drawItem(new ItemStack(Registries.ITEM.get(ingredient.item())), cx, cy);
				int stored = forge.getStored(ingredient.item());
				int need = selected.required(ingredient.item());
				context.drawText(textRenderer, Math.min(stored, need) + "/" + need, cx + 18, cy, stored >= need ? GREEN : RED,
					true);
				// Under it, how many the player carries: green if deposited + carried covers the recipe.
				int have = carried(ingredient.item());
				context.getMatrices().push();
				context.getMatrices().translate(cx + 18, cy + 10, 0.0F);
				context.getMatrices().scale(0.75F, 0.75F, 1.0F);
				context.drawText(textRenderer, Text.translatable("screen.dungeonmanager.mana_forge.have", have), 0, 0,
					stored + have >= need ? GREEN : RED, true);
				context.getMatrices().pop();
			}
		} else {
			context.drawText(textRenderer, Text.translatable("screen.dungeonmanager.mana_forge.pick"),
				x + COUNTERS_X + 2, y + COUNTERS_Y + 4, 0xAAAAAA, false);
		}

		// Infusion bar above the result slot.
		int barX = x + ManaForgeScreenHandler.RESULT_X + 5;
		int barTop = y + COUNTERS_Y;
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
					context.drawTooltip(textRenderer, counterTooltip(forge, selected, ingredients.get(i).item()), mouseX, mouseY);
				}
			}
			long price = ManaForgeBlockEntity.coinPrice(selected);
			if (price > 0L && isIn(mouseX, mouseY, x + LIST_X, y + COINS_Y, LIST_W, COINS_H)) {
				long have = carriedCoins();
				List<Text> lines = new ArrayList<>();
				lines.add(Text.translatable("screen.dungeonmanager.mana_forge.coins", have, price)
					.styled(style -> style.withColor(have >= price ? GREEN : RED)));
				lines.add(Text.translatable("screen.dungeonmanager.mana_forge.coins_change")
					.styled(style -> style.withColor(GREY)));
				context.drawTooltip(textRenderer, lines, mouseX, mouseY);
			}
		}
		List<ForgeRecipe> recipes = handler.getRecipes();
		for (int i = 0; i < VISIBLE_ROWS && scroll + i < recipes.size(); i++) {
			if (isIn(mouseX, mouseY, x + LIST_X, y + LIST_Y + i * ROW_H, LIST_W, ROW_H)) {
				context.drawItemTooltip(textRenderer, new ItemStack(Registries.ITEM.get(recipes.get(scroll + i).result())),
					mouseX, mouseY);
			}
		}
	}

	/** Item name, then deposited / carried / what is still missing. */
	private List<Text> counterTooltip(ManaForgeBlockEntity forge, ForgeRecipe recipe, Identifier item) {
		List<Text> lines = new ArrayList<>();
		lines.add(new ItemStack(Registries.ITEM.get(item)).getName());
		int stored = forge.getStored(item);
		int need = recipe.required(item);
		int have = carried(item);
		lines.add(Text.translatable("screen.dungeonmanager.mana_forge.stored", Math.min(stored, need), need)
			.styled(style -> style.withColor(GREY)));
		lines.add(Text.translatable("screen.dungeonmanager.mana_forge.in_inventory", have)
			.styled(style -> style.withColor(GREY)));
		int missing = need - stored;
		if (missing <= 0) {
			lines.add(Text.translatable("screen.dungeonmanager.mana_forge.complete").styled(style -> style.withColor(GREEN)));
		} else if (have >= missing) {
			lines.add(Text.translatable("screen.dungeonmanager.mana_forge.missing", missing)
				.styled(style -> style.withColor(GREEN)));
		} else {
			lines.add(Text.translatable("screen.dungeonmanager.mana_forge.missing", missing)
				.styled(style -> style.withColor(RED)));
			lines.add(Text.translatable("screen.dungeonmanager.mana_forge.short", missing - have)
				.styled(style -> style.withColor(RED)));
		}
		return lines;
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
