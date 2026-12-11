package gabriel.dgm.mobs.ai;

import java.util.EnumSet;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * Keeps a ranged dungeon mob (goblin shaman, Luminar acolyte...) at casting distance: walks towards a target that is too far or out of sight, and otherwise
 * strafes around it and backs off when it gets close. Same movement as {@link gabriel.dgm.mobs.goblin.archer.GoblinRangedAttackGoal} (the vanilla
 * bow AI) without the shooting; the attacks are cast by each mob's own goal. When cornered it swats the
 * target away with its staff ({@link StaffStriker#staffStrike}).
 */
public class KiteGoal<T extends DungeonMobEntity & StaffStriker> extends Goal {
	/** Horizontal reach of the staff strike, in blocks. */
	private static final double STRIKE_REACH = 2.2D;
	private static final int STRIKE_COOLDOWN = 30;

	private final T actor;
	private final double speed;
	private final float squaredRange;
	private int targetSeeingTicker;
	private boolean movingToLeft;
	private boolean backward;
	private int combatTicks = -1;
	private int strikeCooldown;

	public KiteGoal(T actor, double speed, float range) {
		this.actor = actor;
		this.speed = speed;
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
		actor.setAttacking(true);
	}

	@Override
	public void stop() {
		actor.setAttacking(false);
		targetSeeingTicker = 0;
		combatTicks = -1;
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

		if (strikeCooldown > 0) {
			strikeCooldown--;
		} else if (canSee && isWithinReach(target)) {
			actor.staffStrike(target);
			strikeCooldown = STRIKE_COOLDOWN;
		}
	}

	private boolean isWithinReach(LivingEntity target) {
		double dx = target.getX() - actor.getX();
		double dz = target.getZ() - actor.getZ();
		return dx * dx + dz * dz <= STRIKE_REACH * STRIKE_REACH && Math.abs(target.getY() - actor.getY()) < 2.0D;
	}
}
