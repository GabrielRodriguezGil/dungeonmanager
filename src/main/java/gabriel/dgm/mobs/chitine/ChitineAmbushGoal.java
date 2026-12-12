package gabriel.dgm.mobs.chitine;

import java.util.EnumSet;

import gabriel.dgm.mobs.goblin.shaman.ShamanRootEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Silk ambush of the {@link ChitineEntity}, with its target up to {@link #RANGE} blocks away and in sight, once every
 * ~12 s:
 * <ol>
 *   <li><b>Silk</b> ({@link #SPIT_TICK}): spits a thread that never misses and roots the target for 1.5 s.</li>
 *   <li><b>Leap</b>: jumps next to the target along a parabola. Skipped when it is already in reach.</li>
 *   <li><b>Flurry</b> ({@link #CUT_TICKS}): three cuts that cause Bleeding. The root lasts about as long as the whole
 *       combo, so it hardly ever misses.</li>
 * </ol>
 * The flight is driven with {@code move(SELF)}, so walls and ceilings still stop it. In a camp it only leaps inside the
 * area: a target it could not reach from there is not ambushed.
 * <p>
 * It shares the shaman's root immunity ({@link ShamanRootEntity#canRoot}): a player just freed is not ambushed for 3 s,
 * so a whole camp of chitines cannot keep a player rooted forever.
 */
public class ChitineAmbushGoal extends Goal {
	private static final double RANGE = 14.0D;
	/** Ticks from the start to the spit (matches the "silk_spit" animation). */
	private static final int SPIT_TICK = 8;
	private static final int MIN_FLIGHT_TICKS = 5;
	private static final int MAX_FLIGHT_TICKS = 8;
	/**
	 * Ticks of the flurry at which each cut lands (matches the "flurry" animation). 10 apart: closer ones would fall
	 * inside the target's invulnerability window and do nothing.
	 */
	private static final int[] CUT_TICKS = {2, 12, 22};
	private static final int FLURRY_TICKS = 28;
	/** Reach of the cuts, from centre to centre. */
	private static final double FLURRY_REACH = 3.5D;
	/** Distance to the target at which it lands. */
	private static final double LANDING_DISTANCE = 1.3D;
	private static final int COOLDOWN_TICKS = 240;
	private static final int COOLDOWN_SPREAD = 20;
	/** The first ambush comes after a random delay in this range, so a whole camp does not jump at once. */
	private static final int FIRST_DELAY_MIN = 20;
	private static final int FIRST_DELAY_MAX = 100;

	private final ChitineEntity actor;
	private LivingEntity target;
	/** Ticks into the current step (silk, leap or flurry). */
	private int ticks;
	private Vec3d takeoff;
	private Vec3d landing;
	private int flightTicks;

	public ChitineAmbushGoal(ChitineEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		LivingEntity candidate = actor.getTarget();
		if (!actor.isValidVictim(candidate)) {
			actor.setNextAmbushAge(-1);
			return false;
		}
		if (actor.getNextAmbushAge() < 0) {
			actor.setNextAmbushAge(actor.age + actor.getRandom().nextBetween(FIRST_DELAY_MIN, FIRST_DELAY_MAX));
		}
		if (actor.age < actor.getNextAmbushAge() || !actor.isOnGround()
				|| actor.getState() != ChitineEntity.State.NONE || actor.isReturningToCamp()
				|| actor.squaredDistanceTo(candidate) > RANGE * RANGE || !ShamanRootEntity.canRoot(candidate)
				|| !actor.getVisibilityCache().canSee(candidate)) {
			return false;
		}
		// In a camp, skip a target outside the area that the flurry could not reach from its edge.
		if (!inReach(actor.clampIntoCampArea(candidate.getPos()), candidate)) {
			return false;
		}
		target = candidate;
		return true;
	}

	/** The state goes back to NONE when the combo ends, or from outside when the camp resets the fight. */
	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && actor.getState() != ChitineEntity.State.NONE && actor.isValidVictim(target);
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		actor.getNavigation().stop();
		setStep(ChitineEntity.State.SILK);
		actor.setNextAmbushAge(actor.age + COOLDOWN_TICKS
			+ actor.getRandom().nextBetween(-COOLDOWN_SPREAD, COOLDOWN_SPREAD));
		// From now on, so two chitines do not ambush the same target at the same time.
		ShamanRootEntity.markRooted(target, SPIT_TICK + ChitineEntity.ROOT_TICKS);
		actor.playSound(SoundEvents.ENTITY_SPIDER_AMBIENT, 1.4F, 0.5F);
	}

	@Override
	public void stop() {
		actor.cutSilk();
		actor.fallDistance = 0.0F;
		actor.setState(ChitineEntity.State.NONE);
		target = null;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	private void setStep(ChitineEntity.State step) {
		ticks = 0;
		actor.setState(step);
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		faceTarget();
		ticks++;
		switch (actor.getState()) {
			case SILK -> tickSilk();
			case LEAP -> tickLeap();
			case FLURRY -> tickFlurry();
			default -> {
			}
		}
	}

	private void tickSilk() {
		if (ticks == SPIT_TICK) {
			actor.spitSilk(target);
		} else if (ticks > SPIT_TICK) {
			double melee = ChitineMeleeGoal.REACH + target.getWidth() * 0.5D;
			if (actor.squaredDistanceTo(target) <= melee * melee) {
				startFlurry();
			} else {
				startLeap();
			}
		}
	}

	private void startLeap() {
		takeoff = actor.getPos();
		landing = findLanding();
		flightTicks = MathHelper.clamp((int) Math.round(3.0D + takeoff.distanceTo(landing) * 0.4D), MIN_FLIGHT_TICKS,
			MAX_FLIGHT_TICKS);
		setStep(ChitineEntity.State.LEAP);
		actor.playSound(SoundEvents.ENTITY_SPIDER_HURT, 1.4F, 0.6F);
	}

	private void tickLeap() {
		double progress = ticks / (double) flightTicks;
		double height = 1.0D + takeoff.distanceTo(landing) * 0.1D;
		Vec3d point = takeoff.lerp(landing, progress).add(0.0D, 4.0D * height * progress * (1.0D - progress), 0.0D);
		// No setNoGravity (it would be saved with the mob): gravity only adds its step after this move, and the next
		// tick drops it.
		actor.setVelocity(Vec3d.ZERO);
		actor.move(MovementType.SELF, point.subtract(actor.getPos()));
		actor.fallDistance = 0.0F;
		if (ticks < flightTicks) {
			return;
		}
		actor.setVelocity(Vec3d.ZERO);
		if (inReach(actor.getPos(), target)) {
			startFlurry();
		} else {
			// A wall or a ceiling stopped the leap.
			actor.setState(ChitineEntity.State.NONE);
		}
	}

	private void startFlurry() {
		actor.cutSilk();
		setStep(ChitineEntity.State.FLURRY);
	}

	private void tickFlurry() {
		for (int cut : CUT_TICKS) {
			if (ticks == cut) {
				actor.playCut();
				if (inReach(actor.getPos(), target)) {
					actor.flurryCut(target);
				}
			}
		}
		if (ticks >= FLURRY_TICKS) {
			actor.setState(ChitineEntity.State.NONE);
		}
	}

	private static boolean inReach(Vec3d from, LivingEntity target) {
		return from.squaredDistanceTo(target.getPos()) <= FLURRY_REACH * FLURRY_REACH;
	}

	/**
	 * A free spot with floor next to the target, the nearest to the chitine's side first and always inside its camp area.
	 * Without any (a pillar, a ledge), the target's own position moved into the area.
	 */
	private Vec3d findLanding() {
		Vec3d center = target.getPos();
		double toActor = MathHelper.atan2(actor.getZ() - center.z, actor.getX() - center.x);
		for (int step : new int[] {0, 1, -1, 2, -2, 3, -3, 4}) {
			double angle = toActor + step * Math.PI / 4.0D;
			Vec3d spot = center.add(Math.cos(angle) * LANDING_DISTANCE, 0.0D, Math.sin(angle) * LANDING_DISTANCE);
			if (actor.clampIntoCampArea(spot).squaredDistanceTo(spot) < 1.0E-4D && canLandAt(spot)) {
				return spot;
			}
		}
		return actor.clampIntoCampArea(center);
	}

	private boolean canLandAt(Vec3d spot) {
		World world = actor.getWorld();
		Box box = actor.getDimensions(actor.getPose()).getBoxAt(spot);
		if (!world.isSpaceEmpty(actor, box)) {
			return false;
		}
		// Up to two blocks down: the target may be in the middle of a jump.
		BlockPos below = BlockPos.ofFloored(spot.x, spot.y - 0.1D, spot.z);
		for (int i = 0; i < 2; i++, below = below.down()) {
			if (!world.getBlockState(below).getCollisionShape(world, below).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private void faceTarget() {
		actor.getLookControl().lookAt(target, 60.0F, 60.0F);
		float yaw = (float) (MathHelper.atan2(target.getZ() - actor.getZ(), target.getX() - actor.getX())
			* 180.0D / Math.PI) - 90.0F;
		actor.setYaw(yaw);
		actor.setBodyYaw(yaw);
		actor.setHeadYaw(yaw);
	}
}
