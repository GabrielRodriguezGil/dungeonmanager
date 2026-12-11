package gabriel.dgm.mobs.goblin.wolfrider;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.FuzzyTargeting;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.util.math.Vec3d;

/**
 * Hit and run of the {@link GoblinWolfRiderEntity}: after the piercing thrust (requested by
 * {@link GoblinWolfRiderMeleeGoal}) the rider trots away to a point {@link #MIN_DISTANCE}-{@link #MAX_DISTANCE}
 * blocks from its target and gets the charge ready, so it comes back ramming. At most {@link #MAX_TICKS}. Inside a
 * camp the navigation never leaves the camp area. With nowhere to go it just keeps fighting in melee.
 */
public class GoblinWolfRiderRetreatGoal extends Goal {
	private static final double MIN_DISTANCE = 8.0D;
	private static final double MAX_DISTANCE = 10.0D;
	private static final int MAX_TICKS = 60;
	private static final double SPEED = 1.2D;
	private static final int ATTEMPTS = 6;

	private final GoblinWolfRiderEntity actor;
	private int ticks;

	public GoblinWolfRiderRetreatGoal(GoblinWolfRiderEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		if (!actor.isRetreatRequested()) {
			return false;
		}
		actor.setRetreatRequested(false);
		LivingEntity target = actor.getTarget();
		if (target == null || !target.isAlive() || actor.getState() != GoblinWolfRiderEntity.State.NONE) {
			return false;
		}
		for (int i = 0; i < ATTEMPTS; i++) {
			Vec3d point = FuzzyTargeting.findFrom(actor, (int) MAX_DISTANCE + 2, 4, target.getPos());
			if (point == null) {
				continue;
			}
			double distance = point.distanceTo(target.getPos());
			if (distance >= MIN_DISTANCE - 1.0D && actor.getNavigation().startMovingTo(point.x, point.y, point.z, SPEED)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
	}

	@Override
	public boolean shouldContinue() {
		LivingEntity target = actor.getTarget();
		return ticks < MAX_TICKS && target != null && target.isAlive() && !actor.getNavigation().isIdle()
			&& actor.squaredDistanceTo(target) < MAX_DISTANCE * MAX_DISTANCE;
	}

	@Override
	public void tick() {
		ticks++;
	}

	@Override
	public void stop() {
		actor.getNavigation().stop();
		// Come back ramming.
		actor.setNextChargeAge(actor.age);
	}
}
