package gabriel.dgm.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;

/**
 * A camp inside a dungeon: an area that groups spawns placed by hand. Its spawns come out together, and the
 * camp only resets (after a real-time cooldown) once every mob of the wave is dead and no player is inside.
 * Every field has a default so older JSON files (and partial ones) still load.
 */
public class CampDefinition {
	/** 30 minutes. */
	public static final int DEFAULT_COOLDOWN_TICKS = 36_000;
	public static final String DEFAULT_LOOT_TABLE = "dungeonmanager:chests/goblin_camp_floor1";
	public static final String DEFAULT_BOSS_LOOT_TABLE = "dungeonmanager:chests/goblin_boss_floor1";

	/** What the area is: a camp of several mobs or the zone of a boss (same cycle; a boss zone adds a boss bar). */
	public enum Type {
		CAMP,
		BOSS;

		public static Type byOrdinal(int ordinal) {
			Type[] values = values();
			return ordinal >= 0 && ordinal < values.length ? values[ordinal] : CAMP;
		}

		/** Default loot table of the chests of this type. */
		public String defaultLootTable() {
			return this == BOSS ? DEFAULT_BOSS_LOOT_TABLE : DEFAULT_LOOT_TABLE;
		}
	}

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
	/** Camp or boss zone; older JSON files (no field) are camps. */
	private Type type = Type.CAMP;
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
	/** Loot table of the camp chests; empty = the chests open empty. */
	private String lootTable = DEFAULT_LOOT_TABLE;
	/** Goes up every time the wave comes out (and with the Reset button): the chests refill once per cycle. */
	private int cycle;
	/** Cycle that was cleared last; the chests are unlocked while it equals {@link #cycle} and no wave is out. */
	private int clearedCycle;
	/** UUIDs of the players that were in (or next to) the area while the current wave was out. */
	private List<String> participants = new ArrayList<>();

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

	public Type getType() {
		return type == null ? Type.CAMP : type;
	}

	public void setType(Type type) {
		this.type = type == null ? Type.CAMP : type;
	}

	public boolean isBossZone() {
		return getType() == Type.BOSS;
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

	/** The area as a block box (both corners included). */
	public BlockBox toBox() {
		return new BlockBox(minX, minY, minZ, maxX, maxY, maxZ);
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

	public String getLootTable() {
		return lootTable == null ? "" : lootTable;
	}

	public void setLootTable(String lootTable) {
		this.lootTable = lootTable == null ? "" : lootTable;
	}

	public int getCycle() {
		return cycle;
	}

	public int getClearedCycle() {
		return clearedCycle;
	}

	public void setClearedCycle(int clearedCycle) {
		this.clearedCycle = clearedCycle;
	}

	/** A new wave (or a manual reset): the chests lock and the participants start over. */
	public void startNewCycle() {
		cycle++;
		getParticipants().clear();
	}

	/** True while the chests of the camp can be opened (the last wave was cleared). */
	public boolean isChestUnlocked() {
		return !active && clearedCycle == cycle;
	}

	public List<String> getParticipants() {
		if (participants == null) {
			participants = new ArrayList<>();
		}
		return participants;
	}

	/** Returns true when the player was not a participant yet. */
	public boolean addParticipant(UUID player) {
		String id = player.toString();
		if (getParticipants().contains(id)) {
			return false;
		}
		getParticipants().add(id);
		return true;
	}

	public boolean isParticipant(UUID player) {
		return getParticipants().contains(player.toString());
	}

	/** True when the position is inside the area grown by {@code margin} blocks on every side. */
	public boolean containsWithMargin(BlockPos pos, int margin) {
		return pos.getX() >= minX - margin && pos.getX() <= maxX + margin && pos.getY() >= minY - margin
			&& pos.getY() <= maxY + margin && pos.getZ() >= minZ - margin && pos.getZ() <= maxZ + margin;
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
