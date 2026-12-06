package gabriel.dgm.mobs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.joml.Vector3f;

import gabriel.dgm.DungeonManager;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Goblin Devourer ("Chamán devorador"): boss of floor 5 and the end of the goblin stretch, fought by a pair of
 * players in its boss zone. The oldest shaman of the tribe. Every attack is telegraphed and can be avoided.
 * <p>
 * <b>Phase 1, the shaman (fase 30a)</b>: it holds at ~8 blocks without fleeing ({@link GoblinDevourerKeepDistanceGoal})
 * and casts ({@link GoblinDevourerAttackGoal}):
 * <ul>
 *   <li><b>Multiple eruption</b>: a green circle under every player and another one between the two.</li>
 *   <li><b>Brambles</b>: a row of small root circles, marked at once, that burst one after the other from the boss
 *       towards a player and root whoever they catch.</li>
 *   <li><b>Tremor</b>: with someone close, it lifts its staff and marks a big circle around itself.</li>
 *   <li><b>Wandering skulls</b> ({@link WanderingSkullEntity}): it throws 1-2 of the skulls on its back; they chase
 *       slowly, explode on contact or after a while, and a single hit or arrow of a player shoots them down. Their
 *       {@code skull_N} bone is hidden while they fly and grows back {@link #SKULL_RETURN_TICKS} later.</li>
 *   <li><b>Claw swipe</b>: a short, telegraphed hit with knockback when the tank sticks to it.</li>
 *   <li><b>Call of the tribe</b> ({@link GoblinDevourerTribeCallGoal}): once, at 75%, a goblin shaman and a goblin
 *       archer join the fight (same system as the Berserker's reinforcements).</li>
 * </ul>
 * <b>Transition (50%)</b> ({@link GoblinDevourerDevourGoal}): once, 3 s invulnerable: it digs its claw into the ground,
 * pulls out a mana crystal, eats it and roars. It grows ({@link #MUTATED_DIMENSIONS}, synced), mana crystals come out
 * of its back, shoulders and arm, its eyes and magic turn cyan, armour +4 and mana damage +20 points. Until fase 30b
 * the mutated boss keeps the phase 1 attacks. The camp combat reset brings it back to phase 1.
 * <p>
 * None of its attacks hurt the mod's own mobs. Every attack derives from {@code attack_damage}.
 */
public class GoblinDevourerEntity extends GoblinEntity {
	public static final RegistryKey<DamageType> ERUPTION_DAMAGE_TYPE = damageType("goblin_devourer_eruption");
	public static final RegistryKey<DamageType> BRAMBLES_DAMAGE_TYPE = damageType("goblin_devourer_brambles");
	public static final RegistryKey<DamageType> TREMOR_DAMAGE_TYPE = damageType("goblin_devourer_tremor");
	public static final RegistryKey<DamageType> SKULL_DAMAGE_TYPE = damageType("goblin_devourer_skull");
	public static final RegistryKey<DamageType> CLAW_DAMAGE_TYPE = damageType("goblin_devourer_claw");

	/** Set to false to disable the shaman and the archer called at 75%. */
	public static final boolean REINFORCEMENTS_ENABLED = true;
	/** Below this fraction of its max health it calls the tribe (once). */
	public static final float CALL_HEALTH_FRACTION = 0.75F;
	/** Below this fraction of its max health it devours the core and mutates (once). */
	public static final float MUTATE_HEALTH_FRACTION = 0.5F;

	/** Eruption: radius, warning (ticks) and damage = attack_damage x factor. */
	public static final float ERUPTION_RADIUS = 2.5F;
	public static final int ERUPTION_WARMUP = 30;
	public static final float ERUPTION_DAMAGE_FACTOR = 1.0F;
	/** Brambles: circles of this radius every {@link #BRAMBLES_SPACING} blocks up to {@link #BRAMBLES_LENGTH}. */
	public static final float BRAMBLES_RADIUS = 1.0F;
	public static final double BRAMBLES_SPACING = 1.5D;
	public static final double BRAMBLES_LENGTH = 12.0D;
	/** Warning of the first bramble circle; each next one bursts {@link #BRAMBLES_STEP_TICKS} later. */
	public static final int BRAMBLES_WARMUP = 16;
	public static final int BRAMBLES_STEP_TICKS = 3;
	public static final float BRAMBLES_DAMAGE_FACTOR = 0.4F;
	/** Ticks during which a player already hurt by a row of brambles is not hurt again by the same row. */
	private static final int BRAMBLE_HIT_WINDOW = 60;
	/** Tremor: radius around the boss, warning (ticks), damage = attack_damage x factor and push. */
	public static final float TREMOR_RADIUS = 5.0F;
	public static final int TREMOR_WARMUP = 24;
	public static final double TREMOR_TRIGGER_DISTANCE = 4.0D;
	private static final float TREMOR_DAMAGE_FACTOR = 1.2F;
	private static final double TREMOR_KNOCKBACK = 1.2D;
	private static final double TREMOR_LIFT = 0.4D;
	/** Wandering skull explosion damage = attack_damage x this factor. */
	public static final float SKULL_DAMAGE_FACTOR = 0.8F;
	/** Ticks a thrown skull takes to grow back on its stick (20 s). */
	public static final int SKULL_RETURN_TICKS = 400;
	public static final int SKULL_COUNT = 4;
	/** Claw swipe: reach (horizontal, from the boss's edge), damage = attack_damage x factor and push. */
	public static final double SWIPE_REACH = 2.0D;
	private static final float SWIPE_DAMAGE_FACTOR = 1.0F;
	private static final double SWIPE_KNOCKBACK = 1.0D;
	private static final double SWIPE_LIFT = 0.25D;
	/** Roar after devouring the core: push radius and strength (no damage). */
	public static final double ROAR_RADIUS = 6.0D;
	private static final double ROAR_KNOCKBACK = 1.3D;
	private static final double ROAR_LIFT = 0.35D;
	/** Ranged attacks look for players up to this distance. */
	public static final double ATTACK_RANGE = 24.0D;
	/** Mana damage share added once mutated (30 % -> 50 % with the default share). */
	private static final float MUTATED_MANA_BONUS = 0.2F;
	private static final double MUTATED_ARMOR_BONUS = 4.0D;
	private static final UUID MUTATED_ARMOR_ID = UUID.fromString("5d0f2b9a-3c4e-4f7a-9a51-30a0de7d3c30");
	public static final EntityDimensions MUTATED_DIMENSIONS = EntityDimensions.changing(1.8F, 3.2F);
	/** Visual scale of the model once it has grown (the renderer eases into it over {@link #GROW_TICKS}). */
	public static final float MUTATED_MODEL_SCALE = 1.3F;
	private static final int GROW_TICKS = 20;

	/** Green of its phase 1 magic and cyan of the mana core (RGB 0-1). */
	private static final DustParticleEffect GREEN_DUST = new DustParticleEffect(new Vector3f(0.45F, 1.0F, 0.3F), 1.3F);
	private static final DustParticleEffect CYAN_DUST = new DustParticleEffect(new Vector3f(0.25F, 0.95F, 1.0F), 1.4F);

	/** Skull positions on its back, in model pixels: x (+ = its left), height, behind (see the model script). */
	private static final double[][] SKULL_OFFSETS = {
		{-8.5D, 37.5D, 4.5D}, {-13.0D, 30.5D, 4.5D}, {6.5D, 39.5D, 5.0D}, {12.5D, 30.0D, 4.5D}};

	/** What the devourer is doing, synced to the client for the animations. */
	public enum State {
		NONE, SWIPE, ERUPTION, BRAMBLES, SLAM, THROW, CALL, DEVOUR;

		private static final State[] VALUES = values();

		static State byId(byte id) {
			return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
		}
	}

	private static final TrackedData<Byte> STATE =
		DataTracker.registerData(GoblinDevourerEntity.class, TrackedDataHandlerRegistry.BYTE);
	/** Phase 2 (after devouring the core): bigger, crystals, cyan glow. */
	private static final TrackedData<Boolean> MUTATED =
		DataTracker.registerData(GoblinDevourerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	/** Bit N set = skull N+1 is flying or growing back (hidden from the model). Never saved. */
	private static final TrackedData<Byte> SKULLS_GONE =
		DataTracker.registerData(GoblinDevourerEntity.class, TrackedDataHandlerRegistry.BYTE);

	private static final RawAnimation IDLE_MUTATED = RawAnimation.begin().thenLoop("idle_mutated");
	private static final RawAnimation WALK_MUTATED = RawAnimation.begin().thenLoop("walk_mutated");
	private static final RawAnimation CAST_CIRCLE = RawAnimation.begin().thenPlay("cast_circle");
	private static final RawAnimation CAST_BRAMBLES = RawAnimation.begin().thenPlay("cast_brambles");
	private static final RawAnimation SLAM = RawAnimation.begin().thenPlay("slam");
	private static final RawAnimation THROW_SKULL = RawAnimation.begin().thenPlay("throw_skull");
	private static final RawAnimation DEVOUR = RawAnimation.begin().thenPlayAndHold("devour");
	private static final String MUTATED_NBT_KEY = "DevourerMutated";
	private static final String CALLED_NBT_KEY = "DevourerCalled";
	private static final String REINFORCEMENTS_NBT_KEY = "DevourerReinforcements";

	/** The tribe was called (75%). */
	private boolean called;
	/** Goblins called by the tribe call; removed if the devourer is killed, discarded or its fight resets. */
	private final List<UUID> reinforcements = new ArrayList<>();
	private final List<WanderingSkullEntity> thrownSkulls = new ArrayList<>();
	/** Age at which each thrown skull grows back on its stick. */
	private final int[] skullReturnAge = new int[SKULL_COUNT];
	/** Bumped by every fight reset, so a running transition or call knows it must stop. */
	private int fightEpoch;
	/** Age of the boss when each player was last hurt by its brambles (one hit per row, see {@link #claimBrambleHit}). */
	private final Map<UUID, Integer> brambleHits = new HashMap<>();
	/** Client: 0-1 growth of the model towards its mutated size. */
	private float growth;
	private float prevGrowth;

	public GoblinDevourerEntity(EntityType<? extends GoblinDevourerEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 200;
	}

	private static RegistryKey<DamageType> damageType(String path) {
		return RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, path));
	}

	/**
	 * Base stats for a pair of level 50-65 players on floor 5 (x1.26 health there: ~7570). Damage is vanilla-scale
	 * because Prominence multiplies mob damage by the player's level.
	 */
	public static DefaultAttributeContainer.Builder createGoblinDevourerAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 6000.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 8.0D)
			.add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 2.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.9D);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(0, new GoblinDevourerDevourGoal(this));
		goalSelector.add(0, new GoblinDevourerTribeCallGoal(this));
		goalSelector.add(1, new GoblinDevourerAttackGoal(this));
		goalSelector.add(2, new GoblinDevourerKeepDistanceGoal(this));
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
		dataTracker.startTracking(MUTATED, false);
		dataTracker.startTracking(SKULLS_GONE, (byte) 0);
	}

	public State getState() {
		return State.byId(dataTracker.get(STATE));
	}

	public void setState(State state) {
		dataTracker.set(STATE, (byte) state.ordinal());
	}

	public boolean isMutated() {
		return dataTracker.get(MUTATED);
	}

	public boolean hasCalledTribe() {
		return called;
	}

	public int getFightEpoch() {
		return fightEpoch;
	}

	/** True while skull {@code index} (0-3) is on its stick. */
	public boolean hasSkull(int index) {
		return (dataTracker.get(SKULLS_GONE) & (1 << index)) == 0;
	}

	public int availableSkulls() {
		int count = 0;
		for (int i = 0; i < SKULL_COUNT; i++) {
			if (hasSkull(i)) {
				count++;
			}
		}
		return count;
	}

	/** Client: growth of the model (0 = phase 1 size, 1 = mutated size). */
	public float getGrowth(float partialTick) {
		return MathHelper.lerp(partialTick, prevGrowth, growth);
	}

	@Override
	public EntityDimensions getDimensions(EntityPose pose) {
		return isMutated() ? MUTATED_DIMENSIONS : super.getDimensions(pose);
	}

	@Override
	public void onTrackedDataSet(TrackedData<?> data) {
		super.onTrackedDataSet(data);
		if (MUTATED.equals(data)) {
			calculateDimensions();
		}
	}

	/** 30 % mana damage in phase 1, 20 points more once mutated (or the spawn's own value, plus the same bonus). */
	@Override
	public float getManaShare() {
		float share = super.getManaShare();
		return isMutated() ? Math.min(1.0F, share + MUTATED_MANA_BONUS) : share;
	}

	/** Visible, alive, non-creative players within {@code range} blocks, closest first. */
	public List<PlayerEntity> findPlayers(double range) {
		List<PlayerEntity> players = new ArrayList<>();
		for (PlayerEntity player : getWorld().getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(range),
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			if (player.isAlive() && squaredDistanceTo(player) <= range * range && getVisibilityCache().canSee(player)) {
				players.add(player);
			}
		}
		players.sort(Comparator.comparingDouble(this::squaredDistanceTo));
		return players;
	}

	/** Horizontal distance from the edge of the boss to the edge of {@code entity}. */
	public double edgeDistanceTo(Entity entity) {
		double dx = entity.getX() - getX();
		double dz = entity.getZ() - getZ();
		return Math.sqrt(dx * dx + dz * dz) - (getWidth() + entity.getWidth()) / 2.0D;
	}

	// ------------------------------------------------------------------ attacks

	/** Multiple eruption: a circle under every player and one between the first two. Server only. */
	public void castEruptions(List<PlayerEntity> players) {
		if (!(getWorld() instanceof ServerWorld world) || players.isEmpty()) {
			return;
		}
		float damage = attackDamage() * ERUPTION_DAMAGE_FACTOR;
		int count = Math.min(players.size(), 4);
		for (int i = 0; i < count; i++) {
			ShamanCircleEntity.cast(world, this, players.get(i).getPos(), ShamanCircleEntity.Kind.ERUPTION,
				ERUPTION_RADIUS, ERUPTION_WARMUP, damage, ERUPTION_DAMAGE_TYPE);
		}
		if (count >= 2) {
			Vec3d a = players.get(0).getPos();
			Vec3d b = players.get(1).getPos();
			// Only when there is room between them: otherwise their own circles already cover it.
			if (a.squaredDistanceTo(b) > 4.0D * ERUPTION_RADIUS * ERUPTION_RADIUS) {
				ShamanCircleEntity.cast(world, this, a.add(b).multiply(0.5D), ShamanCircleEntity.Kind.ERUPTION,
					ERUPTION_RADIUS, ERUPTION_WARMUP, damage, ERUPTION_DAMAGE_TYPE);
			}
		}
	}

	/**
	 * Whether a root of its brambles may hurt {@code player}: only the first root of a row that reaches the player
	 * does, so standing between two roots is one hit, not two. A row lasts ~1 s and the brambles recharge in 12 s.
	 */
	public boolean claimBrambleHit(PlayerEntity player) {
		Integer last = brambleHits.get(player.getUuid());
		if (last != null && age - last < BRAMBLE_HIT_WINDOW) {
			return false;
		}
		brambleHits.put(player.getUuid(), age);
		return true;
	}

	/** Brambles: a row of root circles from the boss towards {@code target}, bursting one after the other. */
	public void castBrambles(Vec3d target) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Vec3d flat = new Vec3d(target.x - getX(), 0.0D, target.z - getZ());
		if (flat.lengthSquared() < 1.0E-4D) {
			flat = getRotationVector().multiply(1.0D, 0.0D, 1.0D);
		}
		Vec3d direction = flat.normalize();
		float damage = attackDamage() * BRAMBLES_DAMAGE_FACTOR;
		int steps = (int) Math.floor(BRAMBLES_LENGTH / BRAMBLES_SPACING);
		for (int i = 1; i <= steps; i++) {
			Vec3d point = getPos().add(direction.multiply(i * BRAMBLES_SPACING)).add(0.0D, 1.0D, 0.0D);
			ShamanCircleEntity.cast(world, this, point, ShamanCircleEntity.Kind.ROOTS, BRAMBLES_RADIUS,
				BRAMBLES_WARMUP + (i - 1) * BRAMBLES_STEP_TICKS, damage, BRAMBLES_DAMAGE_TYPE);
		}
	}

	/** Tremor warning: the big red circle around the boss. Server only. */
	public void markTremor() {
		if (getWorld() instanceof ServerWorld world) {
			ShamanCircleEntity.cast(world, this, getPos(), ShamanCircleEntity.Kind.WARNING, TREMOR_RADIUS,
				TREMOR_WARMUP, 0.0F);
			playSound(SoundEvents.ENTITY_RAVAGER_STEP, 1.5F, 0.5F);
		}
	}

	/** Tremor impact: damages and pushes away every player in {@link #TREMOR_RADIUS}. Server only. */
	public void tremorImpact() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		float damage = attackDamage() * TREMOR_DAMAGE_FACTOR;
		DamageSource source = source(world, TREMOR_DAMAGE_TYPE);
		Box area = getBoundingBox().expand(TREMOR_RADIUS, 2.0D, TREMOR_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance <= TREMOR_RADIUS && ManaDamage.damage(player, source, damage, getManaShare())) {
				pushAway(player, dx, dz, distance, TREMOR_KNOCKBACK, TREMOR_LIFT);
			}
		}
		BlockState ground = world.getBlockState(getBlockPos().down());
		if (ground.isAir()) {
			ground = Blocks.DIRT.getDefaultState();
		}
		BlockStateParticleEffect debris = new BlockStateParticleEffect(ParticleTypes.BLOCK, ground);
		for (int i = 0; i < 90; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0D;
			double r = Math.sqrt(random.nextDouble()) * TREMOR_RADIUS;
			world.spawnParticles(debris, getX() + Math.cos(angle) * r, getY() + 0.1D, getZ() + Math.sin(angle) * r,
				0, 0.0D, 1.0D, 0.0D, 0.3D + random.nextDouble() * 0.3D);
		}
		world.spawnParticles(GREEN_DUST, getX(), getY() + 0.3D, getZ(), 40, TREMOR_RADIUS * 0.4D, 0.2D,
			TREMOR_RADIUS * 0.4D, 0.0D);
		world.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.2D, getZ(), 3, 1.0D, 0.0D, 1.0D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_IRON_GOLEM_ATTACK, getSoundCategory(),
			1.8F, 0.4F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, getSoundCategory(), 0.8F,
			0.7F);
	}

	/** Claw swipe on {@code target} if it is still in reach: damage and push. Server only. */
	public void swipe(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || !canHurt(target)
				|| edgeDistanceTo(target) > SWIPE_REACH + 0.5D || Math.abs(target.getY() - getY()) > 2.5D) {
			playSound(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 1.0F, 0.6F);
			return;
		}
		double dx = target.getX() - getX();
		double dz = target.getZ() - getZ();
		if (ManaDamage.damage(target, source(world, CLAW_DAMAGE_TYPE), attackDamage() * SWIPE_DAMAGE_FACTOR,
				getManaShare())) {
			pushAway(target, dx, dz, Math.sqrt(dx * dx + dz * dz), SWIPE_KNOCKBACK, SWIPE_LIFT);
		}
		world.spawnParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getBodyY(0.5D), target.getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, getSoundCategory(),
			1.3F, 0.6F);
	}

	/** Throws 1-2 skulls from its back at the players (a different one each when it can). Server only. */
	public void throwSkulls(List<PlayerEntity> players) {
		if (!(getWorld() instanceof ServerWorld world) || players.isEmpty()) {
			return;
		}
		int count = Math.min(availableSkulls(), players.size() >= 2 ? 2 : 1 + random.nextInt(2));
		float damage = attackDamage() * SKULL_DAMAGE_FACTOR;
		int thrown = 0;
		for (int i = 0; i < SKULL_COUNT && thrown < count; i++) {
			int index = (i + random.nextInt(SKULL_COUNT)) % SKULL_COUNT;
			if (!hasSkull(index)) {
				index = firstSkull();
			}
			if (index < 0) {
				break;
			}
			PlayerEntity target = players.get(thrown % players.size());
			Vec3d from = skullPos(index);
			WanderingSkullEntity skull = WanderingSkullEntity.launch(world, this, from, target, damage);
			thrownSkulls.add(skull);
			setSkullGone(index, true);
			skullReturnAge[index] = age + SKULL_RETURN_TICKS;
			world.spawnParticles(GREEN_DUST, from.x, from.y, from.z, 12, 0.2D, 0.2D, 0.2D, 0.0D);
			thrown++;
		}
		if (thrown > 0) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_WITHER_SHOOT, getSoundCategory(), 0.8F,
				1.2F);
		}
	}

	private int firstSkull() {
		for (int i = 0; i < SKULL_COUNT; i++) {
			if (hasSkull(i)) {
				return i;
			}
		}
		return -1;
	}

	private void setSkullGone(int index, boolean gone) {
		byte bits = dataTracker.get(SKULLS_GONE);
		bits = (byte) (gone ? bits | (1 << index) : bits & ~(1 << index));
		dataTracker.set(SKULLS_GONE, bits);
	}

	/** World position of skull {@code index} on its back, roughly (follows the body's yaw and the growth). */
	public Vec3d skullPos(int index) {
		double scale = (isMutated() ? MUTATED_MODEL_SCALE : 1.0F) / 16.0D;
		double[] offset = SKULL_OFFSETS[index];
		return modelPoint(offset[0] * scale, offset[1] * scale, offset[2] * scale);
	}

	/** A point given in the model's frame (x = its left, y = up, z = behind) in world coordinates. */
	private Vec3d modelPoint(double left, double up, double behind) {
		float yaw = bodyYaw * ((float) Math.PI / 180.0F);
		// Facing f = (-sin yaw, cos yaw); its left hand points to (cos yaw, sin yaw).
		double fx = -MathHelper.sin(yaw);
		double fz = MathHelper.cos(yaw);
		double lx = MathHelper.cos(yaw);
		double lz = MathHelper.sin(yaw);
		return new Vec3d(getX() + lx * left - fx * behind, getY() + up, getZ() + lz * left - fz * behind);
	}

	/** Call of the tribe: a goblin shaman and a goblin archer join the fight. Server only. */
	public void callTribe() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		called = true;
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.EVENT_RAID_HORN.value(), getSoundCategory(), 2.0F,
			1.3F);
		world.spawnParticles(GREEN_DUST, getX(), getY() + 2.0D, getZ(), 30, 0.6D, 0.6D, 0.6D, 0.0D);
		if (REINFORCEMENTS_ENABLED) {
			summon(world, ModMobs.GOBLIN_SHAMAN, 2.5D);
			summon(world, ModMobs.GOBLIN_ARCHER, -2.5D);
		}
	}

	private void summon(ServerWorld world, EntityType<? extends DungeonMobEntity> type, double side) {
		DungeonMobEntity goblin = type.create(world);
		if (goblin == null) {
			return;
		}
		Vec3d at = modelPoint(side, 0.0D, 1.0D);
		goblin.refreshPositionAndAngles(at.x, getY(), at.z, getYaw(), 0.0F);
		if (!world.isSpaceEmpty(goblin)) {
			goblin.refreshPositionAndAngles(getX(), getY(), getZ(), getYaw(), 0.0F);
		}
		goblin.initialize(world, world.getLocalDifficulty(goblin.getBlockPos()), SpawnReason.MOB_SUMMONED, null, null);
		// Same floor as the boss: they scale like the zone's own mobs.
		goblin.applyFloorScaling(getDungeonFloor(), DungeonManager.getInstance().getFloorScaling());
		goblin.setTarget(getTarget());
		if (getCampArea() != null) {
			// In a camp, they do not path out of it either (they are not camp members: no teleport).
			goblin.setCampLeash(getCampArea(), getCampHome());
		}
		world.spawnEntity(goblin);
		reinforcements.add(goblin.getUuid());
		world.spawnParticles(ParticleTypes.POOF, goblin.getX(), goblin.getY() + 0.5D, goblin.getZ(), 15,
			0.3D, 0.4D, 0.3D, 0.02D);
	}

	// ------------------------------------------------------------------ transition (devour the core)

	/** Where the claw digs (in front, on its left), at ground level. */
	private Vec3d clawGroundPos() {
		return modelPoint(0.8D, 0.1D, -0.9D);
	}

	/** Transition effects, by tick of the {@link GoblinDevourerDevourGoal} (0-59). Server only. */
	public void devourEffects(int tick) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Vec3d claw = clawGroundPos();
		if (tick == 0) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, getSoundCategory(),
				1.5F, 0.6F);
		}
		if (tick >= 6 && tick <= 18 && tick % 2 == 0) {
			BlockState ground = world.getBlockState(BlockPos.ofFloored(claw.x, claw.y - 0.5D, claw.z));
			if (!ground.isAir()) {
				world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), claw.x, claw.y,
					claw.z, 15, 0.3D, 0.1D, 0.3D, 0.15D);
			}
			if (tick == 10) {
				world.playSound(null, claw.x, claw.y, claw.z, SoundEvents.BLOCK_ROOTED_DIRT_BREAK, getSoundCategory(),
					1.5F, 0.5F);
			}
		}
		if (tick >= 17 && tick <= 36) {
			// The mana crystal comes out of the ground and rises to its mouth.
			double rise = (tick - 17) / 19.0D;
			Vec3d core = claw.lerp(modelPoint(0.2D, getHeight() * 0.8D, -0.5D), rise);
			world.spawnParticles(CYAN_DUST, core.x, core.y + 0.2D, core.z, 4, 0.15D, 0.15D, 0.15D, 0.0D);
			world.spawnParticles(ParticleTypes.END_ROD, core.x, core.y + 0.2D, core.z, 1, 0.1D, 0.1D, 0.1D, 0.02D);
			if (tick == 18) {
				world.playSound(null, claw.x, claw.y, claw.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK,
					getSoundCategory(), 1.5F, 0.7F);
			}
		}
		if (tick == 38) {
			Vec3d mouth = modelPoint(0.0D, getHeight() * 0.8D, -0.5D);
			world.spawnParticles(CYAN_DUST, mouth.x, mouth.y, mouth.z, 20, 0.2D, 0.2D, 0.2D, 0.0D);
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EAT, getSoundCategory(), 1.6F,
				0.5F);
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, getSoundCategory(),
				1.4F, 0.5F);
		}
		if (tick == 45) {
			roarAndMutate(world);
		}
	}

	/** Roar after eating the core: pushes every player around away and mutates. */
	private void roarAndMutate(ServerWorld world) {
		Box area = getBoundingBox().expand(ROAR_RADIUS, 2.0D, ROAR_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance <= ROAR_RADIUS) {
				pushAway(player, dx, dz, distance, ROAR_KNOCKBACK, ROAR_LIFT);
			}
		}
		world.spawnParticles(ParticleTypes.SONIC_BOOM, getX(), getY() + getHeight() * 0.7D, getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
		world.spawnParticles(CYAN_DUST, getX(), getY() + 1.5D, getZ(), 80, 1.2D, 1.2D, 1.2D, 0.0D);
		world.spawnParticles(ParticleTypes.END_ROD, getX(), getY() + 1.5D, getZ(), 40, 1.0D, 1.2D, 1.0D, 0.08D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_RAVAGER_ROAR, getSoundCategory(), 2.0F, 0.5F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, getSoundCategory(),
			2.0F, 0.6F);
		setMutated(true);
	}

	private void setMutated(boolean mutated) {
		dataTracker.set(MUTATED, mutated);
		applyMutationArmor(mutated);
		calculateDimensions();
	}

	private void applyMutationArmor(boolean mutated) {
		EntityAttributeInstance armor = getAttributeInstance(EntityAttributes.GENERIC_ARMOR);
		if (armor == null) {
			return;
		}
		armor.removeModifier(MUTATED_ARMOR_ID);
		if (mutated) {
			armor.addPersistentModifier(new EntityAttributeModifier(MUTATED_ARMOR_ID, "Goblin Devourer mutation",
				MUTATED_ARMOR_BONUS, EntityAttributeModifier.Operation.ADDITION));
		}
	}

	// ------------------------------------------------------------------ helpers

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

	/** Chant at the start of a spell. */
	public void playCastSound() {
		playSound(SoundEvents.ENTITY_EVOKER_CAST_SPELL, 1.4F, 0.6F);
	}

	/** Growl while it raises the claw before the swipe. */
	public void playSwipeWarning() {
		playSound(SoundEvents.ENTITY_ZOMBIE_AMBIENT, 1.6F, 0.5F);
	}

	// ------------------------------------------------------------------ ticking

	@Override
	public void tick() {
		super.tick();
		prevGrowth = growth;
		float targetGrowth = isMutated() ? 1.0F : 0.0F;
		growth = age <= 1 || targetGrowth < growth ? targetGrowth : Math.min(targetGrowth, growth + 1.0F / GROW_TICKS);
		if (getWorld().isClient) {
			return;
		}
		thrownSkulls.removeIf(Entity::isRemoved);
		for (int i = 0; i < SKULL_COUNT; i++) {
			if (!hasSkull(i) && age >= skullReturnAge[i] && getWorld() instanceof ServerWorld world) {
				setSkullGone(i, false);
				Vec3d at = skullPos(i);
				world.spawnParticles(GREEN_DUST, at.x, at.y, at.z, 10, 0.15D, 0.15D, 0.15D, 0.0D);
			}
		}
		if (isMutated() && age % 5 == 0 && getWorld() instanceof ServerWorld world) {
			world.spawnParticles(CYAN_DUST, getX(), getY() + getHeight() * 0.6D, getZ(), 1, getWidth() * 0.4D,
				getHeight() * 0.3D, getWidth() * 0.4D, 0.0D);
		}
	}

	/** Invulnerable while it devours the core (only /kill and the void get through). */
	@Override
	public boolean damage(DamageSource source, float amount) {
		if (!getWorld().isClient && getState() == State.DEVOUR
				&& !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			if (getWorld() instanceof ServerWorld world && age % 4 == 0) {
				world.spawnParticles(CYAN_DUST, getX(), getBodyY(0.6D), getZ(), 6, 0.5D, 0.6D, 0.5D, 0.0D);
			}
			return false;
		}
		return super.damage(source, amount);
	}

	/** Killed or discarded (not unloaded): its reinforcements and its flying skulls vanish too, without loot. */
	@Override
	public void remove(RemovalReason reason) {
		if ((reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED)
				&& getWorld() instanceof ServerWorld world) {
			dismissReinforcements(world);
			discardSkulls();
		}
		super.remove(reason);
	}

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

	private void discardSkulls() {
		for (WanderingSkullEntity skull : thrownSkulls) {
			skull.discard();
		}
		thrownSkulls.clear();
	}

	/**
	 * Camp combat reset (nobody left in its zone): the fight starts over in phase 1. Normal size and glow, no
	 * crystals, every skull back on its stick, the reinforcements vanish and it can call the tribe again.
	 */
	@Override
	public void onCampCombatReset() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		fightEpoch++;
		dismissReinforcements(world);
		discardSkulls();
		dataTracker.set(SKULLS_GONE, (byte) 0);
		called = false;
		setState(State.NONE);
		setMutated(false);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean(MUTATED_NBT_KEY, isMutated());
		nbt.putBoolean(CALLED_NBT_KEY, called);
		NbtList list = new NbtList();
		for (UUID uuid : reinforcements) {
			list.add(NbtHelper.fromUuid(uuid));
		}
		nbt.put(REINFORCEMENTS_NBT_KEY, list);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		boolean mutated = nbt.getBoolean(MUTATED_NBT_KEY);
		dataTracker.set(MUTATED, mutated);
		applyMutationArmor(mutated);
		called = nbt.getBoolean(CALLED_NBT_KEY);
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

	@Override
	public boolean isPushable() {
		return getState() != State.DEVOUR && super.isPushable();
	}

	// ------------------------------------------------------------------ sounds (placeholders: deep zombie)

	@Override
	public float getSoundPitch() {
		return (random.nextFloat() - random.nextFloat()) * 0.1F + 0.5F;
	}

	@Override
	protected float getSoundVolume() {
		return 1.8F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_ZOMBIE_STEP, 0.4F, 0.5F);
	}

	// ------------------------------------------------------------------ animations

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state -> {
			boolean walking = state.isMoving() && getState() == State.NONE;
			if (isMutated()) {
				return state.setAndContinue(walking ? WALK_MUTATED : IDLE_MUTATED);
			}
			return state.setAndContinue(walking ? WALK : IDLE);
		}));
		controllers.add(new AnimationController<>(this, "ability", 3, state -> {
			RawAnimation animation = switch (getState()) {
				case SWIPE -> ATTACK;
				case ERUPTION, CALL -> CAST_CIRCLE;
				case BRAMBLES -> CAST_BRAMBLES;
				case SLAM -> SLAM;
				case THROW -> THROW_SKULL;
				case DEVOUR -> DEVOUR;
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
