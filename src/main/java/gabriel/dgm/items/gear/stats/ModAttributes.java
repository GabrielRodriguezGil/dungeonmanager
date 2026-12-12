package gabriel.dgm.items.gear.stats;

import org.jetbrains.annotations.Nullable;

import gabriel.dgm.DungeonManager;
import net.minecraft.entity.attribute.ClampedEntityAttribute;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Attributes of the mod (namespace {@code dungeonmanager}). Only what vanilla lacks: health, armor, toughness and
 * knockback resistance of the dungeon gear use the vanilla attributes.
 * <p>
 * Registered when this class loads, which happens the first time the player attributes are built (see
 * {@code PlayerAttributesMixin}, during bootstrap, before the registries freeze) or at mod init, whichever is first.
 */
public final class ModAttributes {
	/** Health points healed per second, applied every tick on the server ({@link HealthRegenHandler}). Players only. */
	public static final EntityAttribute HEALTH_REGEN = Registry.register(Registries.ATTRIBUTE,
		new Identifier(DungeonManager.MOD_ID, "generic.health_regen"),
		new ClampedEntityAttribute("attribute.name.dungeonmanager.generic.health_regen", 0.0D, 0.0D, 10_000.0D)
			.setTracked(true));

	/**
	 * Percent (0–100) less damage the player deals to the mobs of this mod (fase 26b): the tank set gives 7.5 per
	 * piece. Applied by {@code DungeonMobEntity#damage} on the final amount, so enchantments, crits and other mods'
	 * percent bonuses are cut too. Never touches damage against vanilla or other mods' mobs.
	 */
	public static final EntityAttribute DUNGEON_DAMAGE_PENALTY = Registry.register(Registries.ATTRIBUTE,
		new Identifier(DungeonManager.MOD_ID, "generic.dungeon_damage_penalty"),
		new ClampedEntityAttribute("attribute.name.dungeonmanager.generic.dungeon_damage_penalty", 0.0D, 0.0D, 100.0D)
			.setTracked(true));

	/**
	 * Damage of an arrow shot at full draw by a ranged weapon of this mod (fase 28): the bow in the main hand plus the
	 * ranger armor and set bonus. Only {@link gabriel.dgm.items.gear.weapons.DungeonBowItem} reads it; vanilla and other mods' bows ignore it. Used only
	 * without Ranged Weapon API: see {@link #rangedDamage}.
	 */
	public static final EntityAttribute RANGED_DAMAGE = Registry.register(Registries.ATTRIBUTE,
		new Identifier(DungeonManager.MOD_ID, "generic.ranged_damage"),
		new ClampedEntityAttribute("attribute.name.dungeonmanager.generic.ranged_damage", 0.0D, 0.0D, 10_000.0D)
			.setTracked(true));

	/**
	 * Power of the spells of the mod's staffs (fase 29): the staff in the main hand plus the mage armor and set bonus.
	 * The mana orb deals this to the target it hits. Only {@link gabriel.dgm.items.gear.weapons.DungeonStaffItem} reads it. Used only without Spell
	 * Power: see {@link #magicDamage}.
	 */
	public static final EntityAttribute MAGIC_DAMAGE = Registry.register(Registries.ATTRIBUTE,
		new Identifier(DungeonManager.MOD_ID, "generic.magic_damage"),
		new ClampedEntityAttribute("attribute.name.dungeonmanager.generic.magic_damage", 0.0D, 0.0D, 10_000.0D)
			.setTracked(true));

	/** {@code ranged_weapon:damage} of Ranged Weapon API (talents, jewelry and bows of Prominence). */
	private static final Identifier EXTERNAL_RANGED_DAMAGE_ID = new Identifier("ranged_weapon", "damage");

	private ModAttributes() {
	}

	/**
	 * The ranged damage attribute of Ranged Weapon API ({@code ranged_weapon:damage}) if that mod is installed
	 * (Prominence), or null.
	 */
	@Nullable
	public static EntityAttribute externalRangedDamage() {
		return Registries.ATTRIBUTE.getOrEmpty(EXTERNAL_RANGED_DAMAGE_ID).orElse(null);
	}

	/**
	 * The attribute the ranged gear of this mod uses: {@code ranged_weapon:damage} when Ranged Weapon API is installed
	 * (Prominence), so the bow and the ranger set add to the same stat as the modpack's bows and its talents, jewelry
	 * and stat screens scale and show it; {@link #RANGED_DAMAGE} otherwise. Both mean the damage of an arrow at full
	 * draw (Ranged Weapon API multiplies the vanilla arrow, 6 at full draw, by value / 6).
	 */
	public static EntityAttribute rangedDamage() {
		EntityAttribute external = externalRangedDamage();
		return external != null ? external : RANGED_DAMAGE;
	}

	/**
	 * The spell power of a school of Spell Power ({@code spell_power:arcane}, {@code :frost}, {@code :fire}: talents,
	 * jewelry, staffs and robes of Prominence) if that mod is installed, or null.
	 */
	@Nullable
	public static EntityAttribute externalMagicDamage(MagicSchool school) {
		return Registries.ATTRIBUTE.getOrEmpty(new Identifier("spell_power", school.id())).orElse(null);
	}

	/**
	 * The attribute the magic gear of this mod uses: {@code spell_power:arcane} when Spell Power is installed
	 * (Prominence), so the staff and the mage set add to the same stat as the modpack's staffs and robes and its
	 * talents scale it; {@link #MAGIC_DAMAGE} otherwise. Both mean the damage of a spell of coefficient 1 (the mana orb
	 * on the target it hits).
	 */
	public static EntityAttribute magicDamage() {
		return magicDamage(MagicSchool.ARCANE);
	}

	/**
	 * The attribute of the magic gear of a school: {@code spell_power:<school>} with Spell Power (the frost and fire
	 * mage sets add to the same stat as the modpack's frost and fire staffs and robes), {@link #MAGIC_DAMAGE} otherwise
	 * (all three schools share it).
	 */
	public static EntityAttribute magicDamage(MagicSchool school) {
		EntityAttribute external = externalMagicDamage(school);
		return external != null ? external : MAGIC_DAMAGE;
	}

	/** Forces the class to load, which registers the attributes. */
	public static void register() {
	}
}
