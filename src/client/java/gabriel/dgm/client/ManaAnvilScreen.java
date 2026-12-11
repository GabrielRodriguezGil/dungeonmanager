package gabriel.dgm.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.ManaAnvilBlockEntity;
import gabriel.dgm.blocks.ManaAnvilScreenHandler;
import gabriel.dgm.blocks.PlayerMaterials;
import gabriel.dgm.items.gear.GearData;
import gabriel.dgm.items.gear.GearDurability;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearStats;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;

/**
 * Screen of the mana anvil: the piece slot on the left with its level and a preview of what the next level adds,
 * the counters of the next level's cost in the middle (what the player carries plus what the anvil still keeps /
 * needed, green when enough), the coins under the preview, the progress bar on the right, and the Upgrade button
 * (Withdraw only shows while an anvil from before 1.26 still keeps something). Two tabs over the counters, Upgrade
 * and Repair (fase 25d), choose which price the counters, the coins and the action button show; the tab is only
 * client state. Every action goes to the server as a vanilla button click; the counters come from the anvil block
 * entity.
 * <p>
 * Fase 33: the level line shows the chance of the next upgrade. While an upgrade runs, the counters give way to the
 * chance wheel ({@link AnvilWheel}), which spins and then slows down onto the outcome the server rolled; the result
 * stays a couple of seconds under it.
 */
public class ManaAnvilScreen extends HandledScreen<ManaAnvilScreenHandler> {
	private static final int WIDTH = 248;
	private static final int HEIGHT = 222;
	private static final int LEFT_X = 8;
	private static final int LEFT_Y = 18;
	private static final int LEFT_W = 76;
	private static final int LEFT_H = 114;
	private static final int COUNTERS_X = 90;
	private static final int COUNTERS_Y = 20;
	private static final int COUNTER_W = 62;
	private static final int COUNTER_H = 18;
	private static final int COINS_Y = 112;
	private static final int BG = 0xFF2A2630;
	private static final int PANEL = 0xFF1B1820;
	private static final int BORDER = 0xFF4E5A6E;
	private static final int SLOT_BG = 0xFF111015;
	private static final int GREEN = 0x55FF55;
	private static final int RED = 0xFF6655;
	private static final int GREY = 0xAAAAAA;
	private static final int MANA = 0xFF6CEBFF;
	private static final int GREY_TEXT = 0xC0C0C0;

	private ButtonWidget actionButton;
	private ButtonWidget upgradeTab;
	private ButtonWidget repairTab;
	private boolean repairing;
	private ButtonWidget withdrawButton;
	private final AnvilWheel wheel = new AnvilWheel();
	/** Serial of the last result this screen has seen ({@link ManaAnvilBlockEntity#getResultSerial}); -1 = not read yet. */
	private int knownSerial = -1;
	/** Ticks the last result is still shown under the wheel. */
	private int resultTicks;
	private static final int RESULT_SHOW_TICKS = 50;
	private static final int WHEEL_RADIUS = 34;

	public ManaAnvilScreen(ManaAnvilScreenHandler handler, PlayerInventory inventory, Text title) {
		super(handler, inventory, title);
		backgroundWidth = WIDTH;
		backgroundHeight = HEIGHT;
		playerInventoryTitleX = ManaAnvilScreenHandler.INVENTORY_X;
		playerInventoryTitleY = ManaAnvilScreenHandler.INVENTORY_Y - 11;
	}

