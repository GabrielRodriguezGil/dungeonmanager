package gabriel.dgm.mobs.chitine;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.effects.ModEffects;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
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
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Chitine (floor 5, fase 42): a thin, hunched, four-armed cave creature that lives in big camps of its own kind. The two
 * lower hands carry daggers.
 * <ul>
 *   <li><b>Slash</b> ({@link ChitineMeleeGoal}): normal dagger hit, one every 1.5 s.</li>
 *   <li><b>Silk ambush</b> ({@link ChitineAmbushGoal}): spits a silk thread that never misses and roots its target,
 *       leaps next to it and cuts three times, causing Bleeding.</li>
 *   <li><b>Dagger throw</b> ({@link ChitineDaggerThrowGoal}, {@link ChitineDaggerEntity}): when the target is out of
 *       reach and the ambush is not available.</li>
 * </ul>
 * Every attack is attack_damage x a factor, so the "Damage" stat of a spawn tunes them all. It never hurts the mod's
 * own mobs.
 */
public class ChitineEntity extends DungeonMobEntity {
	public static final RegistryKey<DamageType> SLASH_DAMAGE_TYPE = damageType("chitine_slash");
	public static final RegistryKey<DamageType> FLURRY_DAMAGE_TYPE = damageType("chitine_flurry");
	public static final RegistryKey<DamageType> BLEED_DAMAGE_TYPE = damageType("chitine_bleed");

	private static final float SLASH_DAMAGE_FACTOR = 1.0F;
	/** Damage of each cut of the flurry. */
	private static final float FLURRY_DAMAGE_FACTOR = 0.5F;
	/** Damage of each bleeding tick (once per second), the same as the Goblin Berserker's. */
	private static final float BLEED_DAMAGE_FACTOR = 0.1F;
	private static final float DAGGER_DAMAGE_FACTOR = 0.8F;
	private static final int BLEED_TICKS = 80;
	static final int ROOT_TICKS = 30;
	private static final float DAGGER_SPEED = 1.5F;

	private static final DustParticleEffect SILK = new DustParticleEffect(new Vector3f(0.93F, 0.93F, 0.88F), 0.6F);
	private static final int NO_SILK = -1;

	/** What the chitine is doing, synced to the client for the animations. */
	public enum State {
		NONE, SILK, LEAP, FLURRY, THROW;

		private static final State[] VALUES = values();

		static State byId(byte id) {
			return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
		}
	}

	private static final TrackedData<Byte> STATE =
		DataTracker.registerData(ChitineEntity.class, TrackedDataHandlerRegistry.BYTE);
	/** Entity id at the other end of the silk thread ({@link #NO_SILK} = no thread); the client draws it. */
	private static final TrackedData<Integer> SILK_TARGET =
		DataTracker.registerData(ChitineEntity.class, TrackedDataHandlerRegistry.INTEGER);

	private static final RawAnimation SILK_SPIT = RawAnimation.begin().thenPlayAndHold("silk_spit");
	private static final RawAnimation LEAP = RawAnimation.begin().thenPlayAndHold("leap");
	private static final RawAnimation FLURRY = RawAnimation.begin().thenPlay("flurry");
	private static final RawAnimation THROW = RawAnimation.begin().thenPlay("throw");

	/** Entities bleeding because of this chitine, with the age (of the chitine) when the bleeding ends. */
	private final Map<UUID, Integer> bleeding = new HashMap<>();
	/** Age from which the ambush and the dagger throw may start (-1 = not in combat yet). Not saved. */
	private int nextAmbushAge = -1;
	private int nextThrowAge = -1;

	public ChitineEntity(EntityType<? extends ChitineEntity> type, World world) {
		super(type, world);
		experiencePoints = 12;
	}

