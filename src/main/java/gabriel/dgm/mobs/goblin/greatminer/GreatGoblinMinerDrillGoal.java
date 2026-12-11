package gabriel.dgm.mobs.goblin.greatminer;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * Continuous drill of the {@link GreatGoblinMinerEntity}. When its target is close and the drill is off cooldown, the
 * goblin stops and starts its drills (wind-up, while it still turns to face the target), then locks its facing and
 * drills for a while, hitting a cone in front of it three times ({@link GreatGoblinMinerEntity#drillHit}), and finally
 * recovers for a moment. The {@code drill} animation is synced with {@link GreatGoblinMinerEntity#setDrilling}.
 * <p>
 * Hits are 10 ticks apart so the vanilla damage cooldown of players never swallows one.
 */
public class GreatGoblinMinerDrillGoal extends Goal {
	/** Ticks of wind-up (engine start) before the drilling starts. */
	private static final int WINDUP_TICKS = 12;
	/** Ticks of drilling. */
	private static final int DRILL_TICKS = 30;
	/** Ticks after the wind-up at which each drill hit lands. */
	private static final int[] HIT_TICKS = {5, 15, 25};
	/** Ticks the goblin stays still after drilling (recovery, end of the animation). */
	private static final int RECOVERY_TICKS = 8;
	/** Ticks between two drills. */
	private static final int COOLDOWN_TICKS = 200;
	/** The first drill of a fight comes a bit later, so it does not open every fight. */
	private static final int FIRST_DELAY_TICKS = 60;

	private final GreatGoblinMinerEntity actor;
	private final double squaredTriggerRange;
	private int ticks;
	private int nextDrillAge = -1;
	/** Facing locked at the end of the wind-up: the drill cone does not follow the players. */
	private float lockedYaw;

	public GreatGoblinMinerDrillGoal(GreatGoblinMinerEntity actor) {
		this.actor = actor;
		this.squaredTriggerRange = GreatGoblinMinerEntity.DRILL_TRIGGER_RANGE * GreatGoblinMinerEntity.DRILL_TRIGGER_RANGE;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity target = actor.getTarget();
		if (target == null || !target.isAlive()) {
			nextDrillAge = -1;
			return false;
		}
		if (nextDrillAge < 0) {
			nextDrillAge = actor.age + FIRST_DELAY_TICKS;
		}
		return actor.age >= nextDrillAge
			&& actor.isOnGround()
			&& actor.squaredDistanceTo(target) <= squaredTriggerRange
			&& actor.getVisibilityCache().canSee(target);
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < WINDUP_TICKS + DRILL_TICKS + RECOVERY_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		lockedYaw = actor.getHeadYaw();
		actor.getNavigation().stop();
		actor.setDrilling(true);
		actor.playDrillWarning();
	}

	@Override
	public void stop() {
		actor.setDrilling(false);
		nextDrillAge = actor.age + COOLDOWN_TICKS;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		LivingEntity target = actor.getTarget();
		if (ticks < WINDUP_TICKS) {
			if (target != null) {
				actor.getLookControl().lookAt(target, 30.0F, 30.0F);
				// Turn the whole body towards the target, so the cone points where the goblin looks.
				lockedYaw = actor.getHeadYaw();
			}
		} else {
			actor.setYaw(lockedYaw);
			actor.setBodyYaw(lockedYaw);
			actor.setHeadYaw(lockedYaw);
		}
		int drillTick = ticks - WINDUP_TICKS;
		if (drillTick >= 0 && drillTick < DRILL_TICKS) {
			for (int hitTick : HIT_TICKS) {
				if (drillTick == hitTick) {
					actor.drillHit(lockedYaw);
				}
			}
			if (drillTick % 10 == 0) {
				actor.playDrillLoop();
			}
		}
		ticks++;
	}
}
