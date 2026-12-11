package gabriel.dgm.mobs.goblin.berserker;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * Whirlwind of the {@link GoblinBerserkerEntity}. When its target is close and the attack is off cooldown:
 * <ol>
 *   <li><b>Wind-up</b> ({@link #WINDUP_TICKS}): stops, raises the axes and growls.</li>
 *   <li><b>Spin</b> ({@link #SPIN_TICKS}): walks slowly towards its target, hitting and pushing everyone around
 *       every {@link #HIT_INTERVAL_TICKS} ({@link GoblinBerserkerEntity#whirlwindHit}).</li>
 *   <li><b>Dizzy</b> ({@link #DIZZY_TICKS}): stays still and takes +50% damage. The DPS window.</li>
 * </ol>
 * It cannot be interrupted once started.
 */
public class GoblinBerserkerWhirlwindGoal extends Goal {
	private static final int WINDUP_TICKS = 18;
	private static final int SPIN_TICKS = 60;
	private static final int DIZZY_TICKS = 40;
	/** Matches the players' invulnerability time, so every hit can land. */
	private static final int HIT_INTERVAL_TICKS = 10;
	/** Walking speed while spinning (multiplier of its movement speed). */
	private static final double SPIN_SPEED = 0.5D;
	private static final int COOLDOWN_TICKS = 280;
	private static final int ENRAGED_COOLDOWN_TICKS = 180;
	private static final int FIRST_DELAY_TICKS = 100;
	private static final double TRIGGER_RANGE = 6.0D;

	private final GoblinBerserkerEntity actor;
	private int ticks;
	private int nextAge = -1;

	public GoblinBerserkerWhirlwindGoal(GoblinBerserkerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity target = actor.getTarget();
		if (target == null || !target.isAlive()) {
			nextAge = -1;
			return false;
		}
		if (nextAge < 0) {
			nextAge = actor.age + FIRST_DELAY_TICKS;
		}
		return actor.age >= nextAge
			&& actor.isOnGround()
			&& actor.getState() == GoblinBerserkerEntity.State.NONE
			&& actor.squaredDistanceTo(target) <= TRIGGER_RANGE * TRIGGER_RANGE
			&& actor.getVisibilityCache().canSee(target);
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < WINDUP_TICKS + SPIN_TICKS + DIZZY_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setState(GoblinBerserkerEntity.State.WHIRLWIND_WINDUP);
		actor.playWhirlwindWarning();
	}

	@Override
	public void stop() {
		actor.getNavigation().stop();
		actor.setState(GoblinBerserkerEntity.State.NONE);
		nextAge = actor.age + (actor.isEnraged() ? ENRAGED_COOLDOWN_TICKS : COOLDOWN_TICKS);
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		LivingEntity target = actor.getTarget();
		if (ticks < WINDUP_TICKS) {
			actor.getNavigation().stop();
			if (target != null) {
				actor.getLookControl().lookAt(target, 30.0F, 30.0F);
			}
		} else if (ticks < WINDUP_TICKS + SPIN_TICKS) {
			int spin = ticks - WINDUP_TICKS;
			if (spin == 0) {
				actor.setState(GoblinBerserkerEntity.State.WHIRLWIND);
			}
			if (target != null && target.isAlive() && spin % 10 == 0) {
				actor.getNavigation().startMovingTo(target, SPIN_SPEED);
			}
			if (spin % HIT_INTERVAL_TICKS == 0) {
				actor.whirlwindHit();
			}
		} else {
			if (ticks == WINDUP_TICKS + SPIN_TICKS) {
				actor.setState(GoblinBerserkerEntity.State.DIZZY);
				actor.playDizzySound();
			}
			actor.getNavigation().stop();
		}
		ticks++;
	}
}