	/** Base stats: the toughest normal mob of the first stretch (floor 5), above the goblin wolf rider. */
	public static DefaultAttributeContainer.Builder createChitineAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 550.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 28.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 4.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.2D);
	}

	private static RegistryKey<DamageType> damageType(String path) {
		return RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, path));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(STATE, (byte) State.NONE.ordinal());
		dataTracker.startTracking(SILK_TARGET, NO_SILK);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(1, new ChitineAmbushGoal(this));
		goalSelector.add(2, new ChitineDaggerThrowGoal(this));
		goalSelector.add(3, new ChitineMeleeGoal(this));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	public State getState() {
		return State.byId(dataTracker.get(STATE));
	}

	void setState(State state) {
		dataTracker.set(STATE, (byte) state.ordinal());
	}

	int getNextAmbushAge() {
		return nextAmbushAge;
	}

	void setNextAmbushAge(int age) {
		nextAmbushAge = age;
	}

	int getNextThrowAge() {
		return nextThrowAge;
	}

	void setNextThrowAge(int age) {
		nextThrowAge = age;
	}

	/** A living target it may hurt: never the mod's own mobs (e.g. one it targets out of revenge). */
	boolean isValidVictim(LivingEntity target) {
		return target != null && target.isAlive() && !target.isRemoved() && target.getWorld() == getWorld()
			&& EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR.test(target)
			&& !ModMobs.isModEntity(Registries.ENTITY_TYPE.getId(target.getType()));
	}

	// ------------------------------------------------------------------ attacks (server)

	/** Normal dagger hit: attack_damage x 1.0. */
	void slash(LivingEntity target) {
		swingHand(Hand.MAIN_HAND);
		if (getWorld() instanceof ServerWorld world && isValidVictim(target)) {
			ManaDamage.damage(target, source(world, SLASH_DAMAGE_TYPE), attackDamage() * SLASH_DAMAGE_FACTOR,
				getManaShare());
		}
	}

	/** Silk thread: a direct hit that cannot be dodged. No damage, only Rooted. */
	void spitSilk(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		dataTracker.set(SILK_TARGET, target.getId());
		target.addStatusEffect(new StatusEffectInstance(ModEffects.ROOTED, ROOT_TICKS, 0, false, false, true), this);
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.COBWEB.getDefaultState()),
			target.getX(), target.getY() + 0.3D, target.getZ(), 25, 0.3D, 0.3D, 0.3D, 0.05D);
		playSound(SoundEvents.ENTITY_LLAMA_SPIT, 1.2F, 0.7F);
		world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_WOOL_PLACE,
			getSoundCategory(), 1.2F, 0.6F);
	}

	void cutSilk() {
		dataTracker.set(SILK_TARGET, NO_SILK);
	}

	/** One cut of the flurry: attack_damage x 0.5 without knockback (it would push the target out of the next cut). */
	void flurryCut(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || !isValidVictim(target)) {
			return;
		}
		if (damageInPlace(target, source(world, FLURRY_DAMAGE_TYPE), attackDamage() * FLURRY_DAMAGE_FACTOR)) {
			target.addStatusEffect(new StatusEffectInstance(ModEffects.BLEEDING, BLEED_TICKS, 0), this);
			bleeding.put(target.getUuid(), age + BLEED_TICKS);
		}
		world.spawnParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getBodyY(0.5D), target.getZ(),
			1, 0.2D, 0.2D, 0.2D, 0.0D);
	}

	/** Whoosh of a flurry cut, also when it misses. */
	void playCut() {
		playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.9F, 1.5F);
	}

	/** Throws a dagger straight at the target: attack_damage x 0.8. */
	void throwDagger(LivingEntity target) {
		ChitineDaggerEntity dagger = new ChitineDaggerEntity(getWorld(), this, attackDamage() * DAGGER_DAMAGE_FACTOR);
		dagger.setPosition(getX(), getY() + 1.1D, getZ());
		Vec3d aim = new Vec3d(target.getX(), target.getBodyY(0.6D), target.getZ()).subtract(dagger.getPos());
		dagger.setVelocity(aim.x, aim.y, aim.z, DAGGER_SPEED, 1.0F);
		getWorld().spawnEntity(dagger);
		playSound(SoundEvents.ITEM_TRIDENT_THROW, 0.9F, 1.6F);
	}

	/** {@link ManaDamage#damage} leaving the target's motion as it was: no knockback. */
	private boolean damageInPlace(LivingEntity target, DamageSource source, float amount) {
		Vec3d velocity = target.getVelocity();
		boolean modified = target.velocityModified;
		boolean hit = ManaDamage.damage(target, source, amount, getManaShare());
		target.setVelocity(velocity);
		target.velocityModified = modified;
		return hit;
	}

	private float attackDamage() {
		return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
	}

	private DamageSource source(ServerWorld world, RegistryKey<DamageType> type) {
		return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type), this);
	}

	// ------------------------------------------------------------------ ticking, fight reset

	@Override
	public void tick() {
		super.tick();
		if (getWorld() instanceof ServerWorld world) {
			// Not during the flurry: a bleeding tick would start the invulnerability window and swallow the next cut.
			if (age % 20 == 0 && !bleeding.isEmpty() && isAlive() && getState() != State.FLURRY) {
				tickBleeding(world);
			}
		} else if (age % 2 == 0) {
			drawSilk();
		}
	}

	/** The effect only shows the icon; the chitine deals the damage, so Prominence scales it like any other hit. */
	private void tickBleeding(ServerWorld world) {
		DamageSource source = source(world, BLEED_DAMAGE_TYPE);
		Iterator<Map.Entry<UUID, Integer>> it = bleeding.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			if (age > entry.getValue() || !(world.getEntity(entry.getKey()) instanceof LivingEntity victim)
					|| !isValidVictim(victim) || !victim.hasStatusEffect(ModEffects.BLEEDING)) {
				it.remove();
				continue;
			}
			damageInPlace(victim, source, attackDamage() * BLEED_DAMAGE_FACTOR);
			world.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, victim.getX(), victim.getBodyY(0.6D), victim.getZ(),
				2, 0.2D, 0.2D, 0.2D, 0.0D);
		}
	}

	/** Client: the thread from the mouth to the target, as a line of particles. */
	private void drawSilk() {
		int id = dataTracker.get(SILK_TARGET);
		Entity target = id == NO_SILK ? null : getWorld().getEntityById(id);
		if (target == null) {
			return;
		}
		Vec3d forward = Vec3d.fromPolar(0.0F, bodyYaw);
		Vec3d mouth = getPos().add(forward.x * 0.6D, 1.35D, forward.z * 0.6D);
		Vec3d thread = new Vec3d(target.getX(), target.getBodyY(0.5D), target.getZ()).subtract(mouth);
		int points = Math.max(2, (int) (thread.length() * 4.0D));
		for (int i = 0; i <= points; i++) {
			Vec3d point = mouth.add(thread.multiply(i / (double) points));
			getWorld().addParticle(SILK, point.x, point.y, point.z, 0.0D, 0.0D, 0.0D);
		}
	}

	/** Camp or patrol combat reset: the bleeding stops and the abilities start from zero (a running one ends itself). */
	@Override
	public void onCampCombatReset() {
		bleeding.clear();
		nextAmbushAge = -1;
		nextThrowAge = -1;
		cutSilk();
		setState(State.NONE);
	}

	// ------------------------------------------------------------------ sounds (placeholders: deep spider)

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_SPIDER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_SPIDER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_SPIDER_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_SPIDER_STEP, 0.15F, 0.8F);
	}

	@Override
	public float getSoundPitch() {
		return super.getSoundPitch() - 0.35F;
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
		controllers.add(new AnimationController<>(this, "ability", 2, state -> {
			RawAnimation animation = switch (getState()) {
				case SILK -> SILK_SPIT;
				case LEAP -> LEAP;
				case FLURRY -> FLURRY;
				case THROW -> THROW;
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
