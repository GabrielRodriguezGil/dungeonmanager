package gabriel.dgm.blocks;

import java.util.List;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import org.jetbrains.annotations.Nullable;

/**
 * Straw cot of the goblin camps (fase 32) and silk nest of the chitine ones (fase 43): a one-block bed. Right click sleeps like a vanilla bed (only at night,
 * not with monsters around), so the night passes if everyone sleeps, but it does NOT set the respawn point
 * (decided by Gabriel: respawning inside the dungeon would break it).
 * <p>
 * It extends {@link BedBlock} only because vanilla wakes up anyone whose sleeping position is not a BedBlock and
 * reads its FACING and OCCUPIED properties; everything that assumes a two-block bed (the head part, the block
 * entity renderer, the bounce) is turned off. PART is always FOOT. FACING points to the pillow, like a bed.
 */
// AbstractBlock marks these overrides as deprecated ("call through BlockState"); overriding them is the intended use.
@SuppressWarnings("deprecation")
public class GoblinCotBlock extends BedBlock {
	private final java.util.Map<Direction, VoxelShape> outline;
	private final java.util.Map<Direction, VoxelShape> collision;

	public GoblinCotBlock(Settings settings, VoxelShape outlineNorth, VoxelShape collisionNorth) {
		super(DyeColor.BROWN, settings);
		this.outline = PropShapes.byFacing(outlineNorth);
		this.collision = PropShapes.byFacing(collisionNorth);
	}

	@Override
	@Nullable
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		// Like a bed: the pillow points away from whoever places it.
		return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing());
	}

	@Override
	public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
		// A bed places its head part here; the cot is a single block.
	}

	@Override
	public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
			WorldAccess world, BlockPos pos, BlockPos neighborPos) {
		// A bed breaks when its other half is missing; the cot has none.
		return state;
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
		if (world.isClient) {
			return ActionResult.CONSUME;
		}
		if (player.isSleeping() || !player.isAlive()) {
			return ActionResult.CONSUME;
		}
		if (!world.getDimension().bedWorks()) {
			player.sendMessage(Text.translatable(getTranslationKey() + ".cannot_sleep"), true);
			return ActionResult.SUCCESS;
		}
		if (state.get(OCCUPIED)) {
			player.sendMessage(Text.translatable("block.minecraft.bed.occupied"), true);
			return ActionResult.SUCCESS;
		}
		Vec3d center = Vec3d.ofBottomCenter(pos);
		if (Math.abs(player.getX() - center.x) > 3.0 || Math.abs(player.getY() - center.y) > 2.0
				|| Math.abs(player.getZ() - center.z) > 3.0) {
			player.sendMessage(Text.translatable("block.minecraft.bed.too_far_away"), true);
			return ActionResult.SUCCESS;
		}
		if (world.isDay()) {
			player.sendMessage(Text.translatable("block.minecraft.bed.no_sleep"), true);
			return ActionResult.SUCCESS;
		}
		if (!player.isCreative()) {
			// Same rule as a bed: no sleeping with monsters nearby (the goblins of a camp count).
			List<HostileEntity> monsters = world.getEntitiesByClass(HostileEntity.class,
				new Box(center.x - 8.0, center.y - 5.0, center.z - 8.0, center.x + 8.0, center.y + 5.0, center.z + 8.0),
				monster -> monster.isAngryAt(player));
			if (!monsters.isEmpty()) {
				player.sendMessage(Text.translatable("block.minecraft.bed.not_safe"), true);
				return ActionResult.SUCCESS;
			}
		}
		// Unlike PlayerEntity#trySleep, this does not touch the respawn point.
		player.sleep(pos);
		((ServerWorld) world).updateSleepingPlayers();
		return ActionResult.SUCCESS;
	}

	@Override
	public void onEntityLand(BlockView world, Entity entity) {
		// No bed bounce.
		entity.setVelocity(entity.getVelocity().multiply(1.0, 0.0, 1.0));
	}

	@Override
	public BlockRenderType getRenderType(BlockState state) {
		// Plain JSON model instead of the bed's block entity renderer.
		return BlockRenderType.MODEL;
	}

	@Override
	@Nullable
	public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
		return null;
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return outline.get(state.get(FACING));
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return collision.get(state.get(FACING));
	}
}
