package gabriel.dgm.blocks;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import gabriel.dgm.items.gear.GearData;
import gabriel.dgm.items.gear.stats.GearRegistry;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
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
import net.minecraft.util.Identifier;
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
 * Mana forge: keeps a pool of deposited materials (one counter per item, kept when the recipe changes), the
 * selected recipe, the result slot and the infusion in progress. The server does everything: the Deposit button and
 * shift-click move into the pool what the selected recipe still lacks, straight from the player's inventory, and it
 * runs the infusion. The
 * client only gets the counters and the state (vanilla block entity update) to draw the screen and the animation.
 */
public class ManaForgeBlockEntity extends BlockEntity implements GeoBlockEntity, ExtendedScreenHandlerFactory {
	/** Only kept to read forges from before 1.26 (its content goes back to the player when the screen opens). */
	public static final int DEPOSIT_SLOT = 0;
	public static final int RESULT_SLOT = 1;
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	private static final RawAnimation INFUSE = RawAnimation.begin().thenLoop("infuse");

	private static final String POOL_KEY = "Pool";
	private static final String RECIPE_KEY = "Recipe";
	private static final String INFUSE_LEFT_KEY = "InfuseLeft";
	private static final String INFUSE_TOTAL_KEY = "InfuseTotal";
	private static final String INFUSE_RESULT_KEY = "InfuseResult";

	private final Map<Identifier, Integer> pool = new LinkedHashMap<>();
	private final SimpleInventory inventory = new SimpleInventory(2) {
		@Override
		public void markDirty() {
			super.markDirty();
			ManaForgeBlockEntity.this.markDirty();
		}
	};
	@Nullable
	private Identifier selectedRecipe;
	private int infuseLeft;
	private int infuseTotal;
	@Nullable
	private Identifier infuseResult;

