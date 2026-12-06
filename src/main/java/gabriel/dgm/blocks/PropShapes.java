package gabriel.dgm.blocks;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

/** Turns a shape drawn for a block that faces north into the shapes for the 4 horizontal facings (like the blockstate y rotation). */
final class PropShapes {
	private PropShapes() {
	}

	static Map<Direction, VoxelShape> byFacing(VoxelShape north) {
		Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
		for (Direction dir : Direction.Type.HORIZONTAL) {
			map.put(dir, rotate(north, dir));
		}
		return map;
	}

	private static VoxelShape rotate(VoxelShape shape, Direction to) {
		if (to == Direction.NORTH || shape.isEmpty()) {
			return shape;
		}
		VoxelShape[] out = {VoxelShapes.empty()};
		shape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
			VoxelShape box = switch (to) {
				case SOUTH -> VoxelShapes.cuboid(1 - maxX, minY, 1 - maxZ, 1 - minX, maxY, 1 - minZ);
				case EAST -> VoxelShapes.cuboid(1 - maxZ, minY, minX, 1 - minZ, maxY, maxX);
				case WEST -> VoxelShapes.cuboid(minZ, minY, 1 - maxX, maxZ, maxY, 1 - minX);
				default -> VoxelShapes.cuboid(minX, minY, minZ, maxX, maxY, maxZ);
			};
			out[0] = VoxelShapes.union(out[0], box);
		});
		return out[0].simplify();
	}
}
