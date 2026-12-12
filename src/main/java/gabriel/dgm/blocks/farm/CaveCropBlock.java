package gabriel.dgm.blocks.farm;

import java.util.function.Supplier;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemConvertible;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

/**
 * Cave crop (fase 40): four growth stages (age 0–3, like beetroots) on {@link FarmBlocks#CAVE_FARMLAND}. It lives on
 * the mana of the soil, not on light: it can be planted and grows in full darkness. Each random tick has a
 * 1-in-{@value #GROWTH_CHANCE} chance to advance a stage (about 20 minutes from seed to harvest at the default tick
 * speed); bone meal advances one stage.
 */
public class CaveCropBlock extends CropBlock {
	public static final IntProperty AGE = Properties.AGE_3;
	public static final int MAX_AGE = 3;
	private static final int GROWTH_CHANCE = 6;

	private final Supplier<ItemConvertible> seeds;
	private final VoxelShape[] shapes;

	/** @param heights outline height (pixels) of each stage */
	public CaveCropBlock(Settings settings, Supplier<ItemConvertible> seeds, int... heights) {
		super(settings);
		this.seeds = seeds;
		this.shapes = new VoxelShape[MAX_AGE + 1];
		for (int age = 0; age <= MAX_AGE; age++) {
			shapes[age] = Block.createCuboidShape(0, 0, 0, 16, heights[age], 16);
		}
	}

	@Override
	public IntProperty getAgeProperty() {
		return AGE;
	}

	@Override
	public int getMaxAge() {
		return MAX_AGE;
	}

	@Override
	protected ItemConvertible getSeedsItem() {
		return seeds.get();
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(AGE);
	}

	@Override
	protected boolean canPlantOnTop(BlockState floor, BlockView world, BlockPos pos) {
		return floor.isOf(FarmBlocks.CAVE_FARMLAND);
	}

	/** Only the soil matters: no light requirement. */
	@Override
	public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
		BlockPos below = pos.down();
		return canPlantOnTop(world.getBlockState(below), world, below);
	}

	@Override
	public void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		int age = getAge(state);
		if (age < MAX_AGE && random.nextInt(GROWTH_CHANCE) == 0) {
			world.setBlockState(pos, withAge(age + 1), Block.NOTIFY_LISTENERS);
		}
	}

	@Override
	protected int getGrowthAmount(World world) {
		return 1;
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return shapes[getAge(state)];
	}
}
