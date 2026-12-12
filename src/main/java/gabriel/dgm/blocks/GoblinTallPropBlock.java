package gabriel.dgm.blocks;

import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

/**
 * Decoration of the goblin camps that is 2 blocks tall (fase 32): totem, skull pike, banner; also used by the
 * chitine camps (fase 43): idol, cocoon, larder. It works like a door:
 * placing it fills the block above too, and removing either half removes the other. Each half has its own model.
 * Rotatable (the front faces whoever places it); shapes are given for the north facing.
 */
// AbstractBlock marks these overrides as deprecated ("call through BlockState"); overriding them is the intended use.
@SuppressWarnings("deprecation")
public class GoblinTallPropBlock extends HorizontalFacingBlock {
	public static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;

	private final Map<Direction, VoxelShape> lowerOutline;
	private final Map<Direction, VoxelShape> lowerCollision;
	private final Map<Direction, VoxelShape> upperOutline;
	private final Map<Direction, VoxelShape> upperCollision;

	public GoblinTallPropBlock(Settings settings, VoxelShape lowerOutline, VoxelShape lowerCollision,
			VoxelShape upperOutline, VoxelShape upperCollision) {
		super(settings);
		this.lowerOutline = PropShapes.byFacing(lowerOutline);
		this.lowerCollision = PropShapes.byFacing(lowerCollision);
		this.upperOutline = PropShapes.byFacing(upperOutline);
		this.upperCollision = PropShapes.byFacing(upperCollision);
		setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH).with(HALF, DoubleBlockHalf.LOWER));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FACING, HALF);
	}

	@Override
	@Nullable
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		BlockPos pos = ctx.getBlockPos();
		World world = ctx.getWorld();
		if (pos.getY() < world.getTopY() - 1 && world.getBlockState(pos.up()).canReplace(ctx)) {
			return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite()).with(HALF, DoubleBlockHalf.LOWER);
		}
		return null;
	}

	@Override
	public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
		world.setBlockState(pos.up(), state.with(HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
	}

	@Override
	public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
		if (state.get(HALF) == DoubleBlockHalf.UPPER) {
			BlockState below = world.getBlockState(pos.down());
			return below.isOf(this) && below.get(HALF) == DoubleBlockHalf.LOWER;
		}
		return super.canPlaceAt(state, world, pos);
	}

	@Override
	public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
			WorldAccess world, BlockPos pos, BlockPos neighborPos) {
		DoubleBlockHalf half = state.get(HALF);
		boolean towardsOtherHalf = direction.getAxis() == Direction.Axis.Y
			&& (half == DoubleBlockHalf.LOWER) == (direction == Direction.UP);
		if (towardsOtherHalf) {
			// The other half was removed: this one goes too.
			return neighborState.isOf(this) && neighborState.get(HALF) != half
				? state.with(FACING, neighborState.get(FACING))
				: Blocks.AIR.getDefaultState();
		}
		return state;
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return (state.get(HALF) == DoubleBlockHalf.LOWER ? lowerOutline : upperOutline).get(state.get(FACING));
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return (state.get(HALF) == DoubleBlockHalf.LOWER ? lowerCollision : upperCollision).get(state.get(FACING));
	}
}
