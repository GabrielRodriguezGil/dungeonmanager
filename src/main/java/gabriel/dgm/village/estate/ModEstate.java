package gabriel.dgm.village.estate;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Registers the estate board (phase 35c): where players buy building plots of a village. Only ops place it. */
public final class ModEstate {
	public static final Board BOARD = Registry.register(Registries.BLOCK, new Identifier(DungeonManager.MOD_ID, "estate_board"),
		new Board(AbstractBlock.Settings.create().strength(2.0F, 3_600_000.0F).sounds(BlockSoundGroup.WOOD).nonOpaque()
			.pistonBehavior(PistonBehavior.BLOCK)));

	static {
		Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, "estate_board"), new BlockItem(BOARD, new FabricItemSettings()));
	}

	private ModEstate() {
	}

	public static void register() {
		EstateNetworking.register();
		EstateManager.register();
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> !state.isOf(BOARD) || player.hasPermissionLevel(2));
	}

	/** The board: a notice board on a post, inside a village. Right-click opens the plots for sale. */
	public static class Board extends HorizontalFacingBlock {
		public Board(Settings settings) {
			super(settings);
			setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
		}

		@Override
		protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
			builder.add(FACING);
		}

		@Override
		public BlockState getPlacementState(ItemPlacementContext ctx) {
			PlayerEntity player = ctx.getPlayer();
			if (!ctx.getWorld().isClient && player instanceof ServerPlayerEntity sp) {
				if (!sp.hasPermissionLevel(2)) {
					sp.sendMessage(Text.translatable("village.dungeonmanager.estate.ops_only").formatted(Formatting.RED), true);
					return null;
				}
				if (EstateNetworking.villageAt(sp, ctx.getBlockPos()) == null) {
					sp.sendMessage(Text.translatable("village.dungeonmanager.estate.only_in_village").formatted(Formatting.RED), true);
					return null;
				}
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
				EstateNetworking.open(sp, pos, Text.empty(), true);
			}
			return ActionResult.CONSUME;
		}
	}
}
