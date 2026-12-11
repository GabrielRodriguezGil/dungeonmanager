package gabriel.dgm.mobs.goblin.devourer;

import java.util.EnumSet;

import net.minecraft.entity.ai.goal.Goal;

/**
 * Transition of the {@link GoblinDevourerEntity} (fase 30a): the first time it drops below 50% health it stops for
 * {@link #TOTAL_TICKS} ticks (3 s), invulnerable: it digs its claw into the ground, pulls out a mana crystal, eats
 * it and roars, pushing everyone around away, and mutates ({@link GoblinDevourerEntity#devourEffects}). The core is
 * only visual (the room has nothing to place). Once per fight: the mutation is kept in the NBT and only the camp
 * combat reset undoes it (which also stops a transition halfway). It waits for a running attack to finish.
 */
public class GoblinDevourerDevourGoal extends Goal {
	/** 3 s: matches the "devour" animation (the roar and the mutation happen at tick 45). */
	private static final int TOTAL_TICKS = 60;

	private final GoblinDevourerEntity actor;
	private int ticks;
	private int epoch;

	public GoblinDevourerDevourGoal(GoblinDevourerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		return !actor.isMutated() && actor.isAlive() && actor.getState() == GoblinDevourerEntity.State.NONE
			&& actor.getHealth() < actor.getMaxHealth() * GoblinDevourerEntity.MUTATE_HEALTH_FRACTION;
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
		actor.setState(GoblinDevourerEntity.State.DEVOUR);
	}

	@Override
	public void stop() {
		if (actor.getState() == GoblinDevourerEntity.State.DEVOUR) {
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
		actor.devourEffects(ticks);
		ticks++;
	}
}
