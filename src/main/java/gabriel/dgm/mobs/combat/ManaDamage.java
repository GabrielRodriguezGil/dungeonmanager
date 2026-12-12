package gabriel.dgm.mobs.combat;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * Mana damage (phase 24b): every hit of a Dungeon Manager mob deals part of its damage as "mana", which ignores
 * enchantments (Protection) and effects (Resistance) but not armour. No mixins, and only our mobs' hits go through here.
 *
 * <p>A hit is not split in two (armour in 1.20.1 is not linear, so two small hits would be reduced far more than one
 * big hit and an unenchanted player would take less than before). Instead:
 * <ol>
 *   <li>The normal hit is dealt whole, exactly as before (type, knockback, shield, death message, Prominence
 *       scaling).</li>
 *   <li>If it landed on a target that was not inside its invulnerability window and survived, the loss
 *       {@code Δ} is compared with what armour alone would have left: {@code A = getDamageLeft(L, armour, toughness)},
 *       where {@code L = lastDamageTaken} is the damage already scaled by level and difficulty.</li>
 *   <li>The top-up {@code share × (A − Δ)} is taken straight from absorption and health. It is not a second
 *       {@code damage()} call: in Prominence small hits are cancelled before {@code ALLOW_DAMAGE} and bigger ones are
 *       rescaled non-linearly (measured in the game, phase 24b). Only a lethal top-up is a real hit, dealt as
 *       {@code dungeonmanager:mana} with the same attacker, so death, totems and the death message still work.</li>
 * </ol>
 * Without enchantments or effects {@code A ≈ Δ} and nothing is added. With them the target loses
 * {@code (1 − share)·Δ + share·A}: at least the share of the hit after armour.
 */
