package gabriel.dgm.village.npc;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * How a village NPC goes through a wooden door: one at a time. Each door has a turn. The NPC whose turn it is opens the
 * door and crosses; anyone else whose path goes through it waits beside the doorway, out of the way. The door closes
 * when nobody is crossing or waiting. A turn lasts a few seconds at most, so an NPC that stops halfway never blocks the
 * others. Replaces the vanilla door goal, with which two NPCs meeting in a doorway pushed each other and opened and
 * closed the door forever.
 */
public final class NpcDoors {
	private static final double REACH = 2.5D;
	private static final double CLEAR = 1.0D;
	private static final int TURN_TICKS = 100;
	private static final int CLOSE_DELAY = 10;

	private static final class Turn {
		UUID holder;
		long until;
		/** The last one that let its turn run out: the others go first for a moment. */
		UUID late;
		long lateUntil;
		long lastWait = Long.MIN_VALUE / 2;
		long freeSince;
		/** Opened by an NPC, so an NPC's turn closes it (a door left open by a player stays open). */
		boolean opened;
	}

	private static final Map<ServerWorld, Map<BlockPos, Turn>> TURNS = new HashMap<>();

	private final VillagerNpcEntity npc;
	private BlockPos door;
	private boolean holding;
	/** Side of the door it came from: −1 or 1 along the door's facing, 0 if it started in the doorway. */
	private int side;
	private BlockPos crossed;
	private long crossedUntil;

	NpcDoors(VillagerNpcEntity npc) {
		this.npc = npc;
	}

