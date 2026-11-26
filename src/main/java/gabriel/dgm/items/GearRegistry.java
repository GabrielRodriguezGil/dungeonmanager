package gabriel.dgm.items;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.item.Item;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;

/**
 * Stats of the dungeon gear and its sets, loaded from the datapacks ({@code dungeon_gear/} and
 * {@code dungeon_gear_sets/}) and reloaded with {@code /reload}. The server loads them and sends a copy to every
 * client ({@link #SYNC}) for the tooltips and the attribute screen; the server copy is the one that counts.
 * <p>
 * Both sides share this static copy: on the integrated server the client copy is the same data.
 */
public final class GearRegistry {
	public static final Identifier SYNC = new Identifier(DungeonManager.MOD_ID, "gear_sync");
	private static final int MAX_STATS = 32;

	private static volatile Map<Identifier, GearStats> stats = Map.of();
	private static volatile List<GearSet> sets = List.of();

	private GearRegistry() {
	}

	@Nullable
	public static GearStats stats(Item item) {
		return stats.get(Registries.ITEM.getId(item));
	}

	public static List<GearSet> sets() {
		return sets;
	}

	/** The set that holds this piece, if any. */
	public static Optional<GearSet> setOf(Item item) {
		Identifier id = Registries.ITEM.getId(item);
		return sets.stream().filter(set -> set.pieces().contains(id)).findFirst();
	}

	// ------------------------------------------------------------------------------------------------ loading
	public static final class Loader implements SimpleSynchronousResourceReloadListener {
		@Override
		public Identifier getFabricId() {
			return new Identifier(DungeonManager.MOD_ID, "dungeon_gear");
		}

		@Override
		public void reload(ResourceManager manager) {
			Map<Identifier, GearStats> loadedStats = new LinkedHashMap<>();
			for (Map.Entry<Identifier, Resource> entry : manager.findResources("dungeon_gear",
					id -> id.getPath().endsWith(".json")).entrySet()) {
				try (Reader reader = entry.getValue().getReader()) {
					GearStats gear = parseStats(JsonParser.parseReader(reader).getAsJsonObject());
					if (gear != null) {
						loadedStats.put(gear.item(), gear);
					}
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Skipping dungeon gear file {}: {}", entry.getKey(), e.getMessage());
				}
			}
			List<GearSet> loadedSets = new ArrayList<>();
			for (Map.Entry<Identifier, Resource> entry : manager.findResources("dungeon_gear_sets",
					id -> id.getPath().endsWith(".json")).entrySet()) {
				try (Reader reader = entry.getValue().getReader()) {
					GearSet set = parseSet(fileId(entry.getKey(), "dungeon_gear_sets/"),
						JsonParser.parseReader(reader).getAsJsonObject());
					if (set != null) {
						loadedSets.add(set);
					}
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Skipping dungeon gear set file {}: {}", entry.getKey(), e.getMessage());
				}
			}
			stats = Map.copyOf(loadedStats);
			sets = List.copyOf(loadedSets);
			DungeonManager.LOGGER.info("Loaded {} dungeon gear pieces and {} gear sets.", loadedStats.size(), loadedSets.size());
		}
	}

	private static Identifier fileId(Identifier resource, String folder) {
		String path = resource.getPath();
		return new Identifier(resource.getNamespace(), path.substring(folder.length(), path.length() - ".json".length()));
	}

	@Nullable
	private static GearStats parseStats(JsonObject json) {
		Identifier item = new Identifier(JsonHelper.getString(json, "item"));
		if (!Registries.ITEM.containsId(item)) {
			DungeonManager.LOGGER.warn("Dungeon gear: unknown item {}", item);
			return null;
		}
		return new GearStats(item, JsonHelper.getString(json, "class", "tank"),
			Math.max(1, JsonHelper.getInt(json, "tier", 1)), parseStatMap(JsonHelper.getObject(json, "stats")));
	}

	@Nullable
	private static GearSet parseSet(Identifier id, JsonObject json) {
		List<Identifier> pieces = new ArrayList<>();
		for (JsonElement element : JsonHelper.getArray(json, "pieces")) {
			Identifier piece = new Identifier(element.getAsString());
			if (!Registries.ITEM.containsId(piece)) {
				DungeonManager.LOGGER.warn("Dungeon gear set {}: unknown item {}", id, piece);
				return null;
			}
			pieces.add(piece);
		}
		if (pieces.isEmpty()) {
			return null;
		}
		return new GearSet(id, pieces, parseStatMap(JsonHelper.getObject(json, "bonus", new JsonObject())));
	}

	private static Map<String, Double> parseStatMap(JsonObject json) {
		Map<String, Double> map = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> stat : json.entrySet()) {
			if (GearStats.attribute(stat.getKey()) == null) {
				DungeonManager.LOGGER.warn("Dungeon gear: unknown stat {}", stat.getKey());
				continue;
			}
			double value = stat.getValue().getAsDouble();
			if (Double.isFinite(value)) {
				map.put(stat.getKey(), value);
			}
		}
		return map;
	}

	// ------------------------------------------------------------------------------------------------ sync
	public static void sendTo(ServerPlayerEntity player) {
		PacketByteBuf buf = PacketByteBufs.create();
		Collection<GearStats> all = stats.values();
		buf.writeVarInt(all.size());
		for (GearStats gear : all) {
			buf.writeIdentifier(gear.item());
			buf.writeString(gear.gearClass());
			buf.writeVarInt(gear.tier());
			writeStatMap(buf, gear.stats());
		}
		buf.writeVarInt(sets.size());
		for (GearSet set : sets) {
			buf.writeIdentifier(set.id());
			buf.writeVarInt(set.pieces().size());
			set.pieces().forEach(buf::writeIdentifier);
			writeStatMap(buf, set.bonus());
		}
		ServerPlayNetworking.send(player, SYNC, buf);
	}

	/** Client side: replaces the local copy with the one the server sent. */
	public static void readSync(PacketByteBuf buf) {
		Map<Identifier, GearStats> readStats = new LinkedHashMap<>();
		int count = Math.min(buf.readVarInt(), 4096);
		for (int i = 0; i < count; i++) {
			Identifier item = buf.readIdentifier();
			String gearClass = buf.readString(32);
			int tier = buf.readVarInt();
			readStats.put(item, new GearStats(item, gearClass, tier, readStatMap(buf)));
		}
		List<GearSet> readSets = new ArrayList<>();
		int setCount = Math.min(buf.readVarInt(), 1024);
		for (int i = 0; i < setCount; i++) {
			Identifier id = buf.readIdentifier();
			int pieceCount = Math.min(buf.readVarInt(), 16);
			List<Identifier> pieces = new ArrayList<>();
			for (int p = 0; p < pieceCount; p++) {
				pieces.add(buf.readIdentifier());
			}
			readSets.add(new GearSet(id, pieces, readStatMap(buf)));
		}
		stats = Map.copyOf(readStats);
		sets = List.copyOf(readSets);
	}

	private static void writeStatMap(PacketByteBuf buf, Map<String, Double> map) {
		buf.writeVarInt(map.size());
		map.forEach((key, value) -> {
			buf.writeString(key);
			buf.writeDouble(value);
		});
	}

	private static Map<String, Double> readStatMap(PacketByteBuf buf) {
		Map<String, Double> map = new LinkedHashMap<>();
		int count = Math.min(buf.readVarInt(), MAX_STATS);
		for (int i = 0; i < count; i++) {
			map.put(buf.readString(128), buf.readDouble());
		}
		return map;
	}
}
