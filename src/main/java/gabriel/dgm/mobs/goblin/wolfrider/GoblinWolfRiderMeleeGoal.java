package gabriel.dgm.mobs.goblin.wolfrider;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;

/**
 * Long spear of the {@link GoblinWolfRiderEntity}: thrusts from {@link #REACH} blocks, one every
 * {@link #ATTACK_INTERVAL_TICKS}. Every {@link #HITS_PER_COMBO}th thrust is a telegraphed piercing one: the rider pulls
 * the spear back (the {@code pierce} animation and a metal scrape) and only hits after {@link #WINDUP_TICKS} if the
 * target is still in reach. Backing off dodges it. Then it asks the retreat goal to ride away (hit and run).
 */
public class GoblinWolfRiderMeleeGoal extends MeleeAttackGoal {
	/** Reach of the spear from the wolf's centre, in blocks (plus half the target's width). */
	private static final double REACH = 3.5D;
	/** Extra reach of the piercing thrust when it lands, so a target that barely moved still gets hit. */
	private static final double PIERCE_EXTRA_REACH = 0.5D;
	private static final int HITS_PER_COMBO = 3;
	private static final int ATTACK_INTERVAL_TICKS = 30;
	/** Ticks from the start of the piercing thrust to the hit (matches the "pierce" animation). */
	private static final int WINDUP_TICKS = 8;
	private static final int RECOVERY_TICKS = 4;

	private final GoblinWolfRiderEntity actor;
	private int hits;
	/** Ticks into the piercing thrust, or -1 when not doing one. */
	private int pierceTicks = -1;
	private int nextAttackAge;

	public GoblinWolfRiderMeleeGoal(GoblinWolfRiderEntity actor) {
		super(actor, 1.0D, true);
		this.actor = actor;
	}

	@Override
	protected double getSquaredMaxAttackDistance(LivingEntity entity) {
		double reach = REACH + entity.getWidth() * 0.5D;
		return reach * reach;
	}

	@Override
	public boolean canStart() {
		return actor.getState() == GoblinWolfRiderEntity.State.NONE && super.canStart();
	}

	@Override
	protected void attack(LivingEntity target, double squaredDistance) {
		if (pierceTicks >= 0 || squaredDistance > getSquaredMaxAttackDistance(target) || actor.age < nextAttackAge
				|| !actor.getVisibilityCache().canSee(target)) {
			return;
		}
		nextAttackAge = actor.age + ATTACK_INTERVAL_TICKS;
		if (hits + 1 >= HITS_PER_COMBO) {
			hits = 0;
			pierceTicks = 0;
			actor.getNavigation().stop();
			actor.setState(GoblinWolfRiderEntity.State.PIERCE);
			actor.playPierceWarning();
		} else {
			hits++;
			actor.spearHit(target);
		}
	}

	@Override
	public void tick() {
		if (pierceTicks < 0) {
			super.tick();
			return;
		}
		actor.getNavigation().stop();
		LivingEntity target = actor.getTarget();
		if (target != null) {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
		}
		pierceTicks++;
		if (pierceTicks == WINDUP_TICKS && target != null) {
			double reach = Math.sqrt(getSquaredMaxAttackDistance(target)) + PIERCE_EXTRA_REACH;
			if (actor.squaredDistanceTo(target) <= reach * reach) {
				actor.pierceHit(target);
			}
		}
		if (pierceTicks >= WINDUP_TICKS + RECOVERY_TICKS) {
			endPierce();
			actor.setRetreatRequested(true);
		}
	}

	@Override
	public boolean shouldContinue() {
		// Finish a started piercing thrust even if the target steps out of the normal chase conditions.
		return pierceTicks >= 0 ? actor.isAlive() : super.shouldContinue();
	}

	@Override
	public void stop() {
		super.stop();
		endPierce();
	}

	private void endPierce() {
		if (pierceTicks >= 0 && actor.getState() == GoblinWolfRiderEntity.State.PIERCE) {
			actor.setState(GoblinWolfRiderEntity.State.NONE);
		}
		pierceTicks = -1;
	}
}
