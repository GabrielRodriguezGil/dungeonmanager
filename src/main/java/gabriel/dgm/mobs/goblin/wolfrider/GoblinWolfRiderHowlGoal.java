package gabriel.dgm.mobs.goblin.wolfrider;

import java.util.EnumSet;

import net.minecraft.entity.ai.goal.Goal;

/**
 * Pack howl of the {@link GoblinWolfRiderEntity}: the first time it drops below half health (once per fight) it stops,
 * raises the wolf's muzzle and howls ({@code howl} animation); at {@link #HOWL_TICK} the howl gives Pack Fury to the
 * mod's mobs around ({@link GoblinWolfRiderEntity#howl()}).
 */
public class GoblinWolfRiderHowlGoal extends Goal {
	private static final int DURATION_TICKS = 30;
	private static final int HOWL_TICK = 8;

	private final GoblinWolfRiderEntity actor;
	private int ticks;

	public GoblinWolfRiderHowlGoal(GoblinWolfRiderEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		return actor.wantsToHowl() && actor.isOnGround() && actor.getState() == GoblinWolfRiderEntity.State.NONE;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < DURATION_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setState(GoblinWolfRiderEntity.State.HOWL);
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		if (ticks == HOWL_TICK) {
			actor.howl();
		}
		ticks++;
	}

	@Override
	public void stop() {
		if (!actor.hasHowled() && actor.isAlive()) {
			actor.howl();  // interrupted before the howl tick: still howls, and never twice
		}
		actor.setState(GoblinWolfRiderEntity.State.NONE);
	}
}
