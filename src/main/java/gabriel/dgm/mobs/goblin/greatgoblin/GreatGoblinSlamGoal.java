package gabriel.dgm.mobs.goblin.greatgoblin;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * Ground slam of the {@link GreatGoblinEntity}. When its target is close and the slam is off cooldown, the goblin
 * stops, winds up (the {@code slam} animation, synced with {@link GreatGoblinEntity#setSlamming}), hits the ground
 * ({@link GreatGoblinEntity#slam}) and stays still for a moment before going back to its normal melee attack.
 */
public class GreatGoblinSlamGoal extends Goal {
	/** Ticks from the start of the wind-up to the impact (matches the "slam" animation). */
	private static final int WINDUP_TICKS = 15;
	/** Ticks the goblin stays still after the impact (recovery, rest of the animation). */
	private static final int RECOVERY_TICKS = 8;
	/** Ticks between two slams. */
	private static final int COOLDOWN_TICKS = 160;
	/** The first slam of a fight comes a bit later, so it does not open every fight. */
	private static final int FIRST_DELAY_TICKS = 60;

	private final GreatGoblinEntity actor;
	private final double squaredTriggerRange;
	private int ticks;
	private int nextSlamAge = -1;

	public GreatGoblinSlamGoal(GreatGoblinEntity actor) {
		this.actor = actor;
		this.squaredTriggerRange = GreatGoblinEntity.SLAM_RADIUS * GreatGoblinEntity.SLAM_RADIUS;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity target = actor.getTarget();
		if (target == null || !target.isAlive()) {
			nextSlamAge = -1;
			return false;
		}
		if (nextSlamAge < 0) {
			nextSlamAge = actor.age + FIRST_DELAY_TICKS;
		}
		return actor.age >= nextSlamAge
			&& actor.isOnGround()
			&& actor.squaredDistanceTo(target) <= squaredTriggerRange
			&& actor.getVisibilityCache().canSee(target);
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < WINDUP_TICKS + RECOVERY_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setSlamming(true);
		actor.playSlamWarning();
	}

	@Override
	public void stop() {
		actor.setSlamming(false);
		nextSlamAge = actor.age + COOLDOWN_TICKS;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		LivingEntity target = actor.getTarget();
		if (target != null && ticks < WINDUP_TICKS) {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
		}
		if (++ticks == WINDUP_TICKS) {
			actor.slam();
		}
	}
}
