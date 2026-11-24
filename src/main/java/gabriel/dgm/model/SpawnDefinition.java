package gabriel.dgm.model;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SpawnDefinition {
	private String id = "spawn_1";
	private String entityId = "minecraft:zombie";
	private double x;
	private double y;
	private double z;
	private String dimension = "minecraft:overworld";
	private int intervalTicks = 200;
	private int batchSize = 1;
	private boolean enabled = true;
	/**
	 * Real-world time (epoch milliseconds) when the next wave may spawn; 0 = ready.
	 * Wall-clock based so the timer keeps running while the area is unloaded, while the server lags
	 * and even while the server is off.
	 */
	private long nextRunAt;
	/** True while the last spawned wave has not been cleared yet; the respawn timer starts when it is. */
	private boolean waveActive;
	private Map<String, Long> trackedEntities = new LinkedHashMap<>();
	private Set<UUID> livingEntityIds = new HashSet<>();
	private String trackingTag = "dungeonmanager.spawn." + UUID.randomUUID();
	/** Optional stat overrides (only for dungeonmanager mobs); null in saves from before phase 3. */
	private SpawnStats stats;
	/** ID of the camp this spawn belongs to; empty = standalone spawn. Missing in saves from before phase 13. */
	private String camp = "";
	/** ID of the patrol route its mobs walk; empty = no route. Missing in saves from before phase 24. */
	private String route = "";

	/** Never null: empty when the spawn has no patrol route. */
	public String getRoute() {
		return route == null ? "" : route;
	}

	public void setRoute(String route) {
		this.route = route == null ? "" : route.trim();
	}

	public boolean hasRoute() {
		return !getRoute().isEmpty();
	}

	/** Never null: empty when the spawn is standalone. */
	public String getCamp() {
		return camp == null ? "" : camp;
	}

	public void setCamp(String camp) {
		this.camp = camp == null ? "" : camp.trim();
	}

	public boolean hasCamp() {
		return !getCamp().isEmpty();
	}

	/** Never null: an empty object when the spawn uses the mob's base stats. */
	public SpawnStats getStats() {
		return stats == null ? new SpawnStats() : stats;
	}

	public void setStats(SpawnStats stats) {
		this.stats = stats == null || stats.isEmpty() ? null : stats;
	}

	public boolean hasCustomStats() {
		return stats != null && !stats.isEmpty();
	}

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getEntityId() {
		return entityId;
	}

	public void setEntityId(String entityId) {
		this.entityId = entityId;
	}

	public double getX() {
		return x;
	}

	public void setX(double x) {
		this.x = x;
	}

	public double getY() {
		return y;
	}

	public void setY(double y) {
		this.y = y;
	}

	public double getZ() {
		return z;
	}

	public void setZ(double z) {
		this.z = z;
	}

	public String getDimension() {
		return dimension;
	}

	public void setDimension(String dimension) {
		this.dimension = dimension;
	}

	public int getIntervalTicks() {
		return intervalTicks;
	}

	public void setIntervalTicks(int intervalTicks) {
		this.intervalTicks = Math.max(1, intervalTicks);
	}

	public int getBatchSize() {
		return batchSize;
	}

	public void setBatchSize(int batchSize) {
		this.batchSize = Math.max(1, batchSize);
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	/** Interval in real milliseconds (1 tick = 50 ms). */
	public long getIntervalMillis() {
		return intervalTicks * 50L;
	}

	public long getNextRunAt() {
		return nextRunAt;
	}

	public void setNextRunAt(long nextRunAt) {
		this.nextRunAt = nextRunAt;
	}

	public boolean isWaveActive() {
		return waveActive;
	}

	public void setWaveActive(boolean waveActive) {
		this.waveActive = waveActive;
	}

	public boolean hasLivingEntities() {
		return !getTrackedEntities().isEmpty() || !getLivingEntityIds().isEmpty();
	}

	public boolean trackLivingEntity(UUID entityId, int chunkX, int chunkZ) {
		long chunk = packChunk(chunkX, chunkZ);
		Long previous = getTrackedEntitiesMap().put(entityId.toString(), chunk);
		getLivingEntityIds().remove(entityId);
		return previous == null || previous.longValue() != chunk;
	}

	public boolean untrackLivingEntity(UUID entityId) {
		boolean wasTracked = getTrackedEntitiesMap().remove(entityId.toString()) != null;
		return getLivingEntityIds().remove(entityId) || wasTracked;
	}

	public Map<UUID, Long> getTrackedEntities() {
		Map<String, Long> trackedEntities = getTrackedEntitiesMap();
		Map<UUID, Long> entities = new LinkedHashMap<>();
		Iterator<Map.Entry<String, Long>> iterator = trackedEntities.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<String, Long> entry = iterator.next();
			try {
				entities.put(UUID.fromString(entry.getKey()), entry.getValue());
			} catch (IllegalArgumentException ignored) {
				iterator.remove();
			}
		}
		return entities;
	}

	private Map<String, Long> getTrackedEntitiesMap() {
		if (trackedEntities == null) {
			trackedEntities = new LinkedHashMap<>();
		}
		return trackedEntities;
	}

	public boolean forgetTrackedEntity(UUID entityId) {
		return getTrackedEntitiesMap().remove(entityId.toString()) != null;
	}

	public void clearLegacyTracking() {
		getLivingEntityIds().clear();
	}

	public static long packChunk(int chunkX, int chunkZ) {
		return ((long) chunkX << 32) | (chunkZ & 0xffffffffL);
	}

	public static int unpackChunkX(long packed) {
		return (int) (packed >> 32);
	}

	public static int unpackChunkZ(long packed) {
		return (int) packed;
	}

	public String getTrackingTag() {
		if (trackingTag == null || trackingTag.isBlank()) {
			trackingTag = "dungeonmanager.spawn." + UUID.randomUUID();
		}
		return trackingTag;
	}

	private Set<UUID> getLivingEntityIds() {
		if (livingEntityIds == null) {
			livingEntityIds = new HashSet<>();
		}
		return livingEntityIds;
	}

	public String getNormalizedId() {
		return id == null ? "" : id.toLowerCase(Locale.ROOT);
	}
}
