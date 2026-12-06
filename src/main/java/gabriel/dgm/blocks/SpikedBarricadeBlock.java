package gabriel.dgm.blocks;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.state.StateManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Spiked barricade (fase 31): wooden stakes crossed in X with barbed wire, to fence the goblin camps.
 * A solid, rotatable block that hurts whoever pushes into it, like a cactus, except the mobs of the mod
 * (so goblins can stand against it). Its collision is 1.5 blocks tall, like a fence, so it cannot be jumped.
 * Creative only and unbreakable in survival, like the other camp blocks.
 */
// AbstractBlock marks these overrides as deprecated ("call through BlockState"); overriding them is the intended use.
@SuppressWarnings("deprecation")
public class SpikedBarricadeBlock extends HorizontalFacingBlock {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "spiked_barricade"));
	/** Damage per hit (before armor). The vanilla hurt cooldown limits it to about two hits per second. */
	public static final float DAMAGE = 10.0F;

	/** Outline: the visible block. */
	private static final VoxelShape OUTLINE = VoxelShapes.fullCube();
	/**
	 * Collision: 1 px inset on every side (like the cactus), so an entity pushing into it overlaps the block cell
	 * and triggers {@link #onEntityCollision}; 24 px tall (like a fence) so it cannot be jumped over.
	 */
	private static final VoxelShape COLLISION = Block.createCuboidShape(1.0D, 0.0D, 1.0D, 15.0D, 24.0D, 15.0D);

	public SpikedBarricadeBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		// The front (the side with the wire) faces whoever places it.
		return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return OUTLINE;
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return COLLISION;
	}

	@Override
	public void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
		if (world.isClient || !(entity instanceof LivingEntity) || entity instanceof DungeonMobEntity) {
			return;
		}
		DamageSource source = new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE_TYPE));
		entity.damage(source, DAMAGE);
	}
}
