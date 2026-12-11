package gabriel.dgm.blocks;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.DungeonGear;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearStats;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;
import net.minecraft.util.math.MathHelper;

/**
 * Upgrade costs of the mana anvil (fase 25b), from the datapacks, reloaded with {@code /reload}:
 * <ul>
 * <li>{@code data/<ns>/mana_anvil/*.json}: one file per tier with its level cap, the duration of the upgrade, a cost
 * multiplier per slot, the list of levels (materials and coin value of each one) and, optionally, the price of a
 * full repair ({@code "repair"}, fase 25d; without it the tier cannot be repaired).</li>
 * <li>{@code data/<ns>/mana_anvil_currency/*.json}: the coins the anvil takes and their value
 * ({@code [{"item": "lightmanscurrency:coin_copper", "value": 1}, ...]}). Unknown coin items (the mod is missing) are
 * ignored; with no known coin the coin part of every cost is skipped.</li>
 * </ul>
 * The server loads them and sends a copy to every client ({@link #SYNC}) for the tooltips and the anvil screen; the
 * server copy is the one that counts.
 */
public final class AnvilCosts {
	public static final Identifier SYNC = new Identifier(DungeonManager.MOD_ID, "anvil_sync");
	public static final int MAX_LEVEL = 100;
	public static final int DEFAULT_DURATION = 40;
	public static final int MAX_INGREDIENTS = 10;
	/** The level the tier progression check compares (fase 33): the levels after it (PRI…PEN) are the long-term extra. */
	public static final int DESIGN_LEVEL = 10;

	/** One coin the anvil accepts and its value (in the smallest coin). */
	public record Coin(Identifier item, long value) {
	}

	/**
	 * What one attempt at reaching a level costs (before the slot multiplier) and its odds (fase 33):
	 * {@code chance} % of success (100 by default: it never fails), {@code failBonus} points added per failed attempt of
	 * the piece at this level, {@code durabilityLoss} % of the maximum durability lost on a failure, {@code downgrade}:
	 * whether a failure also takes one level away, and {@code pity}: the attempt at which success is sure (after
	 * {@code pity - 1} failures at this level; 0 = no hard pity).
	 */
	public record Level(long coins, List<ForgeRecipe.Ingredient> ingredients, double chance, double failBonus,
			double durabilityLoss, boolean downgrade, int pity) {
		public Level {
			ingredients = List.copyOf(ingredients);
		}

		public Level(long coins, List<ForgeRecipe.Ingredient> ingredients) {
			this(coins, ingredients, 100.0D, 0.0D, 0.0D, false, 0);
		}
	}

	/** The final price of one upgrade: materials (merged per item) and coin value. */
	public record Cost(Map<Identifier, Integer> ingredients, long coins) {
		public Cost {
			ingredients = Map.copyOf(new LinkedHashMap<>(ingredients));
		}

		public int required(Identifier item) {
			return ingredients.getOrDefault(item, 0);
		}
	}

	/**
	 * Price of a full repair (from 0 to the whole durability) of a +0 piece, before the slot multiplier:
	 * <pre>"repair": {"coins": 200, "level_percent": 8, "ingredients": [{"item": "...", "count": 20}, ...]}</pre>
	 * A repair pays the worn fraction of it, and each upgrade level adds {@code levelPercent} %.
	 */
	public record Repair(long coins, double levelPercent, List<ForgeRecipe.Ingredient> ingredients) {
		public Repair {
			ingredients = List.copyOf(ingredients);
		}
	}

	/** Costs of one tier; level {@code n} (1-based) is {@code levels.get(n - 1)}. {@code repair} may be null. */
	public record Tier(int tier, int maxLevel, int duration, Map<EquipmentSlot, Double> slotMultiplier, List<Level> levels,
			@Nullable Repair repair) {
		public Tier {
			slotMultiplier = Map.copyOf(slotMultiplier);
			levels = List.copyOf(levels);
		}
	}

	private static volatile Map<Integer, Tier> tiers = Map.of();
	private static volatile List<Coin> coins = List.of();

	private AnvilCosts() {
	}

	@Nullable
	public static Tier tier(int tier) {
		return tiers.get(tier);
	}

