package gabriel.dgm.model;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

/**
 * Portal between floors (phase 41). The area is the surface that fills with portal blocks when it opens; the frames
 * are the dungeon portal frames placed next to that area. Each frame holds one of the required items; when every
 * required item is in a frame the portal opens and takes whoever walks in to the destination.
 *
 * <p>Every field has a default so older saves (without portals) still load.
 */
public class PortalDefinition {
	public static final int DEFAULT_OPEN_SECONDS = 600;
	public static final List<String> DEFAULT_ITEMS = List.of(
		"dungeonmanager:goblin_ear", "dungeonmanager:great_goblin_fang", "dungeonmanager:golden_goblin_idol");

	private String id = "";
	private int minX;
	private int minY;
	private int minZ;
	private int maxX;
	private int maxY;
	private int maxZ;
	private String destinationDimension = "minecraft:overworld";
	private double destinationX;
	private double destinationY;
	private double destinationZ;
	private float destinationYaw;
	/** Item IDs the frames need (one per frame); empty = always open. */
	private List<String> requiredItems = new ArrayList<>();
	/** Seconds it stays open; 0 = until it is closed from the GUI. */
	private int openSeconds = DEFAULT_OPEN_SECONDS;
	/** Frames that hold an item right now. */
	private List<Slot> slots = new ArrayList<>();
	private boolean open;
	/** World time when it closes again; 0 = no limit. */
	private long closeAt;

	/** Only on the client (GUI): items in the frames and seconds until it closes. Not saved. */
	private transient int clientFilled;
	private transient long clientRemaining;

	public int getClientFilled() {
		return clientFilled;
	}

	public long getClientRemaining() {
		return clientRemaining;
	}

	public void setClientInfo(int filled, long remaining) {
		this.clientFilled = filled;
		this.clientRemaining = remaining;
	}

	/** A frame (position) and the item put in it. */
	public static class Slot {
		private int x;
		private int y;
		private int z;
		private String item = "";

		public Slot() {
		}

		public Slot(BlockPos pos, String item) {
			this.x = pos.getX();
			this.y = pos.getY();
			this.z = pos.getZ();
			this.item = item;
		}

		public BlockPos getPos() {
			return new BlockPos(x, y, z);
		}

		public String getItem() {
			return item == null ? "" : item;
		}
	}

	public String getId() {
		return id == null ? "" : id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public void setBounds(BlockPos first, BlockPos second) {
		minX = Math.min(first.getX(), second.getX());
		minY = Math.min(first.getY(), second.getY());
		minZ = Math.min(first.getZ(), second.getZ());
		maxX = Math.max(first.getX(), second.getX());
		maxY = Math.max(first.getY(), second.getY());
		maxZ = Math.max(first.getZ(), second.getZ());
	}

	public BlockPos getMin() {
		return new BlockPos(minX, minY, minZ);
	}

	public BlockPos getMax() {
		return new BlockPos(maxX, maxY, maxZ);
	}

	public boolean contains(BlockPos pos) {
		return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY
			&& pos.getZ() >= minZ && pos.getZ() <= maxZ;
	}

	/** True when the frame at {@code pos} belongs to this portal: within {@code margin} blocks of the area. */
	public boolean isNear(BlockPos pos, int margin) {
		return pos.getX() >= minX - margin && pos.getX() <= maxX + margin && pos.getY() >= minY - margin
			&& pos.getY() <= maxY + margin && pos.getZ() >= minZ - margin && pos.getZ() <= maxZ + margin;
	}

	public String getDestinationDimension() {
		return destinationDimension == null || destinationDimension.isEmpty() ? "minecraft:overworld" : destinationDimension;
	}

	public void setDestination(String dimension, double x, double y, double z, float yaw) {
		this.destinationDimension = dimension;
		this.destinationX = x;
		this.destinationY = y;
		this.destinationZ = z;
		this.destinationYaw = yaw;
	}

	public double getDestinationX() {
		return destinationX;
	}

	public double getDestinationY() {
		return destinationY;
	}

	public double getDestinationZ() {
		return destinationZ;
	}

	public float getDestinationYaw() {
		return destinationYaw;
	}

	public List<String> getRequiredItems() {
		if (requiredItems == null) {
			requiredItems = new ArrayList<>();
		}
		return requiredItems;
	}

	public void setRequiredItems(List<String> items) {
		requiredItems = new ArrayList<>(items);
	}

	public int getOpenSeconds() {
		return Math.max(0, openSeconds);
	}

	public void setOpenSeconds(int openSeconds) {
		this.openSeconds = openSeconds;
	}

	public List<Slot> getSlots() {
		if (slots == null) {
			slots = new ArrayList<>();
		}
		return slots;
	}

	/** Required items that are not in a frame yet (one entry per missing copy). */
	public List<String> getMissingItems() {
		List<String> missing = new ArrayList<>(getRequiredItems());
		for (Slot slot : getSlots()) {
			missing.remove(slot.getItem());
		}
		return missing;
	}

	public boolean isOpen() {
		return open;
	}

	public void setOpen(boolean open) {
		this.open = open;
	}

	public long getCloseAt() {
		return closeAt;
	}

	public void setCloseAt(long closeAt) {
		this.closeAt = closeAt;
	}
}
