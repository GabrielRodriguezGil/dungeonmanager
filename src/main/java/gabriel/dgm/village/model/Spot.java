package gabriel.dgm.village.model;

/** A single designated block: a job site (with its trade), a point of interest (with its kind) or an entrance. */
public final class Spot {
	public static final String JOB = "JOB";
	public static final String POI = "POI";
	public static final String ENTRANCE = "ENTRANCE";

	public String id = "";
	public String kind = POI;
	/** Trade of a job site (bell_ringer, guard, sweeper, fisher, farmer, tavernkeeper, waiter) or kind of point. */
	public String type = "";
	public Pos pos;
}