	/** Level cap of a tier, or {@link #MAX_LEVEL} when the tier has no cost file (nothing to cap against). */
	public static int maxLevel(int tier) {
		Tier data = tiers.get(tier);
		return data == null ? MAX_LEVEL : data.maxLevel();
	}

	/** The level a piece of this tier counts as: never below 0 nor above the cap of its tier. */
	public static int clampLevel(int tier, int level) {
		return MathHelper.clamp(level, 0, maxLevel(tier));
	}

	/** Coins the anvil takes, highest value first (only those whose item exists). */
	public static List<Coin> coins() {
		return coins;
	}

	/** Value of one of these coins, or 0 if it is not a currency coin. */
	public static long coinValue(Item item) {
		Identifier id = Registries.ITEM.getId(item);
		for (Coin coin : coins) {
			if (coin.item().equals(id)) {
				return coin.value();
			}
		}
		return 0L;
	}

	/**
	 * Price of raising a piece to {@code targetLevel}, or empty if its tier has no costs or the level is past the
	 * cap. The counts are multiplied by the slot's multiplier and rounded up; the coin part is 0 without known coins.
	 */
	public static Optional<Cost> cost(GearStats gear, EquipmentSlot slot, int targetLevel) {
		Tier data = tiers.get(gear.tier());
		if (data == null || targetLevel < 1 || targetLevel > data.maxLevel() || targetLevel > data.levels().size()) {
			return Optional.empty();
		}
		Level level = data.levels().get(targetLevel - 1);
		double multiplier = data.slotMultiplier().getOrDefault(slot, 1.0D);
		Map<Identifier, Integer> ingredients = new LinkedHashMap<>();
		for (ForgeRecipe.Ingredient ingredient : level.ingredients()) {
			int count = (int) Math.min(ForgeRecipe.MAX_COUNT, Math.ceil(ingredient.count() * multiplier - 1.0E-9D));
			if (count > 0) {
				ingredients.merge(ingredient.item(), count, Integer::sum);
			}
		}
		long coinCost = coins.isEmpty() ? 0L : (long) Math.ceil(level.coins() * multiplier - 1.0E-9D);
		return Optional.of(new Cost(ingredients, Math.max(0L, coinCost)));
	}

	/**
	 * Price of repairing a piece that has lost {@code wornFraction} (0..1) of its durability, at upgrade level
	 * {@code level}: the full repair price × worn fraction × slot multiplier × (1 + level_percent / 100 × level),
	 * rounded up (at least 1 of each material while something is worn). Empty if nothing is worn or the tier has no
	 * repair price.
	 */
	public static Optional<Cost> repairCost(GearStats gear, EquipmentSlot slot, int level, double wornFraction) {
		Tier data = tiers.get(gear.tier());
		if (data == null || data.repair() == null || !(wornFraction > 0.0D)) {
			return Optional.empty();
		}
		Repair repair = data.repair();
		double factor = Math.min(1.0D, wornFraction) * data.slotMultiplier().getOrDefault(slot, 1.0D)
			* (1.0D + repair.levelPercent() / 100.0D * Math.max(0, level));
		Map<Identifier, Integer> ingredients = new LinkedHashMap<>();
		for (ForgeRecipe.Ingredient ingredient : repair.ingredients()) {
			int count = (int) Math.min(ForgeRecipe.MAX_COUNT, Math.max(1.0D, Math.ceil(ingredient.count() * factor - 1.0E-9D)));
			ingredients.merge(ingredient.item(), count, Integer::sum);
		}
		long coinCost = coins.isEmpty() || repair.coins() <= 0L ? 0L
			: (long) Math.max(1.0D, Math.ceil(repair.coins() * factor - 1.0E-9D));
		return Optional.of(new Cost(ingredients, coinCost));
	}

	/** Odds of reaching {@code targetLevel}, or null if its tier has no costs or the level is past the cap. */
	@Nullable
	public static Level level(int tier, int targetLevel) {
		Tier data = tiers.get(tier);
		if (data == null || targetLevel < 1 || targetLevel > data.maxLevel() || targetLevel > data.levels().size()) {
			return null;
		}
		return data.levels().get(targetLevel - 1);
	}

