package gabriel.dgm.blocks.portal;

import gabriel.dgm.portals.PortalManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Surface of an open portal between floors (phase 41). It only exists while the portal is open; walking into it
 * takes the player to the destination of its portal. No collision, unbreakable, no item.
 */
public class DungeonPortalBlock extends Block {
	public DungeonPortalBlock(Settings settings) {
		super(settings);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return VoxelShapes.empty();
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return VoxelShapes.empty();
	}

	@Override
	@SuppressWarnings("deprecation")
	public void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
		if (!world.isClient() && entity instanceof ServerPlayerEntity player) {
			PortalManager.onPortalCollision(player, pos);
		}
	}

	/** The faces between two portal blocks are not drawn, so a thick portal looks like one surface. */
	@Override
	@SuppressWarnings("deprecation")
	public boolean isSideInvisible(BlockState state, BlockState stateFrom, net.minecraft.util.math.Direction direction) {
		return stateFrom.isOf(this) || super.isSideInvisible(state, stateFrom, direction);
	}

	@Override
	public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
		for (int i = 0; i < 2; i++) {
			world.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(),
				pos.getZ() + random.nextDouble(), (random.nextDouble() - 0.5D) * 0.5D, -random.nextDouble() * 0.3D,
				(random.nextDouble() - 0.5D) * 0.5D);
		}
		if (random.nextInt(60) == 0) {
			world.playSound(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
				net.minecraft.sound.SoundEvents.BLOCK_PORTAL_AMBIENT, net.minecraft.sound.SoundCategory.BLOCKS,
				0.4F, 0.8F + random.nextFloat() * 0.3F, false);
		}
	}

	@Override
	public ItemStack getPickStack(BlockView world, BlockPos pos, BlockState state) {
		return ItemStack.EMPTY;
	}
}
