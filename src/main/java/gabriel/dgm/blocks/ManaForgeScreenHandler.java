package gabriel.dgm.blocks;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.math.BlockPos;

/**
 * Screen of the mana forge: a take-only result slot and the player inventory (shift-click on a material sends what
 * the selected recipe lacks straight into the forge). The recipe list is the
 * one of the server when the screen opened (sent in the opening data). The buttons use the vanilla button packet
 * ({@link #onButtonClick}): 0..n-1 select that recipe, {@link #BUTTON_INFUSE}, {@link #BUTTON_WITHDRAW} and
 * {@link #BUTTON_DEPOSIT} (takes what the recipe lacks from the player's inventory); the server
 * checks the index, the distance and the state before acting.
 */
public class ManaForgeScreenHandler extends ScreenHandler {
	public static final int BUTTON_INFUSE = 1000;
	public static final int BUTTON_WITHDRAW = 1001;
	public static final int BUTTON_DEPOSIT = 1002;
	public static final int PLAYER_START = 1;
	public static final int RESULT_X = 224;
	public static final int RESULT_Y = 92;
	public static final int INVENTORY_X = 47;
	public static final int INVENTORY_Y = 140;
	private static final double MAX_DISTANCE_SQ = 8.0D * 8.0D;

	private final Inventory inventory;
	private final BlockPos pos;
	private final List<ForgeRecipe> recipes;
	@Nullable
	private final ManaForgeBlockEntity forge;

	/** Client side, from the opening data. */
	public ManaForgeScreenHandler(int syncId, PlayerInventory playerInventory, PacketByteBuf buf) {
		this(syncId, playerInventory, new SimpleInventory(2), buf.readBlockPos(), readRecipes(buf), null);
	}

	/** Server side. */
	public ManaForgeScreenHandler(int syncId, PlayerInventory playerInventory, ManaForgeBlockEntity forge,
			List<ForgeRecipe> recipes) {
		this(syncId, playerInventory, forge.getInventory(), forge.getPos(), recipes, forge);
	}

	private ManaForgeScreenHandler(int syncId, PlayerInventory playerInventory, Inventory inventory, BlockPos pos,
			List<ForgeRecipe> recipes, @Nullable ManaForgeBlockEntity forge) {
		super(ModBlocks.MANA_FORGE_SCREEN, syncId);
		this.inventory = inventory;
		this.pos = pos;
		this.recipes = List.copyOf(recipes);
		this.forge = forge;
		addSlot(new Slot(inventory, ManaForgeBlockEntity.RESULT_SLOT, RESULT_X, RESULT_Y) {
			@Override
			public boolean canInsert(ItemStack stack) {
				return false;
			}
		});
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
			}
		}
		for (int col = 0; col < 9; col++) {
			addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, INVENTORY_Y + 58));
		}
	}

	public static void writeOpeningData(PacketByteBuf buf, BlockPos pos) {
		buf.writeBlockPos(pos);
		List<ForgeRecipe> all = ForgeRecipes.all();
		buf.writeVarInt(all.size());
		all.forEach(recipe -> recipe.write(buf));
	}

	private static List<ForgeRecipe> readRecipes(PacketByteBuf buf) {
		int count = Math.min(buf.readVarInt(), 256);
		List<ForgeRecipe> list = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			list.add(ForgeRecipe.read(buf));
		}
		return list;
	}

	public BlockPos getPos() {
		return pos;
	}

	public List<ForgeRecipe> getRecipes() {
		return recipes;
	}

	@Override
	public boolean onButtonClick(PlayerEntity player, int id) {
		if (forge == null || forge.isRemoved() || !canUse(player)) {
			return false;
		}
		if (id >= 0 && id < recipes.size()) {
			forge.selectRecipe(recipes.get(id).id());
			return true;
		}
		if (id == BUTTON_INFUSE) {
			return forge.startInfusion(player);
		}
		if (id == BUTTON_WITHDRAW) {
			forge.withdraw(player);
			return true;
		}
		if (id == BUTTON_DEPOSIT) {
			return forge.depositFromInventory(player);
		}
		return false;
	}

	/**
	 * Shift-click: the result goes to the player; a player stack sends into the forge what the selected recipe lacks
	 * of it (server side; the client waits for the slot sync).
	 */
	@Override
	public ItemStack quickMove(PlayerEntity player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasStack()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getStack();
		ItemStack original = stack.copy();
		if (index < PLAYER_START) {
			if (!insertItem(stack, PLAYER_START, slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else if (forge == null || forge.isRemoved() || forge.depositStack(stack) <= 0) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setStack(ItemStack.EMPTY);
		} else {
			slot.markDirty();
		}
		return original;
	}

	@Override
	public boolean canUse(PlayerEntity player) {
		if (forge != null) {
			return !forge.isRemoved() && player.squaredDistanceTo(pos.toCenterPos()) <= MAX_DISTANCE_SQ
				&& player.getWorld() == forge.getWorld();
		}
		return true;
	}
}
