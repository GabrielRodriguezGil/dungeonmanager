package gabriel.dgm.blocks;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.camps.CampManager;
import gabriel.dgm.model.CampDefinition;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Per-player loot of a camp chest. Each player gets their own 27 slots, filled from the camp's loot table the first
 * time they open it in a cycle; what they leave stays there until the camp comes out again (new cycle).
 */
public class CampChestBlockEntity extends BlockEntity {
	public static final int SIZE = 27;
	private static final String MESSAGE = "message.dungeonmanager.camp_chest.";

	private final Map<UUID, PlayerLoot> loot = new HashMap<>();

	public CampChestBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.CAMP_CHEST_ENTITY, pos, state);
	}

	/** Once per second: updates the lock look and drops the loot of past cycles. */
	public static void serverTick(World world, BlockPos pos, BlockState state, CampChestBlockEntity chest) {
		if ((world.getTime() + pos.asLong()) % 20L != 0L) {
			return;
		}
		Optional<DungeonManager.CampAt> camp = DungeonManager.getInstance().findCampAt(world, pos);
		boolean locked = camp.map(found -> !found.camp().isChestUnlocked()).orElse(true);
		if (state.get(CampChestBlock.LOCKED) != locked) {
			world.setBlockState(pos, state.with(CampChestBlock.LOCKED, locked), Block.NOTIFY_ALL);
		}
		camp.ifPresent(found -> chest.dropOldCycles(found.camp().getCycle()));
	}

	/** Server side: opens the player's own loot if the camp lets them. */
	public void tryOpen(ServerPlayerEntity player) {
		if (!(world instanceof ServerWorld serverWorld)) {
			return;
		}
		Optional<DungeonManager.CampAt> found = DungeonManager.getInstance().findCampAt(serverWorld, pos);
		if (found.isEmpty()) {
			deny(player, Text.translatable(MESSAGE + "no_camp"));
			return;
		}
		CampDefinition camp = found.get().camp();
		boolean creative = player.isCreative();
		if (!creative && !camp.isChestUnlocked()) {
			Text reason = camp.isActive()
				? Text.translatable(MESSAGE + "locked_alive",
					CampManager.countAlive(found.get().dungeon().getCampSpawns(camp.getId())))
				: Text.translatable(MESSAGE + "locked");
			deny(player, reason);
			return;
		}
		if (!creative && !camp.isParticipant(player.getUuid())) {
			deny(player, Text.translatable(MESSAGE + "not_participant"));
			return;
		}
		dropOldCycles(camp.getCycle());
		PlayerLoot playerLoot = loot.get(player.getUuid());
		if (playerLoot == null) {
			playerLoot = new PlayerLoot(camp.getCycle(), createInventory());
			fill(serverWorld, camp, player, playerLoot.inventory());
			loot.put(player.getUuid(), playerLoot);
			markDirty();
		}
		Inventory inventory = playerLoot.inventory();
		player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
			(syncId, playerInventory, opener) -> GenericContainerScreenHandler.createGeneric9x3(syncId, playerInventory, inventory),
			getCachedState().getBlock().getName()));
		serverWorld.playSound(null, pos, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.5F,
			serverWorld.random.nextFloat() * 0.1F + 0.9F);
	}

	private void deny(ServerPlayerEntity player, Text message) {
		player.sendMessage(message, true);
		player.getWorld().playSound(null, pos, SoundEvents.BLOCK_CHEST_LOCKED, SoundCategory.BLOCKS, 1.0F, 1.0F);
	}

	private void fill(ServerWorld world, CampDefinition camp, PlayerEntity player, Inventory inventory) {
		Identifier id = Identifier.tryParse(camp.getLootTable());
		if (id == null || camp.getLootTable().isEmpty()) {
			return;
		}
		LootTable table = world.getServer().getLootManager().getLootTable(id);
		if (table == LootTable.EMPTY) {
			DungeonManager.LOGGER.warn("Camp '{}' uses loot table '{}', which does not exist.", camp.getId(), id);
			return;
		}
		LootContextParameterSet parameters = new LootContextParameterSet.Builder(world)
			.add(LootContextParameters.ORIGIN, Vec3d.ofCenter(pos))
			.add(LootContextParameters.THIS_ENTITY, player)
			.luck(player.getLuck())
			.build(LootContextTypes.CHEST);
		table.supplyInventory(inventory, parameters, world.random.nextLong());
	}

	/** The loot of past cycles is gone: the camp came out again. */
	private void dropOldCycles(int cycle) {
		if (loot.values().removeIf(entry -> entry.cycle() != cycle)) {
			markDirty();
		}
	}

	private SimpleInventory createInventory() {
		SimpleInventory inventory = new SimpleInventory(SIZE) {
			@Override
			public boolean canPlayerUse(PlayerEntity player) {
				return Inventory.canPlayerUse(CampChestBlockEntity.this, player);
			}
		};
		inventory.addListener(changed -> markDirty());
		return inventory;
	}

	@Override
	protected void writeNbt(NbtCompound nbt) {
		super.writeNbt(nbt);
		NbtList players = new NbtList();
		for (Map.Entry<UUID, PlayerLoot> entry : loot.entrySet()) {
			NbtCompound player = new NbtCompound();
			player.putUuid("Player", entry.getKey());
			player.putInt("Cycle", entry.getValue().cycle());
			player.put("Items", writeItems(entry.getValue().inventory()));
			players.add(player);
		}
		nbt.put("PlayerLoot", players);
	}

	@Override
	public void readNbt(NbtCompound nbt) {
		super.readNbt(nbt);
		loot.clear();
		NbtList players = nbt.getList("PlayerLoot", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < players.size(); i++) {
			NbtCompound player = players.getCompound(i);
			if (!player.containsUuid("Player")) {
				continue;
			}
			SimpleInventory inventory = createInventory();
			readItems(inventory, player.getList("Items", NbtElement.COMPOUND_TYPE));
			loot.put(player.getUuid("Player"), new PlayerLoot(player.getInt("Cycle"), inventory));
		}
	}

	/** Keeps each stack in its slot (SimpleInventory's own list format packs them together). */
	private static NbtList writeItems(SimpleInventory inventory) {
		NbtList items = new NbtList();
		for (int slot = 0; slot < inventory.size(); slot++) {
			ItemStack stack = inventory.getStack(slot);
			if (!stack.isEmpty()) {
				NbtCompound item = new NbtCompound();
				item.putByte("Slot", (byte) slot);
				stack.writeNbt(item);
				items.add(item);
			}
		}
		return items;
	}

	private static void readItems(SimpleInventory inventory, NbtList items) {
		for (int i = 0; i < items.size(); i++) {
			NbtCompound item = items.getCompound(i);
			int slot = item.getByte("Slot") & 255;
			if (slot < inventory.size()) {
				inventory.setStack(slot, ItemStack.fromNbt(item));
			}
		}
	}

	private record PlayerLoot(int cycle, SimpleInventory inventory) {
	}
}
