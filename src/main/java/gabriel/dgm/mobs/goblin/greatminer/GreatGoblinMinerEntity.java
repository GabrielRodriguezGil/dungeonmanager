package gabriel.dgm.mobs.goblin.greatminer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Mini boss of the mine zones: huge, hunched goblin with a mining helmet, a gas mask and a drill in each hand.
 * <p>
 * Besides its normal hits it performs a continuous drill ({@link GreatGoblinMinerDrillGoal}) every few seconds when a
 * player is close: after a short wind-up it stands still and drills a cone in front of it, hitting three times. Each
 * drill hit deals {@code attack_damage} x {@link #DRILL_DAMAGE_FACTOR} through its own damage type, so the "Damage"
 * stat of a spawn tunes both attacks. Only players are hurt, never the mod's own mobs.
 */
public class GreatGoblinMinerEntity extends GoblinEntity {
	public static final RegistryKey<DamageType> DRILL_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "great_goblin_miner_drill"));
	/**
	 * Drill hit damage = attack_damage x this factor. Kept low on purpose: DAS adds a flat +3.6 to every hit, so each
	 * drill hit still lands for ~50-70 after armor at level 50-65 on hard (about 200 if a player eats all three).
	 */
	private static final float DRILL_DAMAGE_FACTOR = 0.25F;
	/** The drill trigger range: the target must be this close for the drill to start. */
	public static final double DRILL_TRIGGER_RANGE = 3.0D;
	/** Reach of each drill hit (from the goblin's position). */
	private static final double DRILL_REACH = 3.5D;
	/** Minimum cosine between the facing direction and a player (0.5 = a 120 degree cone). */
	private static final double DRILL_CONE_COS = 0.5D;
	private static final double DRILL_KNOCKBACK = 0.15D;
	private static final RawAnimation DRILL = RawAnimation.begin().thenPlay("drill");
	private static final TrackedData<Boolean> DRILLING =
		DataTracker.registerData(GreatGoblinMinerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	public GreatGoblinMinerEntity(EntityType<? extends GreatGoblinMinerEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 40;
	}

	/**
	 * Base stats for level 50-65 players: survives ~5 hits of ~170. Damage is vanilla-scale because Prominence
	 * multiplies mob damage by the player's level (base 4 measured ~100 after 20 armor on hard).
	 */
	public static DefaultAttributeContainer.Builder createGreatGoblinMinerAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 800.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.26D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 10.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6D);
	}

	/** Too big for the props: in a camp it only stands guard. */
	@Override
	public boolean isCampGuardOnly() {
		return true;
	}

	@Override
	protected void initGoals() {
		super.initGoals();
		goalSelector.add(1, new GreatGoblinMinerDrillGoal(this));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(DRILLING, false);
	}

	public boolean isDrilling() {
		return dataTracker.get(DRILLING);
	}

	public void setDrilling(boolean drilling) {
		dataTracker.set(DRILLING, drilling);
	}

	/**
	 * One hit of the drill: damages every player in a cone in front of the goblin (facing {@code yaw}) and pushes
	 * them back slightly. Server only.
	 */
	public void drillHit(float yaw) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		double dirX = -MathHelper.sin(yaw * MathHelper.RADIANS_PER_DEGREE);
		double dirZ = MathHelper.cos(yaw * MathHelper.RADIANS_PER_DEGREE);
		float damage = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * DRILL_DAMAGE_FACTOR;
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DRILL_DAMAGE_TYPE), this);
		Box area = getBoundingBox().expand(DRILL_REACH, 1.0D, DRILL_REACH);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance > DRILL_REACH) {
				continue;
			}
			// Players standing inside the goblin's own hitbox count as in front of it.
			if (distance > 0.6D && (dx * dirX + dz * dirZ) / distance < DRILL_CONE_COS) {
				continue;
			}
			if (ManaDamage.damage(player, source, damage, getManaShare())) {
				double resistance = 1.0D - player.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
				if (resistance > 0.0D) {
					player.addVelocity(dirX * DRILL_KNOCKBACK * resistance, 0.0D, dirZ * DRILL_KNOCKBACK * resistance);
					player.velocityModified = true;
				}
				world.spawnParticles(ParticleTypes.CRIT, player.getX(), player.getBodyY(0.5D), player.getZ(),
					10, 0.3D, 0.3D, 0.3D, 0.2D);
			}
		}

		double tipX = getX() + dirX * 1.6D;
		double tipZ = getZ() + dirZ * 1.6D;
		world.spawnParticles(ParticleTypes.SMOKE, tipX, getBodyY(0.45D), tipZ, 6, 0.25D, 0.15D, 0.25D, 0.02D);
		world.spawnParticles(ParticleTypes.CRIT, tipX, getBodyY(0.45D), tipZ, 8, 0.3D, 0.2D, 0.3D, 0.3D);
		world.playSound(null, tipX, getBodyY(0.45D), tipZ, SoundEvents.ENTITY_ZOMBIE_ATTACK_IRON_DOOR,
			getSoundCategory(), 0.6F, 1.4F + random.nextFloat() * 0.2F);
	}

	/** Engine start and growl that warn players before the drill. */
	public void playDrillWarning() {
		playSound(SoundEvents.BLOCK_PISTON_EXTEND, 1.2F, 0.5F);
		playSound(SoundEvents.ENTITY_ZOMBIE_AMBIENT, 1.4F, 0.5F);
	}

	/** Engine noise while drilling. */
	public void playDrillLoop() {
		playSound(SoundEvents.BLOCK_PISTON_CONTRACT, 0.6F, 0.6F + random.nextFloat() * 0.2F);
	}

	// Placeholder sounds: the goblin ones (vanilla zombie), deeper.
	@Override
	public float getSoundPitch() {
		return (random.nextFloat() - random.nextFloat()) * 0.1F + 0.65F;
	}

	@Override
	protected float getSoundVolume() {
		return 1.4F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_ZOMBIE_STEP, 0.35F, 0.65F);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		super.registerControllers(controllers);
		controllers.add(new AnimationController<>(this, "drill", 2, state -> {
			if (isDrilling()) {
				return state.setAndContinue(DRILL);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
