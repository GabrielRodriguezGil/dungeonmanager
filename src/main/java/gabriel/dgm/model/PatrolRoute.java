package gabriel.dgm.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A patrol route of a dungeon (phase 24): points placed by hand in the GUI that the mobs of the spawns using it walk
 * through. Every field has a default so older JSON files (and partial ones) still load.
 */
public class PatrolRoute {
	public static final int MAX_ROUTES_PER_DUNGEON = 32;
	public static final int MIN_POINTS = 2;
	public static final int MAX_POINTS = 32;
	/** Longest distance between two consecutive points (the pathfinding does not reach farther). */
	public static final double MAX_SEGMENT_LENGTH = 32.0D;

	/** How the route is walked. */
	public enum Mode {
		/** A → B → C → B → A … */
		PING_PONG,
		/** A → B → C → A … */
		LOOP;

		public static Mode byOrdinal(int ordinal) {
			Mode[] values = values();
			return ordinal >= 0 && ordinal < values.length ? values[ordinal] : PING_PONG;
		}
	}

	private String id = "";
	private Mode mode = Mode.PING_PONG;
	private List<PatrolPoint> points = new ArrayList<>();

	public String getId() {
		return id == null ? "" : id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public Mode getMode() {
		return mode == null ? Mode.PING_PONG : mode;
	}

	public void setMode(Mode mode) {
		this.mode = mode == null ? Mode.PING_PONG : mode;
	}

	public boolean isLoop() {
		return getMode() == Mode.LOOP;
	}

	public List<PatrolPoint> getPoints() {
		if (points == null) {
			points = new ArrayList<>();
		}
		points.removeIf(point -> point == null);
		return points;
	}

	public void setPoints(List<PatrolPoint> points) {
		this.points = new ArrayList<>();
		if (points != null) {
			for (PatrolPoint point : points) {
				if (point != null) {
					this.points.add(point.copy());
				}
			}
		}
	}

	/** True when the route has enough points to be walked. */
	public boolean isWalkable() {
		return getPoints().size() >= MIN_POINTS;
	}
}