public final class ManaDamage {
	public static final RegistryKey<DamageType> MANA_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "mana"));
	/** Share used by a mod mob that is not in {@link #DEFAULT_SHARES}. */
	public static final float FALLBACK_SHARE = 0.2F;
	/** Smallest top-up worth dealing (avoids hurt sounds for rounding noise). */
	private static final float MIN_TOP_UP = 0.05F;
	/** Vanilla: hits are ignored (or only their excess counts) while timeUntilRegen is above this. */
	private static final int INVULNERABILITY_THRESHOLD = 10;

	/** Default mana share of each mob (0–1), by entity id path. */
	private static final Map<String, Float> DEFAULT_SHARES = Map.ofEntries(
		Map.entry("goblin", 0.20F),
		Map.entry("goblin_archer", 0.20F),
		Map.entry("goblin_crossbowman", 0.40F),
		Map.entry("goblin_pyromancer", 0.20F),
		Map.entry("goblin_wolf_rider", 0.30F),
		Map.entry("great_goblin", 0.30F),
		Map.entry("goblin_berserker", 0.40F),
		Map.entry("goblin_devourer", 0.30F),
		Map.entry("goblin_miner", 0.20F),
		Map.entry("great_goblin_miner", 0.35F),
		Map.entry("goblin_shaman", 0.20F),
		Map.entry("chitine", 0.30F),
		Map.entry("luminar_acolyte", 0.20F));

	private ManaDamage() {
	}

	/** Default share (0–1) of a mob type; {@link #FALLBACK_SHARE} for other mod mobs, 0 for foreign mobs. */
	public static float defaultShare(EntityType<?> type) {
		Identifier id = Registries.ENTITY_TYPE.getId(type);
		if (!DungeonManager.MOD_ID.equals(id.getNamespace())) {
			return 0.0F;
		}
		return DEFAULT_SHARES.getOrDefault(id.getPath(), FALLBACK_SHARE);
	}

	/** Share (0–1) of the damage an entity deals as mana: its own for our mobs, 0 for anything else. */
	public static float shareOf(Entity entity) {
		return entity instanceof DungeonMobEntity mob ? mob.getManaShare() : 0.0F;
	}

	/** State of the target taken right before a hit. */
	public record Snapshot(LivingEntity target, boolean fresh, float healthBefore) {
	}

	/** Takes the target's state right before a hit; {@code null} when it is not a living entity. */
	public static Snapshot snapshot(Entity target) {
		if (!(target instanceof LivingEntity living) || living.getWorld().isClient) {
			return null;
		}
		return new Snapshot(living, living.timeUntilRegen <= INVULNERABILITY_THRESHOLD, totalHealth(living));
	}

	/**
	 * Deals {@code amount} with {@code source} and then the mana top-up for {@code share}. Use it instead of
	 * {@code target.damage(source, amount)} in every attack of the mod's mobs. Returns what the normal hit returned.
	 */
	public static boolean damage(Entity target, DamageSource source, float amount, float share) {
		Snapshot snapshot = snapshot(target);
		boolean hit = target.damage(source, amount);
		if (hit) {
			complete(snapshot, source, amount, share);
		}
		return hit;
	}

	/** Melee damage of a vanilla {@code MobEntity.tryAttack}: attack damage plus the main hand's enchantment bonus. */
	public static float meleeAmount(LivingEntity attacker, Entity target) {
		float amount = (float) attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
		if (target instanceof LivingEntity living) {
			amount += EnchantmentHelper.getAttackDamage(attacker.getMainHandStack(), living.getGroup());
		}
		return amount;
	}

	/**
	 * Adds the mana top-up after a normal hit of {@code amount} with {@code source} landed (see the class comment).
	 * Does nothing when the snapshot is {@code null}, the target was inside its invulnerability window, died, or lost
	 * nothing to enchantments and effects.
	 */
	public static void complete(Snapshot snapshot, DamageSource source, float amount, float share) {
		if (snapshot == null || !snapshot.fresh() || share <= 0.0F || amount <= 0.0F) {
			return;
		}
		LivingEntity target = snapshot.target();
		if (!target.isAlive() || !(target.getWorld() instanceof ServerWorld world)) {
			return;
		}
		float scaled = target.lastDamageTaken;
		float lost = snapshot.healthBefore() - totalHealth(target);
		if (scaled <= 0.0F || lost <= 0.0F) {
			return;
		}
		float afterArmor = source.isIn(DamageTypeTags.BYPASSES_ARMOR) ? scaled
			: DamageUtil.getDamageLeft(scaled, (float) target.getArmor(),
				(float) target.getAttributeValue(EntityAttributes.GENERIC_ARMOR_TOUGHNESS));
		float topUp = Math.min(share, 1.0F) * (afterArmor - lost);
		if (topUp < MIN_TOP_UP) {
			return;
		}
		if (topUp < totalHealth(target)) {
			// Not lethal: taken straight from absorption and then health. A second damage() call is not reliable in the
			// modpack (small hits are cancelled before ALLOW_DAMAGE and big ones are rescaled non-linearly).
			float fromAbsorption = Math.min(target.getAbsorptionAmount(), topUp);
			target.setAbsorptionAmount(target.getAbsorptionAmount() - fromAbsorption);
			target.setHealth(target.getHealth() - (topUp - fromAbsorption));
		} else {
			// Lethal: a real hit, so death, totems and the death message work as usual.
			int regen = target.timeUntilRegen;
			target.timeUntilRegen = 0;
			if (!target.damage(manaSource(world, source), Float.MAX_VALUE)) {
				target.damage(world.getDamageSources().genericKill(), Float.MAX_VALUE);
			}
			if (target.isAlive()) {
				target.lastDamageTaken = scaled;
				target.timeUntilRegen = regen;
			}
		}
		world.spawnParticles(ParticleTypes.WITCH, target.getX(), target.getBodyY(0.6D), target.getZ(),
			6, 0.3D, 0.4D, 0.3D, 0.05D);
	}

	/** {@code dungeonmanager:mana} with the same attacker and direct source (projectile) as the normal hit. */
	private static DamageSource manaSource(ServerWorld world, DamageSource source) {
		return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(MANA_DAMAGE_TYPE),
			source.getSource(), source.getAttacker());
	}

	private static float totalHealth(LivingEntity entity) {
		return entity.getHealth() + entity.getAbsorptionAmount();
	}
}
