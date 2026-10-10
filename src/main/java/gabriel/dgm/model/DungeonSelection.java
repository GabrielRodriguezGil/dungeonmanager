package gabriel.dgm.model;

import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class DungeonSelection {
	private final BlockPos first;
	private final BlockPos second;
	private final RegistryKey<World> dimension;

	public DungeonSelection(BlockPos first, BlockPos second, RegistryKey<World> dimension) {
		this.first = first;
		this.second = second;
		this.dimension = dimension;
	}

	public BlockPos getFirst() {
		return first;
	}

	public BlockPos getSecond() {
		return second;
	}

	public RegistryKey<World> getDimension() {
		return dimension;
	}

	public boolean isComplete() {
		return first != null && second != null && dimension != null;
	}

	public String describe() {
		return "Selection[first=" + first + ", second=" + second + ", world=" + dimension.getValue() + "]";
	}
}
