package gabriel.dgm.mobs.ai;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.model.PatrolPoint;
import gabriel.dgm.model.PatrolRoute;
import net.minecraft.util.math.Vec3d;

/**
 * Immutable copy of a patrol route handed to a mob by the patrol manager (not saved: it is set again every few ticks,
 * like the camp leash). Records compare by value, so an unchanged route is not handed over again.
 */
public record PatrolPath(List<Vec3d> points, List<Integer> pauses, boolean loop) {
	public PatrolPath {
		points = List.copyOf(points);
		pauses = List.copyOf(pauses);
	}

	public static PatrolPath of(PatrolRoute route) {
		List<Vec3d> points = new ArrayList<>();
		List<Integer> pauses = new ArrayList<>();
		for (PatrolPoint point : route.getPoints()) {
			points.add(new Vec3d(point.getX(), point.getY(), point.getZ()));
			pauses.add(point.getPauseTicks());
		}
		return new PatrolPath(points, pauses, route.isLoop());
	}

	public int size() {
		return points.size();
	}

	public Vec3d point(int index) {
		return points.get(Math.floorMod(index, points.size()));
	}

	public int pause(int index) {
		return pauses.get(Math.floorMod(index, pauses.size()));
	}

	/** Index of the point closest to that position. */
	public int nearestIndex(Vec3d pos) {
		int best = 0;
		double bestDistance = Double.MAX_VALUE;
		for (int i = 0; i < points.size(); i++) {
			double distance = points.get(i).squaredDistanceTo(pos);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = i;
			}
		}
		return best;
	}

	/** Distance from the position to the route (its segments, plus the closing one of a loop). */
	public double distanceTo(Vec3d pos) {
		if (points.size() == 1) {
			return points.get(0).distanceTo(pos);
		}
		double best = Double.MAX_VALUE;
		int segments = loop ? points.size() : points.size() - 1;
		for (int i = 0; i < segments; i++) {
			best = Math.min(best, distanceToSegment(pos, points.get(i), points.get((i + 1) % points.size())));
		}
		return best;
	}

	private static double distanceToSegment(Vec3d pos, Vec3d start, Vec3d end) {
		Vec3d segment = end.subtract(start);
		double lengthSquared = segment.lengthSquared();
		if (lengthSquared < 1.0E-6D) {
			return pos.distanceTo(start);
		}
		double t = Math.max(0.0D, Math.min(1.0D, pos.subtract(start).dotProduct(segment) / lengthSquared));
		return pos.distanceTo(start.add(segment.multiply(t)));
	}
}
