package gabriel.dgm.mobs.goblin.wolfrider;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Wolf charge of the {@link GoblinWolfRiderEntity}. With its target {@link #MIN_DISTANCE}-{@link #MAX_DISTANCE} blocks
 * away and in sight, the wolf crouches and growls for {@link #WINDUP_TICKS} (dust under its paws), then rams in a
 * straight line at {@link #SPEED} blocks per tick for up to {@link #CHARGE_TICKS}. Every player it touches is hit once
 * ({@link GoblinWolfRiderEntity#chargeHit}).
 * <p>
 * The direction is locked {@link #LOCK_BEFORE_TICKS} before it sets off: a side step at the last moment dodges it.
 * The run is driven with {@code move(SELF)}, so blocks stop it (1-block steps are climbed); running head-on into a
 * wall stuns it for {@link #STUN_TICKS}. In a camp, a charge that would leave the area stops at the edge, unstunned.
 * Once every {@link #COOLDOWN_TICKS}; the first one {@link #FIRST_DELAY_TICKS} after it finds a target, or right after
 * a retreat ({@link GoblinWolfRiderRetreatGoal}).
 */
public class GoblinWolfRiderChargeGoal extends Goal {
	private static final double MIN_DISTANCE = 6.0D;
	private static final double MAX_DISTANCE = 14.0D;
	private static final int WINDUP_TICKS = 16;
	private static final int LOCK_BEFORE_TICKS = 5;
	private static final int CHARGE_TICKS = 24;
	private static final double SPEED = 0.9D;
	private static final int STUN_TICKS = 30;
	private static final int COOLDOWN_TICKS = 200;
	private static final int FIRST_DELAY_TICKS = 60;
	/** Below this fraction of the intended step, the run counts as blocked. */
	private static final double BLOCKED_FRACTION = 0.3D;

	private final GoblinWolfRiderEntity actor;
	private final Set<UUID> hitPlayers = new HashSet<>();
	private LivingEntity target;
	private Vec3d direction;
	private int ticks;
	/** Tick (counted from the start of the goal) at which the run ended, or -1 while it goes on. */
	private int endTick;
	private boolean stunned;

	public GoblinWolfRiderChargeGoal(GoblinWolfRiderEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		LivingEntity candidate = actor.getTarget();
		if (candidate == null || !candidate.isAlive()) {
			actor.setNextChargeAge(-1);
			return false;
		}
		if (actor.getNextChargeAge() < 0) {
			actor.setNextChargeAge(actor.age + FIRST_DELAY_TICKS);
		}
		if (actor.age < actor.getNextChargeAge() || !actor.isOnGround()
				|| actor.getState() != GoblinWolfRiderEntity.State.NONE) {
			return false;
		}
		double distance = actor.distanceTo(candidate);
		if (distance < MIN_DISTANCE || distance > MAX_DISTANCE || !actor.getVisibilityCache().canSee(candidate)) {
			return false;
		}
		target = candidate;
		return true;
	}

	@Override
	public boolean shouldContinue() {
		if (!actor.isAlive()) {
			return false;
		}
		return endTick < 0 || ticks < endTick + (stunned ? STUN_TICKS : 0);
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		endTick = -1;
		stunned = false;
		direction = null;
		hitPlayers.clear();
		actor.getNavigation().stop();
		actor.setState(GoblinWolfRiderEntity.State.CHARGE_WINDUP);
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		if (ticks < WINDUP_TICKS) {
			windup();
		} else if (endTick < 0) {
			run();
		}
		ticks++;
	}

	private void windup() {
		actor.chargeWindupTick(ticks);
		if (direction == null) {
			// Still tracking the target until the direction locks.
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
			Vec3d toTarget = target.getPos().subtract(actor.getPos());
			face(toTarget);
			if (ticks >= WINDUP_TICKS - LOCK_BEFORE_TICKS) {
				Vec3d flat = new Vec3d(toTarget.x, 0.0D, toTarget.z);
				direction = flat.lengthSquared() < 1.0E-4D ? actor.getRotationVector() : flat.normalize();
			}
		} else {
			face(direction);
		}
		if (ticks == WINDUP_TICKS - 1) {
			actor.setState(GoblinWolfRiderEntity.State.CHARGE);
			actor.playChargeStart();
		}
	}

	private void run() {
		int runTick = ticks - WINDUP_TICKS;
		face(direction);
		Vec3d step = direction.multiply(SPEED);
		if (actor.getCampArea() != null && actor.isInsideCampArea()) {
			Vec3d next = actor.getPos().add(step);
			if (!actor.getCampArea().contains(BlockPos.ofFloored(next.x, actor.getY(), next.z))) {
				finish(false);
				return;
			}
		}
		Vec3d before = actor.getPos();
		actor.setVelocity(Vec3d.ZERO);
		actor.move(MovementType.SELF, new Vec3d(step.x, actor.isOnGround() ? -0.1D : -0.4D, step.z));
		actor.fallDistance = 0.0F;
		if (runTick % 4 == 0) {
			actor.playGallop();
		}
		for (PlayerEntity player : actor.getWorld().getEntitiesByClass(PlayerEntity.class,
				actor.getBoundingBox().expand(0.3D, 0.0D, 0.3D), p -> p.isAlive() && !p.isSpectator())) {
			if (hitPlayers.add(player.getUuid())) {
				actor.chargeHit(player, direction);
			}
		}
		Vec3d moved = actor.getPos().subtract(before);
		double horizontal = Math.sqrt(moved.x * moved.x + moved.z * moved.z);
		if (actor.horizontalCollision && horizontal < SPEED * BLOCKED_FRACTION) {
			finish(true);
		} else if (runTick + 1 >= CHARGE_TICKS || actor.isTouchingWater()) {
			finish(false);
		}
	}

	private void finish(boolean hitWall) {
		endTick = ticks + 1;
		stunned = hitWall;
		actor.setVelocity(Vec3d.ZERO);
		if (hitWall) {
			actor.setState(GoblinWolfRiderEntity.State.STUNNED);
			actor.playWallHit();
		} else {
			actor.setState(GoblinWolfRiderEntity.State.NONE);
		}
	}

	private void face(Vec3d toward) {
		float yaw = (float) (MathHelper.atan2(toward.z, toward.x) * 180.0D / Math.PI) - 90.0F;
		actor.setYaw(yaw);
		actor.setBodyYaw(yaw);
		actor.setHeadYaw(yaw);
	}

	@Override
	public void stop() {
		actor.setState(GoblinWolfRiderEntity.State.NONE);
		actor.setNextChargeAge(actor.age + COOLDOWN_TICKS);
		target = null;
		direction = null;
	}
}
