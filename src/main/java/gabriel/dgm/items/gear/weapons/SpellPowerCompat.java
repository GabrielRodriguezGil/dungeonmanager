package gabriel.dgm.items.gear.weapons;

import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Map;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.stats.MagicSchool;
import gabriel.dgm.items.gear.stats.ModAttributes;
import net.minecraft.entity.LivingEntity;

/**
 * Optional bridge to Spell Power (Prominence) for the staffs of the mod (fase 29), by reflection: no dependency, not
 * even at compile time. When the mod is present the spell power of a mana orb is
 * {@code SpellPower.getSpellPower(SpellSchools.<SCHOOL>, caster).randomValue()} (the spell power of the staff's school,
 * {@link MagicSchool}, with the spell critical chance and damage, as in a spell of Wizards) and its cooldown is divided
 * by {@code SpellPower.getHaste(caster, <SCHOOL>)} (spell haste, 1 = none). Without it, or if the reflection fails,
 * the value of {@link ModAttributes#magicDamage(MagicSchool)} is used, without critical strikes or haste.
 */
public final class SpellPowerCompat {
	private static boolean resolved;
	private static boolean available;
	private static final Map<MagicSchool, Object> SCHOOLS = new EnumMap<>(MagicSchool.class);
	private static Method getSpellPower;
	private static Method randomValue;
	private static Method getHaste;

	private SpellPowerCompat() {
	}

	private static synchronized void resolve() {
		if (resolved) {
			return;
		}
		resolved = true;
		try {
			Class<?> spellPower = Class.forName("net.spell_power.api.SpellPower");
			Class<?> school = Class.forName("net.spell_power.api.SpellSchool");
			Class<?> schools = Class.forName("net.spell_power.api.SpellSchools");
			for (MagicSchool magic : MagicSchool.values()) {
				SCHOOLS.put(magic, schools.getField(magic.name()).get(null));
			}
			getSpellPower = spellPower.getMethod("getSpellPower", school, LivingEntity.class);
			randomValue = Class.forName("net.spell_power.api.SpellPower$Result").getMethod("randomValue");
			getHaste = spellPower.getMethod("getHaste", LivingEntity.class, school);
			available = true;
		} catch (ClassNotFoundException e) {
			available = false;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			available = false;
			DungeonManager.LOGGER.warn("Spell Power found but its API could not be read; staffs use the attribute", e);
		}
	}

	private static synchronized boolean available() {
		resolve();
		return available;
	}

	private static synchronized void disable() {
		available = false;
	}

	/** Spell power of one cast of a school (with a random critical strike under Spell Power). */
	public static double spellPower(LivingEntity caster, MagicSchool school) {
		if (available()) {
			try {
				Object result = getSpellPower.invoke(null, SCHOOLS.get(school), caster);
				return Math.max(0.0D, ((Number) randomValue.invoke(result)).doubleValue());
			} catch (ReflectiveOperationException | RuntimeException e) {
				DungeonManager.LOGGER.warn("Spell Power call failed; using the attribute", e);
				disable();
			}
		}
		return caster.getAttributeValue(ModAttributes.magicDamage(school));
	}

	/** Spell haste multiplier of a school (1 = none), between 1 and 4. */
	public static double haste(LivingEntity caster, MagicSchool school) {
		if (available()) {
			try {
				double haste = ((Number) getHaste.invoke(null, caster, SCHOOLS.get(school))).doubleValue();
				return Double.isFinite(haste) ? Math.max(1.0D, Math.min(4.0D, haste)) : 1.0D;
			} catch (ReflectiveOperationException | RuntimeException e) {
				return 1.0D;
			}
		}
		return 1.0D;
	}
}