	// Client side: when the last state arrived (to count the infusion down locally).
	private long clientReceivedAt;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public ManaForgeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.MANA_FORGE_ENTITY, pos, state);
	}

	// ------------------------------------------------------------------------------------------------ server tick
	public static void serverTick(World world, BlockPos pos, BlockState state, ManaForgeBlockEntity forge) {
		if (forge.infuseLeft > 0) {
			forge.infuseLeft--;
			if (world instanceof ServerWorld serverWorld) {
				forge.infusionEffects(serverWorld);
			}
			if (forge.infuseLeft == 0) {
				forge.finishInfusion();
			}
			forge.markDirty();
		}
	}

	/**
	 * Takes from the player's inventory everything the selected recipe still lacks (server side). Returns whether
	 * anything went in. Allowed during an infusion: its materials were already spent when it started.
	 */
	public boolean depositFromInventory(PlayerEntity player) {
		ForgeRecipe recipe = ForgeRecipes.get(selectedRecipe);
		if (recipe == null) {
			return false;
		}
		boolean changed = false;
		for (ForgeRecipe.Ingredient ingredient : recipe.ingredients()) {
			int missing = recipe.required(ingredient.item()) - pool.getOrDefault(ingredient.item(), 0);
			if (missing <= 0) {
				continue;
			}
			int taken = PlayerMaterials.take(player.getInventory(), ingredient.item(), missing);
			if (taken > 0) {
				pool.merge(ingredient.item(), taken, Integer::sum);
				changed = true;
			}
		}
		if (changed) {
			markDirty();
			sync();
		}
		return changed;
	}

	/** Shift-click: moves from this stack into the pool what the selected recipe still lacks; returns how many. */
	public int depositStack(ItemStack stack) {
		ForgeRecipe recipe = ForgeRecipes.get(selectedRecipe);
		if (stack.isEmpty() || recipe == null) {
			return 0;
		}
		Identifier item = Registries.ITEM.getId(stack.getItem());
		int taken = Math.min(recipe.required(item) - pool.getOrDefault(item, 0), stack.getCount());
		if (taken <= 0) {
			return 0;
		}
		pool.merge(item, taken, Integer::sum);
		stack.decrement(taken);
		markDirty();
		sync();
		return taken;
	}

	/** Forges from before 1.26 had a deposit slot: whatever was left there goes back to the player. */
	private void returnOldDeposit(PlayerEntity player) {
		ItemStack old = inventory.getStack(DEPOSIT_SLOT);
		if (!old.isEmpty()) {
			inventory.setStack(DEPOSIT_SLOT, ItemStack.EMPTY);
			player.getInventory().offerOrDrop(old);
		}
	}

	private void infusionEffects(ServerWorld world) {
		double x = pos.getX() + 0.5D;
		double y = pos.getY() + 1.1D;
		double z = pos.getZ() + 0.5D;
		if (infuseLeft % 4 == 0) {
			world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 3, 0.25D, 0.1D, 0.25D, 0.01D);
			world.spawnParticles(ParticleTypes.ENCHANT, x, y + 0.4D, z, 6, 0.4D, 0.3D, 0.4D, 0.4D);
		}
		if (infuseLeft % 20 == 0) {
			world.playSound(null, pos, SoundEvents.BLOCK_BLASTFURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 1.0F, 0.8F);
		}
	}

	// ------------------------------------------------------------------------------------------------ actions (server)
	public void selectRecipe(Identifier recipeId) {
		if (infuseLeft > 0 || ForgeRecipes.get(recipeId) == null) {
			return;
		}
		selectedRecipe = recipeId;
		markDirty();
		sync();
	}

	/**
	 * Coin value this recipe charges: its {@code coins}, or 0 without known currency coins (then infusions are free,
	 * like the upgrades of the mana anvil).
	 */
	public static long coinPrice(ForgeRecipe recipe) {
		return AnvilCosts.coins().isEmpty() ? 0L : recipe.coins();
	}

	/**
	 * Starts the infusion of the selected recipe if the pool holds everything, the player's inventory covers the coin
	 * price and nothing else is infusing. The coins are taken with change; if they do not cover it, nothing is spent.
	 */
	public boolean startInfusion(PlayerEntity player) {
		ForgeRecipe recipe = ForgeRecipes.get(selectedRecipe);
		if (infuseLeft > 0 || recipe == null || !isComplete(recipe)) {
			return false;
		}
		PlayerInventory playerInventory = player.getInventory();
		long price = coinPrice(recipe);
		if (price > 0L) {
			long overpaid = PlayerMaterials.payCoins(playerInventory, price);
			if (overpaid < 0L) {
				return false;
			}
			if (overpaid > 0L) {
				AnvilCosts.change(overpaid).forEach(playerInventory::offerOrDrop);
			}
		}
		for (ForgeRecipe.Ingredient ingredient : recipe.ingredients()) {
			int left = pool.getOrDefault(ingredient.item(), 0) - ingredient.count();
			if (left > 0) {
				pool.put(ingredient.item(), left);
			} else {
				pool.remove(ingredient.item());
			}
		}
		infuseTotal = recipe.duration();
		infuseLeft = recipe.duration();
		infuseResult = recipe.result();
		if (world != null) {
			world.playSound(null, pos, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.BLOCKS, 1.0F, 1.2F);
		}
		markDirty();
		sync();
		return true;
	}

	private void finishInfusion() {
		Item item = infuseResult == null ? null : Registries.ITEM.get(infuseResult);
		infuseResult = null;
		infuseTotal = 0;
		if (item != null && world instanceof ServerWorld serverWorld) {
			ItemStack result = new ItemStack(item);
			if (GearRegistry.stats(item) != null) {
				GearData.setLevel(result, 0);
			}
			if (inventory.getStack(RESULT_SLOT).isEmpty()) {
				inventory.setStack(RESULT_SLOT, result);
			} else {
				ItemEntity drop = new ItemEntity(serverWorld, pos.getX() + 0.5D, pos.getY() + 1.2D, pos.getZ() + 0.5D, result);
				drop.setToDefaultPickupDelay();
				serverWorld.spawnEntity(drop);
			}
			serverWorld.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 1.0F, 0.7F);
			serverWorld.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1.0F, 1.0F);
			serverWorld.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 1.3D, pos.getZ() + 0.5D,
				30, 0.3D, 0.3D, 0.3D, 0.08D);
		}
		sync();
	}

	/** Gives the whole pool back to the player (what does not fit is dropped at their feet). */
	public void withdraw(PlayerEntity player) {
		if (pool.isEmpty()) {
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
		markDirty();
		sync();
	}

	public boolean isComplete(ForgeRecipe recipe) {
		for (ForgeRecipe.Ingredient ingredient : recipe.ingredients()) {
			if (pool.getOrDefault(ingredient.item(), 0) < recipe.required(ingredient.item())) {
				return false;
			}
		}
		return true;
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

	@Nullable
	public Identifier getSelectedRecipe() {
		return selectedRecipe;
	}

	public boolean isInfusing() {
		return infuseLeft > 0;
	}

	/** Client side: progress of the infusion, 0..1 (counted down locally since the last update). */
	public float getClientProgress(long worldTime) {
		if (infuseTotal <= 0 || infuseLeft <= 0) {
			return 0.0F;
		}
		long left = Math.max(0L, infuseLeft - (worldTime - clientReceivedAt));
		return 1.0F - (float) left / infuseTotal;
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
		if (selectedRecipe != null) {
			nbt.putString(RECIPE_KEY, selectedRecipe.toString());
		}
		nbt.putInt(INFUSE_LEFT_KEY, infuseLeft);
		nbt.putInt(INFUSE_TOTAL_KEY, infuseTotal);
		if (infuseResult != null) {
			nbt.putString(INFUSE_RESULT_KEY, infuseResult.toString());
		}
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
		selectedRecipe = nbt.contains(RECIPE_KEY) ? Identifier.tryParse(nbt.getString(RECIPE_KEY)) : null;
		infuseLeft = Math.max(0, nbt.getInt(INFUSE_LEFT_KEY));
		infuseTotal = Math.max(0, nbt.getInt(INFUSE_TOTAL_KEY));
		infuseResult = nbt.contains(INFUSE_RESULT_KEY) ? Identifier.tryParse(nbt.getString(INFUSE_RESULT_KEY)) : null;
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
		ManaForgeScreenHandler.writeOpeningData(buf, pos);
	}

	@Override
	public Text getDisplayName() {
		return Text.translatable("block.dungeonmanager.mana_forge");
	}

	@Override
	public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
		returnOldDeposit(player);
		return new ManaForgeScreenHandler(syncId, playerInventory, this, ForgeRecipes.all());
	}

	// ------------------------------------------------------------------------------------------------ GeckoLib
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "forge", 8,
			state -> state.setAndContinue(isInfusing() ? INFUSE : IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
