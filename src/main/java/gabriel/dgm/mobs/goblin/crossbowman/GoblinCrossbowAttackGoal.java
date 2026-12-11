package gabriel.dgm.mobs.goblin.crossbowman;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

/**
 * AI of the goblin crossbowman. Unlike the archer it does not strafe: it walks until the target is in range and in
 * sight, backs off when the target gets close and otherwise stands still.
 * <p>
 * Each shot: it plants itself and aims for {@link #AIM_TICKS} (crossbow click and a red line to the target), locks
 * the aim point {@link #AIM_TICKS} - {@link #LOCK_TICK} ticks before firing (so a last-moment side step dodges it),
 * fires and reloads for {@link #RELOAD_TICKS}. One shot every ~4.5 s.
 */
public class GoblinCrossbowAttackGoal extends Goal {
	private static final float RANGE = 18.0F;
	private static final float SQUARED_RANGE = RANGE * RANGE;
	/** Closer than this (and not aiming) it backs off. */
	private static final double SQUARED_BACK_OFF = 7.0D * 7.0D;
	private static final int AIM_TICKS = 20;
	/** Tick of the aim when the shot direction is locked. */
	private static final int LOCK_TICK = 15;
	private static final int RELOAD_TICKS = 70;
	/** Delay before the first shot once the target is in sight. */
	private static final int FIRST_SHOT_DELAY = 20;
	/** Out of sight for this long while aiming, the aim is cancelled. */
	private static final int LOST_SIGHT_TICKS = 60;

	private final GoblinCrossbowmanEntity actor;
	private final double speed;
	private int cooldown;
	private int aimTicks = -1;
	private Vec3d lockedAim;
	private int targetSeeingTicker;

	public GoblinCrossbowAttackGoal(GoblinCrossbowmanEntity actor, double speed) {
		this.actor = actor;
		this.speed = speed;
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
		actor.setAttacking(true);
		cooldown = FIRST_SHOT_DELAY;
	}

	@Override
	public void stop() {
		actor.setAttacking(false);
		targetSeeingTicker = 0;
		aimTicks = -1;
		lockedAim = null;
		actor.setShotState(GoblinCrossbowmanEntity.STATE_IDLE);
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
		double distance = actor.squaredDistanceTo(target);
		boolean canSee = actor.getVisibilityCache().canSee(target);
		if (canSee != targetSeeingTicker > 0) {
			targetSeeingTicker = 0;
		}
		targetSeeingTicker += canSee ? 1 : -1;

		if (aimTicks >= 0) {
			tickAim(target);
			return;
		}

		boolean inPosition = distance <= SQUARED_RANGE && targetSeeingTicker >= 5;
		if (!inPosition) {
			actor.getNavigation().startMovingTo(target, speed);
		} else if (distance < SQUARED_BACK_OFF) {
			actor.getNavigation().stop();
			actor.getMoveControl().strafeTo(-0.6F, 0.0F);
		} else {
			actor.getNavigation().stop();
		}
		actor.getLookControl().lookAt(target, 30.0F, 30.0F);

		if (cooldown > 0) {
			cooldown--;
			if (cooldown == RELOAD_TICKS / 2 && actor.getShotState() == GoblinCrossbowmanEntity.STATE_RELOADING) {
				actor.playSound(SoundEvents.ITEM_CROSSBOW_LOADING_MIDDLE, 0.8F, 0.8F);
			}
			if (cooldown == 0) {
				actor.setShotState(GoblinCrossbowmanEntity.STATE_IDLE);
			}
		} else if (inPosition && canSee) {
			aimTicks = 0;
			lockedAim = null;
			actor.getNavigation().stop();
			actor.setShotState(GoblinCrossbowmanEntity.STATE_AIMING);
			actor.playSound(SoundEvents.ITEM_CROSSBOW_LOADING_END, 1.0F, 1.1F);
		}
	}

	private void tickAim(LivingEntity target) {
		actor.getNavigation().stop();
		if (targetSeeingTicker < -LOST_SIGHT_TICKS) {
			aimTicks = -1;
			lockedAim = null;
			cooldown = FIRST_SHOT_DELAY;
			actor.setShotState(GoblinCrossbowmanEntity.STATE_IDLE);
			return;
		}
		aimTicks++;
		if (aimTicks == LOCK_TICK || lockedAim == null && aimTicks > LOCK_TICK) {
			lockedAim = aimPoint(target);
		}
		Vec3d aim = lockedAim != null ? lockedAim : aimPoint(target);
		actor.getLookControl().lookAt(aim.x, aim.y, aim.z, 30.0F, 30.0F);
		if (aimTicks % 2 == 0) {
			actor.drawAimLine(extend(aim));
		}
		if (aimTicks >= AIM_TICKS) {
			actor.shootAt(aim);
			aimTicks = -1;
			lockedAim = null;
			cooldown = RELOAD_TICKS;
			actor.setShotState(GoblinCrossbowmanEntity.STATE_RELOADING);
			actor.playSound(SoundEvents.ITEM_CROSSBOW_LOADING_START, 0.8F, 0.9F);
		} else if (aimTicks == AIM_TICKS - 2) {
			actor.playSound(SoundEvents.ITEM_CROSSBOW_LOADING_MIDDLE, 0.6F, 1.4F);
		}
	}

	private static Vec3d aimPoint(LivingEntity target) {
		return new Vec3d(target.getX(), target.getBodyY(0.5D), target.getZ());
	}

	/** The line goes a little past the aim point, so it is seen reaching the target. */
	private Vec3d extend(Vec3d aim) {
		Vec3d from = actor.getMuzzlePos();
		return from.add(aim.subtract(from).multiply(1.1D));
	}
}
