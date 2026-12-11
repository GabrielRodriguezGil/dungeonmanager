package gabriel.dgm.items.gear.stats;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.AnvilCosts;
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
	private static volatile Map<String, GearUpgrade> upgrades = Map.of();

	private GearRegistry() {
	}

	@Nullable
	public static GearStats stats(Item item) {
		return stats.get(Registries.ITEM.getId(item));
	}

	public static List<GearSet> sets() {
		return sets;
	}

	/** Upgrade pack of a gear class (mana anvil), or null if the class has none. */
	@Nullable
	public static GearUpgrade upgrade(String gearClass) {
		return upgrades.get(gearClass);
	}

	/**
	 * Stats of a piece at an upgrade level: the base stats plus {@code level} packs of its class. The level is first
	 * clamped to the cap of its tier ({@link AnvilCosts#clampLevel}).
	 */
	public static Map<String, Double> statsAt(GearStats gear, int level) {
		int effective = AnvilCosts.clampLevel(gear.tier(), level);
		GearUpgrade upgrade = upgrades.get(gear.gearClass());
		return upgrade == null ? gear.stats() : upgrade.apply(gear.stats(), effective);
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
			Map<String, GearUpgrade> loadedUpgrades = new LinkedHashMap<>();
			for (Map.Entry<Identifier, Resource> entry : manager.findResources("gear_upgrades",
					id -> id.getPath().endsWith(".json")).entrySet()) {
				try (Reader reader = entry.getValue().getReader()) {
					GearUpgrade upgrade = parseUpgrade(JsonParser.parseReader(reader).getAsJsonObject());
					loadedUpgrades.put(upgrade.gearClass(), upgrade);
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Skipping gear upgrade file {}: {}", entry.getKey(), e.getMessage());
				}
			}
			stats = Map.copyOf(loadedStats);
			sets = List.copyOf(loadedSets);
			upgrades = Map.copyOf(loadedUpgrades);
			DungeonManager.LOGGER.info("Loaded {} dungeon gear pieces, {} gear sets and {} upgrade packs.",
				loadedStats.size(), loadedSets.size(), loadedUpgrades.size());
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
			Math.max(1, JsonHelper.getInt(json, "tier", 1)), parseStatMap(JsonHelper.getObject(json, "stats")),
			parseDurability(item, json));
	}

	/** {@code "durability"}: hits before the piece breaks; missing or 0 = it never wears out. */
	private static int parseDurability(Identifier item, JsonObject json) {
		int durability = JsonHelper.getInt(json, "durability", 0);
		if (durability < 0 || durability > GearStats.MAX_DURABILITY) {
			DungeonManager.LOGGER.warn("Dungeon gear {}: durability {} out of 0–{}; clamped", item, durability,
				GearStats.MAX_DURABILITY);
		}
		return durability;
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

	private static GearUpgrade parseUpgrade(JsonObject json) {
		List<String> scaled = new ArrayList<>();
		for (JsonElement element : JsonHelper.getArray(json, "stats", new JsonArray())) {
			String stat = element.getAsString();
			if (GearStats.attribute(stat) == null) {
				DungeonManager.LOGGER.warn("Gear upgrade: unknown stat {}", stat);
			} else {
				scaled.add(stat);
			}
		}
		double percent = JsonHelper.getDouble(json, "percent_per_level", 0.0D);
		if (!Double.isFinite(percent) || percent < 0.0D || percent > 1000.0D) {
			throw new IllegalArgumentException("percent_per_level must be 0–1000");
		}
		int heavyFrom = Math.max(1, JsonHelper.getInt(json, "heavy_levels_from", GearUpgrade.DEFAULT_HEAVY_FROM));
		double heavyWeight = JsonHelper.getDouble(json, "heavy_level_weight", 1.0D);
		if (!Double.isFinite(heavyWeight) || heavyWeight < 0.0D || heavyWeight > 100.0D) {
			throw new IllegalArgumentException("heavy_level_weight must be 0–100");
		}
		return new GearUpgrade(JsonHelper.getString(json, "class"), percent, scaled,
			parseStatMap(JsonHelper.getObject(json, "flat_per_level", new JsonObject())), heavyFrom, heavyWeight);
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
			buf.writeVarInt(gear.durability());
		}
		buf.writeVarInt(sets.size());
		for (GearSet set : sets) {
			buf.writeIdentifier(set.id());
			buf.writeVarInt(set.pieces().size());
			set.pieces().forEach(buf::writeIdentifier);
			writeStatMap(buf, set.bonus());
		}
		buf.writeVarInt(upgrades.size());
		for (GearUpgrade upgrade : upgrades.values()) {
			buf.writeString(upgrade.gearClass());
			buf.writeDouble(upgrade.percentPerLevel());
			buf.writeVarInt(upgrade.scaledStats().size());
			upgrade.scaledStats().forEach(buf::writeString);
			writeStatMap(buf, upgrade.flatPerLevel());
			buf.writeVarInt(upgrade.heavyLevelsFrom());
			buf.writeDouble(upgrade.heavyLevelWeight());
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
			Map<String, Double> pieceStats = readStatMap(buf);
			readStats.put(item, new GearStats(item, gearClass, tier, pieceStats, buf.readVarInt()));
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
		Map<String, GearUpgrade> readUpgrades = new LinkedHashMap<>();
		int upgradeCount = Math.min(buf.readVarInt(), 64);
		for (int i = 0; i < upgradeCount; i++) {
			String gearClass = buf.readString(32);
			double percent = buf.readDouble();
			int scaledCount = Math.min(buf.readVarInt(), MAX_STATS);
			List<String> scaled = new ArrayList<>();
			for (int s = 0; s < scaledCount; s++) {
				scaled.add(buf.readString(128));
			}
			Map<String, Double> flat = readStatMap(buf);
			int heavyFrom = Math.max(1, buf.readVarInt());
			double heavyWeight = buf.readDouble();
			readUpgrades.put(gearClass, new GearUpgrade(gearClass, percent, scaled, flat, heavyFrom, heavyWeight));
		}
		stats = Map.copyOf(readStats);
		sets = List.copyOf(readSets);
		upgrades = Map.copyOf(readUpgrades);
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
