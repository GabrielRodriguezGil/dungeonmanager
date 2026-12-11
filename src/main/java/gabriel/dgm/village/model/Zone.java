package gabriel.dgm.village.model;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.math.BlockPos;

/**
 * An area inside a village: church (with its altar), convent (beds of the monks and nuns), tavern (bar, kitchen,
 * tables with seats and inn beds), shop (owned by a player, who places the displays inside) or building plot (35c).
 */
public final class Zone {
	public static final String CHURCH = "CHURCH";
	public static final String CONVENT = "CONVENT";
	public static final String TAVERN = "TAVERN";
	public static final String SHOP = "SHOP";
	/** A building plot (phase 35c): a player buys it and the mod builds houses on it that pay rent. */
	public static final String PLOT = "PLOT";

	public String id = "";
	public String type = CHURCH;
	public Pos min;
	public Pos max;
	public Pos altar;
	public Pos bar;
	public Pos kitchen;
	public List<Pos> beds = new ArrayList<>();
	public List<TavernTable> tables = new ArrayList<>();
	public String owner = "";
	public String ownerName = "";

	public boolean contains(BlockPos pos) {
		return min != null && max != null
			&& pos.getX() >= min.x && pos.getX() <= max.x
			&& pos.getY() >= min.y && pos.getY() <= max.y
			&& pos.getZ() >= min.z && pos.getZ() <= max.z;
	}

	public List<TavernTable> tables() {
		return tables == null ? (tables = new ArrayList<>()) : tables;
	}

	public List<Pos> beds() {
		return beds == null ? (beds = new ArrayList<>()) : beds;
	}
}
