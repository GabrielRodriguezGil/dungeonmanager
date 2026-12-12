package gabriel.dgm.client;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.FloorScaling;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.PatrolPoint;
import gabriel.dgm.model.PatrolRoute;
import gabriel.dgm.model.SpawnDefinition;
import gabriel.dgm.model.SpawnStats;
import gabriel.dgm.network.DungeonNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class DungeonClientNetworking {
	private DungeonClientNetworking() {
	}

	public static void registerReceivers() {
		ClientPlayNetworking.registerGlobalReceiver(DungeonNetworking.OPEN_GUI, (client, handler, buf, responseSender) -> {
			int screen = buf.readableBytes() > 0 ? buf.readByte() : DungeonNetworking.SCREEN_MENU;
			client.execute(() -> {
				if (client.player != null) {
					client.setScreen(switch (screen) {
						case DungeonNetworking.SCREEN_DUNGEON -> new DungeonManagementScreen();
						case DungeonNetworking.SCREEN_NPCS -> new gabriel.dgm.client.village.NpcManagementScreen();
						default -> new DungeonHubScreen();
					});
				}
			});
		});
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
				dungeon.setFloor(buf.readVarInt());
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
					spawn.setCamp(buf.readString(64));
					spawn.setRoute(buf.readString(64));
					dungeon.addSpawn(spawn);
				}
				int mineCount = Math.min(buf.readVarInt(), 64);
				for (int j = 0; j < mineCount; j++) {
					MineDefinition mine = new MineDefinition();
					mine.setId(buf.readString(64));
					mine.setBounds(readPos(buf), readPos(buf));
					mine.setIntervalTicks(buf.readVarInt());
					mine.setEnabled(buf.readBoolean());
					mine.setFiller(buf.readString(256));
					String extra = buf.readString(DungeonNetworking.EXTRA_BLOCKS_PACKET_LIMIT);
					mine.setExtraBlocks(extra.isEmpty() ? List.of() : List.of(extra.split(",\\s*")));
					int oreCount = buf.readVarInt();
					mine.setSummary(oreCount, buf.readVarInt());
					dungeon.addMine(mine);
				}
				long receivedAt = System.currentTimeMillis();
				int campCount = Math.min(buf.readVarInt(), 64);
				for (int j = 0; j < campCount; j++) {
					CampDefinition camp = new CampDefinition();
					camp.setId(buf.readString(64));
					camp.setBounds(readPos(buf), readPos(buf));
					camp.setCooldownTicks(buf.readVarInt());
					camp.setEnabled(buf.readBoolean());
					CampDefinition.Status status = CampDefinition.Status.byOrdinal(buf.readVarInt());
					int alive = buf.readVarInt();
					camp.setSummary(status, alive, buf.readVarLong(), receivedAt);
					camp.setLootTable(buf.readString(256));
					camp.setType(CampDefinition.Type.byOrdinal(buf.readVarInt()));
					dungeon.addCamp(camp);
				}
				int routeCount = Math.min(buf.readVarInt(), PatrolRoute.MAX_ROUTES_PER_DUNGEON);
				for (int j = 0; j < routeCount; j++) {
					PatrolRoute route = new PatrolRoute();
					route.setId(buf.readString(64));
					route.setMode(PatrolRoute.Mode.byOrdinal(buf.readVarInt()));
					route.setPoints(DungeonNetworking.readPoints(buf));
					dungeon.addRoute(route);
				}
				int portalCount = Math.min(buf.readVarInt(), gabriel.dgm.portals.PortalManager.MAX_PORTALS_PER_DUNGEON);
				for (int j = 0; j < portalCount; j++) {
					gabriel.dgm.model.PortalDefinition portal = new gabriel.dgm.model.PortalDefinition();
					portal.setId(buf.readString(64));
					portal.setBounds(readPos(buf), readPos(buf));
					String destination = buf.readString(256);
					double x = buf.readDouble();
					double y = buf.readDouble();
					double z = buf.readDouble();
					portal.setDestination(destination, x, y, z, buf.readFloat());
					String items = buf.readString(DungeonNetworking.EXTRA_BLOCKS_PACKET_LIMIT);
					portal.setRequiredItems(items.isBlank() ? List.of() : List.of(items.split(",\\s*")));
					portal.setOpenSeconds(buf.readVarInt());
					portal.setOpen(buf.readBoolean());
					int filled = buf.readVarInt();
					portal.setClientInfo(filled, buf.readVarLong());
					dungeon.getPortals().add(portal);
				}
				dungeons.add(dungeon);
			}

			BlockPos first = buf.readBoolean() ? readPos(buf) : null;
			BlockPos second = buf.readBoolean() ? readPos(buf) : null;
			String dimension = buf.readString(256);
			FloorScaling scaling = new FloorScaling(buf.readDouble(), buf.readDouble(), buf.readDouble());
			int lootCount = Math.min(buf.readVarInt(), DungeonNetworking.MAX_LOOT_TABLES);
			List<Identifier> lootTables = new ArrayList<>(lootCount);
			for (int i = 0; i < lootCount; i++) {
				lootTables.add(buf.readIdentifier());
			}
			client.execute(() -> {
				DungeonManagementScreen.updateLootTables(lootTables);
				DungeonManagementScreen.updateServerState(dungeons, first, second, dimension, scaling, success, message);
			});
		});
	}

	public static void sendAction(String action, String dungeonName, String value1, String value2,
			double x, double y, double z, int interval, int batchSize) {
		sendAction(action, dungeonName, value1, value2, "", "", "", x, y, z, interval, batchSize, new SpawnStats());
	}

	public static void sendAction(String action, String dungeonName, String value1, String value2, String value3,
			String camp, String route, double x, double y, double z, int interval, int batchSize, SpawnStats stats) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(dungeonName == null ? "" : dungeonName, 64);
		buf.writeString(value1 == null ? "" : value1, 256);
		buf.writeString(value2 == null ? "" : value2, 256);
		buf.writeString(value3 == null ? "" : value3, 256);
		buf.writeString(camp == null ? "" : camp, 64);
		buf.writeString(route == null ? "" : route, 64);
		buf.writeDouble(x);
		buf.writeDouble(y);
		buf.writeDouble(z);
		buf.writeVarInt(interval);
		buf.writeVarInt(batchSize);
		DungeonNetworking.writeStats(buf, stats == null ? new SpawnStats() : stats);
		ClientPlayNetworking.send(DungeonNetworking.GUI_ACTION, buf);
	}

	public static void sendMineAction(String action, String dungeonName, String mineId, String previousMineId,
			String filler, String extraBlocks, BlockPos first, BlockPos second, int interval) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(dungeonName == null ? "" : dungeonName, 64);
		buf.writeString(mineId == null ? "" : mineId, 64);
		buf.writeString(previousMineId == null ? "" : previousMineId, 64);
		buf.writeString(filler == null ? "" : filler, 256);
		buf.writeString(extraBlocks == null ? "" : extraBlocks, DungeonNetworking.EXTRA_BLOCKS_PACKET_LIMIT);
		DungeonNetworking.writePos(buf, first == null ? BlockPos.ORIGIN : first);
		DungeonNetworking.writePos(buf, second == null ? BlockPos.ORIGIN : second);
		buf.writeVarInt(interval);
		ClientPlayNetworking.send(DungeonNetworking.MINE_ACTION, buf);
	}

	public static void sendCampAction(String action, String dungeonName, String campId, String previousCampId,
			BlockPos first, BlockPos second, int cooldown, String lootTable, CampDefinition.Type type) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(dungeonName == null ? "" : dungeonName, 64);
		buf.writeString(campId == null ? "" : campId, 64);
		buf.writeString(previousCampId == null ? "" : previousCampId, 64);
		DungeonNetworking.writePos(buf, first == null ? BlockPos.ORIGIN : first);
		DungeonNetworking.writePos(buf, second == null ? BlockPos.ORIGIN : second);
		buf.writeVarInt(cooldown);
		buf.writeString(lootTable == null ? "" : lootTable, 256);
		buf.writeVarInt((type == null ? CampDefinition.Type.CAMP : type).ordinal());
		ClientPlayNetworking.send(DungeonNetworking.CAMP_ACTION, buf);
	}

	public static void sendRouteAction(String action, String dungeonName, String routeId, String previousRouteId,
			PatrolRoute.Mode mode, List<PatrolPoint> points) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(dungeonName == null ? "" : dungeonName, 64);
		buf.writeString(routeId == null ? "" : routeId, 64);
		buf.writeString(previousRouteId == null ? "" : previousRouteId, 64);
		buf.writeVarInt((mode == null ? PatrolRoute.Mode.PING_PONG : mode).ordinal());
		DungeonNetworking.writePoints(buf, points == null ? List.of() : points);
		ClientPlayNetworking.send(DungeonNetworking.ROUTE_ACTION, buf);
	}

	public static void sendPortalAction(String action, String dungeonName, String portalId, String previousId,
			BlockPos first, BlockPos second, String dimension, double x, double y, double z, float yaw, String items,
			int openSeconds) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(dungeonName == null ? "" : dungeonName, 64);
		buf.writeString(portalId == null ? "" : portalId, 64);
		buf.writeString(previousId == null ? "" : previousId, 64);
		DungeonNetworking.writePos(buf, first == null ? BlockPos.ORIGIN : first);
		DungeonNetworking.writePos(buf, second == null ? BlockPos.ORIGIN : second);
		buf.writeString(dimension == null ? "" : dimension, 256);
		buf.writeDouble(x);
		buf.writeDouble(y);
		buf.writeDouble(z);
		buf.writeFloat(yaw);
		buf.writeString(items == null ? "" : items, DungeonNetworking.EXTRA_BLOCKS_PACKET_LIMIT);
		buf.writeVarInt(openSeconds);
		ClientPlayNetworking.send(DungeonNetworking.PORTAL_ACTION, buf);
	}

	private static BlockPos readPos(PacketByteBuf buf) {
		return DungeonNetworking.readPos(buf);
	}
}
