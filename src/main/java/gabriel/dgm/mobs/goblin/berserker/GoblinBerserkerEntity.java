package gabriel.dgm.mobs.goblin.berserker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.effects.ModEffects;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SpawnReason;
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
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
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
 * Goblin Berserker: miniboss of the first floor, fought alone by a pair of players in its own room. A huge goblin
 * with an axe in each hand. Every special attack is telegraphed and can be avoided:
 * <ul>
 *   <li><b>Cross slashes</b> ({@link GoblinBerserkerMeleeGoal}): alternates the axes; every third hit is a
 *       telegraphed X slash that misses if the target backs off and otherwise applies Bleeding.</li>
 *   <li><b>Whirlwind</b> ({@link GoblinBerserkerWhirlwindGoal}): raises the axes and growls, spins for 3 s walking
 *       slowly and hitting everyone around, then stays dizzy for 2 s taking +50% damage (the DPS window).</li>
 *   <li><b>Boomerang axe</b> ({@link GoblinBerserkerThrowGoal}, {@link BerserkerAxeEntity}): throws its left axe
 *       at the farthest player; it flies straight, comes back and hits on both ways.</li>
 *   <li><b>Crushing leap</b> ({@link GoblinBerserkerLeapGoal}): a red circle marks where it will land 1.2 s later.</li>
 *   <li><b>Rage</b> ({@link GoblinBerserkerRoarGoal}): below 50% health it roars once (push and Slowness), its eyes
 *       glow red, it hits faster, spins more often and calls two goblin warriors.</li>
 * </ul>
 * None of its attacks hurt the mod's own mobs. Every attack derives from {@code attack_damage}, so the "Damage" stat
 * of a spawn tunes them all together.
 */
public class GoblinBerserkerEntity extends GoblinEntity {
	public static final RegistryKey<DamageType> CROSS_SLASH_DAMAGE_TYPE = damageType("goblin_berserker_cross_slash");
	public static final RegistryKey<DamageType> WHIRLWIND_DAMAGE_TYPE = damageType("goblin_berserker_whirlwind");
	public static final RegistryKey<DamageType> BLEED_DAMAGE_TYPE = damageType("goblin_berserker_bleed");
	public static final RegistryKey<DamageType> AXE_DAMAGE_TYPE = damageType("goblin_berserker_axe");
	public static final RegistryKey<DamageType> LEAP_DAMAGE_TYPE = damageType("goblin_berserker_leap");

	/** Set to false to disable the two goblin warriors called by the rage roar. */
	public static final boolean REINFORCEMENTS_ENABLED = true;
	private static final int REINFORCEMENT_COUNT = 2;
	/** Below this fraction of its max health the berserker enrages. */
	private static final float RAGE_HEALTH_FRACTION = 0.5F;

	/** X slash damage = attack_damage x this factor. */
	private static final float CROSS_SLASH_DAMAGE_FACTOR = 1.3F;
	/** Damage of each whirlwind hit = attack_damage x this factor. */
	private static final float WHIRLWIND_DAMAGE_FACTOR = 0.6F;
	/** Damage of each bleeding tick (once per second) = attack_damage x this factor. */
	private static final float BLEED_DAMAGE_FACTOR = 0.1F;
	/** Damage the berserker takes while dizzy is multiplied by this. */
	private static final float DIZZY_DAMAGE_TAKEN_FACTOR = 1.5F;
	public static final int BLEED_TICKS = 80;
	public static final double WHIRLWIND_RADIUS = 3.0D;
	private static final double WHIRLWIND_KNOCKBACK = 0.9D;
	private static final double WHIRLWIND_LIFT = 0.25D;
	/** Boomerang axe damage (each way) = attack_damage x this factor. */
	public static final float AXE_DAMAGE_FACTOR = 0.8F;
	/** Leap impact damage = attack_damage x this factor. */
	private static final float LEAP_DAMAGE_FACTOR = 1.0F;
	public static final float LEAP_RADIUS = 3.5F;
	private static final double LEAP_KNOCKBACK = 1.2D;
	private static final double LEAP_LIFT = 0.5D;
	public static final double ROAR_RADIUS = 8.0D;
	private static final double ROAR_KNOCKBACK = 1.0D;
	private static final double ROAR_LIFT = 0.3D;
	private static final int ROAR_SLOWNESS_TICKS = 40;
	/** Ranged attacks (axe, leap) aim at the farthest player between these distances. */
	public static final double FAR_MIN = 6.0D;
	public static final double FAR_MAX = 16.0D;

