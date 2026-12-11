package gabriel.dgm.items.gear.stats;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What one upgrade level (mana anvil, fase 25b) adds to a piece of a gear class, from
 * {@code data/<ns>/gear_upgrades/*.json}:
 * <pre>{"class": "tank", "percent_per_level": 6, "stats": ["max_health", "armor", "armor_toughness", "health_regen"],
 *  "flat_per_level": {}, "heavy_levels_from": 11, "heavy_level_weight": 2}</pre>
 * Each level adds {@code percent_per_level} % of the piece's base value of every stat in {@code stats}, plus the
 * optional flat amounts of {@code flat_per_level}. The pack is the same for every piece and tier of the class; the
 * percentage makes it follow the weight of each piece.
 * <p>
 * Fase 33: the levels from {@code heavy_levels_from} on (PRI…PEN, 11–15) count {@code heavy_level_weight} times each
 * (by default 1: every level counts the same, as before).
 */
public record GearUpgrade(String gearClass, double percentPerLevel, List<String> scaledStats,
		Map<String, Double> flatPerLevel, int heavyLevelsFrom, double heavyLevelWeight) {
	public static final int DEFAULT_HEAVY_FROM = 11;

	public GearUpgrade {
		scaledStats = List.copyOf(scaledStats);
		flatPerLevel = Map.copyOf(new LinkedHashMap<>(flatPerLevel));
	}

	public GearUpgrade(String gearClass, double percentPerLevel, List<String> scaledStats, Map<String, Double> flatPerLevel) {
		this(gearClass, percentPerLevel, scaledStats, flatPerLevel, DEFAULT_HEAVY_FROM, 1.0D);
	}

	/** How many normal levels {@code level} is worth: the heavy levels count {@link #heavyLevelWeight} each. */
	public double weightedLevels(int level) {
		if (level <= 0) {
			return 0.0D;
		}
		int normal = Math.min(level, heavyLevelsFrom - 1);
		int heavy = Math.max(0, level - (heavyLevelsFrom - 1));
		return normal + heavy * heavyLevelWeight;
	}

	/** Base stats of the piece plus {@code level} levels of this pack (keeps the order of the base stats). */
	public Map<String, Double> apply(Map<String, Double> base, int level) {
		Map<String, Double> out = new LinkedHashMap<>(base);
		double levels = weightedLevels(level);
		if (levels <= 0.0D) {
			return out;
		}
		for (String stat : scaledStats) {
			Double value = base.get(stat);
			if (value != null) {
				out.put(stat, value + value * percentPerLevel / 100.0D * levels);
			}
		}
		flatPerLevel.forEach((stat, value) -> out.merge(stat, value * levels, Double::sum));
		return out;
	}
}
