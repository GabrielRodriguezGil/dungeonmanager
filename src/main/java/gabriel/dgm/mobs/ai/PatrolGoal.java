package gabriel.dgm.mobs.ai;

import java.util.EnumSet;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.util.math.Vec3d;

/**
 * Walks a mob through its patrol route (phase 24) while it has no target: point after point, waiting the pause of each
 * one, in a loop or back and forth. Priority 4: above wandering (5), below every attack. On start (spawn, end of a
 * fight, reload) it heads to the closest point. A point it cannot reach within {@link #MAX_TICKS_TO_POINT} is skipped.
 */
public class PatrolGoal extends Goal {
	private static final double SPEED = 0.8D;
	private static final int REPATH_TICKS = 20;
	private static final int MAX_TICKS_TO_POINT = 200;
	private static final double ARRIVE_HORIZONTAL = 1.5D;
	private static final double ARRIVE_VERTICAL = 2.0D;

	private final DungeonMobEntity actor;
	private PatrolPath path;
	private int index;
	/** +1 or -1 (only back-and-forth routes turn around). */
	private int direction = 1;
	private int pauseLeft;
	private int repathIn;
	private int ticksToPoint;

	public PatrolGoal(DungeonMobEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		PatrolPath current = actor.getPatrolPath();
		return current != null && current.size() >= 2 && actor.getTarget() == null && !actor.isReturningToPatrol()
			&& !actor.isReturningToCamp();
	}

	@Override
	public boolean shouldContinue() {
		return canStart();
	}

	@Override
	public void start() {
		PatrolPath current = actor.getPatrolPath();
		if (current != path) {
			path = current;
			direction = 1;
		}
		if (path == null || path.size() < 2) {
			// The route was removed in between (canStart is checked every other tick, tick runs every tick).
			return;
		}
		index = path.nearestIndex(actor.getPos());
		pauseLeft = 0;
		repathIn = 0;
		ticksToPoint = 0;
	}

	@Override
	public void stop() {
		actor.getNavigation().stop();
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		if (actor.getPatrolPath() != path) {
			// The route was edited (or removed) while walking it.
			start();
		}
		if (path == null || path.size() < 2) {
			// No route any more: stand still until the goal selector stops this goal (next tick).
			actor.getNavigation().stop();
			return;
		}
		if (pauseLeft > 0) {
			pauseLeft--;
			Vec3d next = path.point(nextIndex());
			actor.getLookControl().lookAt(next.x, next.y + actor.getStandingEyeHeight(), next.z);
			if (pauseLeft == 0) {
				advance();
			}
			return;
		}
		Vec3d target = path.point(index);
		double dx = target.x - actor.getX();
		double dz = target.z - actor.getZ();
		if (dx * dx + dz * dz <= ARRIVE_HORIZONTAL * ARRIVE_HORIZONTAL
				&& Math.abs(target.y - actor.getY()) <= ARRIVE_VERTICAL) {
			actor.getNavigation().stop();
			int pause = path.pause(index);
			if (pause > 0) {
				pauseLeft = pause;
			} else {
				advance();
			}
			return;
		}
		if (++ticksToPoint > MAX_TICKS_TO_POINT) {
			// Unreachable (blocked corridor, point inside a wall...): go on with the next one.
			advance();
			return;
		}
		if (--repathIn <= 0 || actor.getNavigation().isIdle()) {
			repathIn = REPATH_TICKS;
			actor.getNavigation().startMovingTo(target.x, target.y, target.z, SPEED);
		}
	}

	private int nextIndex() {
		int size = path.size();
		if (path.loop()) {
			return (index + 1) % size;
		}
		int next = index + direction;
		return next < 0 || next >= size ? index - direction : next;
	}

	private void advance() {
		int size = path.size();
		if (!path.loop() && (index + direction < 0 || index + direction >= size)) {
			direction = -direction;
		}
		index = nextIndex();
		ticksToPoint = 0;
		repathIn = 0;
	}
}
