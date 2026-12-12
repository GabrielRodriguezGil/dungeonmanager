package gabriel.dgm.items.gear.stats;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Base stats of one piece of dungeon gear, from {@code data/<ns>/dungeon_gear/*.json}:
 * <pre>{"item": "dungeonmanager:tank_t1_chestplate", "class": "tank", "tier": 1,
 *  "stats": {"max_health": 85, "armor": 17, "armor_toughness": 3, "knockback_resistance": 0.1, "health_regen": 4}}</pre>
 * Stat keys are the short names of {@link #attribute} or any full attribute id ({@code minecraft:generic.luck}).
 * Every stat is a flat addition. The upgrade level of the piece (fase 25b) is stored in the stack ({@link gabriel.dgm.items.gear.GearData})
 * and will add a per-level pack on top of these base values.
 *
 * @param gearClass  tank, warrior, assassin, ranger or mage
 * @param tier       stretch of 5 floors (1 = floors 1–5)
 * @param durability hits the piece takes before it breaks ({@code "durability"} in the JSON, fase 25d); 0 = it never
 *                   wears out. The wear is stored in the stack ({@link gabriel.dgm.items.gear.GearData#getWear}), see {@link gabriel.dgm.items.gear.GearDurability}.
 */
public record GearStats(Identifier item, String gearClass, int tier, Map<String, Double> stats, int durability) {
	public static final int MAX_DURABILITY = 1_000_000;

	public GearStats {
		stats = Map.copyOf(new LinkedHashMap<>(stats));
		durability = Math.max(0, Math.min(MAX_DURABILITY, durability));
	}

	/** The attribute of a stat key (short name or full id), or null if unknown. */
	@Nullable
	public static EntityAttribute attribute(String key) {
		return switch (key) {
			case "max_health" -> EntityAttributes.GENERIC_MAX_HEALTH;
			case "armor" -> EntityAttributes.GENERIC_ARMOR;
			case "armor_toughness" -> EntityAttributes.GENERIC_ARMOR_TOUGHNESS;
			case "knockback_resistance" -> EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE;
			case "attack_damage" -> EntityAttributes.GENERIC_ATTACK_DAMAGE;
			case "attack_speed" -> EntityAttributes.GENERIC_ATTACK_SPEED;
			case "movement_speed" -> EntityAttributes.GENERIC_MOVEMENT_SPEED;
			case "health_regen" -> ModAttributes.HEALTH_REGEN;
			case "dungeon_damage_penalty" -> ModAttributes.DUNGEON_DAMAGE_PENALTY;
			case "ranged_damage" -> ModAttributes.rangedDamage();
			case "magic_damage" -> ModAttributes.magicDamage(MagicSchool.ARCANE);
			case "frost_magic_damage" -> ModAttributes.magicDamage(MagicSchool.FROST);
			case "fire_magic_damage" -> ModAttributes.magicDamage(MagicSchool.FIRE);
			default -> {
				Identifier id = Identifier.tryParse(key);
				yield id != null && key.indexOf(':') > 0 ? Registries.ATTRIBUTE.get(id) : null;
			}
		};
	}

	/**
	 * How a stat is applied: {@code movement_speed} is a fraction of the base speed (0.05 = +5 %, shown as a
	 * percentage in the vanilla tooltip); every other stat is a flat amount.
	 */
	public static EntityAttributeModifier.Operation operation(String key) {
		return "movement_speed".equals(key) || "minecraft:generic.movement_speed".equals(key)
			? EntityAttributeModifier.Operation.MULTIPLY_BASE : EntityAttributeModifier.Operation.ADDITION;
	}

	/** First floor of a tier (tier 1 → 1, tier 2 → 6). */
	public static int firstFloor(int tier) {
		return (Math.max(1, tier) - 1) * 5 + 1;
	}

	/** Last floor of a tier (tier 1 → 5). */
	public static int lastFloor(int tier) {
		return Math.max(1, tier) * 5;
	}
}
