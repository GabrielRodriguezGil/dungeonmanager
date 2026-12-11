package gabriel.dgm.mobs.luminar.acolyte;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;

/**
 * The acolyte stops, raises its sceptre ("cast" animation, {@link #CAST_TICKS}) and fires a {@link LightBoltEntity}
 * at {@link #RELEASE_TICK}. Needs the target in sight and within {@link #CAST_RANGE}; between casts the
 * {@link gabriel.dgm.mobs.ai.KiteGoal} keeps it at distance.
 */
public class LuminarAcolyteCastGoal extends Goal {
	private static final double CAST_RANGE = 16.0D;
	/** Matches the 0.8 s "cast" animation. */
	private static final int CAST_TICKS = 16;
	/** Matches the thrust of the sceptre in the "cast" animation (0.5 s). */
	private static final int RELEASE_TICK = 10;
	private static final int COOLDOWN = 50;
	private static final int FIRST_DELAY = 20;

	private final LuminarAcolyteEntity actor;
	private boolean inFight;
	private int nextCastAge;
	private int ticks;

	public LuminarAcolyteCastGoal(LuminarAcolyteEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity target = actor.getTarget();
		if (target == null || !target.isAlive()) {
			inFight = false;
			return false;
		}
		if (!inFight) {
			inFight = true;
			nextCastAge = actor.age + FIRST_DELAY;
		}
		return actor.age >= nextCastAge
			&& actor.squaredDistanceTo(target) <= CAST_RANGE * CAST_RANGE
			&& actor.getVisibilityCache().canSee(target);
	}

	@Override
	public boolean shouldContinue() {
		LivingEntity target = actor.getTarget();
		return ticks < CAST_TICKS && target != null && target.isAlive();
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setCasting(true);
		actor.playCastSound();
	}

	@Override
	public void stop() {
		actor.setCasting(false);
		nextCastAge = actor.age + COOLDOWN;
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
		actor.getLookControl().lookAt(target, 30.0F, 30.0F);
		actor.bodyYaw = actor.headYaw;
		if (++ticks == RELEASE_TICK) {
			actor.shootBolt(target);
		}
	}
}
