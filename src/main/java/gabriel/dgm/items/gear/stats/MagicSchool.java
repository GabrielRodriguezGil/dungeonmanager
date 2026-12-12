package gabriel.dgm.items.gear.stats;

/**
 * School of magic of a mage set and its staff (fase 29, frost and fire added in 1.55.0). In Prominence each one is a
 * school of Spell Power ({@code spell_power:<id>}, field {@code SpellSchools.<NAME>}): its spell power, critical
 * strikes and haste drive the mana orb of the staff. Without Spell Power every school uses
 * {@link ModAttributes#MAGIC_DAMAGE}.
 */
public enum MagicSchool {
	ARCANE("arcane", "magic_damage"),
	FROST("frost", "frost_magic_damage"),
	FIRE("fire", "fire_magic_damage");

	private final String id;
	private final String statKey;

	MagicSchool(String id, String statKey) {
		this.id = id;
		this.statKey = statKey;
	}

	/** Path of the Spell Power attribute ({@code spell_power:<id>}). */
	public String id() {
		return id;
	}

	/** Stat key of the gear data ({@code dungeon_gear/*.json}) for the spell power of this school. */
	public String statKey() {
		return statKey;
	}
}
