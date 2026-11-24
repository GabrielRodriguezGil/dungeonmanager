package gabriel.dgm.mobs;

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
 * Goblin wolf rider (floors 3-5): corridor patroller, a goblin with a spear riding a big grey wolf. Goblin and wolf are
 * one single entity (one GeckoLib model), so there are no mounts to break or dismount.
 * <p>
 * Fase 23a: model, idle/walk and a provisional melee AI (a plain spear thrust). Its real attacks come in fase 23b and
 * the hand-made patrol routes in fase 24. Much faster than a goblin on foot. Its 1.3-block wide box needs corridors at
 * least 2 blocks wide; with that width the vanilla melee reach is already ~2.7 blocks, enough for the spear.
 */
public class GoblinWolfRiderEntity extends DungeonMobEntity {
	public GoblinWolfRiderEntity(EntityType<? extends GoblinWolfRiderEntity> type, World world) {
		super(type, world);
		setStepHeight(1.0F);
		experiencePoints = 10;
	}

	/** Base stats: above the crossbowman and the pyromancer (the floor 2 goblins), and much faster. */
	public static DefaultAttributeContainer.Builder createGoblinWolfRiderAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 450.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.36D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 5.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.4D);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(2, new MeleeAttackGoal(this, 1.0D, true));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.7D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 10.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	// Placeholder sounds: the wolf's.
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_WOLF_GROWL;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_WOLF_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_WOLF_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_WOLF_STEP, 0.2F, 0.8F);
	}

	@Override
	public float getSoundPitch() {
		return super.getSoundPitch() - 0.15F;
	}
}