	@Override
	protected void init() {
		super.init();
		actionButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_anvil.upgrade"),
			button -> click(repairing ? ManaAnvilScreenHandler.BUTTON_REPAIR : ManaAnvilScreenHandler.BUTTON_UPGRADE))
			.dimensions(x + COUNTERS_X, y + 114, 60, 20).build());
		upgradeTab = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_anvil.tab_upgrade"),
			button -> setRepairing(false)).dimensions(x + COUNTERS_X - 1, y + 2, COUNTER_W, 14).build());
		repairTab = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_anvil.tab_repair"),
			button -> setRepairing(true)).dimensions(x + COUNTERS_X + COUNTER_W + 1, y + 2, COUNTER_W, 14).build());
		setRepairing(repairing);
		withdrawButton = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.dungeonmanager.mana_anvil.withdraw"),
			button -> click(ManaAnvilScreenHandler.BUTTON_WITHDRAW)).dimensions(x + COUNTERS_X + 64, y + 114, 60, 20)
			.tooltip(Tooltip.of(Text.translatable("screen.dungeonmanager.mana_anvil.withdraw.tooltip"))).build());
	}

	/** Switches the tab: the selected one is drawn inactive, and the action button follows it. */
	private void setRepairing(boolean value) {
		repairing = value;
		upgradeTab.active = repairing;
		repairTab.active = !repairing;
		actionButton.setMessage(Text.translatable(repairing ? "screen.dungeonmanager.mana_anvil.repair"
			: "screen.dungeonmanager.mana_anvil.upgrade"));
	}

	/** The price the counters show: the next level, or the repair in the Repair tab. */
	private Optional<AnvilCosts.Cost> currentCost(ItemStack piece) {
		return repairing ? ManaAnvilBlockEntity.repairCost(piece) : ManaAnvilBlockEntity.nextCost(piece);
	}

	private void click(int id) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.interactionManager != null) {
			client.interactionManager.clickButton(handler.syncId, id);
		}
	}

	private ManaAnvilBlockEntity anvil() {
		MinecraftClient client = MinecraftClient.getInstance();
		return client.world != null && client.world.getBlockEntity(handler.getPos()) instanceof ManaAnvilBlockEntity anvil
			? anvil : null;
	}

	private ItemStack piece() {
		return handler.slots.get(ManaAnvilBlockEntity.PIECE_SLOT).getStack();
	}

	@Override
	protected void handledScreenTick() {
		super.handledScreenTick();
		ManaAnvilBlockEntity anvil = anvil();
		Optional<AnvilCosts.Cost> cost = currentCost(piece());
		boolean needsRepair = !repairing && ManaAnvilBlockEntity.needsRepairToUpgrade(piece());
		actionButton.active = anvil != null && cost.isPresent() && !anvil.isUpgrading() && playerInventory() != null
			&& anvil.canAfford(cost.get(), playerInventory()) && !needsRepair;
		actionButton.setTooltip(needsRepair ? Tooltip.of(Text.translatable("screen.dungeonmanager.mana_anvil.repair_first")) : null);
		if (anvil != null) {
			int serial = anvil.getResultSerial();
			if (knownSerial >= 0 && serial != knownSerial && anvil.getLastResult() != ManaAnvilBlockEntity.RESULT_NONE) {
				resultTicks = RESULT_SHOW_TICKS;
			}
			knownSerial = serial;
		}
		if (resultTicks > 0 && (anvil == null || !anvil.isUpgrading())) {
			resultTicks--;
		}
		withdrawButton.visible = anvil != null && anvil.hasDeposits();
		withdrawButton.active = withdrawButton.visible && !anvil.isUpgrading();
	}

	private PlayerInventory playerInventory() {
		return client == null || client.player == null ? null : client.player.getInventory();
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
		context.fill(x + LEFT_X - 1, y + LEFT_Y - 1, x + LEFT_X + LEFT_W + 1, y + LEFT_Y + LEFT_H + 1, PANEL);
		context.fill(x + COUNTERS_X - 1, y + COUNTERS_Y - 3, x + COUNTERS_X + 2 * COUNTER_W + 1,
			y + COUNTERS_Y + 5 * COUNTER_H + 1, PANEL);
		slotBg(context, ManaAnvilScreenHandler.PIECE_X, ManaAnvilScreenHandler.PIECE_Y, true);
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				slotBg(context, ManaAnvilScreenHandler.INVENTORY_X + col * 18, ManaAnvilScreenHandler.INVENTORY_Y + row * 18, false);
			}
		}
		for (int col = 0; col < 9; col++) {
			slotBg(context, ManaAnvilScreenHandler.INVENTORY_X + col * 18, ManaAnvilScreenHandler.INVENTORY_Y + 58, false);
		}

		ManaAnvilBlockEntity anvil = anvil();
		ItemStack piece = piece();
		GearStats gear = ManaAnvilBlockEntity.gearOf(piece);
		Optional<AnvilCosts.Cost> cost = currentCost(piece);
		if (repairing) {
			drawDurabilityInfo(context, gear, piece);
		} else {
			drawPieceInfo(context, gear, piece);
		}

		PlayerInventory carried = playerInventory();
		if (anvil != null && drawWheel(context, anvil, delta)) {
			// The wheel takes the place of the counters while an upgrade runs.
		} else if (cost.isPresent() && anvil != null && carried != null) {
			List<Map.Entry<Identifier, Integer>> ingredients = new ArrayList<>(cost.get().ingredients().entrySet());
			for (int i = 0; i < ingredients.size() && i < 10; i++) {
				Map.Entry<Identifier, Integer> ingredient = ingredients.get(i);
				int cx = x + COUNTERS_X + (i / 5) * COUNTER_W;
				int cy = y + COUNTERS_Y + (i % 5) * COUNTER_H;
				context.drawItem(new ItemStack(Registries.ITEM.get(ingredient.getKey())), cx, cy);
				int have = anvil.available(ingredient.getKey(), carried);
				int need = ingredient.getValue();
				context.drawText(textRenderer, Math.min(have, need) + "/" + need, cx + 18, cy + 4,
					have >= need ? GREEN : RED, true);
			}
			long coins = cost.get().coins();
			if (coins > 0L) {
				ItemStack coin = CoinDisplay.icon(coins);
				int cx = x + LEFT_X + 2;
				int cy = y + COINS_Y;
				context.drawItem(coin, cx, cy);
				long have = anvil.availableCoins(carried);
				context.drawText(textRenderer, CoinDisplay.compact(Math.min(have, coins)) + "/" + CoinDisplay.compact(coins), cx + 18, cy + 4,
					have >= coins ? GREEN : RED, true);
			}
		} else {
			Text hint = gear == null ? Text.translatable("screen.dungeonmanager.mana_anvil.no_piece")
				: repairing ? repairHint(gear, piece)
				: AnvilCosts.tier(gear.tier()) == null ? Text.translatable("screen.dungeonmanager.mana_anvil.no_costs")
				: Text.translatable("screen.dungeonmanager.mana_anvil.max");
			context.drawTextWrapped(textRenderer, hint, x + COUNTERS_X + 2, y + COUNTERS_Y + 4, 2 * COUNTER_W - 4, GREY);
		}

		// Progress bar on the right.
		int barX = x + ManaAnvilScreenHandler.BAR_X + 5;
		int barTop = y + COUNTERS_Y;
		int barBottom = y + 132;
		context.fill(barX, barTop, barX + 6, barBottom, SLOT_BG);
		if (anvil != null && anvil.isUpgrading() && client != null && client.world != null) {
			float progress = anvil.getClientProgress(client.world.getTime());
			int filled = (int) ((barBottom - barTop) * progress);
			context.fill(barX + 1, barTop + 1, barX + 5, barTop + 1 + Math.max(0, filled - 2), MANA);
		}
	}

	/**
	 * The chance wheel over the counters panel while an upgrade spins or reveals its outcome, and the result under it
	 * for a moment after. Returns false (draws nothing) otherwise.
	 */
	private boolean drawWheel(DrawContext context, ManaAnvilBlockEntity anvil, float delta) {
		if (client == null || client.world == null) {
			return false;
		}
		long time = client.world.getTime();
		int outcome = anvil.getOutcome();
		if (anvil.isSpinning()) {
			wheel.spin(anvil.getClientSpinTicks(time, delta));
		} else if (outcome != ManaAnvilBlockEntity.OUTCOME_NONE) {
			wheel.reveal(anvil.getAttemptChance(), outcome == ManaAnvilBlockEntity.OUTCOME_SUCCESS,
				anvil.getClientRevealProgress(time, delta));
		} else if (resultTicks <= 0) {
			wheel.reset();
			return false;
		}
		int cx = x + COUNTERS_X + COUNTER_W;
		int cy = y + COUNTERS_Y + 6 + WHEEL_RADIUS;
		wheel.draw(context, textRenderer, cx, cy, WHEEL_RADIUS, anvil.getAttemptChance());
		if (anvil.isUpgrading()) {
			Text pity = pityLine(piece());
			if (pity != null) {
				context.drawCenteredTextWithShadow(textRenderer, pity, cx, cy + WHEEL_RADIUS + 5, 0xFFE070);
			}
		}
		if (resultTicks > 0 && !anvil.isUpgrading()) {
			int kind = anvil.getLastResult();
			Text text = switch (kind) {
				case ManaAnvilBlockEntity.RESULT_SUCCESS -> Text.translatable("screen.dungeonmanager.mana_anvil.wheel_success",
					GearData.levelLabel(anvil.getLastResultLevel()));
				case ManaAnvilBlockEntity.RESULT_FAIL_DOWNGRADE -> Text.translatable("screen.dungeonmanager.mana_anvil.wheel_fail_down",
					GearData.levelLabel(anvil.getLastResultLevel()));
				default -> Text.translatable("screen.dungeonmanager.mana_anvil.wheel_fail");
			};
			int color = kind == ManaAnvilBlockEntity.RESULT_SUCCESS ? GREEN : RED;
			context.drawCenteredTextWithShadow(textRenderer, text, cx, cy + WHEEL_RADIUS + 5, color);
		}
		return true;
	}

	/** Under the spinning wheel: "Pity 1/4", or "Success guaranteed!" on the pity attempt; null for levels without pity. */
	private static Text pityLine(ItemStack piece) {
		GearStats gear = ManaAnvilBlockEntity.gearOf(piece);
		if (gear == null) {
			return null;
		}
		int target = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(piece)) + 1;
		AnvilCosts.Level odds = AnvilCosts.level(gear.tier(), target);
		if (odds == null || odds.pity() <= 0) {
			return null;
		}
		int fails = GearData.getFails(piece, target);
		return fails >= odds.pity() - 1 ? Text.translatable("screen.dungeonmanager.mana_anvil.pity_sure")
			: Text.translatable("screen.dungeonmanager.mana_anvil.pity_short", fails, odds.pity() - 1);
	}

	/** Why the Repair tab has no price: the piece does not wear out, its tier has no repair price, or it is full. */
	private static Text repairHint(GearStats gear, ItemStack piece) {
		AnvilCosts.Tier tier = AnvilCosts.tier(gear.tier());
		if (!GearDurability.hasDurability(piece)) {
			return Text.translatable("screen.dungeonmanager.mana_anvil.no_durability");
		}
		if (tier == null || tier.repair() == null) {
			return Text.translatable("screen.dungeonmanager.mana_anvil.no_repair");
		}
		return Text.translatable("screen.dungeonmanager.mana_anvil.full");
	}

	/** Durability line of the Repair tab ("1200 / 2500 → 2500"), under the piece slot. */
	private void drawDurabilityInfo(DrawContext context, GearStats gear, ItemStack piece) {
		if (gear == null || gear.durability() <= 0) {
			return;
		}
		int left = x + LEFT_X + 4;
		int top = y + ManaAnvilScreenHandler.PIECE_Y + 22;
		context.drawText(textRenderer, Text.translatable("screen.dungeonmanager.mana_anvil.durability"), left, top,
			0xFFD87A, true);
		Text now = Text.literal(GearDurability.remaining(piece) + " / " + gear.durability())
			.formatted(GearDurability.color(piece));
		context.drawText(textRenderer, now, left, top + 12, 0xFFFFFF, false);
		if (GearDurability.isWorn(piece)) {
			context.drawText(textRenderer, Text.literal("→ " + gear.durability()), left, top + 22, GREEN, false);
		}
	}

	/** Level line ("+3 → +4") and what the next level adds, under the piece slot. */
	private void drawPieceInfo(DrawContext context, GearStats gear, ItemStack piece) {
		int left = x + LEFT_X + 4;
		int top = y + ManaAnvilScreenHandler.PIECE_Y + 22;
		if (gear == null) {
			return;
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(piece));
		AnvilCosts.Tier tier = AnvilCosts.tier(gear.tier());
		boolean capped = tier != null && level >= tier.maxLevel();
		Text line = capped ? Text.translatable("screen.dungeonmanager.mana_anvil.level_max", GearData.levelLabel(level))
			: Text.empty().append(GearData.levelLabel(level)).append(" → ").append(GearData.levelLabel(level + 1));
		context.drawText(textRenderer, line, left, top, capped ? 0xFF7FD0 : 0xFFD87A, true);
		if (capped || tier == null) {
			return;
		}
		double chance = ManaAnvilBlockEntity.nextChance(piece);
		String percent = AnvilWheel.formatChance(chance);
		context.drawText(textRenderer, percent, x + LEFT_X + LEFT_W - 2 - textRenderer.getWidth(percent), top,
			chanceColor(chance), true);
		Map<String, Double> now = GearRegistry.statsAt(gear, level);
		Map<String, Double> next = GearRegistry.statsAt(gear, level + 1);
		int row = 0;
		for (Map.Entry<String, Double> stat : next.entrySet()) {
			double gain = stat.getValue() - now.getOrDefault(stat.getKey(), 0.0D);
			if (Math.abs(gain) < 1.0E-6D) {
				continue;
			}
			Text text = Text.literal((gain > 0 ? "+" : "") + format(gain) + " ").append(statName(stat.getKey()));
			context.drawText(textRenderer, textRenderer.trimToWidth(text, LEFT_W - 6).getString(), left,
				top + 12 + row * 10, 0x9FE8F0, false);
			row++;
		}
	}

	private static int chanceColor(double chance) {
		return chance >= 100.0D ? GREEN : chance >= 50.0D ? 0xFFE070 : chance >= 20.0D ? 0xFFA040 : RED;
	}

	/** Tooltip of the chance on the level line: base, bonus of the failed attempts and what a failure costs. */
	private List<Text> chanceTooltip(ItemStack piece) {
		List<Text> lines = new ArrayList<>();
		GearStats gear = ManaAnvilBlockEntity.gearOf(piece);
		if (gear == null) {
			return lines;
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(piece));
		AnvilCosts.Level odds = AnvilCosts.level(gear.tier(), level + 1);
		if (odds == null) {
			return lines;
		}
		double chance = ManaAnvilBlockEntity.nextChance(piece);
		lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.chance", AnvilWheel.formatChance(chance)));
		int fails = GearData.getFails(piece, level + 1);
		boolean sure = odds.pity() > 0 && fails >= odds.pity() - 1;
		if (sure) {
			lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.pity_sure").styled(st -> st.withColor(GREEN)));
		} else if (fails > 0 && odds.failBonus() > 0.0D) {
			lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.chance_stacks", AnvilWheel.formatChance(odds.chance()),
				AnvilWheel.formatChance(chance - odds.chance()), fails).styled(st -> st.withColor(GREY_TEXT)));
		}
		if (odds.pity() > 0) {
			lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.pity", Math.min(fails, odds.pity() - 1), odds.pity() - 1,
				odds.pity()).styled(st -> st.withColor(GREY_TEXT)));
		}
		if (chance < 100.0D) {
			if (odds.failBonus() > 0.0D) {
				lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.chance_bonus", AnvilWheel.formatChance(odds.failBonus()))
					.styled(st -> st.withColor(GREY_TEXT)));
			}
			lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.fail_cost").styled(st -> st.withColor(RED)));
			if (odds.durabilityLoss() > 0.0D && GearDurability.hasDurability(piece)) {
				lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.fail_durability",
					GearDurability.upgradeLoss(piece, odds.durabilityLoss())).styled(st -> st.withColor(RED)));
			}
			if (odds.downgrade() && level > 0) {
				lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.fail_downgrade", GearData.levelLabel(level - 1))
					.styled(st -> st.withColor(RED)));
			}
		}
		return lines;
	}

	/** Short stat name for the preview (falls back to the attribute name). */
	private static Text statName(String key) {
		String shortKey = "screen.dungeonmanager.mana_anvil.stat." + key;
		if (Language.getInstance().hasTranslation(shortKey)) {
			return Text.translatable(shortKey);
		}
		EntityAttribute attribute = GearStats.attribute(key);
		return attribute == null ? Text.literal(key) : Text.translatable(attribute.getTranslationKey());
	}

	private static String format(double value) {
		String text = String.format(Locale.ROOT, "%.2f", value);
		return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
	}

	private void slotBg(DrawContext context, int sx, int sy, boolean highlight) {
		context.fill(x + sx - 2, y + sy - 2, x + sx + 18, y + sy + 18, highlight ? 0xFF3A5A66 : SLOT_BG);
		if (highlight) {
			context.fill(x + sx - 1, y + sy - 1, x + sx + 17, y + sy + 17, SLOT_BG);
		}
	}

	@Override
	protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
		context.drawText(textRenderer, title, 8, 6, 0xD0E8FF, false);
		context.drawText(textRenderer, playerInventoryTitle, playerInventoryTitleX, playerInventoryTitleY, 0xC0C0C0, false);
	}

	private void renderHoverTooltips(DrawContext context, int mouseX, int mouseY) {
		Optional<AnvilCosts.Cost> cost = currentCost(piece());
		ManaAnvilBlockEntity anvil = anvil();
		PlayerInventory carried = playerInventory();
		if (cost.isPresent()) {
			List<Identifier> items = new ArrayList<>(cost.get().ingredients().keySet());
			boolean wheelShown = anvil != null && (anvil.isSpinning()
				|| anvil.getOutcome() != ManaAnvilBlockEntity.OUTCOME_NONE || resultTicks > 0);
			for (int i = 0; i < items.size() && i < 10 && !wheelShown; i++) {
				int cx = x + COUNTERS_X + (i / 5) * COUNTER_W;
				int cy = y + COUNTERS_Y + (i % 5) * COUNTER_H;
				if (isIn(mouseX, mouseY, cx, cy, COUNTER_W, COUNTER_H)) {
					Identifier item = items.get(i);
					List<Text> lines = new ArrayList<>();
					lines.add(new ItemStack(Registries.ITEM.get(item)).getName());
					if (anvil != null && carried != null) {
						int need = cost.get().ingredients().get(item);
						int kept = anvil.getStored(item);
						int have = anvil.available(item, carried);
						lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.need", need).styled(s -> s.withColor(GREY_TEXT)));
						lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.in_inventory", have - kept)
							.styled(s -> s.withColor(GREY_TEXT)));
						if (kept > 0) {
							lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.kept", kept).styled(s -> s.withColor(GREY_TEXT)));
						}
						if (have < need) {
							lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.short", need - have)
								.styled(s -> s.withColor(RED)));
						}
					}
					context.drawTooltip(textRenderer, lines, mouseX, mouseY);
				}
			}
			if (cost.get().coins() > 0L && isIn(mouseX, mouseY, x + LEFT_X, y + COINS_Y, LEFT_W, 18)) {
				long kept = anvil == null ? 0L : anvil.getCoinValue();
				long inInventory = carried == null ? 0L : PlayerMaterials.coinValue(carried);
				List<Text> lines = new ArrayList<>();
				lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.coins", inInventory, cost.get().coins()));
				if (kept > 0L) {
					lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.coins_kept", kept).styled(s -> s.withColor(GREY_TEXT)));
				}
				lines.add(Text.translatable("screen.dungeonmanager.mana_anvil.coins_change").styled(s -> s.withColor(GREY_TEXT)));
				context.drawTooltip(textRenderer, lines, mouseX, mouseY);
			}
		}
		if (!repairing && isIn(mouseX, mouseY, x + LEFT_X, y + ManaAnvilScreenHandler.PIECE_Y + 20, LEFT_W, 11)) {
			List<Text> lines = chanceTooltip(piece());
			if (!lines.isEmpty()) {
				context.drawTooltip(textRenderer, lines, mouseX, mouseY);
			}
		}
		if (isIn(mouseX, mouseY, x + ManaAnvilScreenHandler.PIECE_X, y + ManaAnvilScreenHandler.PIECE_Y, 16, 16)
				&& !handler.slots.get(ManaAnvilBlockEntity.PIECE_SLOT).hasStack()) {
			context.drawTooltip(textRenderer, Text.translatable("screen.dungeonmanager.mana_anvil.piece"), mouseX, mouseY);
		}
	}

	private static boolean isIn(double mx, double my, int rx, int ry, int w, int h) {
		return mx >= rx && mx < rx + w && my >= ry && my < ry + h;
	}
}
