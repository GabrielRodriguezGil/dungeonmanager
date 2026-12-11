package gabriel.dgm.patrols;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ai.CombatReset;
import gabriel.dgm.mobs.ai.PatrolPath;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.PatrolRoute;
import gabriel.dgm.model.SpawnDefinition;
import net.minecraft.server.world.ServerWorld;

/**
 * Patrol routes (phase 24). Every few ticks it hands the route of each standalone spawn to its living mobs (only the
 * mod's own mobs: other mobs never get their AI steered) and watches them:
 * <ul>
 *   <li><b>Leash:</b> a patroller farther than {@link #LEASH_DISTANCE} blocks from its route drops its target and walks
 *       back ({@code ReturnToPatrolGoal}) until it is within {@link #RETURNED_DISTANCE}. No teleport.</li>
 *   <li><b>Fight reset:</b> a hurt patroller with no target that loses no health for {@link #COMBAT_RESET_TICKS}
 *       heals fully and drops its fight state, like a closed camp.</li>
 * </ul>
 * Nothing of this is saved: the route is set again after a reload, and the patrol resumes from the closest point.
 */
public final class PatrolManager {
	private static final int INTERVAL = 5;
	public static final double LEASH_DISTANCE = 32.0D;
	public static final double RETURNED_DISTANCE = 6.0D;
	/** 10 s without a target nor damage. */
	public static final int COMBAT_RESET_TICKS = 200;

	/** Calm time and last known health of each patroller (weak keys: dead or unloaded mobs drop out). */
	private final Map<DungeonMobEntity, Calm> calm = new WeakHashMap<>();

	private static final class Calm {
		float health;
		int ticks;

		Calm(float health) {
			this.health = health;
		}
	}

	public void tick(ServerWorld world, DungeonDefinition dungeon, long tick) {
		if (tick % INTERVAL != 0L) {
			return;
		}
		for (SpawnDefinition spawn : dungeon.getSpawns()) {
			PatrolPath path = pathOf(dungeon, spawn).orElse(null);
			for (UUID uuid : spawn.getTrackedEntities().keySet()) {
				if (!(world.getEntity(uuid) instanceof DungeonMobEntity mob) || !mob.isAlive()) {
					continue;
				}
				if (path == null) {
					if (mob.getPatrolPath() != null) {
						mob.clearPatrol();
						calm.remove(mob);
					}
					continue;
				}
				mob.setPatrolPath(path);
				tickLeash(mob);
				tickCombatReset(world, mob);
			}
		}
	}

	/** The route of a standalone spawn, when it can be walked. */
	private static Optional<PatrolPath> pathOf(DungeonDefinition dungeon, SpawnDefinition spawn) {
		if (!spawn.hasRoute() || spawn.hasCamp()) {
			return Optional.empty();
		}
		return dungeon.getRoute(spawn.getRoute()).filter(PatrolRoute::isWalkable).map(PatrolPath::of);
	}

	private static void tickLeash(DungeonMobEntity mob) {
		double distance = mob.getPatrolPath().distanceTo(mob.getPos());
		if (mob.isReturningToPatrol()) {
			if (distance <= RETURNED_DISTANCE) {
				mob.setReturningToPatrol(false);
			}
		} else if (distance > LEASH_DISTANCE) {
			mob.setReturningToPatrol(true);
			mob.setTarget(null);
			mob.setAttacker(null);
		}
	}

	private void tickCombatReset(ServerWorld world, DungeonMobEntity mob) {
		Calm state = calm.computeIfAbsent(mob, key -> new Calm(key.getHealth()));
		float health = mob.getHealth();
		if (mob.getTarget() != null || health < state.health) {
			state.ticks = 0;
		} else {
			state.ticks += INTERVAL;
		}
		state.health = health;
		if (state.ticks >= COMBAT_RESET_TICKS && CombatReset.isHurt(mob)) {
			CombatReset.restore(world, mob, mob, true);
			state.ticks = 0;
			state.health = mob.getHealth();
		}
	}
}
