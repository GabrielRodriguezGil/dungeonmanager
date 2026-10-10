package gabriel.dgm.model;

import java.util.HashSet;
import java.util.Locale;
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
		return !getLivingEntityIds().isEmpty();
	}

	public boolean trackLivingEntity(UUID entityId) {
		return getLivingEntityIds().add(entityId);
	}

	public boolean untrackLivingEntity(UUID entityId) {
		return getLivingEntityIds().remove(entityId);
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
