package gabriel.dgm.village.guild;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * The adventurers' guild counter (phase 35a). Only ops place and break it; every counter opens the same guild.
 * Right-click: sell dungeon loot and buy what other players sold.
 */
public class GuildCounterBlock extends HorizontalFacingBlock {
	public GuildCounterBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(FACING, net.minecraft.util.math.Direction.NORTH));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		PlayerEntity player = ctx.getPlayer();
		if (!ctx.getWorld().isClient && player instanceof ServerPlayerEntity sp && !sp.hasPermissionLevel(2)) {
			sp.sendMessage(Text.translatable("village.dungeonmanager.guild.ops_only").formatted(Formatting.RED), true);
			return null;
		}
		return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
	}

	@Override
	public float calcBlockBreakingDelta(BlockState state, PlayerEntity player, BlockView world, BlockPos pos) {
		return player.hasPermissionLevel(2) ? super.calcBlockBreakingDelta(state, player, world, pos) : 0.0F;
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
		if (world.isClient) {
			return ActionResult.SUCCESS;
		}
		if (player instanceof ServerPlayerEntity sp) {
			GuildNetworking.open(sp, pos, Text.empty(), true);
		}
		return ActionResult.CONSUME;
	}
}
