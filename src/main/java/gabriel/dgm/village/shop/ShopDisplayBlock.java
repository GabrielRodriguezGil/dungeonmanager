package gabriel.dgm.village.shop;

import java.util.Optional;

import gabriel.dgm.village.VillageManager;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A shop display block (phase 34c). Only placed inside a shop zone of a village by its owner (or an op); only the
 * owner and ops manage and break it. Right-click: the owner manages it, everybody else buys.
 */
public class ShopDisplayBlock extends BlockWithEntity {
	public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
	private final ShopKind kind;
	private final VoxelShape[] shapes = new VoxelShape[4];

	public ShopDisplayBlock(ShopKind kind, Settings settings) {
		super(settings);
		this.kind = kind;
		setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
		for (Direction d : Direction.Type.HORIZONTAL) {
			shapes[d.getHorizontal()] = shapeFor(kind, d);
		}
	}

	public ShopKind kind() {
		return kind;
	}

	/** Box in pixels for the north-facing model, rotated for the other directions. */
	private static VoxelShape shapeFor(ShopKind kind, Direction facing) {
		double[] b = switch (kind) {
			case MANNEQUIN -> new double[] {3, 0, 3, 13, 16, 13};
			case SWORD_RACK -> new double[] {1, 0, 4, 15, 16, 12};
			case WALL_RACK -> new double[] {0, 1, 12, 16, 15, 16};
			case SHELF, BOTTLE_RACK -> new double[] {0, 0, 4, 16, 16, 16};
		};
		double x1 = b[0], z1 = b[2], x2 = b[3], z2 = b[5];
		double[] r = switch (facing) {
			case SOUTH -> new double[] {16 - x2, 16 - z2, 16 - x1, 16 - z1};
			case WEST -> new double[] {z1, 16 - x2, z2, 16 - x1};
			case EAST -> new double[] {16 - z2, x1, 16 - z1, x2};
			default -> new double[] {x1, z1, x2, z2};
		};
		return VoxelShapes.cuboid(r[0] / 16, b[1] / 16, r[1] / 16, r[2] / 16, b[4] / 16, r[3] / 16);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return shapes[state.get(FACING).getHorizontal()];
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState rotate(BlockState state, BlockRotation rotation) {
		return state.with(FACING, rotation.rotate(state.get(FACING)));
	}

	@Override
	public BlockState mirror(BlockState state, BlockMirror mirror) {
		return state.rotate(mirror.getRotation(state.get(FACING)));
	}

	@Override
	public BlockRenderType getRenderType(BlockState state) {
		return BlockRenderType.MODEL;
	}

	@Override
	public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
		return new ShopDisplayBlockEntity(pos, state);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		World world = ctx.getWorld();
		PlayerEntity player = ctx.getPlayer();
		if (!world.isClient && player instanceof ServerPlayerEntity sp) {
			Optional<Zone> shop = shopZoneAt(world, ctx.getBlockPos());
			if (shop.isEmpty()) {
				sp.sendMessage(Text.translatable("village.dungeonmanager.shop.only_in_shop").formatted(Formatting.RED), true);
				return null;
			}
			if (!sp.hasPermissionLevel(2) && !sp.getUuidAsString().equals(shop.get().owner)) {
				sp.sendMessage(Text.translatable("village.dungeonmanager.shop.not_your_shop").formatted(Formatting.RED), true);
				return null;
			}
		}
		return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
	}

	public static Optional<Zone> shopZoneAt(World world, BlockPos pos) {
		String dim = world.getRegistryKey().getValue().toString();
		for (Village v : VillageManager.get().villages()) {
			if (v.dimension.equals(dim) && v.contains(pos)) {
				return v.zoneAt(pos, Zone.SHOP);
			}
		}
		return Optional.empty();
	}

	@Override
	public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		super.onPlaced(world, pos, state, placer, stack);
		if (!world.isClient && placer instanceof ServerPlayerEntity sp && world.getBlockEntity(pos) instanceof ShopDisplayBlockEntity be) {
			be.setOwner(sp.getUuid(), sp.getGameProfile().getName());
		}
	}

	public static boolean canManage(PlayerEntity player, ShopDisplayBlockEntity be) {
		return player.getUuid().equals(be.owner()) || player.hasPermissionLevel(2);
	}

	@Override
	public float calcBlockBreakingDelta(BlockState state, PlayerEntity player, BlockView world, BlockPos pos) {
		if (world.getBlockEntity(pos) instanceof ShopDisplayBlockEntity be && !canManage(player, be)) {
			return 0.0F;
		}
		return super.calcBlockBreakingDelta(state, player, world, pos);
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
		if (world.isClient) {
			return ActionResult.SUCCESS;
		}
		if (player instanceof ServerPlayerEntity sp && world.getBlockEntity(pos) instanceof ShopDisplayBlockEntity be) {
			boolean manage = player.getUuid().equals(be.owner()) || (player.hasPermissionLevel(2) && player.isSneaking());
			ShopNetworking.open(sp, be, manage);
		}
		return ActionResult.CONSUME;
	}

	@Override
	public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
		if (!state.isOf(newState.getBlock()) && !world.isClient && world.getBlockEntity(pos) instanceof ShopDisplayBlockEntity be) {
			ShopMail.returnContents(world, be);
		}
		super.onStateReplaced(state, world, pos, newState, moved);
	}
}
