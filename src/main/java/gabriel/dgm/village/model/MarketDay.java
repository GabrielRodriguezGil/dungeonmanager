package gabriel.dgm.village.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** What a village has bought today (phase 34e). Saved so a restart does not refill the day's demand. */
public final class MarketDay {
	public long day = -1L;
	public long spent;
	public int exported;
	public Map<String, Integer> demandUsed = new LinkedHashMap<>();
	public Map<String, Integer> itemCounts = new LinkedHashMap<>();
	public Map<String, Long> spentBy = new LinkedHashMap<>();
	public Map<String, Integer> trips = new LinkedHashMap<>();
	/** Shopping trips each resident will make today (rolled at the start of the day). */
	public Map<String, Integer> plannedTrips = new LinkedHashMap<>();
}
