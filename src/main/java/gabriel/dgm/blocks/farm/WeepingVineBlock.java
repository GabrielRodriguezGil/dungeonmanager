package gabriel.dgm.blocks.farm;

import gabriel.dgm.items.farm.FarmItems;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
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
 * Strand hanging from the weeping lloron (fase 40), like the weeping vines of the Nether: no collision and
 * climbable (tag {@code minecraft:climbable}). The last block of a strand ({@link #TIP}) grows a glowing mana tear
 * ({@link #TEAR}, light 8) that is picked with a right click and grows back. A strand that loses its support breaks.
 */
public class WeepingVineBlock extends Block {
	public static final BooleanProperty TIP = BooleanProperty.of("tip");
	public static final BooleanProperty TEAR = BooleanProperty.of("tear");
	private static final VoxelShape SHAPE = Block.createCuboidShape(4, 0, 4, 12, 16, 12);

	public WeepingVineBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(TIP, true).with(TEAR, false));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(TIP, TEAR);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return SHAPE;
	}

	/** Lloron logs, leaves or another strand above. */
	public static boolean canHangFrom(BlockState above) {
		return above.isOf(FarmBlocks.LLORON_LEAVES) || above.isOf(FarmBlocks.LLORON_LOG)
			|| above.isOf(FarmBlocks.LLORON_VINE);
	}

	@Override
	public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
		return canHangFrom(world.getBlockState(pos.up()));
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		boolean tip = !ctx.getWorld().getBlockState(ctx.getBlockPos().down()).isOf(this);
		return getDefaultState().with(TIP, tip);
	}

	@Override
	public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
			WorldAccess world, BlockPos pos, BlockPos neighborPos) {
		if (direction == Direction.UP && !state.canPlaceAt(world, pos)) {
			world.scheduleBlockTick(pos, this, 1);
		}
		if (direction == Direction.DOWN) {
			boolean tip = !neighborState.isOf(this);
			return state.with(TIP, tip).with(TEAR, tip && state.get(TEAR));
		}
		return state;
	}

	@Override
	public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		if (!state.canPlaceAt(world, pos)) {
			world.breakBlock(pos, true);
		}
	}

	@Override
	public boolean hasRandomTicks(BlockState state) {
		return state.get(TIP) && !state.get(TEAR);
	}

	@Override
	public void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		if (random.nextInt(6) == 0) {
			world.setBlockState(pos, state.with(TEAR, true), Block.NOTIFY_LISTENERS);
		}
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand,
			BlockHitResult hit) {
		if (!state.get(TEAR)) {
			return ActionResult.PASS;
		}
		if (!world.isClient) {
			Block.dropStack(world, pos, new ItemStack(FarmItems.MANA_TEAR));
			world.playSound(null, pos, SoundEvents.BLOCK_CAVE_VINES_PICK_BERRIES, SoundCategory.BLOCKS, 1.0F,
				0.8F + world.random.nextFloat() * 0.4F);
			world.setBlockState(pos, state.with(TEAR, false), Block.NOTIFY_LISTENERS);
		}
		return ActionResult.success(world.isClient);
	}
}
