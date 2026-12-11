package gabriel.dgm.village.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A building plot bought by a player (phase 35c): the houses the mod builds on it, their class, what was paid and
 * the rent they pay the owner every real day. Times are real (epoch milliseconds), not game time.
 */
public final class Estate {
	/** LOW, MIDDLE or HIGH. */
	public String tier = "LOW";
	public String owner = "";
	public String ownerName = "";
	/** Where the house fronts face: NORTH, EAST, SOUTH or WEST. */
	public String facing = "NORTH";
	public int houses;
	public long cost;
	public long rentPerDay;
	public long buildStart;
	public long buildEnd;
	/** Blocks of the build already placed. */
	public int placed;
	public boolean built;
	public long lastRent;
	public long rentPaid;
	public List<String> houseIds = new ArrayList<>();

	public List<String> houseIds() {
		return houseIds == null ? (houseIds = new ArrayList<>()) : houseIds;
	}
}
