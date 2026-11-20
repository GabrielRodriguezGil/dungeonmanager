package gabriel.dgm.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.math.BlockPos;

/**
 * A mine zone inside a dungeon: a cuboid whose captured ore blocks regenerate some time after being mined.
 * Every field has a default so older JSON files (and partial ones) still load.
 */
public class MineDefinition {
	public static final int DEFAULT_INTERVAL_TICKS = 6000;

	private String id = "";
	private int minX;
	private int minY;
	private int minZ;
	private int maxX;
	private int maxY;
	private int maxZ;
	private int intervalTicks = DEFAULT_INTERVAL_TICKS;
	private boolean enabled = true;
	/** Block shown while an ore is mined out. Empty = chosen automatically from each ore. */
	private String filler = "";
	/** Extra block IDs that count as ore when capturing (for ores not detected automatically). */
	private List<String> extraBlocks = new ArrayList<>();
	private List<MineOre> ores = new ArrayList<>();

	/** Ore lookup by packed position, rebuilt lazily. Not saved. */
	private transient Map<Long, MineOre> oreIndex;
	/** Counters sent to the client, which does not receive the ore list. Not saved. */
	private transient int summaryOreCount = -1;
	private transient int summaryDepletedCount;

	public MineDefinition() {
	}

	public String getId() {
		return id == null ? "" : id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public void setBounds(BlockPos first, BlockPos second) {
		this.minX = Math.min(first.getX(), second.getX());
		this.minY = Math.min(first.getY(), second.getY());
		this.minZ = Math.min(first.getZ(), second.getZ());
		this.maxX = Math.max(first.getX(), second.getX());
		this.maxY = Math.max(first.getY(), second.getY());
		this.maxZ = Math.max(first.getZ(), second.getZ());
	}

	public BlockPos getMin() {
		return new BlockPos(minX, minY, minZ);
	}

	public BlockPos getMax() {
		return new BlockPos(maxX, maxY, maxZ);
	}

	public int getMinX() {
		return minX;
	}

	public int getMinY() {
		return minY;
	}

	public int getMinZ() {
		return minZ;
	}

	public int getMaxX() {
		return maxX;
	}

	public int getMaxY() {
		return maxY;
	}

	public int getMaxZ() {
		return maxZ;
	}

	public boolean contains(BlockPos pos) {
		return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY
			&& pos.getZ() >= minZ && pos.getZ() <= maxZ;
	}

	public int getIntervalTicks() {
		return intervalTicks;
	}

	public void setIntervalTicks(int intervalTicks) {
		this.intervalTicks = Math.max(1, intervalTicks);
	}

	public long getIntervalMillis() {
		return intervalTicks * 50L;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getFiller() {
		return filler == null ? "" : filler;
	}

	public void setFiller(String filler) {
		this.filler = filler == null ? "" : filler;
	}

	public List<String> getExtraBlocks() {
		if (extraBlocks == null) {
			extraBlocks = new ArrayList<>();
		}
		return extraBlocks;
	}

	public void setExtraBlocks(List<String> extraBlocks) {
		this.extraBlocks = new ArrayList<>(extraBlocks);
	}

	public List<MineOre> getOres() {
		if (ores == null) {
			ores = new ArrayList<>();
		}
		return ores;
	}

	public void setOres(List<MineOre> ores) {
		this.ores = new ArrayList<>(ores);
		this.oreIndex = null;
	}

	public void removeOre(MineOre ore) {
		getOres().remove(ore);
		this.oreIndex = null;
	}

	public MineOre getOre(BlockPos pos) {
		if (oreIndex == null) {
			Map<Long, MineOre> index = new HashMap<>();
			for (MineOre ore : getOres()) {
				index.put(ore.getPackedPos(), ore);
			}
			oreIndex = index;
		}
		return oreIndex.get(pos.asLong());
	}

	public int getOreCount() {
		return summaryOreCount >= 0 ? summaryOreCount : getOres().size();
	}

	public int getDepletedCount() {
		if (summaryOreCount >= 0) {
			return summaryDepletedCount;
		}
		int count = 0;
		for (MineOre ore : getOres()) {
			if (ore.isDepleted()) {
				count++;
			}
		}
		return count;
	}

	/** Client side: the counters received from the server instead of the ore list. */
	public void setSummary(int oreCount, int depletedCount) {
		this.summaryOreCount = Math.max(0, oreCount);
		this.summaryDepletedCount = Math.max(0, depletedCount);
	}
}
