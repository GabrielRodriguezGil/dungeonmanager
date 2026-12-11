package gabriel.dgm.mobs.goblin.berserker;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;

/**
 * Cross slashes of the {@link GoblinBerserkerEntity}: a normal melee attack that alternates the axes, where every
 * {@link #HITS_PER_COMBO}th hit is an X slash. The X slash is telegraphed: the berserker stops, crosses its axes
 * (the {@code cross_slash} animation, a growl and a blade scrape) and only hits after {@link #WINDUP_TICKS} if the
 * target is still in reach. Backing off dodges it; otherwise it hits harder and applies Bleeding.
 */
public class GoblinBerserkerMeleeGoal extends MeleeAttackGoal {
	private static final int HITS_PER_COMBO = 3;
	/** Ticks from the start of the X slash to the hit (matches the "cross_slash" animation). */
	private static final int WINDUP_TICKS = 12;
	/** Ticks the berserker stays still after the X slash (rest of the animation). */
	private static final int RECOVERY_TICKS = 8;
	/** Extra reach of the X slash over a normal hit, in blocks. */
	private static final double EXTRA_REACH = 0.5D;
	/** Ticks between two hits (vanilla melee uses 20 and cannot be changed, so the goal keeps its own timer). */
	private static final int ATTACK_INTERVAL_TICKS = 20;
	private static final int ENRAGED_ATTACK_INTERVAL_TICKS = 16;

	private final GoblinBerserkerEntity actor;
	private int hits;
	/** Ticks into the X slash, or -1 when not doing one. */
	private int slashTicks = -1;
	private int nextAttackAge;

	public GoblinBerserkerMeleeGoal(GoblinBerserkerEntity actor) {
		super(actor, 1.0D, false);
		this.actor = actor;
	}

	@Override
	protected void attack(LivingEntity target, double squaredDistance) {
		if (slashTicks >= 0 || squaredDistance > getSquaredMaxAttackDistance(target) || actor.age < nextAttackAge) {
			return;
		}
		nextAttackAge = actor.age + (actor.isEnraged() ? ENRAGED_ATTACK_INTERVAL_TICKS : ATTACK_INTERVAL_TICKS);
		// The X slash needs both axes: while the left one flies, the combo waits on its last hit.
		if (hits + 1 >= HITS_PER_COMBO && !actor.isAxeThrown()) {
			hits = 0;
			slashTicks = 0;
			actor.getNavigation().stop();
			actor.setState(GoblinBerserkerEntity.State.CROSS_SLASH);
			actor.playCrossSlashWarning();
		} else {
			hits = Math.min(hits + 1, HITS_PER_COMBO - 1);
			actor.swingAxe(target);
		}
	}

	@Override
	public void tick() {
		if (slashTicks < 0) {
			super.tick();
			return;
		}
		actor.getNavigation().stop();
		LivingEntity target = actor.getTarget();
		if (target != null && slashTicks < WINDUP_TICKS) {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
		}
		slashTicks++;
		if (slashTicks == WINDUP_TICKS && target != null) {
			double reach = Math.sqrt(getSquaredMaxAttackDistance(target)) + EXTRA_REACH;
			if (actor.squaredDistanceTo(target) <= reach * reach) {
				actor.crossSlash(target);
			}
		}
		if (slashTicks >= WINDUP_TICKS + RECOVERY_TICKS) {
			endSlash();
		}
	}

	@Override
	public boolean shouldContinue() {
		// Finish a started X slash even if the target steps out of the normal chase conditions.
		return slashTicks >= 0 ? actor.isAlive() : super.shouldContinue();
	}

	@Override
	public void stop() {
		super.stop();
		endSlash();
	}

	private void endSlash() {
		if (slashTicks >= 0 && actor.getState() == GoblinBerserkerEntity.State.CROSS_SLASH) {
			actor.setState(GoblinBerserkerEntity.State.NONE);
		}
		slashTicks = -1;
	}
}
