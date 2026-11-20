package gabriel.dgm.blocks;

import org.jetbrains.annotations.Nullable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

/**
 * Large mana crystal: a two-block-tall spike that stands on the floor. The lower half is the block a mine
 * captures and the one that holds the loot (the loot table only drops for {@code half=lower}); breaking
 * either half removes the other and drops the shards once.
 */
public class LargeManaCrystalBlock extends Block implements DepletableOre {
	public static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;
	private static final VoxelShape LOWER_SHAPE = Block.createCuboidShape(2.0, 0.0, 2.0, 14.0, 16.0, 14.0);
	private static final VoxelShape UPPER_SHAPE = Block.createCuboidShape(4.0, 0.0, 4.0, 12.0, 14.0, 12.0);

	private final Block depleted;

	public LargeManaCrystalBlock(Block depleted, Settings settings) {
		super(settings);
		this.depleted = depleted;
		setDefaultState(getStateManager().getDefaultState().with(HALF, DoubleBlockHalf.LOWER));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(HALF);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return state.get(HALF) == DoubleBlockHalf.LOWER ? LOWER_SHAPE : UPPER_SHAPE;
	}

	@Override
	@Nullable
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		BlockPos pos = ctx.getBlockPos();
		World world = ctx.getWorld();
		if (pos.getY() < world.getTopY() - 1 && world.getBlockState(pos.up()).canReplace(ctx)) {
			return getDefaultState();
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
		BlockPos support = pos.down();
		return world.getBlockState(support).isSideSolidFullSquare(world, support, Direction.UP);
	}

	@Override
	public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
			WorldAccess world, BlockPos pos, BlockPos neighborPos) {
		DoubleBlockHalf half = state.get(HALF);
		if (direction.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (direction == Direction.UP)) {
			// The other half must still be there.
			if (!neighborState.isOf(this) || neighborState.get(HALF) == half) {
				return Blocks.AIR.getDefaultState();
			}
			return state;
		}
		if (half == DoubleBlockHalf.LOWER && direction == Direction.DOWN && !state.canPlaceAt(world, pos)) {
			return Blocks.AIR.getDefaultState();
		}
		return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
	}

	@Override
	public void afterBreak(World world, PlayerEntity player, BlockPos pos, BlockState state,
			@Nullable BlockEntity blockEntity, ItemStack tool) {
		// The loot table only drops for the lower half, so breaking the top drops as if it were the bottom.
		super.afterBreak(world, player, pos, state.with(HALF, DoubleBlockHalf.LOWER), blockEntity, tool);
	}

	@Override
	public void onProjectileHit(World world, BlockState state, BlockHitResult hit, ProjectileEntity projectile) {
		if (!world.isClient) {
			BlockPos pos = hit.getBlockPos();
			world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.BLOCKS, 1.0F,
				0.5F + world.random.nextFloat() * 1.2F);
			world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 1.0F,
				0.5F + world.random.nextFloat() * 1.2F);
		}
	}

	@Override
	public long getRenderingSeed(BlockState state, BlockPos pos) {
		return 0L;
	}

	// ---------------------------------------------------------------- mines

	@Override
	public BlockState getDepletedState(BlockState ore) {
		return depleted.getDefaultState();
	}

	@Override
	public boolean isCapturable(BlockState state) {
		return state.get(HALF) == DoubleBlockHalf.LOWER;
	}

	@Override
	public BlockPos getOrePos(BlockState state, BlockPos pos) {
		return state.contains(HALF) && state.get(HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
	}

	@Override
	public boolean canRestore(ServerWorld world, BlockPos pos, BlockState ore) {
		BlockPos top = pos.up();
		BlockState above = world.getBlockState(top);
		if (!(above.isAir() || above.isReplaceable() || above.isOf(this))) {
			return false;
		}
		return world.getEntitiesByClass(LivingEntity.class, new Box(top), LivingEntity::isAlive).isEmpty();
	}

	@Override
	public void restore(ServerWorld world, BlockPos pos, BlockState ore) {
		BlockState lower = ore.with(HALF, DoubleBlockHalf.LOWER);
		world.setBlockState(pos, lower, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
		world.setBlockState(pos.up(), lower.with(HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
		world.updateNeighbors(pos, this);
	}
}
