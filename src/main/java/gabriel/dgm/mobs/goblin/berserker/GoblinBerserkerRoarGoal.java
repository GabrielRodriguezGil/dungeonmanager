package gabriel.dgm.mobs.goblin.berserker;

import java.util.EnumSet;

import net.minecraft.entity.ai.goal.Goal;

/**
 * Rage roar of the {@link GoblinBerserkerEntity}: the first time it is enraged (below 50% health) it stops, throws its
 * arms open and roars ({@link GoblinBerserkerEntity#roar}): every player around is pushed back and slowed, and two
 * goblin warriors join the fight. It happens once, also across server restarts. It waits for any running attack to
 * finish (those cannot be interrupted).
 */
public class GoblinBerserkerRoarGoal extends Goal {
	private static final int ROAR_AT_TICKS = 10;
	private static final int TOTAL_TICKS = 30;

	private final GoblinBerserkerEntity actor;
	private int ticks;

	public GoblinBerserkerRoarGoal(GoblinBerserkerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		return actor.isEnraged() && !actor.hasRoared() && actor.isOnGround()
			&& actor.getState() == GoblinBerserkerEntity.State.NONE;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < TOTAL_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setState(GoblinBerserkerEntity.State.ROAR);
	}

	@Override
	public void stop() {
		if (!actor.hasRoared() && actor.isAlive()) {
			actor.roar();
		}
		actor.setState(GoblinBerserkerEntity.State.NONE);
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		if (++ticks == ROAR_AT_TICKS) {
			actor.roar();
		}
	}
}
