package gabriel.dgm.network;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.camps.CampManager;
import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.DungeonSelection;
import gabriel.dgm.model.FloorScaling;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.PatrolPoint;
import gabriel.dgm.model.PatrolRoute;
import gabriel.dgm.model.SpawnDefinition;
import gabriel.dgm.model.SpawnStats;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.loot.LootDataType;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class DungeonNetworking {
	public static final Identifier GUI_ACTION = new Identifier(DungeonManager.MOD_ID, "gui_action");
	public static final Identifier GUI_STATE = new Identifier(DungeonManager.MOD_ID, "gui_state");
	public static final Identifier OPEN_GUI = new Identifier(DungeonManager.MOD_ID, "open_gui");
	public static final Identifier MINE_ACTION = new Identifier(DungeonManager.MOD_ID, "mine_action");
	public static final Identifier CAMP_ACTION = new Identifier(DungeonManager.MOD_ID, "camp_action");
	public static final Identifier ROUTE_ACTION = new Identifier(DungeonManager.MOD_ID, "route_action");
	public static final Identifier PORTAL_ACTION = new Identifier(DungeonManager.MOD_ID, "portal_action");
	public static final int EXTRA_BLOCKS_PACKET_LIMIT = 1024;
	/** Wire limit for custom names; the server validates the real limit ({@link SpawnStats#MAX_NAME_LENGTH}). */
	private static final int NAME_PACKET_LIMIT = 64;

	private DungeonNetworking() {
	}

	/** Screens that {@link #OPEN_GUI} can open: the /dungeon menu, the dungeon GUI and the village/NPC GUI. */
	public static final int SCREEN_MENU = 0;
	public static final int SCREEN_DUNGEON = 1;
	public static final int SCREEN_NPCS = 2;

	public static void sendOpenGui(ServerPlayerEntity player, int screen) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeByte(screen);
		ServerPlayNetworking.send(player, OPEN_GUI, buf);
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(GUI_ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String dungeonName = buf.readString(64);
			String value1 = buf.readString(256);
			String value2 = buf.readString(256);
			String value3 = buf.readString(256);
			String camp = buf.readString(64);
			String route = buf.readString(64);
			double x = buf.readDouble();
			double y = buf.readDouble();
			double z = buf.readDouble();
			int interval = buf.readVarInt();
			int batchSize = buf.readVarInt();
			SpawnStats stats = readStats(buf);

			server.execute(() -> DungeonManager.getInstance().handleGuiAction(
				player, action, dungeonName, value1, value2, value3, camp, route, x, y, z, interval, batchSize, stats));
		});
		ServerPlayNetworking.registerGlobalReceiver(MINE_ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String dungeonName = buf.readString(64);
			String mineId = buf.readString(64);
			String previousMineId = buf.readString(64);
			String filler = buf.readString(256);
			String extraBlocks = buf.readString(EXTRA_BLOCKS_PACKET_LIMIT);
			BlockPos first = readPos(buf);
			BlockPos second = readPos(buf);
			int interval = buf.readVarInt();

			server.execute(() -> DungeonManager.getInstance().handleMineAction(
				player, action, dungeonName, mineId, previousMineId, filler, extraBlocks, first, second, interval));
		});
		ServerPlayNetworking.registerGlobalReceiver(CAMP_ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String dungeonName = buf.readString(64);
			String campId = buf.readString(64);
			String previousCampId = buf.readString(64);
			BlockPos first = readPos(buf);
			BlockPos second = readPos(buf);
			int cooldown = buf.readVarInt();
			String lootTable = buf.readString(256);
			CampDefinition.Type type = CampDefinition.Type.byOrdinal(buf.readVarInt());

			server.execute(() -> DungeonManager.getInstance().handleCampAction(
				player, action, dungeonName, campId, previousCampId, first, second, cooldown, lootTable, type));
		});
		ServerPlayNetworking.registerGlobalReceiver(ROUTE_ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String dungeonName = buf.readString(64);
			String routeId = buf.readString(64);
			String previousRouteId = buf.readString(64);
			PatrolRoute.Mode mode = PatrolRoute.Mode.byOrdinal(buf.readVarInt());
			List<PatrolPoint> points = readPoints(buf);

			server.execute(() -> DungeonManager.getInstance().handleRouteAction(
				player, action, dungeonName, routeId, previousRouteId, mode, points));
		});
		registerPortalReceiver();
	}

	/** Portal actions from the GUI (phase 41). */
	private static void registerPortalReceiver() {
		ServerPlayNetworking.registerGlobalReceiver(PORTAL_ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String dungeonName = buf.readString(64);
			String portalId = buf.readString(64);
			String previousId = buf.readString(64);
			BlockPos first = readPos(buf);
			BlockPos second = readPos(buf);
			String dimension = buf.readString(256);
			double x = buf.readDouble();
			double y = buf.readDouble();
			double z = buf.readDouble();
			float yaw = buf.readFloat();
			String items = buf.readString(EXTRA_BLOCKS_PACKET_LIMIT);
			int openSeconds = buf.readVarInt();

			server.execute(() -> gabriel.dgm.portals.PortalManager.handleAction(player, action, dungeonName, portalId,
				previousId, first, second, dimension, x, y, z, yaw, items, openSeconds));
		});
	}

	/** Point count, then x, y, z (doubles) and the pause (ticks) of each point. */
	public static void writePoints(PacketByteBuf buf, List<PatrolPoint> points) {
		int count = Math.min(points.size(), PatrolRoute.MAX_POINTS);
		buf.writeVarInt(count);
		for (int i = 0; i < count; i++) {
			PatrolPoint point = points.get(i);
			buf.writeDouble(point.getX());
			buf.writeDouble(point.getY());
			buf.writeDouble(point.getZ());
			buf.writeVarInt(point.getPauseTicks());
		}
	}

	/** Reads at most {@link PatrolRoute#MAX_POINTS} points; a longer list is rejected (the rest would be misread). */
	public static List<PatrolPoint> readPoints(PacketByteBuf buf) {
		int count = buf.readVarInt();
		if (count < 0 || count > PatrolRoute.MAX_POINTS) {
			throw new IllegalArgumentException("Too many patrol points: " + count);
		}
		List<PatrolPoint> points = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			double x = buf.readDouble();
			double y = buf.readDouble();
			double z = buf.readDouble();
			points.add(new PatrolPoint(x, y, z, buf.readVarInt()));
		}
		return points;
	}

	/** Bit mask of present fields, one double per present numeric stat, then the name if present. */
	public static void writeStats(PacketByteBuf buf, SpawnStats stats) {
		SpawnStats.Stat[] values = SpawnStats.Stat.values();
		int mask = 0;
		for (int i = 0; i < values.length; i++) {
			if (stats.get(values[i]) != null) {
				mask |= 1 << i;
			}
		}
		String name = stats.getCustomName();
		if (name != null) {
			mask |= 1 << values.length;
		}
		buf.writeVarInt(mask);
		for (int i = 0; i < values.length; i++) {
			if ((mask & (1 << i)) != 0) {
				buf.writeDouble(stats.get(values[i]));
			}
		}
		if (name != null) {
			buf.writeString(name, NAME_PACKET_LIMIT);
		}
	}

	public static SpawnStats readStats(PacketByteBuf buf) {
		SpawnStats.Stat[] values = SpawnStats.Stat.values();
		SpawnStats stats = new SpawnStats();
		int mask = buf.readVarInt();
		for (int i = 0; i < values.length; i++) {
			if ((mask & (1 << i)) != 0) {
				stats.set(values[i], buf.readDouble());
			}
		}
		if ((mask & (1 << values.length)) != 0) {
			stats.setCustomName(buf.readString(NAME_PACKET_LIMIT));
		}
		return stats;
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
			buf.writeVarInt(dungeon.getFloor());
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
				writeStats(buf, spawn.getStats());
				buf.writeString(spawn.getCamp(), 64);
				buf.writeString(spawn.getRoute(), 64);
			}
			int mineCount = Math.min(dungeon.getMines().size(), 64);
			buf.writeVarInt(mineCount);
			for (int mineIndex = 0; mineIndex < mineCount; mineIndex++) {
				MineDefinition mine = dungeon.getMines().get(mineIndex);
				buf.writeString(mine.getId(), 64);
				writePos(buf, mine.getMin());
				writePos(buf, mine.getMax());
				buf.writeVarInt(mine.getIntervalTicks());
				buf.writeBoolean(mine.isEnabled());
				buf.writeString(mine.getFiller(), 256);
				buf.writeString(String.join(", ", mine.getExtraBlocks()), EXTRA_BLOCKS_PACKET_LIMIT);
				buf.writeVarInt(mine.getOreCount());
				buf.writeVarInt(mine.getDepletedCount());
			}
			long now = System.currentTimeMillis();
			int campCount = Math.min(dungeon.getCamps().size(), 64);
			buf.writeVarInt(campCount);
			for (int campIndex = 0; campIndex < campCount; campIndex++) {
				CampDefinition camp = dungeon.getCamps().get(campIndex);
				buf.writeString(camp.getId(), 64);
				writePos(buf, camp.getMin());
				writePos(buf, camp.getMax());
				buf.writeVarInt(camp.getCooldownTicks());
				buf.writeBoolean(camp.isEnabled());
				buf.writeVarInt(camp.computeStatus(now).ordinal());
				buf.writeVarInt(CampManager.countAlive(dungeon.getCampSpawns(camp.getId())));
				buf.writeVarLong(Math.max(0L, camp.getResetAt() - now));
				buf.writeString(camp.getLootTable(), 256);
				buf.writeVarInt(camp.getType().ordinal());
			}
			int routeCount = Math.min(dungeon.getRoutes().size(), PatrolRoute.MAX_ROUTES_PER_DUNGEON);
			buf.writeVarInt(routeCount);
			for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
				PatrolRoute route = dungeon.getRoutes().get(routeIndex);
				buf.writeString(route.getId(), 64);
				buf.writeVarInt(route.getMode().ordinal());
				writePoints(buf, route.getPoints());
			}
			int portalCount = Math.min(dungeon.getPortals().size(), gabriel.dgm.portals.PortalManager.MAX_PORTALS_PER_DUNGEON);
			buf.writeVarInt(portalCount);
			for (int portalIndex = 0; portalIndex < portalCount; portalIndex++) {
				gabriel.dgm.model.PortalDefinition portal = dungeon.getPortals().get(portalIndex);
				buf.writeString(portal.getId(), 64);
				writePos(buf, portal.getMin());
				writePos(buf, portal.getMax());
				buf.writeString(portal.getDestinationDimension(), 256);
				buf.writeDouble(portal.getDestinationX());
				buf.writeDouble(portal.getDestinationY());
				buf.writeDouble(portal.getDestinationZ());
				buf.writeFloat(portal.getDestinationYaw());
				buf.writeString(String.join(", ", portal.getRequiredItems()), EXTRA_BLOCKS_PACKET_LIMIT);
				buf.writeVarInt(portal.getOpenSeconds());
				buf.writeBoolean(portal.isOpen());
				buf.writeVarInt(portal.getSlots().size());
				buf.writeVarLong(gabriel.dgm.portals.PortalManager.remainingSeconds(player.getServer(), dungeon, portal));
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

		FloorScaling scaling = DungeonManager.getInstance().getFloorScaling();
		buf.writeDouble(scaling.getHealthPercent());
		buf.writeDouble(scaling.getDamagePercent());
		buf.writeDouble(scaling.getRegenPercent());

		writeChestLootTables(buf, player);

		ServerPlayNetworking.send(player, GUI_STATE, buf);
	}

	/** Most loot tables sent for the camp form's autocomplete. */
	public static final int MAX_LOOT_TABLES = 256;

	/**
	 * Chest loot tables of the mod ({@code dungeonmanager:chests/...}) known to the server, sorted, for the
	 * autocomplete of the camp form's Loot field. The client of a dedicated server has no loot data of its own.
	 */
	private static void writeChestLootTables(PacketByteBuf buf, ServerPlayerEntity player) {
		List<Identifier> ids = new ArrayList<>();
		for (Identifier id : player.getServer().getLootManager().getIds(LootDataType.LOOT_TABLES)) {
			if (DungeonManager.MOD_ID.equals(id.getNamespace()) && id.getPath().startsWith("chests/")) {
				ids.add(id);
			}
		}
		ids.sort(Identifier::compareTo);
		int count = Math.min(ids.size(), MAX_LOOT_TABLES);
		buf.writeVarInt(count);
		for (int i = 0; i < count; i++) {
			buf.writeIdentifier(ids.get(i));
		}
	}

	public static BlockPos readPos(PacketByteBuf buf) {
		return new BlockPos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
	}

	public static void writePos(PacketByteBuf buf, BlockPos pos) {
		buf.writeVarInt(pos.getX());
		buf.writeVarInt(pos.getY());
		buf.writeVarInt(pos.getZ());
	}
}
