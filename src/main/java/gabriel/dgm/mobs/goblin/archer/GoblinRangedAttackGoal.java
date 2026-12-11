package gabriel.dgm.mobs.goblin.archer;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * Same behaviour as the vanilla {@code BowAttackGoal} (keeps its distance, strafes, backs off when the target gets
 * close) but it does not need a bow in hand: the archer holds nothing, so no mod that rescales bow shots by mobs
 * touches it. Drawing is tracked with {@link GoblinArcherEntity#setDrawing} for the animation.
 */
public class GoblinRangedAttackGoal extends Goal {
	private static final int DRAW_TICKS = 20;

	private final GoblinArcherEntity actor;
	private final double speed;
	private final int attackInterval;
	private final float squaredRange;
	private int cooldown = -1;
	private int drawTicks = -1;
	private int targetSeeingTicker;
	private boolean movingToLeft;
	private boolean backward;
	private int combatTicks = -1;

	public GoblinRangedAttackGoal(GoblinArcherEntity actor, double speed, int attackInterval, float range) {
		this.actor = actor;
		this.speed = speed;
		this.attackInterval = attackInterval;
		this.squaredRange = range * range;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		return actor.getTarget() != null;
	}

	@Override
	public boolean shouldContinue() {
		return canStart() || !actor.getNavigation().isIdle();
	}

	@Override
	public void start() {
		super.start();
		actor.setAttacking(true);
	}

	@Override
	public void stop() {
		super.stop();
		actor.setAttacking(false);
		targetSeeingTicker = 0;
		cooldown = -1;
		stopDrawing();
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
		double distance = actor.squaredDistanceTo(target.getX(), target.getY(), target.getZ());
		boolean canSee = actor.getVisibilityCache().canSee(target);
		if (canSee != targetSeeingTicker > 0) {
			targetSeeingTicker = 0;
		}
		targetSeeingTicker += canSee ? 1 : -1;

		if (distance <= squaredRange && targetSeeingTicker >= 20) {
			actor.getNavigation().stop();
			combatTicks++;
		} else {
			actor.getNavigation().startMovingTo(target, speed);
			combatTicks = -1;
		}
		if (combatTicks >= 20) {
			if (actor.getRandom().nextFloat() < 0.3F) {
				movingToLeft = !movingToLeft;
			}
			if (actor.getRandom().nextFloat() < 0.3F) {
				backward = !backward;
			}
			combatTicks = 0;
		}
		if (combatTicks > -1) {
			if (distance > squaredRange * 0.75F) {
				backward = false;
			} else if (distance < squaredRange * 0.25F) {
				backward = true;
			}
			actor.getMoveControl().strafeTo(backward ? -0.5F : 0.5F, movingToLeft ? 0.5F : -0.5F);
			actor.lookAtEntity(target, 30.0F, 30.0F);
		} else {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
		}

		if (drawTicks >= 0) {
			if (!canSee && targetSeeingTicker < -60) {
				stopDrawing();
			} else if (canSee && ++drawTicks >= DRAW_TICKS) {
				stopDrawing();
				actor.shootAt(target);
				cooldown = attackInterval;
			}
		} else if (--cooldown <= 0 && targetSeeingTicker >= -60) {
			drawTicks = 0;
			actor.setDrawing(true);
		}
	}

	private void stopDrawing() {
		drawTicks = -1;
		actor.setDrawing(false);
	}
}
