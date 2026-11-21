package gabriel.dgm.model;

import net.minecraft.util.math.BlockPos;

/**
 * A camp inside a dungeon: an area that groups spawns placed by hand. Its spawns come out together, and the
 * camp only resets (after a real-time cooldown) once every mob of the wave is dead and no player is inside.
 * Every field has a default so older JSON files (and partial ones) still load.
 */
public class CampDefinition {
	/** 30 minutes. */
	public static final int DEFAULT_COOLDOWN_TICKS = 36_000;

	/** Summary shown by the client (computed by the server, never saved). */
	public enum Status {
		/** The wave is out and some mob is still alive. */
		ACTIVE,
		/** Cleared: waiting for the cooldown. */
		WAITING,
		/** Cooldown over: resets as soon as the area is loaded and empty of players. */
		READY,
		PAUSED;

		public static Status byOrdinal(int ordinal) {
			Status[] values = values();
			return ordinal >= 0 && ordinal < values.length ? values[ordinal] : READY;
		}
	}

	private String id = "";
	private int minX;
	private int minY;
	private int minZ;
	private int maxX;
	private int maxY;
	private int maxZ;
	private int cooldownTicks = DEFAULT_COOLDOWN_TICKS;
	private boolean enabled = true;
	/** True while the last wave has not been cleared yet. */
	private boolean active;
	/** Real-world time (epoch milliseconds) when the camp may reset; 0 = ready. */
	private long resetAt;

	/** Client side: summary received from the server. Not saved. */
	private transient Status summaryStatus;
	private transient int summaryAlive;
	private transient long summaryRemainingMillis;
	/** Client side: when the summary was received, to count down locally. */
	private transient long summaryReceivedAt;

	public CampDefinition() {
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

	public boolean contains(double x, double y, double z) {
		return contains(BlockPos.ofFloored(x, y, z));
	}

	public int getCooldownTicks() {
		return cooldownTicks;
	}

	public void setCooldownTicks(int cooldownTicks) {
		this.cooldownTicks = Math.max(1, cooldownTicks);
	}

	public long getCooldownMillis() {
		return cooldownTicks * 50L;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public boolean isActive() {
		return active;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public long getResetAt() {
		return resetAt;
	}

	public void setResetAt(long resetAt) {
		this.resetAt = resetAt;
	}

	/** Server side: the status the GUI shows. */
	public Status computeStatus(long now) {
		if (active) {
			return Status.ACTIVE;
		}
		if (!enabled) {
			return Status.PAUSED;
		}
		return resetAt > now ? Status.WAITING : Status.READY;
	}

	public Status getSummaryStatus() {
		return summaryStatus == null ? Status.READY : summaryStatus;
	}

	public int getSummaryAlive() {
		return summaryAlive;
	}

	/** Client side: milliseconds left of the cooldown, counting down since the summary was received. */
	public long getRemainingMillis(long now) {
		return Math.max(0L, summaryRemainingMillis - (now - summaryReceivedAt));
	}

	/** Client side: the summary received from the server. */
	public void setSummary(Status status, int alive, long remainingMillis, long receivedAt) {
		this.summaryStatus = status;
		this.summaryAlive = Math.max(0, alive);
		this.summaryRemainingMillis = Math.max(0L, remainingMillis);
		this.summaryReceivedAt = receivedAt;
	}
}
