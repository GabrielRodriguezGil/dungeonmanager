package gabriel.dgm.village.npc;

import java.util.EnumSet;

import gabriel.dgm.village.VillageManager;
import net.minecraft.block.BedBlock;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Runs the NPC's current {@link NpcTask}: walks to the target, acts there for the task's time and asks the village
 * routine for the next task. A task whose target cannot be reached (no path, or no progress for a while) is cancelled.
 */
public class VillagerTaskGoal extends Goal {
	private static final int REPATH_TICKS = 40;
	private final VillagerNpcEntity npc;
	private int repath;
	private double lastDistance = Double.MAX_VALUE;
	private int stuckTicks;
	/** The task the progress counters belong to: a task given from outside (a talk, a call to mass) starts from zero. */
	private NpcTask tracked;

	public VillagerTaskGoal(VillagerNpcEntity npc) {
		this.npc = npc;
		setControls(EnumSet.of(Control.MOVE, Control.JUMP));
	}

	@Override
	public boolean canStart() {
		return true;
	}

	@Override
	public boolean shouldContinue() {
		return true;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		NpcTask task = npc.getTask();
		if (task == null || task.isEnded()) {
			NpcTask next = VillageManager.get().nextTask(npc);
			npc.setTask(next);
			task = next;
			if (task == null) {
				tracked = null;
				return;
			}
		}
		if (task != tracked) {
			tracked = task;
			repath = 0;
			stuckTicks = 0;
			lastDistance = Double.MAX_VALUE;
		}
		if (task.isActing()) {
			act(task);
			return;
		}
		BlockPos target = task.target();
		if (target == null) {
			arrive(task);
			return;
		}
		Vec3d center = Vec3d.ofBottomCenter(target);
		double distance = npc.getPos().squaredDistanceTo(center.x, npc.getY(), center.z);
		boolean closeY = Math.abs(npc.getY() - target.getY()) < 2.5D;
		if (distance <= task.tolerance() * task.tolerance() && closeY) {
			arrive(task);
			return;
		}
		if (npc.doors().isWaiting()) {
			return;  // its turn at a door has not come yet: the wait does not count as being stuck
		}
		if (++task.walkTicks > task.reachTimeout()) {
			end(task, false);
			return;
		}
		if (--repath <= 0 || npc.getNavigation().isIdle()) {
			repath = REPATH_TICKS;
			Path path = npc.getNavigation().findPathTo(target, Math.max(0, (int) task.tolerance() - 1));
			if (path == null) {
				if (distance < 9.0D && closeY) {
					arrive(task);
				} else {
					end(task, false);
				}
				return;
			}
			npc.getNavigation().startMovingAlong(path, task.speed());
		}
		// Stuck detection: no progress in 10 s.
		if (distance < lastDistance - 0.05D) {
			lastDistance = distance;
			stuckTicks = 0;
		} else if (++stuckTicks > 200) {
			end(task, false);
		}
	}

	private void arrive(NpcTask task) {
		npc.getNavigation().stop();
		BlockPos target = task.target();
		if (target != null && task.snaps()) {
			if (task.anim() == VillagerNpcEntity.ANIM_SLEEP
					&& npc.getWorld().getBlockState(target).getBlock() instanceof BedBlock) {
				npc.sleep(target);
			} else if (npc.getWorld().getBlockState(target).getBlock() instanceof net.minecraft.block.StairsBlock) {
				// Sit on the low step, facing away from the back of the stairs.
				net.minecraft.util.math.Direction back = npc.getWorld().getBlockState(target).get(net.minecraft.block.StairsBlock.FACING);
				net.minecraft.util.math.Direction front = back.getOpposite();
				Vec3d c = Vec3d.ofBottomCenter(target).add(front.getOffsetX() * 0.2D, 0.5D, front.getOffsetZ() * 0.2D);
				float yaw = front.asRotation();
				npc.refreshPositionAndAngles(c.x, c.y, c.z, yaw, 0.0F);
				npc.setBodyYaw(yaw);
				npc.setHeadYaw(yaw);
			} else {
				Vec3d c = Vec3d.ofBottomCenter(target);
				double y = npc.getWorld().getBlockState(target).getCollisionShape(npc.getWorld(), target).getMax(net.minecraft.util.math.Direction.Axis.Y);
				npc.refreshPositionAndAngles(c.x, target.getY() + Math.max(0.0D, y), c.z, npc.getYaw(), npc.getPitch());
			}
		}
		npc.setAnim(task.anim());
		if (!task.heldItem().isEmpty()) {
			npc.setHeld(task.heldItem());
		}
		task.arrive(npc);
	}

	private void act(NpcTask task) {
		task.actedTicks++;
		if (task.lookTarget() != null && task.lookTarget().isAlive()) {
			npc.getLookControl().lookAt(task.lookTarget(), 30.0F, 30.0F);
		} else if (task.lookPos() != null) {
			npc.getLookControl().lookAt(Vec3d.ofCenter(task.lookPos()));
		}
		if (task.actTicks() >= 0 && task.actedTicks >= task.actTicks()) {
			end(task, true);
		}
	}

	private void end(NpcTask task, boolean success) {
		npc.getNavigation().stop();
		if (success) {
			task.done(npc);
		} else {
			task.cancel(npc);
		}
		if (npc.getTask() == task) {
			npc.finishTask();
		}
	}
}