	/**
	 * Chance (0..100) of reaching {@code targetLevel} for a piece of {@code tier} that already failed it {@code fails}
	 * times: base chance plus the bonus of every failure, capped at 100, and 100 when the hard pity is reached. 100
	 * when the level has no odds (old data).
	 */
	public static double chance(int tier, int targetLevel, int fails) {
		Level level = level(tier, targetLevel);
		if (level == null) {
			return 100.0D;
		}
		if (level.pity() > 0 && fails >= level.pity() - 1) {
			return 100.0D;
		}
		return MathHelper.clamp(level.chance() + level.failBonus() * Math.max(0, fails), 0.0D, 100.0D);
	}

	/** Duration of an upgrade of this tier, in ticks. */
	public static int duration(int tier) {
		Tier data = tiers.get(tier);
		return data == null ? DEFAULT_DURATION : data.duration();
	}

	/** A coin value as coin stacks, highest coins first (what is not representable by the coins is lost: none if a coin of value 1 exists). */
	public static List<ItemStack> change(long value) {
		List<ItemStack> out = new ArrayList<>();
		long left = value;
		for (Coin coin : coins) {
			Item item = Registries.ITEM.get(coin.item());
			long count = left / coin.value();
			left -= count * coin.value();
			while (count > 0) {
				int stack = (int) Math.min(count, item.getMaxCount());
				out.add(new ItemStack(item, stack));
				count -= stack;
			}
		}
		return out;
	}

	// ------------------------------------------------------------------------------------------------ loading
	public static final class Loader implements SimpleSynchronousResourceReloadListener {
		@Override
		public Identifier getFabricId() {
			return new Identifier(DungeonManager.MOD_ID, "mana_anvil");
		}

		/** After the gear stats, so the tier check below sees them. */
		@Override
		public Collection<Identifier> getFabricDependencies() {
			return Set.of(new Identifier(DungeonManager.MOD_ID, "dungeon_gear"));
		}

		@Override
		public void reload(ResourceManager manager) {
			Map<Integer, Tier> loadedTiers = new TreeMap<>();
			for (Map.Entry<Identifier, Resource> entry : manager.findResources("mana_anvil",
					id -> id.getPath().endsWith(".json")).entrySet()) {
				try (Reader reader = entry.getValue().getReader()) {
					Tier tier = parseTier(entry.getKey(), JsonParser.parseReader(reader).getAsJsonObject());
					if (tier != null) {
						loadedTiers.put(tier.tier(), tier);
					}
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Skipping mana anvil file {}: {}", entry.getKey(), e.getMessage());
				}
			}
			Map<Identifier, Coin> loadedCoins = new LinkedHashMap<>();
			int unknownCoins = 0;
			for (Map.Entry<Identifier, Resource> entry : manager.findResources("mana_anvil_currency",
					id -> id.getPath().endsWith(".json")).entrySet()) {
				try (Reader reader = entry.getValue().getReader()) {
					for (JsonElement element : JsonHelper.getArray(JsonParser.parseReader(reader).getAsJsonObject(), "coins")) {
						JsonObject json = element.getAsJsonObject();
						Identifier item = new Identifier(JsonHelper.getString(json, "item"));
						long value = JsonHelper.getLong(json, "value");
						if (value <= 0L) {
							DungeonManager.LOGGER.warn("Mana anvil currency {}: {} needs a value above 0", entry.getKey(), item);
						} else if (!Registries.ITEM.containsId(item)) {
							unknownCoins++;
						} else {
							loadedCoins.put(item, new Coin(item, value));
						}
					}
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Skipping mana anvil currency file {}: {}", entry.getKey(), e.getMessage());
				}
			}
			if (unknownCoins > 0) {
				DungeonManager.LOGGER.warn("Mana anvil: {} currency coins are unknown items (is the currency mod missing?);"
					+ " they are ignored{}.", unknownCoins, loadedCoins.isEmpty() ? " and upgrades cost no coins" : "");
			}
			List<Coin> sortedCoins = new ArrayList<>(loadedCoins.values());
			sortedCoins.sort(Comparator.comparingLong(Coin::value).reversed());
			tiers = Map.copyOf(loadedTiers);
			coins = List.copyOf(sortedCoins);
			DungeonManager.LOGGER.info("Loaded {} mana anvil tiers and {} currency coins.", loadedTiers.size(), sortedCoins.size());
			checkTierProgression();
		}
	}

