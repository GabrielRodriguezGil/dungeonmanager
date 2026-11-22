package gabriel.dgm.model;

/**
 * Global per-floor scaling of {@code dungeonmanager} mobs. Each floor raises the stat by a percentage over the
 * previous one (compound): {@code multiplier = (1 + percent / 100) ^ (floor - 1)}, so floor 1 is ×1.
 * Saved in {@code <world>/dungeon_manager_settings.json}; missing fields keep these defaults.
 */
public class FloorScaling {
	public static final double MIN_PERCENT = 0.0D;
	public static final double MAX_PERCENT = 50.0D;
	public static final int MIN_FLOOR = 1;
	public static final int MAX_FLOOR = 100;

	private double healthPercent = 6.0D;
	private double damagePercent = 3.0D;
	private double regenPercent = 3.0D;

	public FloorScaling() {
	}

	public FloorScaling(double healthPercent, double damagePercent, double regenPercent) {
		this.healthPercent = healthPercent;
		this.damagePercent = damagePercent;
		this.regenPercent = regenPercent;
	}

	public double getHealthPercent() {
		return sanitize(healthPercent, 6.0D);
	}

	public double getDamagePercent() {
		return sanitize(damagePercent, 3.0D);
	}

	public double getRegenPercent() {
		return sanitize(regenPercent, 3.0D);
	}

	public double healthMultiplier(int floor) {
		return multiplier(getHealthPercent(), floor);
	}

	public double damageMultiplier(int floor) {
		return multiplier(getDamagePercent(), floor);
	}

	public double regenMultiplier(int floor) {
		return multiplier(getRegenPercent(), floor);
	}

	/** Compound multiplier for that floor; ×1 on floor 1 and for "no floor" (0). */
	public static double multiplier(double percent, int floor) {
		if (floor <= 1) {
			return 1.0D;
		}
		return Math.pow(1.0D + percent / 100.0D, floor - 1);
	}

	public static boolean isValidPercent(double value) {
		return Double.isFinite(value) && value >= MIN_PERCENT && value <= MAX_PERCENT;
	}

	public static boolean isValidFloor(int floor) {
		return floor >= MIN_FLOOR && floor <= MAX_FLOOR;
	}

	/** A hand-edited file may hold anything: out of range values fall back to the default. */
	private static double sanitize(double value, double fallback) {
		return isValidPercent(value) ? value : fallback;
	}
}
