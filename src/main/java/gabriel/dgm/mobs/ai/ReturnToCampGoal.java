package gabriel.dgm.mobs.ai;

import java.util.EnumSet;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.util.math.Vec3d;

/**
 * Walks a camp mob back to its spawn point while it is outside its camp area ({@code CampManager} sets the flag).
 * Highest priority, so it interrupts chasing, kiting and wandering; abilities that cannot stop finish first.
 */
public class ReturnToCampGoal extends Goal {
	private static final double SPEED = 1.2D;
	private static final int REPATH_TICKS = 10;

	private final DungeonMobEntity actor;
	private int repathIn;

	public ReturnToCampGoal(DungeonMobEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		return actor.isReturningToCamp() && actor.getCampHome() != null;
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
		Vec3d home = actor.getCampHome();
		if (home == null) {
			return;
		}
		actor.getLookControl().lookAt(home.x, home.y + 1.0D, home.z);
		if (--repathIn <= 0 || actor.getNavigation().isIdle()) {
			repathIn = REPATH_TICKS;
			actor.getNavigation().startMovingTo(home.x, home.y, home.z, SPEED);
		}
	}
}
