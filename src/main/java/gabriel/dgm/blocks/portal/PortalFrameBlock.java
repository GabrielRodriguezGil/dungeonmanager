package gabriel.dgm.blocks.portal;

import gabriel.dgm.portals.PortalManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Frame of a portal between floors (phase 41), like the End portal frame: right-click with the item the portal needs
 * to put it in (it is consumed), with an empty hand to take it back while the portal is closed. Unbreakable in
 * survival. The frame belongs to the portal whose area is next to it ({@link PortalManager}).
 */
public class PortalFrameBlock extends Block {
	public static final BooleanProperty FILLED = BooleanProperty.of("filled");
	private static final VoxelShape SHAPE = Block.createCuboidShape(0, 0, 0, 16, 13, 16);
	private static final VoxelShape FILLED_SHAPE = Block.createCuboidShape(0, 0, 0, 16, 16, 16);

	public PortalFrameBlock(Settings settings) {
		super(settings);
		setDefaultState(getDefaultState().with(FILLED, false));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FILLED);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return state.get(FILLED) ? FILLED_SHAPE : SHAPE;
	}

	@Override
	@SuppressWarnings("deprecation")
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand,
			BlockHitResult hit) {
		if (hand != Hand.MAIN_HAND) {
			return ActionResult.PASS;
		}
		if (world.isClient()) {
			return ActionResult.SUCCESS;
		}
		return player instanceof ServerPlayerEntity serverPlayer
			? PortalManager.onFrameUse(serverPlayer, pos, state) : ActionResult.PASS;
	}
}
