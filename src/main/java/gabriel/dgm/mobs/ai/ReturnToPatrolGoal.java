package gabriel.dgm.mobs.ai;

import java.util.EnumSet;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.util.math.Vec3d;

/**
 * Walks a patroller back to the closest point of its route after it chased a target too far ({@code PatrolManager}
 * sets the flag). Highest priority, like {@link ReturnToCampGoal}; the target is dropped every tick so it does not
 * turn around halfway.
 */
public class ReturnToPatrolGoal extends Goal {
	private static final double SPEED = 1.2D;
	private static final int REPATH_TICKS = 20;

	private final DungeonMobEntity actor;
	private int repathIn;

	public ReturnToPatrolGoal(DungeonMobEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		return actor.isReturningToPatrol() && actor.getPatrolPath() != null;
	}

	@Override
	public boolean shouldContinue() {
		return canStart();
	}

	@Override
	public void start() {
		repathIn = 0;
	}

	@Override
	public void stop() {
		actor.getNavigation().stop();
	}

	@Override
	public void tick() {
		PatrolPath path = actor.getPatrolPath();
		if (path == null) {
			return;
		}
		actor.setTarget(null);
		if (--repathIn <= 0 || actor.getNavigation().isIdle()) {
			repathIn = REPATH_TICKS;
			Vec3d point = path.point(path.nearestIndex(actor.getPos()));
			actor.getLookControl().lookAt(point.x, point.y + actor.getStandingEyeHeight(), point.z);
			actor.getNavigation().startMovingTo(point.x, point.y, point.z, SPEED);
		}
	}
}