	@Nullable
	private static Tier parseTier(Identifier file, JsonObject json) {
		int tier = Math.max(1, JsonHelper.getInt(json, "tier", 1));
		int duration = MathHelper.clamp(JsonHelper.getInt(json, "duration", DEFAULT_DURATION), 20, 20 * 600);
		Map<EquipmentSlot, Double> multipliers = new EnumMap<>(EquipmentSlot.class);
		JsonObject slotJson = JsonHelper.getObject(json, "slot_multiplier", new JsonObject());
		for (Map.Entry<String, JsonElement> entry : slotJson.entrySet()) {
			EquipmentSlot slot = slot(entry.getKey());
			double value = entry.getValue().getAsDouble();
			if (slot == null || !Double.isFinite(value) || value < 0.0D || value > 100.0D) {
				DungeonManager.LOGGER.warn("Mana anvil {}: bad slot multiplier {}", file, entry.getKey());
				continue;
			}
			multipliers.put(slot, value);
		}
		List<Level> levels = new ArrayList<>();
		for (JsonElement element : JsonHelper.getArray(json, "levels")) {
			JsonObject levelJson = element.getAsJsonObject();
			List<ForgeRecipe.Ingredient> ingredients = new ArrayList<>();
			for (JsonElement ingredientElement : JsonHelper.getArray(levelJson, "ingredients", new com.google.gson.JsonArray())) {
				JsonObject ingredient = ingredientElement.getAsJsonObject();
				Identifier item = new Identifier(JsonHelper.getString(ingredient, "item"));
				if (!Registries.ITEM.containsId(item)) {
					DungeonManager.LOGGER.warn("Mana anvil {}: unknown ingredient {}", file, item);
					return null;
				}
				ingredients.add(new ForgeRecipe.Ingredient(item,
					MathHelper.clamp(JsonHelper.getInt(ingredient, "count", 1), 1, ForgeRecipe.MAX_COUNT)));
			}
			if (ingredients.size() > MAX_INGREDIENTS) {
				DungeonManager.LOGGER.warn("Mana anvil {}: a level has more than {} ingredients", file, MAX_INGREDIENTS);
				return null;
			}
			long coinCost = Math.max(0L, JsonHelper.getLong(levelJson, "coins", 0L));
			if (ingredients.isEmpty() && coinCost == 0L) {
				DungeonManager.LOGGER.warn("Mana anvil {}: level {} costs nothing", file, levels.size() + 1);
			}
			levels.add(new Level(coinCost, ingredients, percent(file, levelJson, "chance", 100.0D),
				percent(file, levelJson, "fail_bonus", 0.0D), percent(file, levelJson, "durability_loss", 0.0D),
				JsonHelper.getBoolean(levelJson, "downgrade", false),
				MathHelper.clamp(JsonHelper.getInt(levelJson, "pity", 0), 0, 1000)));
		}
		int maxLevel = MathHelper.clamp(JsonHelper.getInt(json, "max_level", levels.size()), 0, MAX_LEVEL);
		if (maxLevel > levels.size()) {
			DungeonManager.LOGGER.warn("Mana anvil {}: max_level {} but only {} levels; capped to {}", file, maxLevel,
				levels.size(), levels.size());
			maxLevel = levels.size();
		}
		Repair repair = null;
		if (json.has("repair")) {
			repair = parseRepair(file, JsonHelper.getObject(json, "repair"));
		}
		return new Tier(tier, maxLevel, duration, multipliers, levels, repair);
	}

	/** A 0–100 value of a level (chance, fail bonus, durability loss); out of range or missing = the default. */
	private static double percent(Identifier file, JsonObject json, String key, double fallback) {
		double value = JsonHelper.getDouble(json, key, fallback);
		if (!Double.isFinite(value) || value < 0.0D || value > 100.0D) {
			DungeonManager.LOGGER.warn("Mana anvil {}: {} must be 0–100; using {}", file, key, fallback);
			return fallback;
		}
		return value;
	}

