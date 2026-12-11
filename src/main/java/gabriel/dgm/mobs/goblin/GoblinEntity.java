package gabriel.dgm.mobs.goblin;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Goblin warrior: the regular melee goblin of the camps. Small and quick, it holds the line in front of the archers
 * and shamans. Tough for level 50-65 players (survives 2 hits of ~170); damage is vanilla-scale because Prominence
 * multiplies mob damage by the player's level.
 */
public class GoblinEntity extends DungeonMobEntity {
	public GoblinEntity(EntityType<? extends GoblinEntity> type, World world) {
		super(type, world);
	}

	/** Base stats: what a "normal" goblin has when its spawn does not override anything. */
	public static DefaultAttributeContainer.Builder createGoblinAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 300.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 2.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 2.0D);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(2, new MeleeAttackGoal(this, 1.0D, false));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	// Placeholder sounds: vanilla zombie, higher pitched.
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_ZOMBIE_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_ZOMBIE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_ZOMBIE_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_ZOMBIE_STEP, 0.1F, 1.4F);
	}

	@Override
	public float getSoundPitch() {
		return super.getSoundPitch() + 0.5F;
	}
}
