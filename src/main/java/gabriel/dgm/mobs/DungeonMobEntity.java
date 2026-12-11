package gabriel.dgm.mobs;

import gabriel.dgm.items.gear.stats.ModAttributes;
import gabriel.dgm.mobs.ai.CampAreaNavigation;
import gabriel.dgm.mobs.ai.CampRoutineGoal;
import gabriel.dgm.mobs.ai.PatrolGoal;
import gabriel.dgm.mobs.ai.PatrolPath;
import gabriel.dgm.mobs.ai.ReturnToCampGoal;
import gabriel.dgm.mobs.ai.ReturnToPatrolGoal;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.combat.Taunt;
import gabriel.dgm.model.FloorScaling;
import gabriel.dgm.model.SpawnStats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * Base class for every mob added by Dungeon Manager.
 * <ul>
 *   <li>Never despawns: dungeon mobs only disappear when they die (spawn tracking frees the spawn then).</li>
 *   <li>Never spawns naturally: no biome spawns are registered, they only come from dungeon spawns or spawn eggs.</li>
 *   <li>Animated with GeckoLib. Subclasses provide animations named {@code idle}, {@code walk} and {@code attack}
 *       in {@code assets/dungeonmanager/animations/entity/<name>.animation.json}.</li>
 *   <li>Accepts per-spawn stat overrides ({@link #applySpawnStats}), including a regeneration rate that is
 *       not a vanilla attribute and is stored in the entity NBT.</li>
 *   <li>Floor scaling ({@link #applyFloorScaling}): on a dungeon with a floor, base health, damage and regeneration
 *       are multiplied once at spawn, and the floor is kept in the NBT ({@code DungeonFloor}) for the loot.</li>
 *   <li>Camp leash: while it belongs to a camp ({@code CampManager} sets the area every few ticks, it is not
 *       saved), it never paths out of the area ({@link CampAreaNavigation}) and walks back in when pushed out
 *       ({@link ReturnToCampGoal}).</li>
 *   <li>Camp routine (phase 38): without a target, a camp mob guards its spawn point, visits the props and chats
 *       ({@link CampRoutineGoal}) instead of wandering.</li>
 *   <li>Patrol (phase 24): while its spawn has a route ({@code PatrolManager} sets it every few ticks, it is not
 *       saved), it walks the points without a target ({@link PatrolGoal}) and walks back to the route after chasing
 *       too far ({@link ReturnToPatrolGoal}).</li>
 *   <li>Mana damage (phase 24b): part of every hit ignores Protection and Resistance ({@link ManaDamage}). The share
 *       comes from {@link ManaDamage#defaultShare} or the spawn's {@code mana_damage} stat (kept in the NBT,
 *       {@code DungeonManaShare}). Melee hits through vanilla {@link #tryAttack} get it here.</li>
 *   <li>Taunt (fase 39): a tank can force the mob to target them for a while ({@link #taunt}, {@link Taunt}). It is
 *       not saved and the camp reset drops it. Clients see it ({@link #isTaunted}) to draw a mark over the head.</li>
 * </ul>
 */
public abstract class DungeonMobEntity extends HostileEntity implements GeoEntity {
	protected static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	protected static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
	protected static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("attack");
	private static final String REGEN_NBT_KEY = "DungeonRegen";
	private static final String FLOOR_NBT_KEY = "DungeonFloor";
	private static final String MANA_NBT_KEY = "DungeonManaShare";
	/** True while a tank's taunt holds the mob (fase 39); synced for the mark over its head. */
	private static final TrackedData<Boolean> TAUNTED = DataTracker.registerData(DungeonMobEntity.class,
		TrackedDataHandlerRegistry.BOOLEAN);

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	/** Health regained per second (0 = none). */
	private float regenPerSecond;
	/** Floor of the dungeon the mob spawned in (0 = no floor). */
	private int dungeonFloor;
	/** Mana share (0–1) set by the spawn; negative = the mob's default. */
	private float manaShareOverride = -1.0F;
	/** Area of the camp this mob belongs to; null = standalone (no leash). Set by the camp manager, not saved. */
	private BlockBox campArea;
	/** Spawn point of the mob inside its camp. */
	private Vec3d campHome;
	/** True while the mob is outside its camp area and has to walk back. */
	private boolean returningToCamp;
	/** True in boss zones: the mob only guards its spawn point. */
	private boolean campGuardOnly;
	/** Block the camp routine stands on or walks to, so no other mob picks it; null = none. */
	private BlockPos campSpot;
	private final CampRoutineGoal campRoutine;
	/** Patrol route of the mob's spawn; null = no patrol. Set by the patrol manager, not saved. */
	private PatrolPath patrolPath;
	/** True while the patroller chased too far and walks back to its route. */
	private boolean returningToPatrol;
	/** Player whose taunt holds the mob (fase 39); null = not taunted. Server only, not saved. */
	private UUID tauntedBy;
	/** World time at which the taunt ends. */
	private long tauntEnd;

	protected DungeonMobEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		setPersistent();
		// Added here (after initGoals) so no subclass has to register it.
		goalSelector.add(0, new ReturnToCampGoal(this));
		goalSelector.add(0, new ReturnToPatrolGoal(this));
		// Above wandering (5 in every mob), below the attacks; only runs without a target.
		goalSelector.add(4, new PatrolGoal(this));
		campRoutine = new CampRoutineGoal(this);
		goalSelector.add(4, campRoutine);
	}

	/**
	 * Cuts the damage of players who wear gear with a damage penalty (the tank set, fase 26b) by
	 * {@link ModAttributes#DUNGEON_DAMAGE_PENALTY} percent. It works on the final amount, so enchantments, crits and
	 * other mods' bonuses are cut too, and only for the mobs of this mod. Arrows and spells count when the player is
	 * the attacker of the source.
	 */
	@Override
	public boolean damage(DamageSource source, float amount) {
		if (!getWorld().isClient) {
			amount = applyDamagePenalty(source, amount);
		}
		return super.damage(source, amount);
	}

	/** {@code amount} cut by the damage penalty of the player behind {@code source} (also used by the crystal pillar). */
	public static float applyDamagePenalty(DamageSource source, float amount) {
		if (source.getAttacker() instanceof PlayerEntity player) {
			EntityAttributeInstance penalty = player.getAttributeInstance(ModAttributes.DUNGEON_DAMAGE_PENALTY);
			if (penalty != null) {
				double percent = MathHelper.clamp(penalty.getValue(), 0.0D, 100.0D);
				amount *= (float) (1.0D - percent / 100.0D);
			}
		}
		return amount;
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(TAUNTED, false);
	}

	// ------------------------------------------------------------------ taunt (fase 39)

	/**
	 * The mob targets {@code player} for {@code ticks} ticks, whatever its target goals or who hits it. Taunting again
	 * refreshes the time; the last tank to taunt wins.
	 */
	public void taunt(PlayerEntity player, int ticks) {
		tauntedBy = player.getUuid();
		tauntEnd = getWorld().getTime() + ticks;
		dataTracker.set(TAUNTED, true);
		super.setTarget(player);
	}

	/** Ends the taunt (it ran out, the tank left or died, or the camp reset); the mob keeps its current target. */
	public void clearTaunt() {
		tauntedBy = null;
		tauntEnd = 0L;
		if (dataTracker.get(TAUNTED)) {
			dataTracker.set(TAUNTED, false);
		}
	}

	/** Whether a taunt holds the mob (both sides; on the client it only drives the mark over the head). */
	public boolean isTaunted() {
		return dataTracker.get(TAUNTED);
	}

	/** The player whose taunt still holds, or null (and the taunt is dropped) when it ran out or no longer counts. */
	@Nullable
	private PlayerEntity tauntTarget() {
		if (tauntedBy == null) {
			return null;
		}
		PlayerEntity player = getWorld().getPlayerByUuid(tauntedBy);
		if (player == null || !Taunt.canHoldTaunt(player) || getWorld().getTime() >= tauntEnd || !isAlive()) {
			clearTaunt();
			return null;
		}
		return player;
	}

	/** While taunted, any new target is the tank (null still passes: the next tick puts the tank back). */
	@Override
	public void setTarget(@Nullable LivingEntity target) {
		if (target != null && tauntedBy != null && !getWorld().isClient) {
			PlayerEntity taunter = tauntTarget();
			if (taunter != null) {
				target = taunter;
			}
		}
		super.setTarget(target);
	}

	/** Puts the tank back as the target every tick while the taunt holds. */
	private void tickTaunt() {
		if (tauntedBy == null) {
			return;
		}
		PlayerEntity taunter = tauntTarget();
		if (taunter != null && getTarget() != taunter) {
			super.setTarget(taunter);
		}
	}

	@Override
	protected EntityNavigation createNavigation(World world) {
		return new CampAreaNavigation(this, world);
	}

	// ------------------------------------------------------------------ camp leash

	/** {@code guardOnly}: the mob never leaves its spawn point to visit props or chat (boss zones). */
	public void setCampLeash(BlockBox area, Vec3d home, boolean guardOnly) {
		this.campArea = area;
		this.campHome = home;
		this.campGuardOnly = guardOnly;
	}

	public void clearCampLeash() {
		campArea = null;
		campHome = null;
		returningToCamp = false;
	}

	/** True when the camp routine is only standing guard: boss zones, and the mobs that override it (the big ones). */
	public boolean isCampGuardOnly() {
		return campGuardOnly;
	}

	public CampRoutineGoal getCampRoutine() {
		return campRoutine;
	}

	public BlockPos getCampSpot() {
		return campSpot;
	}

	public void setCampSpot(BlockPos spot) {
		campSpot = spot;
	}

	public BlockBox getCampArea() {
		return campArea;
	}

	public Vec3d getCampHome() {
		return campHome;
	}

	public boolean isReturningToCamp() {
		return returningToCamp && campArea != null;
	}

	public void setReturningToCamp(boolean returningToCamp) {
		this.returningToCamp = returningToCamp;
	}

	/** True when the mob has no camp or stands inside its camp area. */
	public boolean isInsideCampArea() {
		return campArea == null || campArea.contains(getBlockPos());
	}

	/**
	 * Pathfinding filter: while the mob is inside its camp area, blocks outside it are not walkable (one block of
	 * vertical slack, so a tight area still allows jumping). Outside the area everything is allowed, to walk back.
	 */
	public boolean isCampNodeAllowed(int x, int y, int z) {
		if (campArea == null || !isInsideCampArea()) {
			return true;
		}
		return x >= campArea.getMinX() && x <= campArea.getMaxX() && z >= campArea.getMinZ() && z <= campArea.getMaxZ()
			&& y >= campArea.getMinY() - 1 && y <= campArea.getMaxY() + 1;
	}

	/** The point moved horizontally into the camp area, leaving room for the mob's width. Unchanged without a camp. */
	public Vec3d clampIntoCampArea(Vec3d point) {
		if (campArea == null) {
			return point;
		}
		double half = getWidth() / 2.0D;
		return new Vec3d(clampAxis(point.x, campArea.getMinX(), campArea.getMaxX() + 1, half), point.y,
			clampAxis(point.z, campArea.getMinZ(), campArea.getMaxZ() + 1, half));
	}

	private static double clampAxis(double value, double min, double max, double half) {
		if (max - min <= half * 2.0D) {
			return (min + max) / 2.0D;
		}
		return MathHelper.clamp(value, min + half, max - half);
	}

	// ------------------------------------------------------------------ patrol (phase 24)

	public PatrolPath getPatrolPath() {
		return patrolPath;
	}

	/** The same route (by value) is not replaced, so the patrol goal keeps its progress. */
	public void setPatrolPath(PatrolPath path) {
		if (path == null) {
			clearPatrol();
		} else if (!path.equals(patrolPath)) {
			patrolPath = path;
		}
	}

	public void clearPatrol() {
		patrolPath = null;
		returningToPatrol = false;
	}

	public boolean isReturningToPatrol() {
		return returningToPatrol && patrolPath != null;
	}

	public void setReturningToPatrol(boolean returningToPatrol) {
		this.returningToPatrol = returningToPatrol;
	}

	/**
	 * Called by the camp manager when the camp resets the fight (nobody inside for a while), after healing the mob.
	 * Also called by the patrol manager when a patroller resets its fight (phase 24).
	 * Subclasses drop their fight state here (rage, summons...).
	 */
	public void onCampCombatReset() {
	}

	/** Vanilla attribute behind a stat, or {@code null} for stats that are not attributes (regeneration). */
	public static EntityAttribute attributeFor(SpawnStats.Stat stat) {
		return switch (stat) {
			case MAX_HEALTH -> EntityAttributes.GENERIC_MAX_HEALTH;
			case ATTACK_DAMAGE -> EntityAttributes.GENERIC_ATTACK_DAMAGE;
			case MOVEMENT_SPEED -> EntityAttributes.GENERIC_MOVEMENT_SPEED;
			case FOLLOW_RANGE -> EntityAttributes.GENERIC_FOLLOW_RANGE;
			case ARMOR -> EntityAttributes.GENERIC_ARMOR;
			case ARMOR_TOUGHNESS -> EntityAttributes.GENERIC_ARMOR_TOUGHNESS;
			case KNOCKBACK_RESISTANCE -> EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE;
			case REGENERATION, MANA_DAMAGE -> null;
		};
	}

	/**
	 * Applies a spawn's overrides on top of the base stats. Called once, before the mob is added to the world;
	 * attribute base values and the custom name are then persisted by vanilla NBT, regeneration by ours.
	 */
	public void applySpawnStats(SpawnStats stats) {
		if (stats == null) {
			return;
		}
		for (SpawnStats.Stat stat : SpawnStats.Stat.values()) {
			Double value = stats.get(stat);
			if (value == null) {
				continue;
			}
			if (stat == SpawnStats.Stat.MANA_DAMAGE) {
				manaShareOverride = (float) (value / 100.0D);
				continue;
			}
			EntityAttribute attribute = attributeFor(stat);
			if (attribute == null) {
				regenPerSecond = value.floatValue();
				continue;
			}
			EntityAttributeInstance instance = getAttributeInstance(attribute);
			if (instance != null) {
				instance.setBaseValue(value);
			}
		}
		String name = stats.getCustomName();
		if (name != null) {
			setCustomName(Text.literal(name));
		}
		setHealth(getMaxHealth());
	}

	/**
	 * Remembers the floor and multiplies the base health, attack damage and regeneration by the compound per-floor
	 * multipliers. Called once at spawn, after {@link #applySpawnStats} (the spawn's values are the base that scales).
	 * Only base values change, so bonuses added by other mods are not multiplied. Floor 1 or no floor: ×1.
	 */
	public void applyFloorScaling(int floor, FloorScaling scaling) {
		dungeonFloor = Math.max(0, floor);
		if (floor <= 1 || scaling == null) {
			return;
		}
		scaleBase(EntityAttributes.GENERIC_MAX_HEALTH, scaling.healthMultiplier(floor));
		scaleBase(EntityAttributes.GENERIC_ATTACK_DAMAGE, scaling.damageMultiplier(floor));
		regenPerSecond = (float) (regenPerSecond * scaling.regenMultiplier(floor));
		setHealth(getMaxHealth());
	}

	private void scaleBase(EntityAttribute attribute, double multiplier) {
		EntityAttributeInstance instance = getAttributeInstance(attribute);
		if (instance != null) {
			instance.setBaseValue(instance.getBaseValue() * multiplier);
		}
	}

	/** Floor of the dungeon where the mob spawned, or 0 when it has none. */
	public int getDungeonFloor() {
		return dungeonFloor;
	}

	public float getRegenPerSecond() {
		return regenPerSecond;
	}

	/** Share (0–1) of each hit dealt as mana damage: the spawn's override or the mob's default. */
	public float getManaShare() {
		return manaShareOverride >= 0.0F ? Math.min(manaShareOverride, 1.0F) : ManaDamage.defaultShare(getType());
	}

	/** Vanilla melee hit plus the mana top-up ({@link ManaDamage}). */
	@Override
	public boolean tryAttack(Entity target) {
		ManaDamage.Snapshot snapshot = ManaDamage.snapshot(target);
		float amount = ManaDamage.meleeAmount(this, target);
		boolean hit = super.tryAttack(target);
		if (hit) {
			ManaDamage.complete(snapshot, getDamageSources().mobAttack(this), amount, getManaShare());
		}
		return hit;
	}

	@Override
	public void tick() {
		if (!getWorld().isClient) {
			tickTaunt();
		}
		super.tick();
		if (!getWorld().isClient) {
			tickTaunt();
		}
		if (!getWorld().isClient && regenPerSecond > 0.0F && isAlive() && getHealth() < getMaxHealth()) {
			heal(regenPerSecond / 20.0F);
		}
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (regenPerSecond > 0.0F) {
			nbt.putFloat(REGEN_NBT_KEY, regenPerSecond);
		}
		if (dungeonFloor > 0) {
			nbt.putInt(FLOOR_NBT_KEY, dungeonFloor);
		}
		if (manaShareOverride >= 0.0F) {
			nbt.putFloat(MANA_NBT_KEY, manaShareOverride);
		}
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		regenPerSecond = Math.max(0.0F, nbt.getFloat(REGEN_NBT_KEY));
		dungeonFloor = Math.max(0, nbt.getInt(FLOOR_NBT_KEY));
		manaShareOverride = nbt.contains(MANA_NBT_KEY) ? MathHelper.clamp(nbt.getFloat(MANA_NBT_KEY), 0.0F, 1.0F) : -1.0F;
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state ->
			state.setAndContinue(state.isMoving() ? WALK : IDLE)));
		controllers.add(new AnimationController<>(this, "attack", 1, state -> {
			if (handSwinging) {
				return state.setAndContinue(ATTACK);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