	/** What the berserker is doing, synced to the client for the animations. */
	public enum State {
		NONE, CROSS_SLASH, WHIRLWIND_WINDUP, WHIRLWIND, DIZZY, THROW, LEAP, LAND, ROAR;

		private static final State[] VALUES = values();

		static State byId(byte id) {
			return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
		}
	}

	private static final TrackedData<Byte> STATE =
		DataTracker.registerData(GoblinBerserkerEntity.class, TrackedDataHandlerRegistry.BYTE);
	/** Hand of the next normal hit; flipped when a swing ends, so the client always has it before the swing. */
	private static final TrackedData<Boolean> LEFT_HAND =
		DataTracker.registerData(GoblinBerserkerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	/** The left axe is flying (hidden from the model, only right-hand hits). Never saved: the axe is not either. */
	private static final TrackedData<Boolean> AXE_THROWN =
		DataTracker.registerData(GoblinBerserkerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	/** Below 50% health: red eyes, faster hits, more whirlwinds. */
	private static final TrackedData<Boolean> ENRAGED =
		DataTracker.registerData(GoblinBerserkerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	private static final RawAnimation ATTACK_LEFT = RawAnimation.begin().thenPlay("attack_left");
	private static final RawAnimation CROSS_SLASH = RawAnimation.begin().thenPlay("cross_slash");
	private static final RawAnimation WHIRLWIND_WINDUP = RawAnimation.begin().thenPlayAndHold("whirlwind_windup");
	private static final RawAnimation WHIRLWIND = RawAnimation.begin().thenLoop("whirlwind");
	private static final RawAnimation DIZZY = RawAnimation.begin().thenLoop("dizzy");
	private static final RawAnimation THROW = RawAnimation.begin().thenPlay("throw");
	private static final RawAnimation LEAP = RawAnimation.begin().thenPlayAndHold("leap");
	private static final RawAnimation LAND = RawAnimation.begin().thenPlay("land");
	private static final RawAnimation ROAR = RawAnimation.begin().thenPlay("roar");
	private static final String ENRAGED_NBT_KEY = "BerserkerEnraged";
	private static final String ROARED_NBT_KEY = "BerserkerRoared";
	private static final String REINFORCEMENTS_NBT_KEY = "BerserkerReinforcements";

	/** Entities bleeding because of this berserker, with the age (of the berserker) when the bleeding ends. */
	private final Map<UUID, Integer> bleeding = new HashMap<>();
	private boolean wasSwinging;
	private boolean roared;
	/** Goblin warriors called by the roar; removed if the berserker is killed or discarded. */
	private final List<UUID> reinforcements = new ArrayList<>();
	private BerserkerAxeEntity thrownAxe;

	public GoblinBerserkerEntity(EntityType<? extends GoblinBerserkerEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 100;
	}

	private static RegistryKey<DamageType> damageType(String path) {
		return RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, path));
	}

	/**
	 * Base stats for a pair of level 50-65 players: survives ~20 hits of ~170. Damage is vanilla-scale because
	 * Prominence multiplies mob damage by the player's level (about 120 per hit at level 50 on hard, before armor).
	 */
	public static DefaultAttributeContainer.Builder createGoblinBerserkerAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 3500.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.26D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 10.0D)
			.add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 2.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.9D);
	}

	/** Too big for the props: in a camp it only stands guard. */
	@Override
	public boolean isCampGuardOnly() {
		return true;
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(0, new GoblinBerserkerRoarGoal(this));
		goalSelector.add(1, new GoblinBerserkerWhirlwindGoal(this));
		goalSelector.add(1, new GoblinBerserkerThrowGoal(this));
		goalSelector.add(1, new GoblinBerserkerLeapGoal(this));
		goalSelector.add(2, new GoblinBerserkerMeleeGoal(this));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(STATE, (byte) State.NONE.ordinal());
		dataTracker.startTracking(LEFT_HAND, false);
		dataTracker.startTracking(AXE_THROWN, false);
		dataTracker.startTracking(ENRAGED, false);
	}

	public boolean isAxeThrown() {
		return dataTracker.get(AXE_THROWN);
	}

	public boolean isEnraged() {
		return dataTracker.get(ENRAGED);
	}

	public boolean hasRoared() {
		return roared;
	}

	/** The farthest visible player between {@link #FAR_MIN} and {@link #FAR_MAX} blocks, or {@code null}. */
	public PlayerEntity findFarthestPlayer() {
		PlayerEntity farthest = null;
		double best = FAR_MIN * FAR_MIN;
		for (PlayerEntity player : getWorld().getEntitiesByClass(PlayerEntity.class,
				getBoundingBox().expand(FAR_MAX), EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double distance = squaredDistanceTo(player);
			if (player.isAlive() && distance >= best && distance <= FAR_MAX * FAR_MAX
					&& getVisibilityCache().canSee(player)) {
				best = distance;
				farthest = player;
			}
		}
		return farthest;
	}

	public State getState() {
		return State.byId(dataTracker.get(STATE));
	}

	public void setState(State state) {
		dataTracker.set(STATE, (byte) state.ordinal());
	}

	// ------------------------------------------------------------------ attacks

	/** Normal hit with the axe of the current hand (the animation alternates them). */
	public void swingAxe(LivingEntity target) {
		swingHand(Hand.MAIN_HAND);
		tryAttack(target);
	}

	/** Resolves the X slash on its target: extra damage and Bleeding. Server only. */
	public void crossSlash(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || !canHurt(target)) {
			return;
		}
		float damage = attackDamage() * CROSS_SLASH_DAMAGE_FACTOR;
		if (ManaDamage.damage(target, source(world, CROSS_SLASH_DAMAGE_TYPE), damage, getManaShare())) {
			target.addStatusEffect(new StatusEffectInstance(ModEffects.BLEEDING, BLEED_TICKS, 0), this);
			bleeding.put(target.getUuid(), age + BLEED_TICKS);
		}
		world.spawnParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getBodyY(0.5D), target.getZ(),
			2, 0.3D, 0.3D, 0.3D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, getSoundCategory(),
			1.4F, 0.6F);
		world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT,
			getSoundCategory(), 1.0F, 0.7F);
	}

	/** One hit of the whirlwind: damages and pushes away every player in {@link #WHIRLWIND_RADIUS}. Server only. */
	public void whirlwindHit() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		float damage = attackDamage() * WHIRLWIND_DAMAGE_FACTOR;
		DamageSource source = source(world, WHIRLWIND_DAMAGE_TYPE);
		Box area = getBoundingBox().expand(WHIRLWIND_RADIUS, 1.0D, WHIRLWIND_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance > WHIRLWIND_RADIUS + getWidth() / 2.0D) {
				continue;
			}
			if (ManaDamage.damage(player, source, damage, getManaShare())) {
				pushAway(player, dx, dz, distance, WHIRLWIND_KNOCKBACK, WHIRLWIND_LIFT);
			}
		}
		for (int i = 0; i < 4; i++) {
			double angle = (age * 0.6D) + i * Math.PI / 2.0D;
			world.spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + Math.cos(angle) * 2.0D, getY() + 1.2D,
				getZ() + Math.sin(angle) * 2.0D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
		}
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, getSoundCategory(),
			1.2F, 0.5F + random.nextFloat() * 0.2F);
	}

	/** Throws the left axe at {@code target} (boomerang, see {@link BerserkerAxeEntity}). Server only. */
	public void throwAxe(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || isAxeThrown()) {
			return;
		}
		BerserkerAxeEntity axe = new BerserkerAxeEntity(world, this, attackDamage() * AXE_DAMAGE_FACTOR);
		Vec3d from = getHandPos();
		axe.refreshPositionAndAngles(from.x, from.y, from.z, getYaw(), 0.0F);
		axe.launchTowards(target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D));
		world.spawnEntity(axe);
		thrownAxe = axe;
		dataTracker.set(AXE_THROWN, true);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_THROW, getSoundCategory(), 1.4F, 0.6F);
	}

	/** Called by the axe when it is back in the hand (or lost). */
	public void onAxeReturned() {
		thrownAxe = null;
		dataTracker.set(AXE_THROWN, false);
	}

	/** Where the left hand is, roughly: where the axe leaves and comes back to. */
	public Vec3d getHandPos() {
		float yaw = bodyYaw * ((float) Math.PI / 180.0F);
		double side = 0.7D;
		return new Vec3d(getX() + Math.cos(yaw) * side, getY() + 1.3D, getZ() + Math.sin(yaw) * side);
	}

	/** Landing of the crushing leap: damages and pushes away every player in {@link #LEAP_RADIUS}. Server only. */
	public void leapImpact() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		float damage = attackDamage() * LEAP_DAMAGE_FACTOR;
		DamageSource source = source(world, LEAP_DAMAGE_TYPE);
		Box area = getBoundingBox().expand(LEAP_RADIUS, 1.5D, LEAP_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance > LEAP_RADIUS) {
				continue;
			}
			if (ManaDamage.damage(player, source, damage, getManaShare())) {
				pushAway(player, dx, dz, distance, LEAP_KNOCKBACK, LEAP_LIFT);
			}
		}
		BlockState ground = world.getBlockState(getBlockPos().down());
		if (!ground.isAir()) {
			world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground),
				getX(), getY() + 0.1D, getZ(), 100, LEAP_RADIUS * 0.4D, 0.1D, LEAP_RADIUS * 0.4D, 0.2D);
		}
		world.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.2D, getZ(), 2, 0.5D, 0.0D, 0.5D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_IRON_GOLEM_ATTACK, getSoundCategory(),
			1.6F, 0.5F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, getSoundCategory(),
			0.7F, 1.1F);
	}

	/** Rage roar: pushes away and slows every player around, then calls the reinforcements. Server only. */
	public void roar() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		roared = true;
		Box area = getBoundingBox().expand(ROAR_RADIUS, 2.0D, ROAR_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance > ROAR_RADIUS) {
				continue;
			}
			pushAway(player, dx, dz, distance, ROAR_KNOCKBACK, ROAR_LIFT);
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ROAR_SLOWNESS_TICKS, 0), this);
		}
		world.spawnParticles(ParticleTypes.SONIC_BOOM, getX(), getY() + getHeight() * 0.7D, getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
		world.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.3D, getZ(), 40, 2.0D, 0.1D, 2.0D, 0.15D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_RAVAGER_ROAR, getSoundCategory(), 2.0F, 0.6F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, getSoundCategory(),
			0.4F, 0.7F);
		if (REINFORCEMENTS_ENABLED) {
			summonReinforcements(world);
		}
	}

	private void summonReinforcements(ServerWorld world) {
		float yaw = bodyYaw * ((float) Math.PI / 180.0F);
		for (int i = 0; i < REINFORCEMENT_COUNT; i++) {
			double side = (i % 2 == 0 ? 1.0D : -1.0D) * 2.5D;
			double x = getX() + Math.cos(yaw) * side;
			double z = getZ() + Math.sin(yaw) * side;
			GoblinEntity goblin = ModMobs.GOBLIN.create(world);
			if (goblin == null) {
				continue;
			}
			goblin.refreshPositionAndAngles(x, getY(), z, getYaw(), 0.0F);
			if (!world.isSpaceEmpty(goblin)) {
				goblin.refreshPositionAndAngles(getX(), getY(), getZ(), getYaw(), 0.0F);
			}
			goblin.initialize(world, world.getLocalDifficulty(goblin.getBlockPos()), SpawnReason.MOB_SUMMONED, null,
				null);
			// Same floor as the Berserker: they scale like the camp's own mobs.
			goblin.applyFloorScaling(getDungeonFloor(), DungeonManager.getInstance().getFloorScaling());
			goblin.setTarget(getTarget());
			if (getCampArea() != null) {
				// In a camp, the warriors do not path out of it either (they are not camp members: no teleport).
				goblin.setCampLeash(getCampArea(), getCampHome(), isCampGuardOnly());
			}
			world.spawnEntity(goblin);
			reinforcements.add(goblin.getUuid());
			world.spawnParticles(ParticleTypes.POOF, goblin.getX(), goblin.getY() + 0.5D, goblin.getZ(), 15,
				0.3D, 0.4D, 0.3D, 0.02D);
		}
	}

	private void pushAway(LivingEntity entity, double dx, double dz, double distance, double strength, double lift) {
		double resistance = 1.0D - entity.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
		if (resistance <= 0.0D) {
			return;
		}
		if (distance < 0.01D) {
			dx = getRotationVector().x;
			dz = getRotationVector().z;
			distance = Math.max(0.01D, Math.sqrt(dx * dx + dz * dz));
		}
		entity.addVelocity(dx / distance * strength * resistance, lift * resistance,
			dz / distance * strength * resistance);
		entity.velocityModified = true;
	}

	private float attackDamage() {
		return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
	}

	DamageSource source(ServerWorld world, RegistryKey<DamageType> type) {
		return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type), this);
	}

	/** Never hurts the mod's own mobs (e.g. a goblin it targets out of revenge). */
	private static boolean canHurt(LivingEntity target) {
		return target.isAlive() && !ModMobs.isModEntity(Registries.ENTITY_TYPE.getId(target.getType()));
	}

	// ------------------------------------------------------------------ warnings and feedback

	/** Growl and blade scrape before the X slash. */
	public void playCrossSlashWarning() {
		playSound(SoundEvents.ENTITY_ZOMBIE_AMBIENT, 1.6F, 0.45F);
		playSound(SoundEvents.ITEM_AXE_SCRAPE, 1.2F, 0.6F);
	}

	/** Deep growl while it raises the axes before the whirlwind. */
	public void playWhirlwindWarning() {
		playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.0F, 1.4F);
	}

	/** Dizzy sound after the whirlwind. */
	public void playDizzySound() {
		playSound(SoundEvents.ENTITY_ZOMBIE_VILLAGER_CONVERTED, 0.6F, 1.6F);
	}

	// ------------------------------------------------------------------ ticking

	@Override
	public void tick() {
		super.tick();
		if (getWorld().isClient) {
			return;
		}
		// Swap the hand once a swing has finished, so the next swing already has the right side synced.
		if (isAxeThrown()) {
			// Only the right axe while the left one flies; the axe may also be gone (chunk unloaded, etc.).
			dataTracker.set(LEFT_HAND, false);
			if (thrownAxe == null || thrownAxe.isRemoved()) {
				onAxeReturned();
			}
		} else if (wasSwinging && !handSwinging) {
			dataTracker.set(LEFT_HAND, !dataTracker.get(LEFT_HAND));
		}
		wasSwinging = handSwinging;

		if (age % 20 == 0 && !bleeding.isEmpty() && getWorld() instanceof ServerWorld world) {
			tickBleeding(world);
		}
		if (getState() == State.DIZZY && age % 4 == 0 && getWorld() instanceof ServerWorld world) {
			double angle = age * 0.4D;
			world.spawnParticles(ParticleTypes.CRIT, getX() + Math.cos(angle) * 0.6D, getY() + getHeight() + 0.2D,
				getZ() + Math.sin(angle) * 0.6D, 2, 0.05D, 0.05D, 0.05D, 0.0D);
		}
	}

	private void tickBleeding(ServerWorld world) {
		float damage = attackDamage() * BLEED_DAMAGE_FACTOR;
		DamageSource source = source(world, BLEED_DAMAGE_TYPE);
		Iterator<Map.Entry<UUID, Integer>> it = bleeding.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			Entity entity = world.getEntity(entry.getKey());
			if (age > entry.getValue() || !(entity instanceof LivingEntity living) || !living.isAlive()
					|| !living.hasStatusEffect(ModEffects.BLEEDING)) {
				it.remove();
				continue;
			}
			ManaDamage.damage(living, source, damage, getManaShare());
			world.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, living.getX(), living.getBodyY(0.6D), living.getZ(),
				2, 0.2D, 0.2D, 0.2D, 0.0D);
		}
	}

	/** Takes +50% damage while dizzy after the whirlwind. */
	@Override
	public boolean damage(DamageSource source, float amount) {
		if (!getWorld().isClient && getState() == State.DIZZY) {
			amount *= DIZZY_DAMAGE_TAKEN_FACTOR;
			if (getWorld() instanceof ServerWorld world) {
				world.spawnParticles(ParticleTypes.ENCHANTED_HIT, getX(), getBodyY(0.6D), getZ(), 6,
					0.4D, 0.4D, 0.4D, 0.1D);
			}
		}
		boolean damaged = super.damage(source, amount);
		if (damaged && !getWorld().isClient && !isEnraged() && isAlive()
				&& getHealth() < getMaxHealth() * RAGE_HEALTH_FRACTION) {
			dataTracker.set(ENRAGED, true);
		}
		return damaged;
	}

	/** Killed or discarded (not unloaded): its reinforcements and its flying axe vanish too, without loot. */
	@Override
	public void remove(RemovalReason reason) {
		if ((reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED)
				&& getWorld() instanceof ServerWorld world) {
			dismissReinforcements(world);
			if (thrownAxe != null) {
				thrownAxe.discard();
			}
		}
		super.remove(reason);
	}

	/** The summoned warriors vanish without loot. */
	private void dismissReinforcements(ServerWorld world) {
		for (UUID uuid : reinforcements) {
			Entity goblin = world.getEntity(uuid);
			if (goblin != null && goblin.isAlive()) {
				world.spawnParticles(ParticleTypes.POOF, goblin.getX(), goblin.getY() + 0.5D, goblin.getZ(), 15,
					0.3D, 0.4D, 0.3D, 0.02D);
				goblin.discard();
			}
		}
		reinforcements.clear();
	}

	/**
	 * Camp combat reset (nobody left in its camp): the fight starts over. No rage (it can roar again), the
	 * reinforcements vanish, the bleeding stops and the flying axe comes back to its hand.
	 */
	@Override
	public void onCampCombatReset() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		dismissReinforcements(world);
		bleeding.clear();
		if (thrownAxe != null) {
			thrownAxe.discard();
		}
		onAxeReturned();
		dataTracker.set(ENRAGED, false);
		roared = false;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean(ENRAGED_NBT_KEY, isEnraged());
		nbt.putBoolean(ROARED_NBT_KEY, roared);
		NbtList list = new NbtList();
		for (UUID uuid : reinforcements) {
			list.add(NbtHelper.fromUuid(uuid));
		}
		nbt.put(REINFORCEMENTS_NBT_KEY, list);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		dataTracker.set(ENRAGED, nbt.getBoolean(ENRAGED_NBT_KEY));
		roared = nbt.getBoolean(ROARED_NBT_KEY);
		reinforcements.clear();
		for (NbtElement element : nbt.getList(REINFORCEMENTS_NBT_KEY, NbtElement.INT_ARRAY_TYPE)) {
			reinforcements.add(NbtHelper.toUuid(element));
		}
	}

	@Override
	public boolean canHaveStatusEffect(StatusEffectInstance effect) {
		if (effect.getEffectType() == ModEffects.BLEEDING || effect.getEffectType() == ModEffects.ROOTED) {
			return false;
		}
		return super.canHaveStatusEffect(effect);
	}

	// ------------------------------------------------------------------ sounds (placeholders: deep zombie)

	@Override
	public float getSoundPitch() {
		return (random.nextFloat() - random.nextFloat()) * 0.1F + 0.55F;
	}

	@Override
	protected float getSoundVolume() {
		return 1.6F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_ZOMBIE_STEP, 0.4F, 0.55F);
	}

	// ------------------------------------------------------------------ animations

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state ->
			state.setAndContinue(state.isMoving() && getState() == State.NONE ? WALK : IDLE)));
		controllers.add(new AnimationController<>(this, "attack", 1, state -> {
			if (handSwinging && getState() == State.NONE) {
				return state.setAndContinue(dataTracker.get(LEFT_HAND) ? ATTACK_LEFT : ATTACK);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
		controllers.add(new AnimationController<>(this, "ability", 3, state -> {
			RawAnimation animation = switch (getState()) {
				case CROSS_SLASH -> CROSS_SLASH;
				case WHIRLWIND_WINDUP -> WHIRLWIND_WINDUP;
				case WHIRLWIND -> WHIRLWIND;
				case DIZZY -> DIZZY;
				case THROW -> THROW;
				case LEAP -> LEAP;
				case LAND -> LAND;
				case ROAR -> ROAR;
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
