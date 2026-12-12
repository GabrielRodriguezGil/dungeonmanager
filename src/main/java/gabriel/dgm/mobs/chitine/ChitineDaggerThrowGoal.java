package gabriel.dgm.mobs.chitine;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.sound.SoundEvents;

/**
 * Dagger throw of the {@link ChitineEntity}, so it is not always in melee: with its target {@link #MIN_DISTANCE} to
 * {@link #MAX_DISTANCE} blocks away and in sight, it stops, throws a dagger ({@link ChitineDaggerEntity}) and the melee
 * goal goes on chasing. One every {@link #COOLDOWN_TICKS}. The ambush goes first (higher priority), so in practice it
 * throws while that one recharges or cannot be used.
 */
public class ChitineDaggerThrowGoal extends Goal {
	private static final double MIN_DISTANCE = 5.0D;
	private static final double MAX_DISTANCE = 14.0D;
	/** Ticks from the start to the release (matches the "throw" animation). */
	private static final int WINDUP_TICKS = 8;
	private static final int RECOVERY_TICKS = 5;
	private static final int COOLDOWN_TICKS = 80;
	/** The first throw comes after a random delay up to this, so a whole camp does not throw at once. */
	private static final int FIRST_DELAY_TICKS = 40;

	private final ChitineEntity actor;
	private LivingEntity target;
	private int ticks;

	public ChitineDaggerThrowGoal(ChitineEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity candidate = actor.getTarget();
		if (!actor.isValidVictim(candidate)) {
			actor.setNextThrowAge(-1);
			return false;
		}
		if (actor.getNextThrowAge() < 0) {
			actor.setNextThrowAge(actor.age + actor.getRandom().nextInt(FIRST_DELAY_TICKS + 1));
		}
		if (actor.age < actor.getNextThrowAge() || !actor.isOnGround() || actor.getState() != ChitineEntity.State.NONE) {
			return false;
		}
		double distance = actor.distanceTo(candidate);
		if (distance < MIN_DISTANCE || distance > MAX_DISTANCE || !actor.getVisibilityCache().canSee(candidate)) {
			return false;
		}
		target = candidate;
		return true;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && actor.getState() == ChitineEntity.State.THROW && actor.isValidVictim(target)
			&& ticks < WINDUP_TICKS + RECOVERY_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setState(ChitineEntity.State.THROW);
		actor.setNextThrowAge(actor.age + COOLDOWN_TICKS);
		actor.playSound(SoundEvents.ITEM_AXE_SCRAPE, 0.7F, 1.7F);
	}

	@Override
	public void stop() {
		actor.setState(ChitineEntity.State.NONE);
		target = null;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		actor.getLookControl().lookAt(target, 30.0F, 30.0F);
		actor.setBodyYaw(actor.getHeadYaw());
		if (++ticks == WINDUP_TICKS) {
			actor.throwDagger(target);
		}
	}
}
