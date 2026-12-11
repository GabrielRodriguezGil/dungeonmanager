package gabriel.dgm.mobs.ai;

import java.util.ArrayList;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/** Fight reset shared by the closed camps (phase 16) and the patrols (phase 24): full health, no fight state. */
public final class CombatReset {
	private CombatReset() {
	}

	/** True when the mob lost health, burns or has a harmful effect. */
	public static boolean isHurt(LivingEntity mob) {
		if (mob.getHealth() < mob.getMaxHealth() || mob.isOnFire()) {
			return true;
		}
		for (StatusEffectInstance effect : mob.getStatusEffects()) {
			if (effect.getEffectType().getCategory() == StatusEffectCategory.HARMFUL) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Full health, no harmful effects nor fire (buffs stay), no target, taunt (fase 39) nor anger, and the mob's own fight state dropped
	 * ({@link DungeonMobEntity#onCampCombatReset}). Hearts and a chime when it was hurt.
	 */
	public static void restore(ServerWorld world, LivingEntity mob, DungeonMobEntity dungeonMob, boolean hurt) {
		for (StatusEffectInstance effect : new ArrayList<>(mob.getStatusEffects())) {
			StatusEffect type = effect.getEffectType();
			if (type.getCategory() == StatusEffectCategory.HARMFUL) {
				mob.removeStatusEffect(type);
			}
		}
		mob.extinguish();
		mob.setHealth(mob.getMaxHealth());
		mob.setAttacker(null);
		if (dungeonMob != null) {
			dungeonMob.clearTaunt();
		}
		if (mob instanceof MobEntity mobEntity) {
			mobEntity.setTarget(null);
		}
		if (mob instanceof Angerable angerable) {
			angerable.stopAnger();
		}
		if (dungeonMob != null) {
			dungeonMob.onCampCombatReset();
		}
		if (hurt) {
			world.spawnParticles(ParticleTypes.HEART, mob.getX(), mob.getBodyY(1.0D) + 0.3D, mob.getZ(), 5,
				0.4D, 0.3D, 0.4D, 0.0D);
			world.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
				SoundCategory.HOSTILE, 1.0F, 1.2F);
		}
	}
}
