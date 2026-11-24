package gabriel.dgm.model;

/** One point of a patrol route: a position and how long the patroller waits there. */
public class PatrolPoint {
	/** Longest pause at a point: 10 minutes. */
	public static final int MAX_PAUSE_TICKS = 12_000;

	private double x;
	private double y;
	private double z;
	/** Ticks the patroller waits at this point (0 = walks on). */
	private int pauseTicks;

	public PatrolPoint() {
	}

	public PatrolPoint(double x, double y, double z, int pauseTicks) {
		this.x = x;
		this.y = y;
		this.z = z;
		setPauseTicks(pauseTicks);
	}

	public double getX() {
		return x;
	}

	public double getY() {
		return y;
	}

	public double getZ() {
		return z;
	}

	public void setPosition(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public int getPauseTicks() {
		return Math.max(0, pauseTicks);
	}

	public void setPauseTicks(int pauseTicks) {
		this.pauseTicks = Math.max(0, Math.min(MAX_PAUSE_TICKS, pauseTicks));
	}

	public PatrolPoint copy() {
		return new PatrolPoint(x, y, z, pauseTicks);
	}
}
