package gabriel.dgm.mobs.luminar.acolyte;

import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ai.KiteGoal;
import gabriel.dgm.mobs.ai.StaffStriker;
import gabriel.dgm.mobs.combat.ManaDamage;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * "Acólito de la Luz", normal mob of the Luminar small dungeon. A ranged caster: it keeps its distance
 * ({@link KiteGoal}), shoots light bolts from its sceptre ({@link LuminarAcolyteCastGoal}, {@link LightBoltEntity})
 * and swats a player who corners it with the staff.
 * <p>
 * Bolt damage is {@code attack_damage} x {@link #BOLT_DAMAGE_FACTOR}, so the "Damage" stat of a spawn tunes it.
 */
public class LuminarAcolyteEntity extends DungeonMobEntity implements StaffStriker {
	public static final float BOLT_DAMAGE_FACTOR = 1.0F;
	private static final float STRIKE_DAMAGE_FACTOR = 0.5F;
	private static final float STRIKE_KNOCKBACK = 0.8F;
	private static final float KEEP_DISTANCE = 12.0F;
	private static final float BOLT_SPEED = 1.2F;
	private static final RawAnimation CAST = RawAnimation.begin().thenPlay("cast");
	private static final TrackedData<Boolean> CASTING =
		DataTracker.registerData(LuminarAcolyteEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	public LuminarAcolyteEntity(EntityType<? extends LuminarAcolyteEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 10;
	}

	/** Same base as the goblin shaman: a fragile caster for level 50-65 players (Prominence scales the damage). */
	public static DefaultAttributeContainer.Builder createLuminarAcolyteAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 200.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 2.0D);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(1, new LuminarAcolyteCastGoal(this));
		goalSelector.add(2, new KiteGoal<>(this, 1.0D, KEEP_DISTANCE));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(CASTING, false);
	}

	public boolean isCasting() {
		return dataTracker.get(CASTING);
	}

	public void setCasting(boolean casting) {
		dataTracker.set(CASTING, casting);
	}

	private float damage(float factor) {
		return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * factor;
	}

	@Override
	public void staffStrike(LivingEntity target) {
		swingHand(Hand.MAIN_HAND);
		if (ManaDamage.damage(target, getDamageSources().mobAttack(this), damage(STRIKE_DAMAGE_FACTOR),
				getManaShare())) {
			target.takeKnockback(STRIKE_KNOCKBACK, getX() - target.getX(), getZ() - target.getZ());
			applyDamageEffects(this, target);
		}
		playSound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.9F);
	}

	/** Fires a light bolt from the sceptre (held in the right hand, raised in front) at the target's chest. */
	public void shootBolt(LivingEntity target) {
		float yaw = bodyYaw * MathHelper.RADIANS_PER_DEGREE;
		double x = getX() - MathHelper.cos(yaw) * 0.35D - MathHelper.sin(yaw) * 0.6D;
		double z = getZ() - MathHelper.sin(yaw) * 0.35D + MathHelper.cos(yaw) * 0.6D;
		double y = getEyeY() + 0.3D;
		LightBoltEntity bolt = new LightBoltEntity(getWorld(), this, damage(BOLT_DAMAGE_FACTOR));
		bolt.refreshPositionAndAngles(x, y, z, getYaw(), getPitch());
		bolt.setVelocity(target.getX() - x, target.getBodyY(0.55D) - y, target.getZ() - z, BOLT_SPEED, 1.0F);
		getWorld().spawnEntity(bolt);
		playSound(SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 1.0F, 1.4F);
	}

	public void playCastSound() {
		playSound(SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.6F, 1.8F);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		super.registerControllers(controllers);
		controllers.add(new AnimationController<>(this, "cast", 2, state -> {
			if (isCasting()) {
				return state.setAndContinue(CAST);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
