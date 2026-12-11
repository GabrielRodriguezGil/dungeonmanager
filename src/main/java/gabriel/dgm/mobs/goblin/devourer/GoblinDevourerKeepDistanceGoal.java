package gabriel.dgm.mobs.goblin.devourer;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * Movement of the {@link GoblinDevourerEntity} in a fight. In phase 1 it walks towards its target until it is about
 * {@link #HOLD_DISTANCE} blocks away and can see it, and then stands its ground. Unlike the goblin shaman it never
 * backs off, so the tank can stick to it (and eat a claw swipe or a tremor). In phase 2 (fase 30b) it fights in
 * melee: it chases its target until it is in reach of the crystal claw.
 */
public class GoblinDevourerKeepDistanceGoal extends Goal {
	/** It stops walking at this distance... */
	private static final double HOLD_DISTANCE = 8.0D;
	/** ...and walks again once the target is farther than this. */
	private static final double RESUME_DISTANCE = 10.0D;
	private static final int REPATH_TICKS = 10;
	/** Phase 2: stops at this distance from its edge to the target's... */
	private static final double MELEE_HOLD_DISTANCE = 1.0D;
	/** ...and chases again past this one. */
	private static final double MELEE_RESUME_DISTANCE = 2.0D;

	private final GoblinDevourerEntity actor;
	private boolean approaching;
	private int repath;

	public GoblinDevourerKeepDistanceGoal(GoblinDevourerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity target = actor.getTarget();
		return target != null && target.isAlive();
	}

	@Override
	public void start() {
		actor.setAttacking(true);
		approaching = true;
		repath = 0;
	}

	@Override
	public void stop() {
		actor.setAttacking(false);
		actor.getNavigation().stop();
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		LivingEntity target = actor.getTarget();
		if (target == null) {
			return;
		}
		boolean melee = actor.isMutated();
		double distance = melee ? actor.edgeDistanceTo(target) : actor.distanceTo(target);
		boolean canSee = actor.getVisibilityCache().canSee(target);
		if (!canSee || distance > (melee ? MELEE_RESUME_DISTANCE : RESUME_DISTANCE)) {
			approaching = true;
		} else if (distance <= (melee ? MELEE_HOLD_DISTANCE : HOLD_DISTANCE)) {
			approaching = false;
		}
		if (approaching) {
			if (--repath <= 0) {
				repath = REPATH_TICKS;
				actor.getNavigation().startMovingTo(target, 1.0D);
			}
		} else {
			actor.getNavigation().stop();
		}
		actor.getLookControl().lookAt(target, 30.0F, 30.0F);
	}
}
