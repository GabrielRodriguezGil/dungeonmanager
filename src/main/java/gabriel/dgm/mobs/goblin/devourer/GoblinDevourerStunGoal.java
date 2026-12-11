package gabriel.dgm.mobs.goblin.devourer;

import java.util.EnumSet;

import net.minecraft.entity.ai.goal.Goal;

/**
 * Keeps the {@link GoblinDevourerEntity} still while it is stunned (fase 30b: after its last crystal pillar breaks).
 * The entity itself counts the stun down and ends it.
 */
public class GoblinDevourerStunGoal extends Goal {
	private final GoblinDevourerEntity actor;

	public GoblinDevourerStunGoal(GoblinDevourerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		return actor.getState() == GoblinDevourerEntity.State.STUNNED;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && actor.getState() == GoblinDevourerEntity.State.STUNNED;
	}

	@Override
	public void start() {
		actor.getNavigation().stop();
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
	}
}