	public static void register() {
		ServerTickEvents.END_WORLD_TICK.register(NpcDoors::closeDoors);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TURNS.clear());
	}

	/** Waiting for its turn: the task keeps its place and does not walk. */
	boolean isWaiting() {
		return door != null && !holding;
	}

	/** Crossing a doorway: it neither pushes nor is pushed by other NPCs. */
	boolean isCrossing() {
		return door != null && holding;
	}

	private static Map<BlockPos, Turn> turns(ServerWorld world) {
		return TURNS.computeIfAbsent(world, w -> new HashMap<>());
	}

	/** Every tick, after the navigation and before the movement. */
	void tick(ServerWorld world) {
		NpcTask task = npc.getTask();
		if (task == null || task.isEnded() || task.isActing()) {
			release(world, false);
			return;
		}
		if (door == null) {
			door = nextDoor(world);
			if (door == null) {
				return;
			}
			double d = along(world.getBlockState(door));
			side = Math.abs(d) < 0.5D ? 0 : d > 0.0D ? 1 : -1;
			holding = false;
		}
		BlockState state = world.getBlockState(door);
		if (!isDoor(state) || distance() > REACH + 1.5D) {
			release(world, false);
			return;
		}
		long now = world.getTime();
		Turn turn = turns(world).computeIfAbsent(door, p -> new Turn());
		if (!holding) {
			if (!take(turn, now)) {
				turn.lastWait = now;
				waitAside(world, state);
				return;
			}
			holding = true;
			npc.getNavigation().stop();
		}
		if (!npc.getUuid().equals(turn.holder) || now > turn.until) {
			release(world, true);
			return;
		}
		double d = along(state);
		if (side == 0 ? Math.abs(d) > CLEAR : d * side < -CLEAR) {
			crossed = door;
			crossedUntil = now + 20;
			release(world, false);
			return;
		}
		if (!state.get(DoorBlock.OPEN)) {
			((DoorBlock) state.getBlock()).setOpen(npc, world, state, door, true);
			turn.opened = true;
		}
	}

	private boolean take(Turn turn, long now) {
		UUID me = npc.getUuid();
		if (turn.holder != null && !turn.holder.equals(me) && now <= turn.until) {
			return false;
		}
		if (me.equals(turn.late) && now < turn.lateUntil && now - turn.lastWait <= 2) {
			return false;
		}
		turn.holder = me;
		turn.until = now + TURN_TICKS;
		return true;
	}

	private void release(ServerWorld world, boolean late) {
		if (door == null) {
			return;
		}
		Turn turn = turns(world).get(door);
		if (holding && turn != null && npc.getUuid().equals(turn.holder)) {
			long now = world.getTime();
			turn.holder = null;
			turn.freeSince = now;
			if (late) {
				turn.late = npc.getUuid();
				turn.lateUntil = now + 20;
			}
		}
		door = null;
		holding = false;
	}

	/** The first wooden door on the next steps of its path, if it is close. */
	private BlockPos nextDoor(ServerWorld world) {
		Path path = npc.getNavigation().getCurrentPath();
		if (path == null || path.isFinished()) {
			return null;
		}
		int from = path.getCurrentNodeIndex();
		for (int i = from; i < Math.min(path.getLength(), from + 4); i++) {
			BlockPos pos = path.getNodePos(i);
			BlockState state = world.getBlockState(pos);
			if (!isDoor(state)) {
				continue;
			}
			BlockPos lower = state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
			if (lower.equals(crossed) && world.getTime() < crossedUntil) {
				continue;
			}
			double dx = lower.getX() + 0.5D - npc.getX();
			double dz = lower.getZ() + 0.5D - npc.getZ();
			return dx * dx + dz * dz <= REACH * REACH && isDoor(world.getBlockState(lower)) ? lower.toImmutable() : null;
		}
		return null;
	}

	private static boolean isDoor(BlockState state) {
		return state.getBlock() instanceof DoorBlock && DoorBlock.canOpenByHand(state);
	}

	private double distance() {
		return Math.sqrt(npc.squaredDistanceTo(door.getX() + 0.5D, npc.getY(), door.getZ() + 0.5D));
	}

	/** Signed distance to the doorway, along the door's facing. */
	private double along(BlockState state) {
		Direction f = state.get(DoorBlock.FACING);
		return (npc.getX() - door.getX() - 0.5D) * f.getOffsetX() + (npc.getZ() - door.getZ() - 0.5D) * f.getOffsetZ();
	}

	/** Stands next to the doorway, on its own side, leaving the way free; stays where it is if there is no room. */
	private void waitAside(ServerWorld world, BlockState state) {
		npc.getNavigation().stop();
		Direction out = state.get(DoorBlock.FACING);
		if (side < 0 || side == 0 && along(state) < 0.0D) {
			out = out.getOpposite();
		}
		Direction first = (npc.getId() & 1) == 0 ? out.rotateYClockwise() : out.rotateYCounterclockwise();
		for (Direction aside : new Direction[] {first, first.getOpposite()}) {
			BlockPos spot = door.offset(out).offset(aside);
			if (!free(world, spot) || !free(world, spot.up()) || free(world, spot.down())) {
				continue;
			}
			Vec3d c = Vec3d.ofBottomCenter(spot);
			if (npc.squaredDistanceTo(c.x, npc.getY(), c.z) > 0.15D) {
				npc.getMoveControl().moveTo(c.x, c.y, c.z, npc.getTask().speed());
			}
			break;
		}
		npc.getLookControl().lookAt(door.getX() + 0.5D, door.getY() + 1.5D, door.getZ() + 0.5D);
	}

	private static boolean free(ServerWorld world, BlockPos pos) {
		return world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
	}

	/** Closes the doors that NPCs opened once nobody uses them. */
	private static void closeDoors(ServerWorld world) {
		Map<BlockPos, Turn> turns = TURNS.get(world);
		if (turns == null || turns.isEmpty()) {
			return;
		}
		long now = world.getTime();
		Iterator<Map.Entry<BlockPos, Turn>> it = turns.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, Turn> e = it.next();
			Turn turn = e.getValue();
			if (turn.holder != null && now > turn.until + 1) {
				turn.holder = null;
				turn.freeSince = now;
			}
			if (turn.holder != null || now - turn.freeSince < CLOSE_DELAY || now - turn.lastWait < CLOSE_DELAY) {
				continue;
			}
			BlockPos pos = e.getKey();
			if (turn.opened && world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
				BlockState state = world.getBlockState(pos);
				if (isDoor(state) && state.get(DoorBlock.OPEN)) {
					if (!world.getNonSpectatingEntities(LivingEntity.class, new Box(pos).expand(0.1D, 0.0D, 0.1D)).isEmpty()) {
						continue;
					}
					((DoorBlock) state.getBlock()).setOpen(null, world, state, pos, false);
				}
			}
			it.remove();
		}
	}
}
