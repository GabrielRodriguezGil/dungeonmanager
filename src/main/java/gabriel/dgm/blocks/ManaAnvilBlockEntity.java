package gabriel.dgm.blocks;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import gabriel.dgm.items.gear.DungeonGear;
import gabriel.dgm.items.gear.GearData;
import gabriel.dgm.items.gear.GearDurability;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearStats;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Mana anvil: a piece slot and the upgrade in progress. Upgrade charges the next level straight from the player's
 * inventory (materials, and coins by value with the change given back at once); the server counts the real
 * inventory. Anvils from before 1.26 may still keep a pool of materials and a coin value: those are spent first and
 * Withdraw gives them back. The client only gets that state and the upgrade progress.
 * <p>
 * An upgrade can fail (fase 33): once started, the cost is paid and the anvil works for {@code duration} ticks (the
 * wheel of the screen spins); then the server rolls against the chance of the attempt ({@link AnvilCosts#chance}, with
 * the failed attempts of the piece) and keeps the outcome for {@link #REVEAL_TICKS} more ticks (the wheel slows down
 * onto it). When those end, the outcome is applied: +1 on a success; on a failure the piece loses durability (never
 * breaking), one more failure is saved for that level (chance and pity) and, from TRI on, it drops one level. While it runs the piece cannot be taken out.
 * <p>
 * Repair (fase 25d) works the same way: it charges the worn fraction of the repair price of the tier
 * ({@link AnvilCosts#repairCost}) and the piece is full again when the animation ends. {@code Job} says which of the
 * two is running (0 = upgrade by default, so anvils saved before 25d load as before).
 */
public class ManaAnvilBlockEntity extends BlockEntity implements GeoBlockEntity, ExtendedScreenHandlerFactory {
	public static final int PIECE_SLOT = 0;
	/** Only kept to read anvils from before 1.26 (its content goes back to the player when the screen opens). */
	public static final int DEPOSIT_SLOT = 1;
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	private static final RawAnimation UPGRADE = RawAnimation.begin().thenLoop("upgrade");

	private static final String POOL_KEY = "Pool";
	private static final String COINS_KEY = "CoinValue";
	private static final String UPGRADE_LEFT_KEY = "UpgradeLeft";
	private static final String UPGRADE_TOTAL_KEY = "UpgradeTotal";
	private static final String JOB_KEY = "Job";
	public static final int JOB_UPGRADE = 0;
	public static final int JOB_REPAIR = 1;
	/** Ticks the wheel takes to slow down onto the outcome, after the spin. */
	public static final int REVEAL_TICKS = 30;
	public static final int OUTCOME_NONE = -1;
	public static final int OUTCOME_FAIL = 0;
	public static final int OUTCOME_SUCCESS = 1;
	public static final int RESULT_NONE = 0;
	public static final int RESULT_SUCCESS = 1;
	public static final int RESULT_FAIL = 2;
	public static final int RESULT_FAIL_DOWNGRADE = 3;
	private static final String CHANCE_KEY = "Chance";
	private static final String REVEAL_LEFT_KEY = "RevealLeft";
	private static final String OUTCOME_KEY = "Outcome";
	private static final String RESULT_KEY = "LastResult";
	private static final String RESULT_LEVEL_KEY = "LastResultLevel";
	private static final String RESULT_SERIAL_KEY = "ResultSerial";
	private static final String STARTER_KEY = "Starter";

	private final Map<Identifier, Integer> pool = new LinkedHashMap<>();
	private long coinValue;
	private final SimpleInventory inventory = new SimpleInventory(2) {
		@Override
		public void markDirty() {
			super.markDirty();
			ManaAnvilBlockEntity.this.markDirty();
		}
	};
	private int upgradeLeft;
	private int upgradeTotal;
	private int job = JOB_UPGRADE;
	/** Chance (0..100) of the upgrade running, fixed when it starts (what the wheel shows). */
	private double attemptChance = 100.0D;
	private int revealLeft;
	private int outcome = OUTCOME_NONE;
	/** Last applied outcome, for the screen: {@link #RESULT_SUCCESS}, {@link #RESULT_FAIL}… and the level it left. */
	private int lastResult = RESULT_NONE;
	private int lastResultLevel;
	/** Goes up with every applied outcome, so an open screen knows a new one arrived. */
	private int resultSerial;
	@Nullable
	private java.util.UUID starter;

	// Client side: when the last state arrived (to count the upgrade down locally).
	private long clientReceivedAt;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public ManaAnvilBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.MANA_ANVIL_ENTITY, pos, state);
	}

	// ------------------------------------------------------------------------------------------------ the piece
	/** Gear stats of the piece in the slot, or null if the slot does not hold dungeon gear (armor or weapon) with data. */
	@Nullable
	public static GearStats gearOf(ItemStack stack) {
		return DungeonGear.slotOf(stack) == null ? null : GearRegistry.stats(stack.getItem());
	}

	/** Price of the next level of the piece in the slot, or empty (no piece, no costs for its tier, or at the cap). */
	public static Optional<AnvilCosts.Cost> nextCost(ItemStack stack) {
		GearStats gear = gearOf(stack);
		if (gear == null) {
			return Optional.empty();
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(stack));
		return AnvilCosts.cost(gear, DungeonGear.slotOf(stack), level + 1);
	}

	/** Chance (0..100) of the next upgrade of this piece, with its failed attempts; 100 without odds. */
	public static double nextChance(ItemStack stack) {
		GearStats gear = gearOf(stack);
		if (gear == null) {
			return 100.0D;
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(stack));
		return AnvilCosts.chance(gear.tier(), level + 1, GearData.getFails(stack, level + 1));
	}

	/**
	 * Whether the next upgrade may fail and the piece has not enough durability left to lose its share: then it has
	 * to be repaired first, so a failure never breaks it.
	 */
	public static boolean needsRepairToUpgrade(ItemStack stack) {
		GearStats gear = gearOf(stack);
		if (gear == null || nextChance(stack) >= 100.0D) {
			return false;
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(stack));
		AnvilCosts.Level odds = AnvilCosts.level(gear.tier(), level + 1);
		return odds != null && !GearDurability.canLoseOnUpgrade(stack, odds.durabilityLoss());
	}

	public Optional<AnvilCosts.Cost> nextCost() {
		return nextCost(inventory.getStack(PIECE_SLOT));
	}

	/** Price of repairing the piece in the slot, or empty (no piece, nothing worn, or no repair price for its tier). */
	public static Optional<AnvilCosts.Cost> repairCost(ItemStack stack) {
		GearStats gear = gearOf(stack);
		if (gear == null || !GearDurability.isWorn(stack)) {
			return Optional.empty();
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(stack));
		return AnvilCosts.repairCost(gear, DungeonGear.slotOf(stack), level,
			GearDurability.wornFraction(stack));
	}

	// ------------------------------------------------------------------------------------------------ server tick
	public static void serverTick(World world, BlockPos pos, BlockState state, ManaAnvilBlockEntity anvil) {
		if (anvil.upgradeLeft > 0) {
			anvil.upgradeLeft--;
			if (world instanceof ServerWorld serverWorld) {
				anvil.upgradeEffects(serverWorld);
			}
			if (anvil.upgradeLeft == 0) {
				if (anvil.job == JOB_UPGRADE) {
					anvil.roll(world);
				} else {
					anvil.finishUpgrade();
				}
			}
			anvil.markDirty();
		} else if (anvil.revealLeft > 0) {
			anvil.revealLeft--;
			if (anvil.revealLeft == 0) {
				anvil.finishUpgrade();
			}
			anvil.markDirty();
		}
	}

	/** End of the spin: rolls the outcome against the chance fixed at the start and starts the reveal. */
	private void roll(World world) {
		outcome = world.getRandom().nextDouble() * 100.0D < attemptChance ? OUTCOME_SUCCESS : OUTCOME_FAIL;
		revealLeft = REVEAL_TICKS;
		upgradeTotal = 0;
		sync();
	}

	/** Anvils from before 1.26 had a deposit slot: whatever was left there goes back to the player. */
	private void returnOldDeposit(PlayerEntity player) {
		ItemStack old = inventory.getStack(DEPOSIT_SLOT);
		if (!old.isEmpty()) {
			inventory.setStack(DEPOSIT_SLOT, ItemStack.EMPTY);
			player.getInventory().offerOrDrop(old);
		}
	}

	private void upgradeEffects(ServerWorld world) {
		double x = pos.getX() + 0.5D;
		double y = pos.getY() + 1.0D;
		double z = pos.getZ() + 0.5D;
		int elapsed = upgradeTotal - upgradeLeft;
		if (elapsed % 10 == 5) {                                                  // the hammer strikes (0.5 s loop)
			world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.6F, 1.1F);
			world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 10, 0.2D, 0.05D, 0.2D, 0.25D);
			world.spawnParticles(ParticleTypes.CRIT, x, y, z, 6, 0.2D, 0.05D, 0.2D, 0.2D);
		}
		if (elapsed % 4 == 0) {
			world.spawnParticles(ParticleTypes.ENCHANT, x, y + 0.4D, z, 4, 0.35D, 0.3D, 0.35D, 0.4D);
		}
	}

	// ------------------------------------------------------------------------------------------------ actions (server)
	/**
	 * Starts the upgrade of the piece if nothing is running and the player can pay the next level. The cost comes
	 * first from what the anvil still keeps from before 1.26 (pool and coin value), then from the player's real
	 * inventory; coins overpaid come back at once as change.
	 */
	public boolean startUpgrade(PlayerEntity player) {
		ItemStack piece = inventory.getStack(PIECE_SLOT);
		if (needsRepairToUpgrade(piece)) {
			return false;
		}
		return start(player, nextCost(piece), JOB_UPGRADE);
	}

	/** Starts the repair of the piece if nothing is running, it is worn and the player can pay the repair. */
	public boolean startRepair(PlayerEntity player) {
		return start(player, repairCost(inventory.getStack(PIECE_SLOT)), JOB_REPAIR);
	}

	private boolean start(PlayerEntity player, Optional<AnvilCosts.Cost> cost, int newJob) {
		ItemStack piece = inventory.getStack(PIECE_SLOT);
		PlayerInventory playerInventory = player.getInventory();
		if (isUpgrading() || cost.isEmpty() || !canAfford(cost.get(), playerInventory)) {
			return false;
		}
		charge(cost.get(), playerInventory);
		GearStats gear = gearOf(piece);
		job = newJob;
		attemptChance = newJob == JOB_UPGRADE ? nextChance(piece) : 100.0D;
		outcome = OUTCOME_NONE;
		starter = player.getUuid();
		upgradeTotal = AnvilCosts.duration(gear == null ? 1 : gear.tier());
		upgradeLeft = upgradeTotal;
		if (world != null) {
			world.playSound(null, pos, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.BLOCKS, 0.8F, 1.5F);
		}
		markDirty();
		sync();
		return true;
	}

	/** Takes the cost: first what the anvil keeps from before 1.26, then the player's inventory (coins with change). */
	private void charge(AnvilCosts.Cost cost, PlayerInventory playerInventory) {
		for (Map.Entry<Identifier, Integer> entry : cost.ingredients().entrySet()) {
			int fromPool = Math.min(entry.getValue(), pool.getOrDefault(entry.getKey(), 0));
			int left = pool.getOrDefault(entry.getKey(), 0) - fromPool;
			if (left > 0) {
				pool.put(entry.getKey(), left);
			} else {
				pool.remove(entry.getKey());
			}
			PlayerMaterials.take(playerInventory, entry.getKey(), entry.getValue() - fromPool);
		}
		long fromBalance = Math.min(coinValue, cost.coins());
		coinValue -= fromBalance;
		long overpaid = PlayerMaterials.payCoins(playerInventory, cost.coins() - fromBalance);
		if (overpaid > 0L) {
			AnvilCosts.change(overpaid).forEach(playerInventory::offerOrDrop);
		}
	}

	private void finishUpgrade() {
		ItemStack piece = inventory.getStack(PIECE_SLOT);
		GearStats gear = gearOf(piece);
		upgradeTotal = 0;
		revealLeft = 0;
		// Anvils saved in the middle of an upgrade before fase 33 have no outcome: it counts as a success, as then.
		boolean failed = job == JOB_UPGRADE && outcome == OUTCOME_FAIL;
		boolean wasRepair = job == JOB_REPAIR;
		outcome = OUTCOME_NONE;
		job = JOB_UPGRADE;
		if (gear != null && wasRepair) {
			GearDurability.repair(piece);
			inventory.setStack(PIECE_SLOT, piece);
		} else if (gear != null && failed) {
			fail(piece, gear);
			return;
		} else if (gear != null) {
			int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(piece));
			int reached = AnvilCosts.clampLevel(gear.tier(), level + 1);
			GearData.setLevel(piece, reached);
			GearData.setFails(piece, reached, 0);
			inventory.setStack(PIECE_SLOT, piece);
			result(RESULT_SUCCESS, reached);
			notifyStarter(Text.translatable("screen.dungeonmanager.mana_anvil.result_success", piece.getName())
				.formatted(Formatting.GREEN));
		}
		if (world instanceof ServerWorld serverWorld) {
			double x = pos.getX() + 0.5D;
			double y = pos.getY() + 1.1D;
			double z = pos.getZ() + 0.5D;
			serverWorld.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1.0F, 1.0F);
			serverWorld.playSound(null, pos, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.6F, 1.4F);
			serverWorld.spawnParticles(ParticleTypes.END_ROD, x, y, z, 30, 0.3D, 0.3D, 0.3D, 0.08D);
		}
		markDirty();
		sync();
	}

	/**
	 * A failed upgrade: the piece loses the durability of the level (never breaking), saves one more failure for the
	 * level it tried (a better chance and closer to the pity next time, even after a downgrade) and, if the level says
	 * so (TRI on: the piece is at DUO or above), drops one level.
	 */
	private void fail(ItemStack piece, GearStats gear) {
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(piece));
		AnvilCosts.Level odds = AnvilCosts.level(gear.tier(), level + 1);
		boolean downgrade = odds != null && odds.downgrade() && level > 0;
		if (odds != null) {
			GearDurability.loseOnUpgrade(piece, odds.durabilityLoss());
		}
		GearData.setFails(piece, level + 1, GearData.getFails(piece, level + 1) + 1);
		int left = downgrade ? level - 1 : level;
		if (downgrade) {
			GearData.setLevel(piece, left);
		}
		inventory.setStack(PIECE_SLOT, piece);
		result(downgrade ? RESULT_FAIL_DOWNGRADE : RESULT_FAIL, left);
		notifyStarter((downgrade
			? Text.translatable("screen.dungeonmanager.mana_anvil.result_fail_down", piece.getName(), GearData.levelLabel(left))
			: Text.translatable("screen.dungeonmanager.mana_anvil.result_fail", piece.getName())).formatted(Formatting.RED));
		if (world instanceof ServerWorld serverWorld) {
			double x = pos.getX() + 0.5D;
			double y = pos.getY() + 1.1D;
			double z = pos.getZ() + 0.5D;
			serverWorld.playSound(null, pos, SoundEvents.BLOCK_ANVIL_DESTROY, SoundCategory.BLOCKS, 0.8F, 1.0F);
			serverWorld.playSound(null, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.5F, 1.2F);
			serverWorld.spawnParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 14, 0.25D, 0.15D, 0.25D, 0.02D);
			serverWorld.spawnParticles(ParticleTypes.LAVA, x, y, z, 4, 0.2D, 0.05D, 0.2D, 0.0D);
		}
		markDirty();
		sync();
	}

	private void result(int kind, int level) {
		lastResult = kind;
		lastResultLevel = level;
		resultSerial++;
	}

	/** Action bar message to the player who started the upgrade, if online. */
	private void notifyStarter(Text text) {
		if (starter != null && world instanceof ServerWorld serverWorld
				&& serverWorld.getPlayerByUuid(starter) instanceof ServerPlayerEntity player) {
			player.sendMessage(text, true);
		}
		starter = null;
	}

	/** Gives the pool and the coin value (as change, highest coins first) back to the player. */
	public void withdraw(PlayerEntity player) {
		if (isUpgrading() || (pool.isEmpty() && coinValue <= 0L)) {
			return;
		}
		for (Map.Entry<Identifier, Integer> entry : pool.entrySet()) {
			Item item = Registries.ITEM.get(entry.getKey());
			int left = entry.getValue();
			while (left > 0) {
				int count = Math.min(left, item.getMaxCount());
				player.getInventory().offerOrDrop(new ItemStack(item, count));
				left -= count;
			}
		}
		pool.clear();
		if (coinValue > 0L && !AnvilCosts.coins().isEmpty()) {
			AnvilCosts.change(coinValue).forEach(stack -> player.getInventory().offerOrDrop(stack));
			coinValue = 0L;
		}
		markDirty();
		sync();
	}

	/** Block removed (only possible in creative): drops the slots, the pool and the coin value. */
	public void dropContents() {
		if (world == null || world.isClient) {
			return;
		}
		ItemScatterer.spawn(world, pos, inventory);
		for (Map.Entry<Identifier, Integer> entry : pool.entrySet()) {
			Item item = Registries.ITEM.get(entry.getKey());
			int left = entry.getValue();
			while (left > 0) {
				int count = Math.min(left, item.getMaxCount());
				ItemScatterer.spawn(world, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, new ItemStack(item, count));
				left -= count;
			}
		}
		if (coinValue > 0L) {
			AnvilCosts.change(coinValue).forEach(stack ->
				ItemScatterer.spawn(world, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, stack));
		}
		pool.clear();
		coinValue = 0L;
	}

	/** Whether what the anvil keeps plus what the player carries covers the cost (materials and coin value). */
	public boolean canAfford(AnvilCosts.Cost cost, PlayerInventory playerInventory) {
		for (Map.Entry<Identifier, Integer> entry : cost.ingredients().entrySet()) {
			if (available(entry.getKey(), playerInventory) < entry.getValue()) {
				return false;
			}
		}
		return availableCoins(playerInventory) >= cost.coins();
	}

	/** This item kept in the anvil plus what the player carries. */
	public int available(Identifier item, PlayerInventory playerInventory) {
		return pool.getOrDefault(item, 0) + PlayerMaterials.count(playerInventory, item);
	}

	/** Coin value kept in the anvil plus the coins the player carries. */
	public long availableCoins(PlayerInventory playerInventory) {
		return coinValue + PlayerMaterials.coinValue(playerInventory);
	}

	private void sync() {
		if (world != null && !world.isClient) {
			world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
		}
	}

	// ------------------------------------------------------------------------------------------------ state
	public SimpleInventory getInventory() {
		return inventory;
	}

	public int getStored(Identifier item) {
		return pool.getOrDefault(item, 0);
	}

	public long getCoinValue() {
		return coinValue;
	}

	public boolean hasDeposits() {
		return !pool.isEmpty() || coinValue > 0L;
	}

	/** Whether an upgrade or repair is running (the spin or the reveal of the outcome). */
	public boolean isUpgrading() {
		return upgradeLeft > 0 || revealLeft > 0;
	}

	/** Chance (0..100) of the upgrade running, as fixed when it started. */
	public double getAttemptChance() {
		return attemptChance;
	}

	/** The rolled outcome while it is being revealed ({@link #OUTCOME_SUCCESS} / {@link #OUTCOME_FAIL}), else none. */
	public int getOutcome() {
		return revealLeft > 0 ? outcome : OUTCOME_NONE;
	}

	/** Whether the wheel is spinning: an upgrade (not a repair) before its roll. */
	public boolean isSpinning() {
		return upgradeLeft > 0 && job == JOB_UPGRADE;
	}

	public int getLastResult() {
		return lastResult;
	}

	public int getLastResultLevel() {
		return lastResultLevel;
	}

	public int getResultSerial() {
		return resultSerial;
	}

	/** Client side: progress of the reveal, 0..1 (counted down locally since the last update); 0 when not revealing. */
	public float getClientRevealProgress(long worldTime, float delta) {
		if (revealLeft <= 0) {
			return 0.0F;
		}
		float left = Math.max(0.0F, revealLeft - (worldTime - clientReceivedAt) - delta);
		return 1.0F - left / REVEAL_TICKS;
	}

	/** Client side: ticks (with partial tick) the spin has run; 0 when not spinning. */
	public float getClientSpinTicks(long worldTime, float delta) {
		if (upgradeTotal <= 0 || upgradeLeft <= 0) {
			return 0.0F;
		}
		long left = Math.max(0L, upgradeLeft - (worldTime - clientReceivedAt));
		return upgradeTotal - left + delta;
	}

	/** What is running: {@link #JOB_UPGRADE} or {@link #JOB_REPAIR} (upgrade when idle). */
	public int getJob() {
		return job;
	}

	/** Client side: progress of the upgrade, 0..1 (counted down locally since the last update). */
	public float getClientProgress(long worldTime) {
		if (upgradeTotal <= 0 || upgradeLeft <= 0) {
			return 0.0F;
		}
		long left = Math.max(0L, upgradeLeft - (worldTime - clientReceivedAt));
		return 1.0F - (float) left / upgradeTotal;
	}

	// ------------------------------------------------------------------------------------------------ NBT and sync
	@Override
	protected void writeNbt(NbtCompound nbt) {
		super.writeNbt(nbt);
		writeState(nbt);
		if (starter != null) {
			nbt.putUuid(STARTER_KEY, starter);
		}
		Inventories.writeNbt(nbt, toList(), true);
	}

	private void writeState(NbtCompound nbt) {
		NbtCompound poolNbt = new NbtCompound();
		pool.forEach((item, count) -> poolNbt.putInt(item.toString(), count));
		nbt.put(POOL_KEY, poolNbt);
		nbt.putLong(COINS_KEY, coinValue);
		nbt.putInt(UPGRADE_LEFT_KEY, upgradeLeft);
		nbt.putInt(UPGRADE_TOTAL_KEY, upgradeTotal);
		nbt.putInt(JOB_KEY, job);
		nbt.putDouble(CHANCE_KEY, attemptChance);
		nbt.putInt(REVEAL_LEFT_KEY, revealLeft);
		nbt.putInt(OUTCOME_KEY, outcome);
		nbt.putInt(RESULT_KEY, lastResult);
		nbt.putInt(RESULT_LEVEL_KEY, lastResultLevel);
		nbt.putInt(RESULT_SERIAL_KEY, resultSerial);
	}

	@Override
	public void readNbt(NbtCompound nbt) {
		super.readNbt(nbt);
		pool.clear();
		NbtCompound poolNbt = nbt.getCompound(POOL_KEY);
		for (String key : poolNbt.getKeys()) {
			Identifier item = Identifier.tryParse(key);
			int count = poolNbt.getInt(key);
			if (item != null && count > 0) {
				pool.put(item, count);
			}
		}
		coinValue = Math.max(0L, nbt.getLong(COINS_KEY));
		upgradeLeft = Math.max(0, nbt.getInt(UPGRADE_LEFT_KEY));
		upgradeTotal = Math.max(0, nbt.getInt(UPGRADE_TOTAL_KEY));
		job = nbt.getInt(JOB_KEY) == JOB_REPAIR ? JOB_REPAIR : JOB_UPGRADE;
		attemptChance = nbt.contains(CHANCE_KEY) ? Math.max(0.0D, Math.min(100.0D, nbt.getDouble(CHANCE_KEY))) : 100.0D;
		revealLeft = Math.max(0, nbt.getInt(REVEAL_LEFT_KEY));
		outcome = nbt.contains(OUTCOME_KEY) ? nbt.getInt(OUTCOME_KEY) : OUTCOME_NONE;
		lastResult = nbt.getInt(RESULT_KEY);
		lastResultLevel = nbt.getInt(RESULT_LEVEL_KEY);
		resultSerial = nbt.getInt(RESULT_SERIAL_KEY);
		starter = nbt.containsUuid(STARTER_KEY) ? nbt.getUuid(STARTER_KEY) : null;
		if (nbt.contains("Items")) {
			DefaultedList<ItemStack> items = DefaultedList.ofSize(inventory.size(), ItemStack.EMPTY);
			Inventories.readNbt(nbt, items);
			for (int i = 0; i < items.size(); i++) {
				inventory.setStack(i, items.get(i));
			}
		}
		if (world != null && world.isClient) {
			clientReceivedAt = world.getTime();
		}
	}

	private DefaultedList<ItemStack> toList() {
		DefaultedList<ItemStack> items = DefaultedList.ofSize(inventory.size(), ItemStack.EMPTY);
		for (int i = 0; i < inventory.size(); i++) {
			items.set(i, inventory.getStack(i));
		}
		return items;
	}

	@Override
	public Packet<ClientPlayPacketListener> toUpdatePacket() {
		return BlockEntityUpdateS2CPacket.create(this);
	}

	/** Sent with the chunk and with every update: counters and state, not the slots (the screen syncs those). */
	@Override
	public NbtCompound toInitialChunkDataNbt() {
		NbtCompound nbt = new NbtCompound();
		writeState(nbt);
		return nbt;
	}

	// ------------------------------------------------------------------------------------------------ screen
	@Override
	public void writeScreenOpeningData(ServerPlayerEntity player, PacketByteBuf buf) {
		buf.writeBlockPos(pos);
	}

	@Override
	public Text getDisplayName() {
		return Text.translatable("block.dungeonmanager.mana_anvil");
	}

	@Override
	public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
		returnOldDeposit(player);
		return new ManaAnvilScreenHandler(syncId, playerInventory, this);
	}

	// ------------------------------------------------------------------------------------------------ GeckoLib
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "anvil", 6,
			state -> state.setAndContinue(isUpgrading() ? UPGRADE : IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