	@Nullable
	private static Repair parseRepair(Identifier file, JsonObject json) {
		List<ForgeRecipe.Ingredient> ingredients = new ArrayList<>();
		for (JsonElement element : JsonHelper.getArray(json, "ingredients", new com.google.gson.JsonArray())) {
			JsonObject ingredient = element.getAsJsonObject();
			Identifier item = new Identifier(JsonHelper.getString(ingredient, "item"));
			if (!Registries.ITEM.containsId(item)) {
				DungeonManager.LOGGER.warn("Mana anvil {}: unknown repair ingredient {}; the tier cannot be repaired", file, item);
				return null;
			}
			ingredients.add(new ForgeRecipe.Ingredient(item,
				MathHelper.clamp(JsonHelper.getInt(ingredient, "count", 1), 1, ForgeRecipe.MAX_COUNT)));
		}
		if (ingredients.size() > MAX_INGREDIENTS) {
			DungeonManager.LOGGER.warn("Mana anvil {}: the repair has more than {} ingredients", file, MAX_INGREDIENTS);
			return null;
		}
		long coinCost = Math.max(0L, JsonHelper.getLong(json, "coins", 0L));
		double percent = JsonHelper.getDouble(json, "level_percent", 0.0D);
		if (!Double.isFinite(percent) || percent < 0.0D || percent > 1000.0D) {
			DungeonManager.LOGGER.warn("Mana anvil {}: repair level_percent must be 0–1000; using 0", file);
			percent = 0.0D;
		}
		if (ingredients.isEmpty() && coinCost == 0L) {
			DungeonManager.LOGGER.warn("Mana anvil {}: the repair costs nothing", file);
		}
		return new Repair(coinCost, percent, ingredients);
	}

	@Nullable
	private static EquipmentSlot slot(String name) {
		return switch (name) {
			case "head" -> EquipmentSlot.HEAD;
			case "chest" -> EquipmentSlot.CHEST;
			case "legs" -> EquipmentSlot.LEGS;
			case "feet" -> EquipmentSlot.FEET;
			case "mainhand" -> EquipmentSlot.MAINHAND;
			case "offhand" -> EquipmentSlot.OFFHAND;
			default -> null;
		};
	}

	/**
	 * Design rule: the set of the next tier at +0 must beat the previous tier at +{@value #DESIGN_LEVEL} (or its cap, if
	 * lower; PRI…PEN are left out since fase 33). Compares the pieces of the
	 * same class and slot stat by stat and only warns in the log (the data stays valid).
	 */
	private static void checkTierProgression() {
		Map<String, GearStats> byKey = new LinkedHashMap<>();
		Map<String, Item> items = new LinkedHashMap<>();
		for (Item item : Registries.ITEM) {
			GearStats gear = GearRegistry.stats(item);
			if (gear != null && item instanceof DungeonGear piece) {
				String key = gear.gearClass() + "/" + piece.gearSlot().getName() + "/" + gear.tier();
				byKey.put(key, gear);
				items.put(key, item);
			}
		}
		for (Map.Entry<String, GearStats> entry : byKey.entrySet()) {
			GearStats lower = entry.getValue();
			String nextKey = entry.getKey().substring(0, entry.getKey().lastIndexOf('/') + 1) + (lower.tier() + 1);
			GearStats upper = byKey.get(nextKey);
			if (upper == null) {
				continue;
			}
			int designLevel = Math.min(DESIGN_LEVEL, maxLevel(lower.tier()));
			Map<String, Double> capped = GearRegistry.statsAt(lower, designLevel);
			for (Map.Entry<String, Double> stat : capped.entrySet()) {
				double next = upper.stats().getOrDefault(stat.getKey(), 0.0D);
				if (next < stat.getValue()) {
					DungeonManager.LOGGER.warn("Gear progression: {} at +0 has {} {} but {} at +{} has {}",
						Registries.ITEM.getId(items.get(nextKey)), next, stat.getKey(),
						Registries.ITEM.getId(items.get(entry.getKey())), designLevel, stat.getValue());
				}
			}
		}
	}

