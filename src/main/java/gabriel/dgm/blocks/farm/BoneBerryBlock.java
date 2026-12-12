package gabriel.dgm.blocks.farm;

import gabriel.dgm.items.farm.FarmItems;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.Fertilizable;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

/**
 * Cluster of bone berries hanging under the leaves of an osario (fase 40), like cocoa on a jungle tree. It ripens in
 * three stages; a ripe cluster gives 1–3 berries on right click (and goes back to the first stage) or when broken.
 * It only survives under osario leaves, so it falls when they are cut or decay.
 */
public class BoneBerryBlock extends Block implements Fertilizable {
	public static final IntProperty AGE = Properties.AGE_2;
	public static final int MAX_AGE = 2;
	private static final VoxelShape[] SHAPES = {
		Block.createCuboidShape(6, 11, 6, 10, 16, 10),
		Block.createCuboidShape(5, 8, 5, 11, 16, 11),
		Block.createCuboidShape(5, 5, 5, 11, 16, 11)};

	public BoneBerryBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(AGE, 0));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(AGE);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return SHAPES[state.get(AGE)];
	}

	@Override
	public boolean hasRandomTicks(BlockState state) {
		return state.get(AGE) < MAX_AGE;
	}

	@Override
	public void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		if (state.get(AGE) < MAX_AGE && random.nextInt(5) == 0) {
			world.setBlockState(pos, state.cycle(AGE), Block.NOTIFY_LISTENERS);
		}
	}

	@Override
	public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
		return world.getBlockState(pos.up()).isOf(FarmBlocks.OSARIO_LEAVES);
	}

	@Override
	public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
			WorldAccess world, BlockPos pos, BlockPos neighborPos) {
		return direction == Direction.UP && !state.canPlaceAt(world, pos) ? Blocks.AIR.getDefaultState() : state;
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand,
			BlockHitResult hit) {
		if (state.get(AGE) < MAX_AGE) {
			return ActionResult.PASS;
		}
		if (!world.isClient) {
			Block.dropStack(world, pos, new ItemStack(FarmItems.BONE_BERRIES, 1 + world.random.nextInt(3)));
			world.playSound(null, pos, SoundEvents.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, SoundCategory.BLOCKS, 1.0F,
				0.8F + world.random.nextFloat() * 0.4F);
			world.setBlockState(pos, state.with(AGE, 0), Block.NOTIFY_LISTENERS);
		}
		return ActionResult.success(world.isClient);
	}

	@Override
	public boolean isFertilizable(WorldView world, BlockPos pos, BlockState state, boolean isClient) {
		return state.get(AGE) < MAX_AGE;
	}

	@Override
	public boolean canGrow(World world, Random random, BlockPos pos, BlockState state) {
		return true;
	}

	@Override
	public void grow(ServerWorld world, Random random, BlockPos pos, BlockState state) {
		world.setBlockState(pos, state.cycle(AGE), Block.NOTIFY_LISTENERS);
	}
}
