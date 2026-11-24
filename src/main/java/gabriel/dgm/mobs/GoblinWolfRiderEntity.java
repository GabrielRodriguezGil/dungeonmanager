package gabriel.dgm.mobs;

import gabriel.dgm.DungeonManager;
import net.minecraft.block.BlockState;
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
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Goblin wolf rider (floors 3-5): corridor patroller, a goblin with a spear riding a big grey wolf. Goblin and wolf are
 * one single entity (one GeckoLib model), so there are no mounts to break or dismount. It harasses: hit and run.
 * <ul>
 *   <li><b>Long spear</b> ({@link GoblinWolfRiderMeleeGoal}): thrusts from 3.5 blocks; every 3rd one is a telegraphed
 *       piercing thrust that partly ignores defences, after which it rides away.</li>
 *   <li><b>Retreat</b> ({@link GoblinWolfRiderRetreatGoal}): trots 8-10 blocks away and gets the charge ready.</li>
 *   <li><b>Wolf charge</b> ({@link GoblinWolfRiderChargeGoal}): crouches, then rams in a straight line; running into a
 *       wall stuns it.</li>
 *   <li><b>Pack howl</b> ({@link GoblinWolfRiderHowlGoal}): once below half health, gives Pack Fury to the mod's mobs
 *       around.</li>
 * </ul>
 * Damage is attack_damage x a factor, so the "Damage" stat of a spawn tunes everything. It never hurts the mod's mobs.
 * Its 1.3-block wide box needs corridors at least 2 blocks wide.
 */
public class GoblinWolfRiderEntity extends DungeonMobEntity {
	public static final RegistryKey<DamageType> SPEAR_DAMAGE_TYPE = damageType("goblin_wolf_rider_spear");
	public static final RegistryKey<DamageType> PIERCE_DAMAGE_TYPE = damageType("goblin_wolf_rider_pierce");
	public static final RegistryKey<DamageType> CHARGE_DAMAGE_TYPE = damageType("goblin_wolf_rider_charge");

	private static final float SPEAR_DAMAGE_FACTOR = 1.0F;
	private static final float PIERCE_DAMAGE_FACTOR = 1.3F;
	/** Share of the piercing thrust dealt as a normal hit; the rest ignores armour, enchantments and effects. */
	private static final float PIERCE_NORMAL_SHARE = 0.7F;
	private static final float CHARGE_DAMAGE_FACTOR = 1.6F;
	private static final double CHARGE_KNOCKBACK = 1.4D;
	private static final double CHARGE_LIFT = 0.4D;
	private static final int CHARGE_SLOWNESS_TICKS = 40;
	private static final float HOWL_HEALTH_FRACTION = 0.5F;
	private static final double HOWL_RADIUS = 12.0D;
	private static final int PACK_FURY_TICKS = 160;
	private static final String HOWLED_NBT_KEY = "Howled";

	private static final RawAnimation PIERCE = RawAnimation.begin().thenPlay("pierce");
	private static final RawAnimation CHARGE_WINDUP = RawAnimation.begin().thenPlayAndHold("charge_windup");
	private static final RawAnimation CHARGE = RawAnimation.begin().thenLoop("charge");
	private static final RawAnimation STUNNED = RawAnimation.begin().thenLoop("stunned");
	private static final RawAnimation HOWL = RawAnimation.begin().thenPlay("howl");

	public enum State {
		NONE, PIERCE, CHARGE_WINDUP, CHARGE, STUNNED, HOWL;

		static State byId(int id) {
			State[] values = values();
			return id >= 0 && id < values.length ? values[id] : NONE;
		}
	}

	private static final TrackedData<Byte> STATE =
		DataTracker.registerData(GoblinWolfRiderEntity.class, TrackedDataHandlerRegistry.BYTE);

	private boolean howled;
	/** Set by the melee goal after the piercing thrust: the retreat goal picks it up. */
	private boolean retreatRequested;
	/** Age from which the charge may start (-1 = not in combat yet). Not saved. */
	private int nextChargeAge = -1;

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

