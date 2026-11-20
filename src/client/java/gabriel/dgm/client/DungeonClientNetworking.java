package gabriel.dgm.client;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.SpawnDefinition;
import gabriel.dgm.model.SpawnStats;
import gabriel.dgm.network.DungeonNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;

public final class DungeonClientNetworking {
	private DungeonClientNetworking() {
	}

	public static void registerReceivers() {
		ClientPlayNetworking.registerGlobalReceiver(DungeonNetworking.OPEN_GUI, (client, handler, buf, responseSender) ->
			client.execute(() -> {
				if (client.player != null) {
					client.setScreen(new DungeonManagementScreen());
				}
			}));
		ClientPlayNetworking.registerGlobalReceiver(DungeonNetworking.GUI_STATE, (client, handler, buf, responseSender) -> {
			boolean success = buf.readBoolean();
			String message = buf.readString(256);
			int dungeonCount = Math.min(buf.readVarInt(), 256);
			List<DungeonDefinition> dungeons = new ArrayList<>(dungeonCount);
			for (int i = 0; i < dungeonCount; i++) {
				DungeonDefinition dungeon = new DungeonDefinition();
				dungeon.setName(buf.readString(64));
				dungeon.setDimension(buf.readString(256));
				dungeon.setMinX(buf.readVarInt());
				dungeon.setMinY(buf.readVarInt());
				dungeon.setMinZ(buf.readVarInt());
				dungeon.setMaxX(buf.readVarInt());
				dungeon.setMaxY(buf.readVarInt());
				dungeon.setMaxZ(buf.readVarInt());
				int spawnCount = Math.min(buf.readVarInt(), 256);
				for (int j = 0; j < spawnCount; j++) {
					SpawnDefinition spawn = new SpawnDefinition();
					spawn.setId(buf.readString(64));
					spawn.setEntityId(buf.readString(256));
					spawn.setX(buf.readDouble());
					spawn.setY(buf.readDouble());
					spawn.setZ(buf.readDouble());
					spawn.setIntervalTicks(buf.readVarInt());
					spawn.setBatchSize(buf.readVarInt());
					spawn.setEnabled(buf.readBoolean());
					spawn.setStats(DungeonNetworking.readStats(buf));
					dungeon.addSpawn(spawn);
				}
				dungeons.add(dungeon);
			}

			BlockPos first = buf.readBoolean() ? readPos(buf) : null;
			BlockPos second = buf.readBoolean() ? readPos(buf) : null;
			String dimension = buf.readString(256);
			client.execute(() -> DungeonManagementScreen.updateServerState(dungeons, first, second, dimension, success, message));
		});
	}

	public static void sendAction(String action, String dungeonName, String value1, String value2,
			double x, double y, double z, int interval, int batchSize) {
		sendAction(action, dungeonName, value1, value2, "", x, y, z, interval, batchSize, new SpawnStats());
	}

	public static void sendAction(String action, String dungeonName, String value1, String value2, String value3,
			double x, double y, double z, int interval, int batchSize, SpawnStats stats) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(dungeonName == null ? "" : dungeonName, 64);
		buf.writeString(value1 == null ? "" : value1, 256);
		buf.writeString(value2 == null ? "" : value2, 256);
		buf.writeString(value3 == null ? "" : value3, 256);
		buf.writeDouble(x);
		buf.writeDouble(y);
		buf.writeDouble(z);
		buf.writeVarInt(interval);
		buf.writeVarInt(batchSize);
		DungeonNetworking.writeStats(buf, stats == null ? new SpawnStats() : stats);
		ClientPlayNetworking.send(DungeonNetworking.GUI_ACTION, buf);
	}

	private static BlockPos readPos(PacketByteBuf buf) {
		return new BlockPos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
	}
}
