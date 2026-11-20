package gabriel.dgm.blocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * An ore of this mod that knows how it looks while it is mined out inside a regenerating mine
 * ({@link gabriel.dgm.mines.MineManager}). Multi-block ores also say which of their blocks is the one
 * the mine tracks and how to put the whole ore back.
 */
public interface DepletableOre {
	/** Block placed in the ore's spot while it is mined out (replaces the stone filler of normal ores). */
	BlockState getDepletedState(BlockState ore);

	/** Whether this state is the block a mine captures (false for the extra parts of a multi-block ore). */
	default boolean isCapturable(BlockState state) {
		return true;
	}

	/** Position of the captured block of the ore that the broken block at {@code pos} belongs to. */
	default BlockPos getOrePos(BlockState state, BlockPos pos) {
		return pos;
	}

	/** Whether the ore can be put back now (extra parts need free space). The captured spot is checked by the mine. */
	default boolean canRestore(ServerWorld world, BlockPos pos, BlockState ore) {
		return true;
	}

	/** Puts the ore back at its captured position. */
	default void restore(ServerWorld world, BlockPos pos, BlockState ore) {
		world.setBlockState(pos, ore, Block.NOTIFY_ALL);
	}
}
