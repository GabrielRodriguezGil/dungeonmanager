package gabriel.dgm.items.gear.stats;

import java.util.List;
import java.util.Map;

import net.minecraft.util.Identifier;

/**
 * A set of dungeon gear, from {@code data/<ns>/dungeon_gear_sets/*.json}:
 * <pre>{"pieces": ["dungeonmanager:tank_t1_helmet", ...], "bonus": {"health_regen": 4}}</pre>
 * Wearing every piece adds the bonus (same stat keys as {@link GearStats}), applied by {@link HealthRegenHandler}.
 */
public record GearSet(Identifier id, List<Identifier> pieces, Map<String, Double> bonus) {
	public GearSet {
		pieces = List.copyOf(pieces);
		bonus = Map.copyOf(bonus);
	}
}
