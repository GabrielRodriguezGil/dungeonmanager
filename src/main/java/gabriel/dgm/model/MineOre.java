package gabriel.dgm.model;

import net.minecraft.util.math.BlockPos;

/**
 * One captured ore block of a mine: where it is, which block state to restore and, while it is mined out,
 * the real time (epoch milliseconds) at which it comes back.
 */
public class MineOre {
	private int x;
	private int y;
	private int z;
	/** Full block state string, e.g. {@code minecraft:redstone_ore[lit=false]}. */
	private String state = "";
	/** 0 = the ore is in place; otherwise the real time at which it regenerates. */
	private long depletedUntil;

	public MineOre() {
	}

	public MineOre(BlockPos pos, String state) {
		this.x = pos.getX();
		this.y = pos.getY();
		this.z = pos.getZ();
		this.state = state;
	}

	public BlockPos getPos() {
		return new BlockPos(x, y, z);
	}

	public long getPackedPos() {
		return BlockPos.asLong(x, y, z);
	}

	public String getState() {
		return state == null ? "" : state;
	}

	public void setState(String state) {
		this.state = state;
	}

	public boolean isDepleted() {
		return depletedUntil != 0L;
	}

	public long getDepletedUntil() {
		return depletedUntil;
	}

	public void setDepletedUntil(long depletedUntil) {
		this.depletedUntil = depletedUntil;
	}
}
