package gabriel.dgm.blocks;

import org.joml.Vector3f;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Hologram clock: a small mana projector placed inside a camp or boss zone. It belongs to the area that holds it
 * (like the camp chest) and projects the camp state above it (see {@link HologramClockBlockEntity}; drawn by the
 * client renderer). Unbreakable in survival.
 */
// AbstractBlock marks these overrides as deprecated ("call through BlockState"); overriding them is the intended use.
@SuppressWarnings("deprecation")
public class HologramClockBlock extends BlockWithEntity {
	private static final VoxelShape SHAPE = Block.createCuboidShape(2.0D, 0.0D, 2.0D, 14.0D, 6.0D, 14.0D);
	/** Mana cyan (#6CEBFF). */
	private static final DustParticleEffect SPARK = new DustParticleEffect(new Vector3f(0.42F, 0.92F, 1.0F), 0.6F);

	public HologramClockBlock(Settings settings) {
		super(settings);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return SHAPE;
	}

	@Override
	public BlockRenderType getRenderType(BlockState state) {
		// BlockWithEntity is invisible by default; the projector is a plain block model (the text is the renderer).
		return BlockRenderType.MODEL;
	}

	/** Client side: a cyan spark now and then rising from the lens. */
	@Override
	public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
		if (random.nextInt(3) != 0) {
			return;
		}
		world.addParticle(SPARK, pos.getX() + 0.4D + random.nextDouble() * 0.2D, pos.getY() + 0.45D,
			pos.getZ() + 0.4D + random.nextDouble() * 0.2D, 0.0D, 0.04D, 0.0D);
	}

	@Override
	public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
		return new HologramClockBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
		return world.isClient ? null : checkType(type, ModBlocks.HOLOGRAM_CLOCK_ENTITY, HologramClockBlockEntity::serverTick);
	}
}
