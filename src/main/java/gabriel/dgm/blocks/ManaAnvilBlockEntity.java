package gabriel.dgm.blocks;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import gabriel.dgm.items.GearData;
import gabriel.dgm.items.GearDurability;
import gabriel.dgm.items.GearRegistry;
import gabriel.dgm.items.GearStats;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ArmorItem;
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
 * An upgrade never fails: once started, the cost is paid and the piece gets +1 when the animation ends. While it
 * runs the piece cannot be taken out.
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

	// Client side: when the last state arrived (to count the upgrade down locally).
	private long clientReceivedAt;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public ManaAnvilBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.MANA_ANVIL_ENTITY, pos, state);
	}

	// ------------------------------------------------------------------------------------------------ the piece
	/** Gear stats of the piece in the slot, or null if the slot does not hold dungeon armor with data. */
	@Nullable
	public static GearStats gearOf(ItemStack stack) {
		return stack.isEmpty() || !(stack.getItem() instanceof ArmorItem) ? null : GearRegistry.stats(stack.getItem());
	}

	/** Price of the next level of the piece in the slot, or empty (no piece, no costs for its tier, or at the cap). */
	public static Optional<AnvilCosts.Cost> nextCost(ItemStack stack) {
		GearStats gear = gearOf(stack);
		if (gear == null) {
			return Optional.empty();
		}
		int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(stack));
		return AnvilCosts.cost(gear, ((ArmorItem) stack.getItem()).getSlotType(), level + 1);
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
		return AnvilCosts.repairCost(gear, ((ArmorItem) stack.getItem()).getSlotType(), level,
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
				anvil.finishUpgrade();
			}
			anvil.markDirty();
		}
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
		return start(player, nextCost(inventory.getStack(PIECE_SLOT)), JOB_UPGRADE);
	}

	/** Starts the repair of the piece if nothing is running, it is worn and the player can pay the repair. */
	public boolean startRepair(PlayerEntity player) {
		return start(player, repairCost(inventory.getStack(PIECE_SLOT)), JOB_REPAIR);
	}

	private boolean start(PlayerEntity player, Optional<AnvilCosts.Cost> cost, int newJob) {
		ItemStack piece = inventory.getStack(PIECE_SLOT);
		PlayerInventory playerInventory = player.getInventory();
		if (upgradeLeft > 0 || cost.isEmpty() || !canAfford(cost.get(), playerInventory)) {
			return false;
		}
		charge(cost.get(), playerInventory);
		GearStats gear = gearOf(piece);
		job = newJob;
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
		if (gear != null && job == JOB_REPAIR) {
			GearDurability.repair(piece);
			inventory.setStack(PIECE_SLOT, piece);
		} else if (gear != null) {
			int level = AnvilCosts.clampLevel(gear.tier(), GearData.getLevel(piece));
			GearData.setLevel(piece, AnvilCosts.clampLevel(gear.tier(), level + 1));
			inventory.setStack(PIECE_SLOT, piece);
		}
		job = JOB_UPGRADE;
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

	/** Gives the pool and the coin value (as change, highest coins first) back to the player. */
	public void withdraw(PlayerEntity player) {
		if (upgradeLeft > 0 || (pool.isEmpty() && coinValue <= 0L)) {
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

	public boolean isUpgrading() {
		return upgradeLeft > 0;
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
