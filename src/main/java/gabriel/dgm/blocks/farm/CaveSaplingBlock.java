package gabriel.dgm.blocks.farm;

import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Fertilizable;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

/**
 * Sapling of a cave tree (fase 40). Like a vanilla sapling it has two stages and then grows into its tree, but it
 * needs no light (the trees live on mana) and the tree is built in code by {@link CaveTrees}, without worldgen
 * features, so these trees never appear naturally. A hanging sapling (the weeping lloron) is planted under a block
 * and grows downwards.
 */
public class CaveSaplingBlock extends PlantBlock implements Fertilizable {
	public static final IntProperty STAGE = Properties.STAGE;
	private static final VoxelShape STANDING = Block.createCuboidShape(2, 0, 2, 14, 12, 14);
	private static final VoxelShape HANGING = Block.createCuboidShape(2, 4, 2, 14, 16, 14);

	/** Builds the tree at the sapling's position; returns false (and changes nothing) if there is no room. */
	@FunctionalInterface
	public interface TreeGrower {
		boolean grow(ServerWorld world, BlockPos pos, Random random);
	}

	private final TreeGrower grower;
	private final Predicate<BlockState> soil;
	private final boolean hanging;

	/**
	 * @param soil    block the sapling may stand on (or, if hanging, hang from)
	 * @param hanging true for a sapling planted under its soil
	 */
	public CaveSaplingBlock(Settings settings, TreeGrower grower, Predicate<BlockState> soil, boolean hanging) {
		super(settings);
		this.grower = grower;
		this.soil = soil;
		this.hanging = hanging;
		setDefaultState(getStateManager().getDefaultState().with(STAGE, 0));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(STAGE);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return hanging ? HANGING : STANDING;
	}

	@Override
	protected boolean canPlantOnTop(BlockState floor, BlockView world, BlockPos pos) {
		return soil.test(floor);
	}

	@Override
	public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
		BlockPos support = hanging ? pos.up() : pos.down();
		return soil.test(world.getBlockState(support));
	}

	@Override
	public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
			WorldAccess world, BlockPos pos, BlockPos neighborPos) {
		if (!state.canPlaceAt(world, pos)) {
			return net.minecraft.block.Blocks.AIR.getDefaultState();
		}
		return state;
	}

	@Override
	public void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		if (random.nextInt(7) == 0) {
			advance(world, pos, state, random);
		}
	}

	private void advance(ServerWorld world, BlockPos pos, BlockState state, Random random) {
		if (state.get(STAGE) == 0) {
			world.setBlockState(pos, state.cycle(STAGE), Block.NO_REDRAW);
		} else {
			grower.grow(world, pos, random);
		}
	}

	@Override
	public boolean isFertilizable(WorldView world, BlockPos pos, BlockState state, boolean isClient) {
		return true;
	}

	@Override
	public boolean canGrow(World world, Random random, BlockPos pos, BlockState state) {
		return world.random.nextFloat() < 0.45F;
	}

	@Override
	public void grow(ServerWorld world, Random random, BlockPos pos, BlockState state) {
		advance(world, pos, state, random);
	}
}
