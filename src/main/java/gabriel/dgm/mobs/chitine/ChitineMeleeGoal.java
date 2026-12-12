package gabriel.dgm.mobs.chitine;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;

/**
 * Slash of the {@link ChitineEntity}: chases its target and hits it with a dagger from {@link #REACH} blocks (long
 * arms), one every {@link #ATTACK_INTERVAL_TICKS}.
 */
public class ChitineMeleeGoal extends MeleeAttackGoal {
	/** Reach from the chitine's centre, in blocks (plus half the target's width). */
	static final double REACH = 2.3D;
	/** Vanilla melee uses 20 and cannot be changed, so the goal keeps its own timer. */
	private static final int ATTACK_INTERVAL_TICKS = 30;

	private final ChitineEntity actor;
	private int nextAttackAge;

	public ChitineMeleeGoal(ChitineEntity actor) {
		super(actor, 1.0D, true);
		this.actor = actor;
	}

	@Override
	protected double getSquaredMaxAttackDistance(LivingEntity entity) {
		double reach = REACH + entity.getWidth() * 0.5D;
		return reach * reach;
	}

	@Override
	protected void attack(LivingEntity target, double squaredDistance) {
		if (squaredDistance > getSquaredMaxAttackDistance(target) || actor.age < nextAttackAge
				|| !actor.getVisibilityCache().canSee(target)) {
			return;
		}
		nextAttackAge = actor.age + ATTACK_INTERVAL_TICKS;
		actor.slash(target);
	}
}
