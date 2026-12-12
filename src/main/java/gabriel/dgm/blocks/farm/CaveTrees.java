package gabriel.dgm.blocks.farm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

/**
 * Shapes of the three cave trees (fase 40), built block by block when a {@link CaveSaplingBlock} grows. They follow
 * the approved design: the osario (bone-white trunk, grey-green crown and bone berries hanging under it, about 9
 * blocks), the sombreron (giant mushroom: ochre stem, stepped red cap and glowing mint gills underneath, about 8
 * blocks) and the weeping lloron (grows down from the ceiling: black trunk, purple-green leaves and hanging strands
 * with mana tears).
 * <p>
 * The trunk must have room (air or replaceable plants); leaves and decorations only fill free spaces. Leaves get
 * their real distance to the logs, so they decay like vanilla leaves when the tree is cut.
 */
public final class CaveTrees {
	private CaveTrees() {
	}

	/** Osario: trunk of 5–6 logs, two rib branches, a rounded crown and 3–5 bone berry clusters under it. */
	public static boolean growOsario(ServerWorld world, BlockPos origin, Random random) {
		int height = 5 + random.nextInt(2);
		int top = height - 1;
		for (int y = 1; y <= top + 2; y++) {
			if (!free(world, origin.up(y))) {
				return false;
			}
		}
		Tree tree = new Tree();
		BlockState log = FarmBlocks.OSARIO_LOG.getDefaultState();
		for (int y = 0; y < height; y++) {
			tree.log(origin.up(y), log);
		}
		tree.log(origin.add(1, top - 2, 0), log.with(PillarBlock.AXIS, Direction.Axis.X));
		tree.log(origin.add(-1, top - 1, 0), log.with(PillarBlock.AXIS, Direction.Axis.X));
		tree.log(origin.add(0, top - 1, 1), log.with(PillarBlock.AXIS, Direction.Axis.Z));
		BlockState leaves = FarmBlocks.OSARIO_LEAVES.getDefaultState();
		int[][] layers = {{top - 1, 2}, {top, 2}, {top + 1, 1}};
		for (int[] layer : layers) {
			int r = layer[1];
			for (int x = -r; x <= r; x++) {
				for (int z = -r; z <= r; z++) {
					if (Math.abs(x) == r && Math.abs(z) == r && random.nextFloat() < 0.7F) {
						continue;
					}
					tree.leaf(origin.add(x, layer[0], z), leaves);
				}
			}
		}
		tree.leaf(origin.up(top + 2), leaves);
		for (Direction dir : Direction.Type.HORIZONTAL) {
			tree.leaf(origin.up(top + 2).offset(dir), leaves);
		}
		// Bone berries under the lowest layer of the crown, away from the trunk.
		List<BlockPos> spots = new ArrayList<>();
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				if (Math.abs(x) + Math.abs(z) >= 2 && tree.hasLeaf(origin.add(x, top - 1, z))) {
					spots.add(origin.add(x, top - 2, z));
				}
			}
		}
		int berries = 3 + random.nextInt(3);
		for (int i = 0; i < berries && !spots.isEmpty(); i++) {
			BlockPos spot = spots.remove(random.nextInt(spots.size()));
			tree.decoration(spot, FarmBlocks.BONE_BERRY_POD.getDefaultState()
				.with(BoneBerryBlock.AGE, random.nextInt(BoneBerryBlock.MAX_AGE + 1)));
		}
		tree.place(world, origin);
		return true;
	}

	/** Sombreron: stem of 6–7 blocks, a stepped cap (3x3, 5x5 and a 7x7 rim) and glowing gills under it. */
	public static boolean growSombreron(ServerWorld world, BlockPos origin, Random random) {
		int stem = 6 + random.nextInt(2);
		int rim = stem - 1;
		for (int y = 1; y <= rim + 2; y++) {
			if (!free(world, origin.up(y))) {
				return false;
			}
		}
		Tree tree = new Tree();
		for (int y = 0; y < stem; y++) {
			tree.log(origin.up(y), FarmBlocks.SOMBRERON_STEM.getDefaultState());
		}
		BlockState cap = FarmBlocks.SOMBRERON_CAP.getDefaultState();
		BlockState gills = FarmBlocks.SOMBRERON_GILLS.getDefaultState();
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				int ax = Math.abs(x);
				int az = Math.abs(z);
				if (ax == 3 && az == 3) {
					continue;
				}
				if (ax == 3 || az == 3) {
					tree.leaf(origin.add(x, rim, z), cap);
				} else if (x != 0 || z != 0) {
					tree.leaf(origin.add(x, rim, z), gills);
				}
				if (ax <= 2 && az <= 2) {
					tree.leaf(origin.add(x, rim + 1, z), cap);
				}
				if (ax <= 1 && az <= 1) {
					tree.leaf(origin.add(x, rim + 2, z), cap);
				}
			}
		}
		tree.place(world, origin);
		return true;
	}

	/** Weeping lloron: hangs from the ceiling; trunk of 3 logs, two layers of leaves and strands with tears. */
	public static boolean growLloron(ServerWorld world, BlockPos origin, Random random) {
		for (int y = 1; y <= 3; y++) {
			if (!free(world, origin.down(y))) {
				return false;
			}
		}
		Tree tree = new Tree();
		for (int y = 0; y < 3; y++) {
			tree.log(origin.down(y), FarmBlocks.LLORON_LOG.getDefaultState());
		}
		BlockState leaves = FarmBlocks.LLORON_LEAVES.getDefaultState();
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				if (Math.abs(x) + Math.abs(z) <= 3 && (x != 0 || z != 0)) {
					tree.leaf(origin.add(x, -2, z), leaves);
				}
				if (Math.abs(x) <= 1 && Math.abs(z) <= 1 && (x != 0 || z != 0)) {
					tree.leaf(origin.add(x, -1, z), leaves);
				}
			}
		}
		tree.leaf(origin.down(3), leaves);
		// Strands hanging from the lowest leaves, 2–5 blocks long, a mana tear on some tips.
		BlockState vine = FarmBlocks.LLORON_VINE.getDefaultState();
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				if (Math.abs(x) + Math.abs(z) > 3 || random.nextFloat() < 0.35F) {
					continue;
				}
				int start = (x == 0 && z == 0) ? -4 : -3;
				int length = 2 + random.nextInt(4);
				List<BlockPos> strand = new ArrayList<>();
				for (int k = 0; k < length; k++) {
					BlockPos pos = origin.add(x, start - k, z);
					if (!free(world, pos)) {
						break;
					}
					strand.add(pos);
				}
				for (int k = 0; k < strand.size(); k++) {
					boolean tip = k == strand.size() - 1;
					tree.decoration(strand.get(k), vine.with(WeepingVineBlock.TIP, tip)
						.with(WeepingVineBlock.TEAR, tip && random.nextBoolean()));
				}
			}
		}
		tree.place(world, origin);
		return true;
	}

	/** Air or a replaceable plant (grass, snow...). */
	private static boolean free(ServerWorld world, BlockPos pos) {
		if (!world.isInBuildLimit(pos)) {
			return false;
		}
		BlockState state = world.getBlockState(pos);
		return state.isAir() || state.isReplaceable();
	}

	/** Blocks of a tree, collected first and placed together. */
	private static final class Tree {
		private final Map<BlockPos, BlockState> logs = new LinkedHashMap<>();
		private final Map<BlockPos, BlockState> leaves = new LinkedHashMap<>();
		private final Map<BlockPos, BlockState> decorations = new LinkedHashMap<>();

		void log(BlockPos pos, BlockState state) {
			logs.put(pos.toImmutable(), state);
			leaves.remove(pos);
		}

		void leaf(BlockPos pos, BlockState state) {
			if (!logs.containsKey(pos)) {
				leaves.put(pos.toImmutable(), state);
			}
		}

		boolean hasLeaf(BlockPos pos) {
			return leaves.containsKey(pos);
		}

		void decoration(BlockPos pos, BlockState state) {
			if (!logs.containsKey(pos) && !leaves.containsKey(pos)) {
				decorations.put(pos.toImmutable(), state);
			}
		}

		void place(ServerWorld world, BlockPos sapling) {
			for (Map.Entry<BlockPos, BlockState> e : logs.entrySet()) {
				if (e.getKey().equals(sapling) || free(world, e.getKey())) {
					world.setBlockState(e.getKey(), e.getValue(), Block.NOTIFY_ALL);
				}
			}
			Map<BlockPos, Integer> distance = distances();
			for (Map.Entry<BlockPos, BlockState> e : leaves.entrySet()) {
				if (free(world, e.getKey())) {
					world.setBlockState(e.getKey(), e.getValue().with(LeavesBlock.DISTANCE,
						distance.getOrDefault(e.getKey(), LeavesBlock.MAX_DISTANCE)), Block.NOTIFY_ALL);
				}
			}
			for (Map.Entry<BlockPos, BlockState> e : decorations.entrySet()) {
				if (free(world, e.getKey())) {
					world.setBlockState(e.getKey(), e.getValue(), Block.NOTIFY_ALL);
				}
			}
		}

		/** Steps from each leaf to the nearest log through other leaves (1 = touching a log), as vanilla counts. */
		private Map<BlockPos, Integer> distances() {
			Map<BlockPos, Integer> distance = new HashMap<>();
			ArrayDeque<BlockPos> queue = new ArrayDeque<>();
			for (BlockPos log : logs.keySet()) {
				for (Direction dir : Direction.values()) {
					BlockPos next = log.offset(dir);
					if (leaves.containsKey(next) && !distance.containsKey(next)) {
						distance.put(next, 1);
						queue.add(next);
					}
				}
			}
			while (!queue.isEmpty()) {
				BlockPos pos = queue.poll();
				int d = distance.get(pos);
				if (d >= LeavesBlock.MAX_DISTANCE) {
					continue;
				}
				for (Direction dir : Direction.values()) {
					BlockPos next = pos.offset(dir);
					if (leaves.containsKey(next) && !distance.containsKey(next)) {
						distance.put(next, d + 1);
						queue.add(next);
					}
				}
			}
			return distance;
		}
	}
}
