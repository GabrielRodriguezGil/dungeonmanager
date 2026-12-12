package gabriel.dgm.blocks;

import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/**
 * Decoration of the goblin camps that fits in one block (fase 32): stool, table, stew pot, loot sack, bone pile.
 * Also used by the chitine camps (fase 43).
 * Purely decorative and rotatable: its front faces whoever places it. The shapes are given for the north facing.
 * Creative only and unbreakable in survival, like the other camp blocks (see {@link ModBlocks}).
 */
// AbstractBlock marks these overrides as deprecated ("call through BlockState"); overriding them is the intended use.
@SuppressWarnings("deprecation")
public class GoblinPropBlock extends HorizontalFacingBlock {
	private final Map<Direction, VoxelShape> outline;
	private final Map<Direction, VoxelShape> collision;

	public GoblinPropBlock(Settings settings, VoxelShape outlineNorth, VoxelShape collisionNorth) {
		super(settings);
		this.outline = PropShapes.byFacing(outlineNorth);
		this.collision = PropShapes.byFacing(collisionNorth);
		setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return outline.get(state.get(FACING));
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return collision.get(state.get(FACING));
	}
}
