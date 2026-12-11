package gabriel.dgm.mobs.goblin.devourer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.effects.ModEffects;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity;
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
import net.minecraft.entity.attribute.EntityAttribute;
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
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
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
 * of its back, shoulders and arm, its eyes and magic turn cyan, armour +4 and mana damage +20 points. The camp combat
 * reset brings it back to phase 1.
 * <p>
 * <b>Phase 2, the abomination (fase 30b)</b>: its boss bar reads "Cumulus Abomination" (unless the spawn names it),
 * it fights in melee and walks 30% faster. The phase 1 attacks are gone ({@link GoblinDevourerAttackGoal}):
 * <ul>
 *   <li><b>Crystal pillars</b> ({@link CrystalPillarEntity}): {@link #PILLAR_COUNT} rise when it mutates. While any
 *       stands it takes {@link #PILLAR_DAMAGE_TAKEN} of the damage; breaking the last one stuns it for
 *       {@link #STUN_TICKS} ticks taking {@link #STUN_DAMAGE_TAKEN} of the damage. A new set rises
 *       {@link #PILLAR_WAVE_TICKS} ticks after one is broken.</li>
 *   <li><b>Crystal claw</b>, <b>mana beam</b> (a 90 degree sweep in front of it) and <b>crystal row</b>.</li>
 *   <li><b>Unstable</b> below {@link #UNSTABLE_HEALTH_FRACTION}: no more pillars, +25% damage and crystals fall from
 *       the ceiling every {@link #FALL_INTERVAL} ticks.</li>
 * </ul>
 * <p>
 * None of its attacks hurt the mod's own mobs. Every attack derives from {@code attack_damage}.
 */
public class GoblinDevourerEntity extends GoblinEntity {
	public static final RegistryKey<DamageType> ERUPTION_DAMAGE_TYPE = damageType("goblin_devourer_eruption");
	public static final RegistryKey<DamageType> BRAMBLES_DAMAGE_TYPE = damageType("goblin_devourer_brambles");
	public static final RegistryKey<DamageType> TREMOR_DAMAGE_TYPE = damageType("goblin_devourer_tremor");
	public static final RegistryKey<DamageType> SKULL_DAMAGE_TYPE = damageType("goblin_devourer_skull");
	public static final RegistryKey<DamageType> CLAW_DAMAGE_TYPE = damageType("goblin_devourer_claw");
	public static final RegistryKey<DamageType> CRYSTAL_CLAW_DAMAGE_TYPE = damageType("goblin_devourer_crystal_claw");
	public static final RegistryKey<DamageType> BEAM_DAMAGE_TYPE = damageType("goblin_devourer_beam");
	public static final RegistryKey<DamageType> HOOK_DAMAGE_TYPE = damageType("goblin_devourer_hook");
	public static final RegistryKey<DamageType> CRYSTAL_ROW_DAMAGE_TYPE = damageType("goblin_devourer_crystal_row");
	public static final RegistryKey<DamageType> FALLING_CRYSTAL_DAMAGE_TYPE =
		damageType("goblin_devourer_falling_crystal");

	/** Set to false to disable the shamans and archers called at 75%. */
	public static final boolean REINFORCEMENTS_ENABLED = true;
	/** Goblins called by the tribe call (hotfix 1.49.0: 3 shamans and 3 archers, was 1 + 1). */
	public static final int REINFORCEMENT_COUNT = 6;
	/** Gap between its body and the ring where the reinforcements appear. */
	private static final double REINFORCEMENT_RING_GAP = 1.5D;
	/** Below this fraction of its max health it calls the tribe (once). */
	public static final float CALL_HEALTH_FRACTION = 0.75F;
	/** Below this fraction of its max health it devours the core and mutates (once). */
	public static final float MUTATE_HEALTH_FRACTION = 0.5F;

	/** Eruption: radius, warning (ticks) and damage = attack_damage x factor. */
	public static final float ERUPTION_RADIUS = 2.5F;
	public static final int ERUPTION_WARMUP = 20;
	public static final float ERUPTION_DAMAGE_FACTOR = 1.0F;
	/** Brambles: circles of this radius every {@link #BRAMBLES_SPACING} blocks up to {@link #BRAMBLES_LENGTH}. */
	public static final float BRAMBLES_RADIUS = 1.0F;
	public static final double BRAMBLES_SPACING = 1.5D;
	public static final double BRAMBLES_LENGTH = 12.0D;
	/** Warning of the first bramble circle; each next one bursts {@link #BRAMBLES_STEP_TICKS} later. */
	public static final int BRAMBLES_WARMUP = 11;
	public static final int BRAMBLES_STEP_TICKS = 3;
	public static final float BRAMBLES_DAMAGE_FACTOR = 0.4F;
	/** Ticks during which a player already hurt by a row of brambles is not hurt again by the same row. */
	private static final int BRAMBLE_HIT_WINDOW = 60;
	/** Tremor: radius around the boss, warning (ticks), damage = attack_damage x factor and push. */
	public static final float TREMOR_RADIUS = 6.5F;
	public static final int TREMOR_WARMUP = 16;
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
	public static final double SWIPE_REACH = 2.5D;
	private static final float SWIPE_DAMAGE_FACTOR = 1.0F;
	private static final double SWIPE_KNOCKBACK = 1.0D;
	private static final double SWIPE_LIFT = 0.25D;
	/** Roar after devouring the core: push radius and strength (no damage). */
	public static final double ROAR_RADIUS = 7.5D;
	private static final double ROAR_KNOCKBACK = 1.3D;
	private static final double ROAR_LIFT = 0.35D;
	/** Ranged attacks look for players up to this distance. */
	public static final double ATTACK_RANGE = 24.0D;
	/** Mana damage share added once mutated (30 % -> 50 % with the default share). */
	private static final float MUTATED_MANA_BONUS = 0.2F;
	private static final double MUTATED_ARMOR_BONUS = 4.0D;
	private static final UUID MUTATED_ARMOR_ID = UUID.fromString("5d0f2b9a-3c4e-4f7a-9a51-30a0de7d3c30");
	public static final EntityDimensions MUTATED_DIMENSIONS = EntityDimensions.changing(3.6F, 6.4F);
	/**
	 * Scale of the whole model (hotfix 1.49.0: twice the size of fase 30, so it looks like a boss). The hitbox of
	 * {@code ModMobs.GOBLIN_DEVOURER} and {@link #MUTATED_DIMENSIONS} are doubled to match.
	 */
	public static final float BASE_MODEL_SCALE = 2.0F;
	/** Visual scale of the model once it has grown (the renderer eases into it over {@link #GROW_TICKS}). */
	public static final float MUTATED_MODEL_SCALE = 1.3F;
	private static final int GROW_TICKS = 20;
	private static final double MUTATED_SPEED_BONUS = 0.3D;
	private static final UUID MUTATED_SPEED_ID = UUID.fromString("5d0f2b9a-3c4e-4f7a-9a51-30b0de7d3c31");

	/** Pillars per set, their health (share of the boss's max health) and how far from the boss they rise. */
	public static final int PILLAR_COUNT = 3;
	public static final float PILLAR_HEALTH_FRACTION = 0.125F;
	private static final double[] PILLAR_RING_RADII = {7.0D, 5.5D, 4.0D};
	/** Share of the damage it takes while a pillar stands (-70%). */
	public static final float PILLAR_DAMAGE_TAKEN = 0.3F;
	/** Stun after the last pillar of a set breaks (4 s), and the share of the damage it takes meanwhile (+50%). */
	public static final int STUN_TICKS = 80;
	public static final float STUN_DAMAGE_TAKEN = 1.5F;
	/** Ticks from breaking a set of pillars to the next set (25 s). */
	public static final int PILLAR_WAVE_TICKS = 500;
	/** Retry when no pillar found room. */
	private static final int PILLAR_RETRY_TICKS = 100;
	/** Crystal claw: reach (from the boss's edge), damage = attack_damage x factor and push. */
	public static final double CRYSTAL_CLAW_REACH = 3.0D;
	private static final float CRYSTAL_CLAW_DAMAGE_FACTOR = 1.5F;
	private static final double CRYSTAL_CLAW_KNOCKBACK = 1.2D;
	private static final double CRYSTAL_CLAW_LIFT = 0.3D;
	/** Mana beam: length, half of the swept angle, warning and sweep (ticks), damage and half-width. */
	public static final double BEAM_LENGTH = 12.0D;
	public static final float BEAM_HALF_ANGLE = 45.0F;
	public static final int BEAM_WARMUP = 14;
	public static final int BEAM_SWEEP_TICKS = 40;
	private static final float BEAM_DAMAGE_FACTOR = 1.2F;
	private static final double BEAM_HIT_RADIUS = 0.9D;
	private static final double BEAM_KNOCKBACK = 0.5D;
	/** Crystal row: circles of this radius every {@link #CRYSTAL_ROW_SPACING} blocks up to the length. */
	public static final float CRYSTAL_ROW_RADIUS = 1.2F;
	public static final double CRYSTAL_ROW_SPACING = 1.5D;
	public static final double CRYSTAL_ROW_LENGTH = 14.0D;
	public static final int CRYSTAL_ROW_WARMUP = 12;
	public static final int CRYSTAL_ROW_STEP_TICKS = 2;
	private static final float CRYSTAL_ROW_DAMAGE_FACTOR = 0.9F;
	/**
	 * Crystal hook (hotfix 1.49.0): it hooks the farthest visible player between {@link #HOOK_MIN_DISTANCE} and
	 * {@link #HOOK_RANGE} blocks, drags them to it and strikes them. It cannot miss once thrown.
	 */
	public static final double HOOK_MIN_DISTANCE = 6.0D;
	public static final double HOOK_RANGE = 20.0D;
	/** Fastest drag (blocks per tick) and the edge distance at which the drag stops. */
	private static final double HOOK_PULL_SPEED = 1.6D;
	private static final double HOOK_STOP_DISTANCE = 1.0D;
	private static final float HOOK_DAMAGE_FACTOR = 1.3F;
	private static final double HOOK_KNOCKBACK = 0.6D;
	private static final double HOOK_LIFT = 0.3D;
	/** Unstable: below this fraction of its max health; damage bonus; ceiling crystals. */
	public static final float UNSTABLE_HEALTH_FRACTION = 0.2F;
	private static final double UNSTABLE_DAMAGE_BONUS = 0.25D;
	private static final UUID UNSTABLE_DAMAGE_ID = UUID.fromString("5d0f2b9a-3c4e-4f7a-9a51-30b0de7d3c32");
	public static final int FALL_INTERVAL = 60;
	private static final float FALL_RADIUS = 1.5F;
	private static final int FALL_WARMUP = 20;
	private static final float FALL_DAMAGE_FACTOR = 1.0F;
	/** The extra ceiling crystal lands this far (min-max) from a random player. */
	private static final double FALL_RANDOM_MIN = 2.0D;
	private static final double FALL_RANDOM_MAX = 6.0D;

	/** Green of its phase 1 magic and cyan of the mana core (RGB 0-1). */
	private static final DustParticleEffect GREEN_DUST = new DustParticleEffect(new Vector3f(0.45F, 1.0F, 0.3F), 1.3F);
	private static final DustParticleEffect CYAN_DUST = new DustParticleEffect(new Vector3f(0.25F, 0.95F, 1.0F), 1.4F);
	private static final DustParticleEffect RED_DUST = new DustParticleEffect(new Vector3f(1.0F, 0.15F, 0.1F), 1.2F);

	/** Skull positions on its back, in model pixels: x (+ = its left), height, behind (see the model script). */
	private static final double[][] SKULL_OFFSETS = {
		{-8.5D, 37.5D, 4.5D}, {-13.0D, 30.5D, 4.5D}, {6.5D, 39.5D, 5.0D}, {12.5D, 30.0D, 4.5D}};

	/** What the devourer is doing, synced to the client for the animations. */
	public enum State {
		NONE, SWIPE, ERUPTION, BRAMBLES, SLAM, THROW, CALL, DEVOUR,
		/** Phase 2 (fase 30b). */
		CLAW, BEAM, CRYSTAL_LINE, SUMMON, STUNNED,
		/** Hotfix 1.49.0: the crystal hook. */
		HOOK;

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
	/** The tremor's slam, faster (hotfix 1.49.0); the pillars keep using {@link #SLAM}. */
	private static final RawAnimation TREMOR = RawAnimation.begin().thenPlay("tremor");
	private static final RawAnimation HOOK = RawAnimation.begin().thenPlay("hook");
	private static final RawAnimation THROW_SKULL = RawAnimation.begin().thenPlay("throw_skull");
	private static final RawAnimation DEVOUR = RawAnimation.begin().thenPlayAndHold("devour");
	private static final RawAnimation CLAW = RawAnimation.begin().thenPlay("claw");
	private static final RawAnimation BEAM = RawAnimation.begin().thenPlay("beam");
	private static final RawAnimation CRYSTAL_LINE = RawAnimation.begin().thenPlay("crystal_line");
	private static final RawAnimation STUNNED = RawAnimation.begin().thenLoop("stunned");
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
	/** Same for the crystal row of phase 2. */
	private final Map<UUID, Integer> crystalRowHits = new HashMap<>();
	/** Pillars of the current set (server). */
	private final List<CrystalPillarEntity> pillars = new ArrayList<>();
	/** A set of pillars is up (until its last pillar breaks). */
	private boolean pillarSetUp;
	/** Age from which a new set of pillars may rise. */
	private int nextPillarSetAge;
	/** Ticks of stun left (server). */
	private int stunTicks;
	/** Age of the next fall of ceiling crystals (unstable). */
	private int nextFallAge;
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

	/** Too big for the props: in a camp it only stands guard. */
	@Override
	public boolean isCampGuardOnly() {
		return true;
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(0, new GoblinDevourerDevourGoal(this));
		goalSelector.add(0, new GoblinDevourerTribeCallGoal(this));
		goalSelector.add(0, new GoblinDevourerStunGoal(this));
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

	/** Below {@link #UNSTABLE_HEALTH_FRACTION} once mutated: no more pillars, more damage, ceiling crystals. */
	public boolean isUnstable() {
		return isMutated() && getHealth() < getMaxHealth() * UNSTABLE_HEALTH_FRACTION;
	}

	/** True while a pillar of the current set stands (server). */
	public boolean hasStandingPillars() {
		for (CrystalPillarEntity pillar : pillars) {
			if (pillar.isAlive() && !pillar.isRemoved()) {
				return true;
			}
		}
		return false;
	}

	/** Phase 2: a new set of pillars is due (not while unstable). */
	public boolean isPillarSetDue() {
		return isMutated() && !pillarSetUp && !isUnstable() && age >= nextPillarSetAge;
	}

	/** Phase 2 name of the boss bar, unless the spawn gave it a name of its own. */
	@Override
	public Text getName() {
		if (isMutated() && !hasCustomName()) {
			return Text.translatable("entity.dungeonmanager.goblin_devourer.mutated");
		}
		return super.getName();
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
		return claimRowHit(brambleHits, player);
	}

	/** Same as {@link #claimBrambleHit} for the crystal row of phase 2. */
	public boolean claimCrystalRowHit(PlayerEntity player) {
		return claimRowHit(crystalRowHits, player);
	}

	private boolean claimRowHit(Map<UUID, Integer> hits, PlayerEntity player) {
		Integer last = hits.get(player.getUuid());
		if (last != null && age - last < BRAMBLE_HIT_WINDOW) {
			return false;
		}
		hits.put(player.getUuid(), age);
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
			Vec3d point = getPos().add(direction.multiply(getWidth() / 2.0D + (i - 1) * BRAMBLES_SPACING + 0.5D))
				.add(0.0D, 1.0D, 0.0D);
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
		double scale = BASE_MODEL_SCALE * (isMutated() ? MUTATED_MODEL_SCALE : 1.0F) / 16.0D;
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

	// ------------------------------------------------------------------ phase 2 attacks (fase 30b)

	/** Crystal claw on {@code target} if it is still in reach: heavy damage and push. Server only. */
	public void crystalClaw(LivingEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || !canHurt(target)
				|| edgeDistanceTo(target) > CRYSTAL_CLAW_REACH + 0.5D || Math.abs(target.getY() - getY()) > 3.0D) {
			playSound(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 1.0F, 0.5F);
			return;
		}
		double dx = target.getX() - getX();
		double dz = target.getZ() - getZ();
		if (ManaDamage.damage(target, source(world, CRYSTAL_CLAW_DAMAGE_TYPE),
				attackDamage() * CRYSTAL_CLAW_DAMAGE_FACTOR, getManaShare())) {
			pushAway(target, dx, dz, Math.sqrt(dx * dx + dz * dz), CRYSTAL_CLAW_KNOCKBACK, CRYSTAL_CLAW_LIFT);
		}
		world.spawnParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getBodyY(0.5D), target.getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
		world.spawnParticles(CYAN_DUST, target.getX(), target.getBodyY(0.5D), target.getZ(), 12, 0.4D, 0.4D, 0.4D,
			0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, getSoundCategory(),
			1.5F, 0.5F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, getSoundCategory(),
			1.0F, 0.8F);
	}

	/** Its claw (left hand), roughly, in world coordinates (follows the body's yaw and its size). */
	public Vec3d clawPos() {
		float grown = BASE_MODEL_SCALE * (isMutated() ? MUTATED_MODEL_SCALE : 1.0F);
		return modelPoint(0.9D * grown, getHeight() * 0.6D, -0.3D * grown);
	}

	// ------------------------------------------------------------------ crystal hook (hotfix 1.49.0)

	/** The farthest visible player it can hook ({@link #HOOK_MIN_DISTANCE}-{@link #HOOK_RANGE}), or null. */
	public PlayerEntity findHookTarget() {
		List<PlayerEntity> players = findPlayers(HOOK_RANGE);
		for (int i = players.size() - 1; i >= 0; i--) {
			PlayerEntity player = players.get(i);
			if (canHurt(player) && edgeDistanceTo(player) >= HOOK_MIN_DISTANCE) {
				return player;
			}
		}
		return null;
	}

	/** Warning of the hook: a growl and a cyan line from its claw to the chosen player. Server only. */
	public void hookWarning(PlayerEntity target, boolean first) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		if (first) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_RAVAGER_ROAR, getSoundCategory(), 1.2F,
				1.3F);
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE,
				getSoundCategory(), 2.0F, 0.6F);
		}
		Vec3d from = clawPos();
		Vec3d to = target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D);
		double length = from.distanceTo(to);
		Vec3d step = to.subtract(from).normalize().multiply(0.6D);
		Vec3d at = from;
		for (double d = 0.0D; d < length; d += 0.6D) {
			world.spawnParticles(CYAN_DUST, at.x, at.y, at.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
			at = at.add(step);
		}
		world.spawnParticles(CYAN_DUST, from.x, from.y, from.z, 6, 0.25D, 0.25D, 0.25D, 0.0D);
		world.spawnParticles(ParticleTypes.END_ROD, to.x, to.y, to.z, 2, 0.3D, 0.4D, 0.3D, 0.01D);
	}

	/** The hook leaves its claw. Server only. */
	public DevourerCrystalEntity throwHook(PlayerEntity target) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return null;
		}
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_THROW, getSoundCategory(), 2.0F,
			0.5F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, getSoundCategory(),
			1.6F, 0.6F);
		return DevourerCrystalEntity.hook(world, clawPos(), yawTowards(target.getPos()));
	}

	/**
	 * Places the hook head {@code progress} (0-1) of the way from its claw to {@code target} and draws the chain.
	 * Server only.
	 */
	public void flyHook(DevourerCrystalEntity hook, PlayerEntity target, float progress) {
		Vec3d from = clawPos();
		Vec3d to = target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D);
		hook.moveHook(from.lerp(to, MathHelper.clamp(progress, 0.0F, 1.0F)), yawTowards(target.getPos()));
		drawHookChain(hook.getPos());
	}

	/** The hook bites: sound and sparks on the player. Server only. */
	public void hookLatch(PlayerEntity target) {
		if (getWorld() instanceof ServerWorld world) {
			world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ITEM_TRIDENT_HIT,
				getSoundCategory(), 1.6F, 0.6F);
			world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_CHAIN_PLACE,
				getSoundCategory(), 1.6F, 0.5F);
			world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getBodyY(0.5D), target.getZ(),
				12, 0.3D, 0.4D, 0.3D, 0.1D);
		}
	}

	/**
	 * One tick of the drag: pulls {@code target} towards it (ignoring knockback resistance: it is a chain, not a
	 * push) and keeps the hook head on them. Returns true once the player is next to it. Server only.
	 */
	public boolean pullHooked(DevourerCrystalEntity hook, PlayerEntity target) {
		double edge = edgeDistanceTo(target);
		Vec3d chest = target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D);
		if (hook != null) {
			hook.moveHook(chest, yawTowards(target.getPos()));
			drawHookChain(chest);
		}
		if (edge <= HOOK_STOP_DISTANCE) {
			target.setVelocity(target.getVelocity().multiply(0.2D, 1.0D, 0.2D));
			target.velocityModified = true;
			return true;
		}
		Vec3d direction = new Vec3d(getX() - target.getX(), 0.0D, getZ() - target.getZ()).normalize();
		double speed = Math.min(HOOK_PULL_SPEED, Math.max(0.5D, edge - HOOK_STOP_DISTANCE + 0.2D));
		target.setVelocity(direction.x * speed, target.isOnGround() ? 0.25D : Math.max(-0.2D,
			target.getVelocity().y), direction.z * speed);
		target.velocityModified = true;
		target.fallDistance = 0.0F;
		return false;
	}

	/** The strike at the end of the drag: heavy damage and a short push. Always lands. Server only. */
	public void hookStrike(PlayerEntity target) {
		if (!(getWorld() instanceof ServerWorld world) || !canHurt(target)) {
			return;
		}
		double dx = target.getX() - getX();
		double dz = target.getZ() - getZ();
		if (ManaDamage.damage(target, source(world, HOOK_DAMAGE_TYPE), attackDamage() * HOOK_DAMAGE_FACTOR,
				getManaShare())) {
			pushAway(target, dx, dz, Math.sqrt(dx * dx + dz * dz), HOOK_KNOCKBACK, HOOK_LIFT);
		}
		world.spawnParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getBodyY(0.5D), target.getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
		world.spawnParticles(CYAN_DUST, target.getX(), target.getBodyY(0.5D), target.getZ(), 20, 0.5D, 0.5D, 0.5D,
			0.0D);
		world.spawnParticles(ParticleTypes.END_ROD, target.getX(), target.getBodyY(0.5D), target.getZ(), 10, 0.3D,
			0.3D, 0.3D, 0.08D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, getSoundCategory(),
			1.6F, 0.5F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, getSoundCategory(),
			1.6F, 0.6F);
	}

	/** The mana chain from its claw to the hook head. */
	private void drawHookChain(Vec3d head) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Vec3d from = clawPos();
		double length = from.distanceTo(head);
		if (length < 0.1D) {
			return;
		}
		Vec3d step = head.subtract(from).multiply(0.4D / length);
		Vec3d at = from;
		for (double d = 0.0D; d < length; d += 0.4D) {
			world.spawnParticles(CYAN_DUST, at.x, at.y, at.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
			at = at.add(step);
		}
		if (age % 2 == 0) {
			world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, head.x, head.y, head.z, 2, 0.1D, 0.1D, 0.1D, 0.02D);
		}
	}

	/** Warning before the crystal claw: a growl and a glint on the claw. */
	public void playClawWarning() {
		playSound(SoundEvents.ENTITY_RAVAGER_ATTACK, 1.4F, 0.6F);
		if (getWorld() instanceof ServerWorld world) {
			Vec3d claw = clawPos();
			world.spawnParticles(CYAN_DUST, claw.x, claw.y, claw.z, 10, 0.2D, 0.2D, 0.2D, 0.0D);
		}
	}

	/** Crystal row: cyan circles from the boss towards {@code target}, each bursting into a spike. Server only. */
	public void castCrystalRow(Vec3d target) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Vec3d direction = flatDirection(target);
		float damage = attackDamage() * CRYSTAL_ROW_DAMAGE_FACTOR;
		int steps = (int) Math.floor(CRYSTAL_ROW_LENGTH / CRYSTAL_ROW_SPACING);
		double start = getWidth() / 2.0D;
		for (int i = 1; i <= steps; i++) {
			Vec3d point = getPos().add(direction.multiply(start + i * CRYSTAL_ROW_SPACING)).add(0.0D, 1.0D, 0.0D);
			ShamanCircleEntity.cast(world, this, point, ShamanCircleEntity.Kind.CRYSTAL_ROW, CRYSTAL_ROW_RADIUS,
				CRYSTAL_ROW_WARMUP + (i - 1) * CRYSTAL_ROW_STEP_TICKS, damage, CRYSTAL_ROW_DAMAGE_TYPE);
		}
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, getSoundCategory(),
			1.6F, 0.7F);
	}

	/** Horizontal unit vector from the boss towards {@code target} (its facing if they overlap). */
	private Vec3d flatDirection(Vec3d target) {
		Vec3d flat = new Vec3d(target.x - getX(), 0.0D, target.z - getZ());
		if (flat.lengthSquared() < 1.0E-4D) {
			flat = getRotationVector().multiply(1.0D, 0.0D, 1.0D);
		}
		return flat.normalize();
	}

	/** Yaw (degrees, Minecraft convention) that faces {@code target}. */
	public float yawTowards(Vec3d target) {
		Vec3d direction = flatDirection(target);
		return (float) (MathHelper.atan2(direction.z, direction.x) * (180.0D / Math.PI)) - 90.0F;
	}

	private static Vec3d yawVector(float yaw) {
		float radians = yaw * ((float) Math.PI / 180.0F);
		return new Vec3d(-MathHelper.sin(radians), 0.0D, MathHelper.cos(radians));
	}

	/** Turns the whole boss to {@code yaw} (the beam sweeps with it). */
	public void faceYaw(float yaw) {
		setYaw(yaw);
		setBodyYaw(yaw);
		setHeadYaw(yaw);
		prevYaw = yaw;
	}

	/**
	 * Mana beam warning: red lines on the ground along both edges of the swept fan and its arc, and the cyan line where
	 * the beam starts. Server only.
	 */
	public void drawBeamWarning(float centerYaw, float startYaw) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		double y = getY() + 0.15D;
		for (float edge : new float[] {centerYaw - BEAM_HALF_ANGLE, centerYaw + BEAM_HALF_ANGLE}) {
			Vec3d direction = yawVector(edge);
			for (double d = 1.0D; d <= BEAM_LENGTH; d += 0.6D) {
				world.spawnParticles(RED_DUST, getX() + direction.x * d, y, getZ() + direction.z * d, 1,
					0.0D, 0.0D, 0.0D, 0.0D);
			}
		}
		for (float a = -BEAM_HALF_ANGLE; a <= BEAM_HALF_ANGLE; a += 4.0F) {
			Vec3d direction = yawVector(centerYaw + a);
			world.spawnParticles(RED_DUST, getX() + direction.x * BEAM_LENGTH, y, getZ() + direction.z * BEAM_LENGTH,
				1, 0.0D, 0.0D, 0.0D, 0.0D);
		}
		Vec3d start = yawVector(startYaw);
		for (double d = 1.0D; d <= BEAM_LENGTH; d += 0.5D) {
			world.spawnParticles(CYAN_DUST, getX() + start.x * d, y + 0.1D, getZ() + start.z * d, 1,
				0.0D, 0.0D, 0.0D, 0.0D);
		}
	}

	/** Start of the beam: the charge sound. */
	public void playBeamWarning() {
		playSound(SoundEvents.ENTITY_GUARDIAN_ATTACK, 2.0F, 0.6F);
		playSound(SoundEvents.BLOCK_BEACON_POWER_SELECT, 1.5F, 0.6F);
	}

	/**
	 * One tick of the mana beam along {@code yaw}: drawn with particles up to the first block, and it hurts every
	 * player it touches, once per beam ({@code hit} keeps who was hit). Server only.
	 */
	public void fireBeam(float yaw, Set<UUID> hit) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Vec3d direction = yawVector(yaw);
		Vec3d origin = getPos().add(direction.multiply(getWidth() * 0.4D)).add(0.0D, getHeight() * 0.55D, 0.0D);
		Vec3d end = origin.add(direction.multiply(BEAM_LENGTH));
		BlockHitResult blocked = world.raycast(new RaycastContext(origin, end, RaycastContext.ShapeType.COLLIDER,
			RaycastContext.FluidHandling.NONE, this));
		if (blocked.getType() != HitResult.Type.MISS) {
			end = blocked.getPos();
		}
		double length = end.distanceTo(origin);
		for (double d = 0.0D; d <= length; d += 0.5D) {
			Vec3d at = origin.add(direction.multiply(d));
			world.spawnParticles(CYAN_DUST, at.x, at.y, at.z, 1, 0.03D, 0.03D, 0.03D, 0.0D);
			if (((int) (d * 2.0D)) % 3 == 0) {
				world.spawnParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.05D, 0.05D, 0.05D, 0.0D);
			}
		}
		if (age % 6 == 0) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_BEACON_AMBIENT, getSoundCategory(), 2.0F,
				1.4F);
		}
		DamageSource source = source(world, BEAM_DAMAGE_TYPE);
		float damage = attackDamage() * BEAM_DAMAGE_FACTOR;
		Box area = new Box(origin, end).expand(BEAM_HIT_RADIUS + 0.5D, 2.0D, BEAM_HIT_RADIUS + 0.5D);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			if (hit.contains(player.getUuid())) {
				continue;
			}
			// Vertical: the beam is at chest height; the player's box must reach it.
			if (player.getY() > origin.y + 0.5D || player.getY() + player.getHeight() < origin.y - 0.5D) {
				continue;
			}
			// Horizontal distance from the player to the segment.
			double px = player.getX() - origin.x;
			double pz = player.getZ() - origin.z;
			double along = MathHelper.clamp(px * direction.x + pz * direction.z, 0.0D, length);
			double ox = px - direction.x * along;
			double oz = pz - direction.z * along;
			if (ox * ox + oz * oz > BEAM_HIT_RADIUS * BEAM_HIT_RADIUS) {
				continue;
			}
			hit.add(player.getUuid());
			if (ManaDamage.damage(player, source, damage, getManaShare())) {
				double dx = player.getX() - getX();
				double dz = player.getZ() - getZ();
				pushAway(player, dx, dz, Math.sqrt(dx * dx + dz * dz), BEAM_KNOCKBACK, 0.2D);
				world.spawnParticles(ParticleTypes.END_ROD, player.getX(), player.getBodyY(0.5D), player.getZ(), 8,
					0.3D, 0.4D, 0.3D, 0.05D);
			}
		}
	}

	/** Raises a set of {@link #PILLAR_COUNT} crystal pillars in a ring around it. Server only. */
	public void summonPillars() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		discardPillars();
		float health = getMaxHealth() * PILLAR_HEALTH_FRACTION;
		double base = random.nextDouble() * Math.PI * 2.0D;
		for (int i = 0; i < PILLAR_COUNT; i++) {
			double angle = base + i * Math.PI * 2.0D / PILLAR_COUNT;
			Vec3d at = findPillarSpot(world, angle);
			if (at != null) {
				pillars.add(CrystalPillarEntity.raise(world, this, at, health));
			}
		}
		pillarSetUp = !pillars.isEmpty();
		if (!pillarSetUp) {
			nextPillarSetAge = age + PILLAR_RETRY_TICKS;
			return;
		}
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, getSoundCategory(),
			2.0F, 0.5F);
		world.spawnParticles(CYAN_DUST, getX(), getY() + 0.3D, getZ(), 40, 2.0D, 0.2D, 2.0D, 0.0D);
	}

	/** Ground spot for a pillar in direction {@code angle}: farthest ring first, inside its zone, with room. */
	private Vec3d findPillarSpot(ServerWorld world, double angle) {
		EntityDimensions size = ModMobs.CRYSTAL_PILLAR.getDimensions();
		BlockBox area = getCampArea();
		for (double radius : PILLAR_RING_RADII) {
			double x = getX() + Math.cos(angle) * radius;
			double z = getZ() + Math.sin(angle) * radius;
			int baseY = MathHelper.floor(getY());
			for (int dy = 3; dy >= -4; dy--) {
				BlockPos pos = BlockPos.ofFloored(x, baseY + dy, z);
				if (area != null && !area.contains(pos)) {
					continue;
				}
				BlockPos below = pos.down();
				if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) {
					continue;
				}
				Box box = size.getBoxAt(x, pos.getY(), z);
				if (world.isSpaceEmpty(box) && !world.containsFluid(box)) {
					return new Vec3d(x, pos.getY(), z);
				}
			}
		}
		return null;
	}

	private void discardPillars() {
		for (CrystalPillarEntity pillar : pillars) {
			if (!pillar.isRemoved()) {
				pillar.discard();
			}
		}
		pillars.clear();
		pillarSetUp = false;
	}

	/** The last pillar broke: stunned for {@link #STUN_TICKS} ticks, taking more damage. */
	private void stun(ServerWorld world) {
		stunTicks = STUN_TICKS;
		setState(State.STUNNED);
		getNavigation().stop();
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_RAVAGER_STUNNED, getSoundCategory(), 2.0F,
			0.6F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, getSoundCategory(), 2.0F,
			0.4F);
		world.spawnParticles(CYAN_DUST, getX(), getY() + getHeight() * 0.6D, getZ(), 60, 1.0D, 1.0D, 1.0D, 0.0D);
	}

	/** Unstable: a ceiling crystal over every player and one more near one of them. Server only. */
	private void dropCeilingCrystals(ServerWorld world) {
		List<PlayerEntity> players = findPlayers(ATTACK_RANGE);
		if (players.isEmpty()) {
			return;
		}
		float damage = attackDamage() * FALL_DAMAGE_FACTOR;
		int count = Math.min(players.size(), 4);
		for (int i = 0; i < count; i++) {
			ShamanCircleEntity.cast(world, this, players.get(i).getPos(), ShamanCircleEntity.Kind.CRYSTAL_FALL,
				FALL_RADIUS, FALL_WARMUP, damage, FALLING_CRYSTAL_DAMAGE_TYPE);
		}
		PlayerEntity near = players.get(random.nextInt(players.size()));
		double angle = random.nextDouble() * Math.PI * 2.0D;
		double r = FALL_RANDOM_MIN + random.nextDouble() * (FALL_RANDOM_MAX - FALL_RANDOM_MIN);
		Vec3d extra = near.getPos().add(Math.cos(angle) * r, 0.0D, Math.sin(angle) * r);
		if (getCampArea() != null) {
			extra = clampIntoCampArea(extra);
		}
		ShamanCircleEntity.cast(world, this, extra, ShamanCircleEntity.Kind.CRYSTAL_FALL, FALL_RADIUS, FALL_WARMUP,
			damage, FALLING_CRYSTAL_DAMAGE_TYPE);
		world.playSound(null, getX(), getY() + 4.0D, getZ(), SoundEvents.BLOCK_POINTED_DRIPSTONE_FALL,
			getSoundCategory(), 2.0F, 0.5F);
	}

	/** Call of the tribe: three goblin shamans and three goblin archers join the fight. Server only. */
	public void callTribe() {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		called = true;
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.EVENT_RAID_HORN.value(), getSoundCategory(), 2.0F,
			1.3F);
		world.spawnParticles(GREEN_DUST, getX(), getY() + 2.0D, getZ(), 30, 0.6D, 0.6D, 0.6D, 0.0D);
		if (REINFORCEMENTS_ENABLED) {
			// Hotfix 1.49.0: 3 shamans and 3 archers, alternating in a ring around it (shamans at the front).
			for (int i = 0; i < REINFORCEMENT_COUNT; i++) {
				double angle = Math.PI * 2.0D * i / REINFORCEMENT_COUNT;
				summon(world, i % 2 == 0 ? ModMobs.GOBLIN_SHAMAN : ModMobs.GOBLIN_ARCHER, angle);
			}
		}
	}

	/** Spawns one reinforcement on the ring around it, {@code angle} radians from its front. */
	private void summon(ServerWorld world, EntityType<? extends DungeonMobEntity> type, double angle) {
		DungeonMobEntity goblin = type.create(world);
		if (goblin == null) {
			return;
		}
		double ring = getWidth() * 0.5D + REINFORCEMENT_RING_GAP;
		Vec3d at = modelPoint(Math.sin(angle) * ring, 0.0D, -Math.cos(angle) * ring);
		if (getCampArea() != null) {
			at = clampIntoCampArea(at);
		}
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
			goblin.setCampLeash(getCampArea(), getCampHome(), isCampGuardOnly());
		}
		world.spawnEntity(goblin);
		reinforcements.add(goblin.getUuid());
		world.spawnParticles(ParticleTypes.POOF, goblin.getX(), goblin.getY() + 0.5D, goblin.getZ(), 15,
			0.3D, 0.4D, 0.3D, 0.02D);
	}

	// ------------------------------------------------------------------ transition (devour the core)

	/** Where the claw digs (in front, on its left), at ground level. */
	private Vec3d clawGroundPos() {
		return modelPoint(0.8D * BASE_MODEL_SCALE, 0.1D, -0.9D * BASE_MODEL_SCALE);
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
			Vec3d core = claw.lerp(modelPoint(0.2D * BASE_MODEL_SCALE, getHeight() * 0.8D, -0.5D * BASE_MODEL_SCALE), rise);
			world.spawnParticles(CYAN_DUST, core.x, core.y + 0.2D, core.z, 4, 0.15D, 0.15D, 0.15D, 0.0D);
			world.spawnParticles(ParticleTypes.END_ROD, core.x, core.y + 0.2D, core.z, 1, 0.1D, 0.1D, 0.1D, 0.02D);
			if (tick == 18) {
				world.playSound(null, claw.x, claw.y, claw.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK,
					getSoundCategory(), 1.5F, 0.7F);
			}
		}
		if (tick == 38) {
			Vec3d mouth = modelPoint(0.0D, getHeight() * 0.8D, -0.5D * BASE_MODEL_SCALE);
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
		summonPillars();
	}

	private void setMutated(boolean mutated) {
		dataTracker.set(MUTATED, mutated);
		applyMutationAttributes(mutated);
		calculateDimensions();
	}

	/** Armour +4 and speed +30% once mutated. */
	private void applyMutationAttributes(boolean mutated) {
		setModifier(EntityAttributes.GENERIC_ARMOR, MUTATED_ARMOR_ID, "Goblin Devourer mutation",
			mutated ? MUTATED_ARMOR_BONUS : 0.0D, EntityAttributeModifier.Operation.ADDITION);
		setModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, MUTATED_SPEED_ID, "Goblin Devourer mutation speed",
			mutated ? MUTATED_SPEED_BONUS : 0.0D, EntityAttributeModifier.Operation.MULTIPLY_BASE);
	}

	/** Puts (or with {@code amount} 0 removes) a persistent modifier. */
	private void setModifier(EntityAttribute attribute, UUID id, String name,
			double amount, EntityAttributeModifier.Operation operation) {
		EntityAttributeInstance instance = getAttributeInstance(attribute);
		if (instance == null) {
			return;
		}
		EntityAttributeModifier current = instance.getModifier(id);
		if (current != null && current.getValue() == amount) {
			return;
		}
		instance.removeModifier(id);
		if (amount != 0.0D) {
			instance.addPersistentModifier(new EntityAttributeModifier(id, name, amount, operation));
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
		if (getWorld() instanceof ServerWorld world) {
			tickPhaseTwo(world);
		}
	}

	/** Pillars, stun, unstable state and ceiling crystals (server). */
	private void tickPhaseTwo(ServerWorld world) {
		boolean unstable = isUnstable();
		setModifier(EntityAttributes.GENERIC_ATTACK_DAMAGE, UNSTABLE_DAMAGE_ID, "Goblin Devourer unstable",
			unstable ? UNSTABLE_DAMAGE_BONUS : 0.0D, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
		if (!isMutated()) {
			return;
		}
		pillars.removeIf(pillar -> pillar.isRemoved() || !pillar.isAlive());
		if (pillarSetUp && pillars.isEmpty()) {
			// The last pillar of the set broke: the damage window, and the next set later.
			pillarSetUp = false;
			nextPillarSetAge = age + PILLAR_WAVE_TICKS;
			if (getState() == State.NONE) {
				stun(world);
			} else {
				stunTicks = -1;   // stunned as soon as the running attack ends
			}
		}
		if (stunTicks < 0 && getState() == State.NONE) {
			stun(world);
		}
		if (getState() == State.STUNNED) {
			if (--stunTicks <= 0) {
				stunTicks = 0;
				setState(State.NONE);
			} else if (age % 4 == 0) {
				world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + getHeight() + 0.2D, getZ(), 3,
					0.4D, 0.1D, 0.4D, 0.02D);
			}
		}
		if (!pillars.isEmpty() && age % 3 == 0) {
			// Shield of the pillars: a shell of cyan sparks around it.
			for (int i = 0; i < 3; i++) {
				double angle = random.nextDouble() * Math.PI * 2.0D;
				double h = random.nextDouble() * getHeight();
				double r = getWidth() * 0.75D;
				world.spawnParticles(ParticleTypes.END_ROD, getX() + Math.cos(angle) * r, getY() + h,
					getZ() + Math.sin(angle) * r, 1, 0.0D, 0.0D, 0.0D, 0.0D);
			}
		}
		if (unstable) {
			if (age % 2 == 0) {
				world.spawnParticles(CYAN_DUST, getX(), getY() + getHeight() * 0.5D, getZ(), 2, getWidth() * 0.5D,
					getHeight() * 0.4D, getWidth() * 0.5D, 0.0D);
			}
			if (getTarget() != null && getState() != State.DEVOUR && age >= nextFallAge) {
				nextFallAge = age + FALL_INTERVAL;
				dropCeilingCrystals(world);
			}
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
		if (!getWorld().isClient && isMutated() && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			if (hasStandingPillars()) {
				amount *= PILLAR_DAMAGE_TAKEN;
				if (getWorld() instanceof ServerWorld world) {
					world.spawnParticles(ParticleTypes.END_ROD, getX(), getBodyY(0.6D), getZ(), 4, 0.5D, 0.6D, 0.5D,
						0.02D);
					world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_HIT,
						getSoundCategory(), 1.2F, 0.8F);
				}
			} else if (getState() == State.STUNNED) {
				amount *= STUN_DAMAGE_TAKEN;
			}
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
			discardPillars();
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
		discardPillars();
		nextPillarSetAge = 0;
		stunTicks = 0;
		nextFallAge = 0;
		setState(State.NONE);
		setMutated(false);
		setModifier(EntityAttributes.GENERIC_ATTACK_DAMAGE, UNSTABLE_DAMAGE_ID, "Goblin Devourer unstable", 0.0D,
			EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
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
		applyMutationAttributes(mutated);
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
		return getState() != State.DEVOUR && getState() != State.STUNNED && super.isPushable();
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
				case SLAM -> TREMOR;
				case THROW -> THROW_SKULL;
				case DEVOUR -> DEVOUR;
				case CLAW -> CLAW;
				case BEAM -> BEAM;
				case CRYSTAL_LINE -> CRYSTAL_LINE;
				case SUMMON -> SLAM;
				case STUNNED -> STUNNED;
				case HOOK -> HOOK;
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
