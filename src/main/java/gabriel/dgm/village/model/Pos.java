package gabriel.dgm.village.model;

import java.util.Objects;

import net.minecraft.util.math.BlockPos;

/**
 * Block position stored in the villages JSON. BlockPos itself is not used there: its field names change between the
 * development and the production (intermediary) mappings, so Gson would write different keys.
 */
public final class Pos {
	public int x;
	public int y;
	public int z;

	public Pos() {
	}

	public Pos(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public static Pos of(BlockPos pos) {
		return new Pos(pos.getX(), pos.getY(), pos.getZ());
	}

	public BlockPos toBlockPos() {
		return new BlockPos(x, y, z);
	}

	public boolean is(BlockPos pos) {
		return pos.getX() == x && pos.getY() == y && pos.getZ() == z;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Pos p && p.x == x && p.y == y && p.z == z;
	}

	@Override
	public int hashCode() {
		return Objects.hash(x, y, z);
	}

	@Override
	public String toString() {
		return x + " " + y + " " + z;
	}
}