	private static RegistryKey<DamageType> damageType(String path) {
		return RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, path));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(STATE, (byte) State.NONE.ordinal());
	}

	public State getState() {
		return State.byId(dataTracker.get(STATE));
	}

	public void setState(State state) {
		dataTracker.set(STATE, (byte) state.ordinal());
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(1, new GoblinWolfRiderHowlGoal(this));
		goalSelector.add(2, new GoblinWolfRiderChargeGoal(this));
		goalSelector.add(2, new GoblinWolfRiderRetreatGoal(this));
		goalSelector.add(3, new GoblinWolfRiderMeleeGoal(this));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.7D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 10.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	// ------------------------------------------------------------------ combat state shared by the goals

	public boolean isRetreatRequested() {
		return retreatRequested;
	}

	public void setRetreatRequested(boolean retreatRequested) {
		this.retreatRequested = retreatRequested;
	}

	public int getNextChargeAge() {
		return nextChargeAge;
	}

	public void setNextChargeAge(int nextChargeAge) {
		this.nextChargeAge = nextChargeAge;
	}

	public boolean hasHowled() {
		return howled;
	}

	public boolean wantsToHowl() {
		return !howled && getHealth() < getMaxHealth() * HOWL_HEALTH_FRACTION;
	}

	// ------------------------------------------------------------------ attacks (server)

	/** Normal spear thrust: attack_damage x 1.0. */
	public void spearHit(LivingEntity target) {
		swingHand(Hand.MAIN_HAND);
		if (getWorld() instanceof ServerWorld world && canHurt(target)) {
			target.damage(source(world, SPEAR_DAMAGE_TYPE), attackDamage() * SPEAR_DAMAGE_FACTOR);
		}
	}

	/** Piercing thrust: attack_damage x 1.3, 70 % as a normal hit and 30 % ignoring armour, enchantments and effects. */
	public void pierceHit(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || !canHurt(target)) {
			return;
		}
		float damage = attackDamage() * PIERCE_DAMAGE_FACTOR;
		boolean hit = target.damage(source(world, SPEAR_DAMAGE_TYPE), damage * PIERCE_NORMAL_SHARE);
		// A raised shield blocks the whole thrust (the first part is blocked, so the second is skipped).
		if (hit || !target.isBlocking()) {
			target.damage(source(world, PIERCE_DAMAGE_TYPE), damage * (1.0F - PIERCE_NORMAL_SHARE));
		}
		playSound(SoundEvents.ITEM_TRIDENT_HIT, 1.0F, 0.8F);
		world.spawnParticles(ParticleTypes.CRIT, target.getX(), target.getBodyY(0.6D), target.getZ(), 10,
			0.3D, 0.3D, 0.3D, 0.2D);
	}

	/** The charging wolf runs into {@code target}: attack_damage x 1.6, a strong push along the charge and Slowness II. */
	public void chargeHit(LivingEntity target, Vec3d direction) {
		if (!(getWorld() instanceof ServerWorld world) || !canHurt(target)) {
			return;
		}
		if (target.damage(source(world, CHARGE_DAMAGE_TYPE), attackDamage() * CHARGE_DAMAGE_FACTOR)) {
			double resistance = 1.0D - target.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
			if (resistance > 0.0D) {
				target.addVelocity(direction.x * CHARGE_KNOCKBACK * resistance, CHARGE_LIFT * resistance,
					direction.z * CHARGE_KNOCKBACK * resistance);
				target.velocityModified = true;
			}
			target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, CHARGE_SLOWNESS_TICKS, 1), this);
		}
		playSound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.7F);
		world.spawnParticles(ParticleTypes.EXPLOSION, target.getX(), target.getBodyY(0.5D), target.getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
	}

	/** Pack howl: Pack Fury to every mod mob around (itself included). Once per fight. */
	public void howl() {
		howled = true;
		playSound(SoundEvents.ENTITY_WOLF_HOWL, 2.0F, 0.7F);
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Box area = getBoundingBox().expand(HOWL_RADIUS);
		for (DungeonMobEntity mob : world.getEntitiesByClass(DungeonMobEntity.class, area, LivingEntity::isAlive)) {
			if (mob.squaredDistanceTo(this) <= HOWL_RADIUS * HOWL_RADIUS) {
				mob.addStatusEffect(new StatusEffectInstance(ModEffects.PACK_FURY, PACK_FURY_TICKS, 0), this);
				world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + mob.getHeight() + 0.3D,
					mob.getZ(), 2, 0.3D, 0.2D, 0.3D, 0.0D);
			}
		}
		world.spawnParticles(ParticleTypes.SONIC_BOOM, getX(), getY() + 1.6D, getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
	}

	private float attackDamage() {
		return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
	}

	private DamageSource source(ServerWorld world, RegistryKey<DamageType> type) {
		return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type), this);
	}

	/** Never hurts the mod's own mobs (e.g. a goblin it targets out of revenge). */
	public static boolean canHurt(LivingEntity target) {
		return target.isAlive() && !ModMobs.isModEntity(Registries.ENTITY_TYPE.getId(target.getType()));
	}

	// ------------------------------------------------------------------ warnings and feedback (server)

	/** Spear pulled back with a metal scrape before the piercing thrust. */
	public void playPierceWarning() {
		playSound(SoundEvents.ITEM_AXE_SCRAPE, 1.2F, 1.3F);
		playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.0F, 0.8F);
	}

	/** Growl and dust under the paws while the wolf crouches before the charge. */
	public void chargeWindupTick(int ticks) {
		if (ticks == 0) {
			playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.8F, 0.6F);
		}
		if (ticks % 3 == 0 && getWorld() instanceof ServerWorld world) {
			BlockState ground = getSteppingBlockState();
			if (!ground.isAir()) {
				world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), getX(), getY() + 0.1D,
					getZ(), 8, 0.6D, 0.05D, 0.6D, 0.1D);
			}
		}
	}

	public void playChargeStart() {
		playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.0F, 1.5F);
	}

	public void playGallop() {
		playSound(SoundEvents.ENTITY_HORSE_GALLOP, 0.8F, 0.8F);
	}

	/** Ran into a wall: a dull thud and a whine. */
	public void playWallHit() {
		playSound(SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 1.0F, 0.6F);
		playSound(SoundEvents.ENTITY_WOLF_WHINE, 1.4F, 0.8F);
	}

	// ------------------------------------------------------------------ ticking, fight reset, NBT

	@Override
	public void tick() {
		super.tick();
		if (getState() == State.STUNNED && age % 4 == 0 && getWorld() instanceof ServerWorld world) {
			double angle = age * 0.4D;
			world.spawnParticles(ParticleTypes.CRIT, getX() + Math.cos(angle) * 0.7D, getY() + 1.4D,
				getZ() + Math.sin(angle) * 0.7D, 2, 0.05D, 0.05D, 0.05D, 0.0D);
		}
	}

	@Override
	public void onCampCombatReset() {
		howled = false;
		retreatRequested = false;
		nextChargeAge = -1;
		setState(State.NONE);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (howled) {
			nbt.putBoolean(HOWLED_NBT_KEY, true);
		}
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		howled = nbt.getBoolean(HOWLED_NBT_KEY);
	}

	// ------------------------------------------------------------------ sounds (placeholders: the wolf's)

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

	// ------------------------------------------------------------------ animations

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state ->
			state.setAndContinue(state.isMoving() && getState() == State.NONE ? WALK : IDLE)));
		controllers.add(new AnimationController<>(this, "attack", 1, state -> {
			if (handSwinging && getState() == State.NONE) {
				return state.setAndContinue(ATTACK);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
		controllers.add(new AnimationController<>(this, "ability", 3, state -> {
			RawAnimation animation = switch (getState()) {
				case PIERCE -> PIERCE;
				case CHARGE_WINDUP -> CHARGE_WINDUP;
				case CHARGE -> CHARGE;
				case STUNNED -> STUNNED;
				case HOWL -> HOWL;
				case NONE -> null;
			};
			if (animation != null) {
				return state.setAndContinue(animation);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