	// ------------------------------------------------------------------------------------------------ sync
	public static void sendTo(ServerPlayerEntity player) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeVarInt(tiers.size());
		for (Tier tier : tiers.values()) {
			buf.writeVarInt(tier.tier());
			buf.writeVarInt(tier.maxLevel());
			buf.writeVarInt(tier.duration());
			buf.writeVarInt(tier.slotMultiplier().size());
			tier.slotMultiplier().forEach((slot, value) -> {
				buf.writeEnumConstant(slot);
				buf.writeDouble(value);
			});
			buf.writeVarInt(tier.levels().size());
			for (Level level : tier.levels()) {
				buf.writeVarLong(level.coins());
				buf.writeVarInt(level.ingredients().size());
				for (ForgeRecipe.Ingredient ingredient : level.ingredients()) {
					buf.writeIdentifier(ingredient.item());
					buf.writeVarInt(ingredient.count());
				}
				buf.writeDouble(level.chance());
				buf.writeDouble(level.failBonus());
				buf.writeDouble(level.durabilityLoss());
				buf.writeBoolean(level.downgrade());
				buf.writeVarInt(level.pity());
			}
			Repair repair = tier.repair();
			buf.writeBoolean(repair != null);
			if (repair != null) {
				buf.writeVarLong(repair.coins());
				buf.writeDouble(repair.levelPercent());
				buf.writeVarInt(repair.ingredients().size());
				for (ForgeRecipe.Ingredient ingredient : repair.ingredients()) {
					buf.writeIdentifier(ingredient.item());
					buf.writeVarInt(ingredient.count());
				}
			}
		}
		buf.writeVarInt(coins.size());
		for (Coin coin : coins) {
			buf.writeIdentifier(coin.item());
			buf.writeVarLong(coin.value());
		}
		ServerPlayNetworking.send(player, SYNC, buf);
	}

	/** Client side: replaces the local copy with the one the server sent. */
	public static void readSync(PacketByteBuf buf) {
		Map<Integer, Tier> readTiers = new TreeMap<>();
		int tierCount = Math.min(buf.readVarInt(), 256);
		for (int t = 0; t < tierCount; t++) {
			int tier = buf.readVarInt();
			int maxLevel = MathHelper.clamp(buf.readVarInt(), 0, MAX_LEVEL);
			int duration = buf.readVarInt();
			Map<EquipmentSlot, Double> multipliers = new EnumMap<>(EquipmentSlot.class);
			int multiplierCount = Math.min(buf.readVarInt(), EquipmentSlot.values().length);
			for (int m = 0; m < multiplierCount; m++) {
				multipliers.put(buf.readEnumConstant(EquipmentSlot.class), buf.readDouble());
			}
			List<Level> levels = new ArrayList<>();
			int levelCount = Math.min(buf.readVarInt(), MAX_LEVEL);
			for (int l = 0; l < levelCount; l++) {
				long coinCost = buf.readVarLong();
				List<ForgeRecipe.Ingredient> ingredients = new ArrayList<>();
				int ingredientCount = Math.min(buf.readVarInt(), MAX_INGREDIENTS);
				for (int i = 0; i < ingredientCount; i++) {
					ingredients.add(new ForgeRecipe.Ingredient(buf.readIdentifier(), buf.readVarInt()));
				}
				levels.add(new Level(coinCost, ingredients, buf.readDouble(), buf.readDouble(), buf.readDouble(),
					buf.readBoolean(), buf.readVarInt()));
			}
			Repair repair = null;
			if (buf.readBoolean()) {
				long repairCoins = buf.readVarLong();
				double percent = buf.readDouble();
				List<ForgeRecipe.Ingredient> ingredients = new ArrayList<>();
				int ingredientCount = Math.min(buf.readVarInt(), MAX_INGREDIENTS);
				for (int i = 0; i < ingredientCount; i++) {
					ingredients.add(new ForgeRecipe.Ingredient(buf.readIdentifier(), buf.readVarInt()));
				}
				repair = new Repair(repairCoins, percent, ingredients);
			}
			readTiers.put(tier, new Tier(tier, maxLevel, duration, multipliers, levels, repair));
		}
		List<Coin> readCoins = new ArrayList<>();
		int coinCount = Math.min(buf.readVarInt(), 64);
		for (int c = 0; c < coinCount; c++) {
			readCoins.add(new Coin(buf.readIdentifier(), buf.readVarLong()));
		}
		tiers = Map.copyOf(readTiers);
		coins = List.copyOf(readCoins);
	}
}
