package gabriel.dgm.blocks;

import java.util.function.BooleanSupplier;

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
 * Screen of the mana anvil: the piece slot (dungeon gear only, locked while upgrading), the deposit slot and the
 * player inventory. The buttons use the vanilla button packet ({@link #onButtonClick}): {@link #BUTTON_UPGRADE} and
 * {@link #BUTTON_WITHDRAW}; the server checks the distance and the state before acting. The costs come from
 * {@link AnvilCosts} (synced at login and after /reload).
 */
public class ManaAnvilScreenHandler extends ScreenHandler {
	public static final int BUTTON_UPGRADE = 0;
	public static final int BUTTON_WITHDRAW = 1;
	public static final int PIECE_X = 34;
	public static final int PIECE_Y = 22;
	public static final int DEPOSIT_X = 224;
	public static final int DEPOSIT_Y = 22;
	public static final int INVENTORY_X = 44;
	public static final int INVENTORY_Y = 140;
	private static final double MAX_DISTANCE_SQ = 8.0D * 8.0D;

	private final BlockPos pos;
	@Nullable
	private final ManaAnvilBlockEntity anvil;

	/** Client side, from the opening data. */
	public ManaAnvilScreenHandler(int syncId, PlayerInventory playerInventory, PacketByteBuf buf) {
		this(syncId, playerInventory, new SimpleInventory(2), buf.readBlockPos(), null);
	}

	/** Server side. */
	public ManaAnvilScreenHandler(int syncId, PlayerInventory playerInventory, ManaAnvilBlockEntity anvil) {
		this(syncId, playerInventory, anvil.getInventory(), anvil.getPos(), anvil);
	}

	private ManaAnvilScreenHandler(int syncId, PlayerInventory playerInventory, Inventory inventory, BlockPos pos,
			@Nullable ManaAnvilBlockEntity anvil) {
		super(ModBlocks.MANA_ANVIL_SCREEN, syncId);
		this.pos = pos;
		this.anvil = anvil;
		BooleanSupplier upgrading = () -> {
			ManaAnvilBlockEntity entity = anvil != null ? anvil
				: playerInventory.player.getWorld().getBlockEntity(pos) instanceof ManaAnvilBlockEntity client ? client : null;
			return entity != null && entity.isUpgrading();
		};
		addSlot(new Slot(inventory, ManaAnvilBlockEntity.PIECE_SLOT, PIECE_X, PIECE_Y) {
			@Override
			public boolean canInsert(ItemStack stack) {
				return !upgrading.getAsBoolean() && ManaAnvilBlockEntity.gearOf(stack) != null;
			}

			@Override
			public boolean canTakeItems(PlayerEntity player) {
				return !upgrading.getAsBoolean();
			}

			@Override
			public int getMaxItemCount() {
				return 1;
			}
		});
		addSlot(new Slot(inventory, ManaAnvilBlockEntity.DEPOSIT_SLOT, DEPOSIT_X, DEPOSIT_Y));
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
			}
		}
		for (int col = 0; col < 9; col++) {
			addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, INVENTORY_Y + 58));
		}
	}

	public BlockPos getPos() {
		return pos;
	}

	@Override
	public boolean onButtonClick(PlayerEntity player, int id) {
		if (anvil == null || anvil.isRemoved() || !canUse(player)) {
			return false;
		}
		if (id == BUTTON_UPGRADE) {
			return anvil.startUpgrade();
		}
		if (id == BUTTON_WITHDRAW) {
			anvil.withdraw(player);
			return true;
		}
		return false;
	}

	/** Shift-click: dungeon gear goes to the piece slot, anything else to the deposit; slots go back to the player. */
	@Override
	public ItemStack quickMove(PlayerEntity player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasStack()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getStack();
		ItemStack original = stack.copy();
		int playerStart = 2;
		int playerEnd = slots.size();
		if (index < playerStart) {
			if (!slot.canTakeItems(player) || !insertItem(stack, playerStart, playerEnd, true)) {
				return ItemStack.EMPTY;
			}
		} else {
			Slot piece = slots.get(ManaAnvilBlockEntity.PIECE_SLOT);
			boolean toPiece = piece.canInsert(stack) && !piece.hasStack();
			int target = toPiece ? ManaAnvilBlockEntity.PIECE_SLOT : ManaAnvilBlockEntity.DEPOSIT_SLOT;
			if (!insertItem(stack, target, target + 1, false)) {
				return ItemStack.EMPTY;
			}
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
		if (anvil != null) {
			return !anvil.isRemoved() && player.squaredDistanceTo(pos.toCenterPos()) <= MAX_DISTANCE_SQ
				&& player.getWorld() == anvil.getWorld();
		}
		return true;
	}
}
