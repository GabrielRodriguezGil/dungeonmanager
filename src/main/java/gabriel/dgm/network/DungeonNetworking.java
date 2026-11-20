package gabriel.dgm.network;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.DungeonSelection;
import gabriel.dgm.model.SpawnDefinition;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class DungeonNetworking {
	public static final Identifier GUI_ACTION = new Identifier(DungeonManager.MOD_ID, "gui_action");
	public static final Identifier GUI_STATE = new Identifier(DungeonManager.MOD_ID, "gui_state");
	public static final Identifier OPEN_GUI = new Identifier(DungeonManager.MOD_ID, "open_gui");

	private DungeonNetworking() {
	}

	public static void sendOpenGui(ServerPlayerEntity player) {
		ServerPlayNetworking.send(player, OPEN_GUI, PacketByteBufs.empty());
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(GUI_ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String dungeonName = buf.readString(64);
			String value1 = buf.readString(256);
			String value2 = buf.readString(256);
			String value3 = buf.readString(256);
			double x = buf.readDouble();
			double y = buf.readDouble();
			double z = buf.readDouble();
			int interval = buf.readVarInt();
			int batchSize = buf.readVarInt();

			server.execute(() -> DungeonManager.getInstance().handleGuiAction(
				player, action, dungeonName, value1, value2, value3, x, y, z, interval, batchSize));
		});
	}

	public static void sendState(ServerPlayerEntity player, boolean success, String message) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBoolean(success);
		buf.writeString(message == null ? "" : message, 256);
		var dungeons = DungeonManager.getInstance().getDungeons();
		buf.writeVarInt(Math.min(dungeons.size(), 256));
		for (int index = 0; index < Math.min(dungeons.size(), 256); index++) {
			DungeonDefinition dungeon = dungeons.get(index);
			buf.writeString(dungeon.getName(), 64);
			buf.writeString(dungeon.getDimension(), 256);
			buf.writeVarInt(dungeon.getMinX());
			buf.writeVarInt(dungeon.getMinY());
			buf.writeVarInt(dungeon.getMinZ());
			buf.writeVarInt(dungeon.getMaxX());
			buf.writeVarInt(dungeon.getMaxY());
			buf.writeVarInt(dungeon.getMaxZ());
			buf.writeVarInt(Math.min(dungeon.getSpawns().size(), 256));
			for (int spawnIndex = 0; spawnIndex < Math.min(dungeon.getSpawns().size(), 256); spawnIndex++) {
				SpawnDefinition spawn = dungeon.getSpawns().get(spawnIndex);
				buf.writeString(spawn.getId(), 64);
				buf.writeString(spawn.getEntityId(), 256);
				buf.writeDouble(spawn.getX());
				buf.writeDouble(spawn.getY());
				buf.writeDouble(spawn.getZ());
				buf.writeVarInt(spawn.getIntervalTicks());
				buf.writeVarInt(spawn.getBatchSize());
				buf.writeBoolean(spawn.isEnabled());
			}
		}

		DungeonSelection selection = DungeonManager.getInstance().getSelection(player.getUuid());
		buf.writeBoolean(selection != null && selection.getFirst() != null);
		if (selection != null && selection.getFirst() != null) {
			writePos(buf, selection.getFirst());
		}
		buf.writeBoolean(selection != null && selection.getSecond() != null);
		if (selection != null && selection.getSecond() != null) {
			writePos(buf, selection.getSecond());
		}
		buf.writeString(selection == null ? "" : selection.getDimension().getValue().toString(), 256);

		ServerPlayNetworking.send(player, GUI_STATE, buf);
	}

	private static void writePos(PacketByteBuf buf, BlockPos pos) {
		buf.writeVarInt(pos.getX());
		buf.writeVarInt(pos.getY());
		buf.writeVarInt(pos.getZ());
	}
}
