package gabriel.dgm.mobs.goblin.berserker;

import java.util.EnumSet;

import gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Crushing leap of the {@link GoblinBerserkerEntity}. It picks the farthest player and a red circle
 * ({@link ShamanCircleEntity} of kind {@code WARNING}) marks where that player stands: the berserker crouches,
 * jumps along a parabola and lands right there {@link #TOTAL_TICKS} later, hitting everyone in
 * {@link GoblinBerserkerEntity#LEAP_RADIUS}. Stepping out of the circle in time dodges it.
 * <p>
 * The flight is driven with {@code move(SELF)} on a fixed parabola, so walls and ceilings still stop it and it never
 * ends up inside blocks. It cannot be interrupted once started. In a camp, the landing point is moved into the camp
 * area (phase 16), so the circle always marks where it really lands.
 */
public class GoblinBerserkerLeapGoal extends Goal {
	private static final int CROUCH_TICKS = 8;
	private static final int FLIGHT_TICKS = 16;
	/** Ticks from the circle appearing to the landing: 1.2 s. */
	private static final int TOTAL_TICKS = CROUCH_TICKS + FLIGHT_TICKS;
	private static final int LAND_TICKS = 12;
	private static final double JUMP_HEIGHT = 3.0D;
	private static final int COOLDOWN_TICKS = 320;
	private static final int FIRST_DELAY_TICKS = 200;
	/** Inside a camp, a landing point moved into the area closer than this (in blocks) cancels the leap. */
	private static final double MIN_LEAP_DISTANCE = 3.0D;

	private final GoblinBerserkerEntity actor;
	private PlayerEntity target;
	private Vec3d start;
	private Vec3d landing;
	private int ticks;
	private int nextAge = -1;
	private boolean landed;

	public GoblinBerserkerLeapGoal(GoblinBerserkerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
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
		if (actor.age < nextAge || !actor.isOnGround() || actor.getState() != GoblinBerserkerEntity.State.NONE) {
			return false;
		}
		target = actor.findFarthestPlayer();
		if (target == null) {
			return false;
		}
		// In a camp it only lands inside the area: aim at the target's position moved into the area, and skip
		// the leap when that point is too close to be worth it.
		landing = actor.clampIntoCampArea(target.getPos());
		if (actor.getPos().squaredDistanceTo(landing.x, actor.getY(), landing.z) < MIN_LEAP_DISTANCE * MIN_LEAP_DISTANCE) {
			target = null;
			return false;
		}
		return true;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < TOTAL_TICKS + LAND_TICKS;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		landed = false;
		actor.getNavigation().stop();
		start = actor.getPos();
		// landing was set (and moved into the camp area) by canStart.
		actor.setState(GoblinBerserkerEntity.State.LEAP);
		actor.playSound(SoundEvents.ENTITY_RAVAGER_STEP, 1.5F, 0.6F);
		if (actor.getWorld() instanceof ServerWorld world) {
			ShamanCircleEntity circle = ShamanCircleEntity.cast(world, actor, landing, ShamanCircleEntity.Kind.WARNING,
				GoblinBerserkerEntity.LEAP_RADIUS, TOTAL_TICKS, 0.0F);
			// Land where the circle snapped to the ground.
			landing = circle.getPos();
		}
	}

	@Override
	public void stop() {
		actor.setNoGravity(false);
		actor.fallDistance = 0.0F;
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
		actor.getLookControl().lookAt(landing.x, landing.y + 1.0D, landing.z, 30.0F, 30.0F);
		if (ticks < CROUCH_TICKS) {
			float yaw = (float) (MathHelper.atan2(landing.z - start.z, landing.x - start.x) * 180.0D / Math.PI) - 90.0F;
			actor.setYaw(yaw);
			actor.setBodyYaw(yaw);
		} else if (ticks < TOTAL_TICKS) {
			if (ticks == CROUCH_TICKS) {
				actor.setNoGravity(true);
				actor.playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.2F, 1.2F);
			}
			double progress = (ticks - CROUCH_TICKS + 1) / (double) FLIGHT_TICKS;
			Vec3d point = start.lerp(landing, progress).add(0.0D, 4.0D * JUMP_HEIGHT * progress * (1.0D - progress), 0.0D);
			actor.setVelocity(Vec3d.ZERO);
			actor.move(MovementType.SELF, point.subtract(actor.getPos()));
			actor.fallDistance = 0.0F;
		} else if (!landed) {
			landed = true;
			actor.setNoGravity(false);
			actor.setVelocity(Vec3d.ZERO);
			actor.fallDistance = 0.0F;
			actor.setState(GoblinBerserkerEntity.State.LAND);
			actor.leapImpact();
		}
		ticks++;
	}
}
