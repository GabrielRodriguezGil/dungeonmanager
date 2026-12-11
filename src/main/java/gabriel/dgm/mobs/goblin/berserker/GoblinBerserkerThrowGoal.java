package gabriel.dgm.mobs.goblin.berserker;

import java.util.EnumSet;

import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;

/**
 * Boomerang axe of the {@link GoblinBerserkerEntity}. When a player is far ({@link GoblinBerserkerEntity#FAR_MIN}
 * to {@link GoblinBerserkerEntity#FAR_MAX} blocks) and the axe is in the hand, the berserker stops, pulls its left
 * arm back with a growl (the {@code throw} animation) and throws the axe at the farthest player
 * ({@link BerserkerAxeEntity}). It cannot be interrupted once started.
 */
public class GoblinBerserkerThrowGoal extends Goal {
	/** Ticks from the start of the wind-up to the release (matches the "throw" animation). */
	private static final int WINDUP_TICKS = 14;
	private static final int RECOVERY_TICKS = 6;
	private static final int COOLDOWN_TICKS = 240;
	private static final int FIRST_DELAY_TICKS = 160;

	private final GoblinBerserkerEntity actor;
	private PlayerEntity target;
	private int ticks;
	private int nextAge = -1;

	public GoblinBerserkerThrowGoal(GoblinBerserkerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		if (actor.getTarget() == null || !actor.getTarget().isAlive()) {
			nextAge = -1;
			return false;
		}
		if (nextAge < 0) {
			nextAge = actor.age + FIRST_DELAY_TICKS;
		}
		if (actor.age < nextAge || !actor.isOnGround() || actor.isAxeThrown()
				|| actor.getState() != GoblinBerserkerEntity.State.NONE) {
			return false;
		}
		target = actor.findFarthestPlayer();
		return target != null;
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
		actor.setState(GoblinBerserkerEntity.State.THROW);
		actor.playSound(SoundEvents.ENTITY_ZOMBIE_AMBIENT, 1.6F, 0.5F);
	}

	@Override
	public void stop() {
		actor.setState(GoblinBerserkerEntity.State.NONE);
		nextAge = actor.age + COOLDOWN_TICKS;
		target = null;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		if (target != null && ticks <= WINDUP_TICKS) {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
			actor.setBodyYaw(actor.getHeadYaw());
		}
		if (++ticks == WINDUP_TICKS && target != null && target.isAlive()) {
			actor.throwAxe(target);
		}
	}
}
