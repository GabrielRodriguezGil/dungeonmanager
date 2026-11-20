package gabriel.dgm.blocks;

import net.minecraft.block.AmethystClusterBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;

/**
 * Small and medium mana crystals: they grow on any face like amethyst buds and, inside a mine, leave
 * their depleted crystal behind when mined.
 */
public class ManaCrystalBlock extends AmethystClusterBlock implements DepletableOre {
	private final Block depleted;

	public ManaCrystalBlock(int height, int xzOffset, Block depleted, Settings settings) {
		super(height, xzOffset, settings);
		this.depleted = depleted;
	}

	@Override
	public BlockState getDepletedState(BlockState ore) {
		BlockState state = depleted.getDefaultState();
		if (ore.contains(FACING) && state.contains(FACING)) {
			state = state.with(FACING, ore.get(FACING));
		}
		return state;
	}
}
