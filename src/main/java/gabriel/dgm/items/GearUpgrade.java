package gabriel.dgm.items;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What one upgrade level (mana anvil, fase 25b) adds to a piece of a gear class, from
 * {@code data/<ns>/gear_upgrades/*.json}:
 * <pre>{"class": "tank", "percent_per_level": 6, "stats": ["max_health", "armor", "armor_toughness", "health_regen"],
 *  "flat_per_level": {}}</pre>
 * Each level adds {@code percent_per_level} % of the piece's base value of every stat in {@code stats}, plus the
 * optional flat amounts of {@code flat_per_level}. The pack is the same for every piece and tier of the class; the
 * percentage makes it follow the weight of each piece.
 */
public record GearUpgrade(String gearClass, double percentPerLevel, List<String> scaledStats,
		Map<String, Double> flatPerLevel) {
	public GearUpgrade {
		scaledStats = List.copyOf(scaledStats);
		flatPerLevel = Map.copyOf(new LinkedHashMap<>(flatPerLevel));
	}

	/** Base stats of the piece plus {@code level} levels of this pack (keeps the order of the base stats). */
	public Map<String, Double> apply(Map<String, Double> base, int level) {
		Map<String, Double> out = new LinkedHashMap<>(base);
		if (level <= 0) {
			return out;
		}
		for (String stat : scaledStats) {
			Double value = base.get(stat);
			if (value != null) {
				out.put(stat, value + value * percentPerLevel / 100.0D * level);
			}
		}
		flatPerLevel.forEach((stat, value) -> out.merge(stat, value * level, Double::sum));
		return out;
	}
}
