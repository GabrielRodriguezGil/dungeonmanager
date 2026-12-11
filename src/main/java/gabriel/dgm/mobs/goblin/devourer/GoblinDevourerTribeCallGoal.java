package gabriel.dgm.mobs.goblin.devourer;

import java.util.EnumSet;

import net.minecraft.entity.ai.goal.Goal;

/**
 * Call of the tribe of the {@link GoblinDevourerEntity}: the first time it drops below 75% health it stops, lifts its
 * staff and three goblin shamans and three goblin archers join the fight (hotfix 1.49.0, was one of each) ({@link GoblinDevourerEntity#callTribe}). Once per
 * fight (kept in the NBT); a combat reset allows it again. It waits for a running attack to finish.
 */
public class GoblinDevourerTribeCallGoal extends Goal {
	private static final int CALL_AT_TICKS = 15;
	private static final int TOTAL_TICKS = 30;

	private final GoblinDevourerEntity actor;
	private int ticks;
	private int epoch;

	public GoblinDevourerTribeCallGoal(GoblinDevourerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		return !actor.hasCalledTribe() && actor.isOnGround() && actor.getState() == GoblinDevourerEntity.State.NONE
			&& actor.getHealth() < actor.getMaxHealth() * GoblinDevourerEntity.CALL_HEALTH_FRACTION;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < TOTAL_TICKS && epoch == actor.getFightEpoch();
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		epoch = actor.getFightEpoch();
		actor.getNavigation().stop();
		actor.setState(GoblinDevourerEntity.State.CALL);
		actor.playCastSound();
	}

	@Override
	public void stop() {
		if (actor.getState() == GoblinDevourerEntity.State.CALL) {
			actor.setState(GoblinDevourerEntity.State.NONE);
		}
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		if (++ticks == CALL_AT_TICKS && !actor.hasCalledTribe()) {
			actor.callTribe();
		}
	}
}
