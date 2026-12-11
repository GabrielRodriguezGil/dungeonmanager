package gabriel.dgm.mobs.goblin.greatgoblin;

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
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Tank of the goblin camps (2-3 per camp): big, slow and tough melee goblin with a club. A camp leader is a Great
 * Goblin with more health and a custom name, set from the Stats tab of its spawn.
 * <p>
 * Besides its normal hits it performs a ground slam ({@link GreatGoblinSlamGoal}) every few seconds when a player is
 * close: after a short wind-up it damages and knocks back every player around it, never the mod's own mobs. Both
 * the hits and the slam use {@code attack_damage}, so the "Damage" stat of a spawn tunes them together.
 */
public class GreatGoblinEntity extends GoblinEntity {
	public static final RegistryKey<DamageType> SLAM_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "great_goblin_slam"));
	/** Slam damage = attack_damage x this factor. */
	private static final float SLAM_DAMAGE_FACTOR = 1.0F;
	public static final double SLAM_RADIUS = 4.0D;
	private static final double SLAM_KNOCKBACK = 1.2D;
	private static final double SLAM_LIFT = 0.4D;
	private static final RawAnimation SLAM = RawAnimation.begin().thenPlay("slam");
	private static final TrackedData<Boolean> SLAMMING =
		DataTracker.registerData(GreatGoblinEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	public GreatGoblinEntity(EntityType<? extends GreatGoblinEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 40;
	}

	/**
	 * Base stats for level 50-65 players: survives ~6 hits of ~170. Damage is vanilla-scale because Prominence
	 * multiplies mob damage by the player's level (about 103 per hit at level 50 on hard, before armor). Kept low
	 * because several of them fight together.
	 */
	public static DefaultAttributeContainer.Builder createGreatGoblinAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 1000.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 8.0D)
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
		goalSelector.add(1, new GreatGoblinSlamGoal(this));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(SLAMMING, false);
	}

	public boolean isSlamming() {
		return dataTracker.get(SLAMMING);
	}

	public void setSlamming(boolean slamming) {
		dataTracker.set(SLAMMING, slamming);
	}

	/** Impact of the ground slam: damages and pushes away every player in {@link #SLAM_RADIUS}. Server only. */
	public void slam() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		float damage = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * SLAM_DAMAGE_FACTOR;
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(SLAM_DAMAGE_TYPE), this);
		Box area = getBoundingBox().expand(SLAM_RADIUS, 1.5D, SLAM_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance > SLAM_RADIUS) {
				continue;
			}
			if (ManaDamage.damage(player, source, damage, getManaShare())) {
				double resistance = 1.0D - player.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
				if (resistance > 0.0D) {
					if (distance < 0.01D) {
						dx = getRotationVector().x;
						dz = getRotationVector().z;
						distance = Math.max(0.01D, Math.sqrt(dx * dx + dz * dz));
					}
					player.addVelocity(dx / distance * SLAM_KNOCKBACK * resistance, SLAM_LIFT * resistance,
						dz / distance * SLAM_KNOCKBACK * resistance);
					player.velocityModified = true;
				}
			}
		}

		BlockState ground = world.getBlockState(getBlockPos().down());
		if (!ground.isAir()) {
			world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground),
				getX(), getY() + 0.1D, getZ(), 80, SLAM_RADIUS * 0.4D, 0.1D, SLAM_RADIUS * 0.4D, 0.15D);
		}
		world.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.2D, getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_IRON_GOLEM_ATTACK, getSoundCategory(),
			1.5F, 0.6F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, getSoundCategory(),
			0.5F, 1.3F);
	}

	/** Deep growl that warns players before the slam. */
	public void playSlamWarning() {
		playSound(SoundEvents.ENTITY_ZOMBIE_AMBIENT, 1.6F, 0.5F);
	}

	// Placeholder sounds: the goblin ones (vanilla zombie), deeper.
	@Override
	public float getSoundPitch() {
		return (random.nextFloat() - random.nextFloat()) * 0.1F + 0.7F;
	}

	@Override
	protected float getSoundVolume() {
		return 1.4F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_ZOMBIE_STEP, 0.3F, 0.7F);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		super.registerControllers(controllers);
		controllers.add(new AnimationController<>(this, "slam", 2, state -> {
			if (isSlamming()) {
				return state.setAndContinue(SLAM);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
