package gabriel.dgm.mobs.goblin.miner;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * Poor goblin miner of the mine zones: melee with a pickaxe.
 * <p>
 * Every third hit that lands is a piercing blow: instead of the vanilla attack it deals {@code attack_damage} x 1.5 through
 * the {@code dungeonmanager:goblin_miner_pierce} damage type, which is tagged {@code minecraft:bypasses_armor}
 * (armor and toughness are ignored, protection enchantments still apply). The "Damage" stat of a spawn tunes both.
 */
public class GoblinMinerEntity extends GoblinEntity {
	public static final RegistryKey<DamageType> PIERCE_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_miner_pierce"));
	/** Normal hits that must land before the next piercing blow. */
	private static final int HITS_BEFORE_PIERCE = 2;
	/**
	 * Piercing blow damage = attack_damage x this factor. Ignoring armor alone adds little in Prominence (armor
	 * only blocks ~16% of hits this big), so the blow also hits harder: measured 59 per normal hit vs 71 unscaled.
	 */
	private static final float PIERCE_DAMAGE_FACTOR = 1.5F;

	/** Normal hits landed since the last piercing blow. Not saved: a reload simply restarts the count. */
	private int hitsSincePierce;

	public GoblinMinerEntity(EntityType<? extends GoblinMinerEntity> type, World world) {
		super(type, world);
	}

	/**
	 * Base stats for level 50-65 players: survives ~3 hits of ~170. Damage is very low on purpose: in Prominence,
	 * DAS adds a flat +3.6 to every mob and the result is multiplied x8 by player level and x1.95 on hard
	 * (measured at 20 armor: base 4 hit for ~100 after armor, base 1 for ~59).
	 */
	public static DefaultAttributeContainer.Builder createGoblinMinerAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 400.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 1.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 4.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.2D);
	}

	@Override
	public boolean tryAttack(Entity target) {
		if (hitsSincePierce < HITS_BEFORE_PIERCE) {
			boolean hit = super.tryAttack(target);
			if (hit) {
				hitsSincePierce++;
			}
			return hit;
		}
		boolean hit = pierce(target);
		if (hit) {
			hitsSincePierce = 0;
		}
		return hit;
	}

	/** Piercing blow: hits harder and ignores the target's armor. */
	private boolean pierce(Entity target) {
		float damage = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * PIERCE_DAMAGE_FACTOR;
		DamageSource source = new DamageSource(
			getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(PIERCE_DAMAGE_TYPE), this);
		boolean hit = ManaDamage.damage(target, source, damage, getManaShare());
		if (hit) {
			applyDamageEffects(this, target);
			onAttacking(target);
			if (getWorld() instanceof ServerWorld world) {
				world.spawnParticles(ParticleTypes.CRIT, target.getX(), target.getBodyY(0.5D), target.getZ(),
					15, 0.3D, 0.3D, 0.3D, 0.2D);
			}
			playSound(SoundEvents.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.5F, 1.6F);
		}
		return hit;
	}
}
