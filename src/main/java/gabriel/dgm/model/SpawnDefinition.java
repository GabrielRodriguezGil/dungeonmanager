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
	private long nextRunTick = 0L;
	private Map<String, Long> trackedEntities = new LinkedHashMap<>();
	private Set<UUID> livingEntityIds = new HashSet<>();
	private String trackingTag = "dungeonmanager.spawn." + UUID.randomUUID();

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

	public long getNextRunTick() {
		return nextRunTick;
	}

	public void setNextRunTick(long nextRunTick) {
		this.nextRunTick = nextRunTick;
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
