package gabriel.dgm.camps;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.SpawnDefinition;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Camps: groups of spawns that come out together and reset together. Cycle: active (wave out) → cleared (every
 * mob dead) → real-time cooldown → reset, only while the area is loaded and no player is inside it.
 * The camp's spawns never respawn on their own; {@code DungeonManager} skips their individual timer.
 */
public final class CampManager {
	public static final int MAX_CAMPS_PER_DUNGEON = 32;
	/** Players this close to the area (in blocks) while the wave is out take part in the clear (chest loot). */
	public static final int PARTICIPANT_MARGIN = 8;

	/** Creates the wave of one spawn (shared with standalone spawns). */
	public interface WaveSpawner {
		/** True when the spawn can produce mobs right now (valid entity, inside the dungeon). */
		boolean canSpawn(DungeonDefinition dungeon, SpawnDefinition spawn);

		void spawnWave(ServerWorld world, SpawnDefinition spawn);
	}

	/** Advances every camp of the dungeon. Returns true when something that is saved changed. */
	public boolean tick(ServerWorld world, DungeonDefinition dungeon, long now, long tick, WaveSpawner spawner) {
		boolean changed = false;
		for (CampDefinition camp : dungeon.getCamps()) {
			changed |= tickCamp(world, dungeon, camp, now, spawner);
			if (camp.isActive() && tick % 20L == 0L) {
				changed |= recordParticipants(world, camp);
			}
		}
		return changed;
	}

	/** Players in (or next to) the area while the wave is out may loot the camp chests once it is cleared. */
	private static boolean recordParticipants(ServerWorld world, CampDefinition camp) {
		boolean changed = false;
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (!player.isSpectator() && camp.containsWithMargin(player.getBlockPos(), PARTICIPANT_MARGIN)) {
				changed |= camp.addParticipant(player.getUuid());
			}
		}
		return changed;
	}

	private boolean tickCamp(ServerWorld world, DungeonDefinition dungeon, CampDefinition camp, long now, WaveSpawner spawner) {
		List<SpawnDefinition> members = dungeon.getCampSpawns(camp.getId());
		if (countAlive(members) > 0) {
			if (!camp.isActive()) {
				// Mobs of a member that are still around (assigned while alive, or reloaded after a reset): they are
				// the current wave, so the camp is cleared when they die.
				camp.setActive(true);
				return true;
			}
			return false;
		}
		if (camp.isActive()) {
			// Last mob of the camp dead: the cooldown starts now (real time).
			camp.setActive(false);
			camp.setResetAt(now + camp.getCooldownMillis());
			// The chests unlock for this cycle.
			camp.setClearedCycle(camp.getCycle());
			return true;
		}
		if (!camp.isEnabled() || camp.getResetAt() > now) {
			return false;
		}
		List<SpawnDefinition> ready = new ArrayList<>();
		for (SpawnDefinition spawn : members) {
			if (!spawn.isEnabled() || !spawner.canSpawn(dungeon, spawn)
					|| !camp.contains(spawn.getX(), spawn.getY(), spawn.getZ())) {
				continue;
			}
			if (!world.shouldTickEntity(BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ()))) {
				// Part of the camp is not loaded: never spawn half a camp.
				return false;
			}
			ready.add(spawn);
		}
		if (ready.isEmpty() || hasPlayerInside(world, camp)) {
			return false;
		}
		camp.startNewCycle();
		for (SpawnDefinition spawn : ready) {
			spawner.spawnWave(world, spawn);
		}
		camp.setActive(true);
		return true;
	}

	public static int countAlive(List<SpawnDefinition> members) {
		int alive = 0;
		for (SpawnDefinition spawn : members) {
			alive += spawn.getTrackedEntities().size();
		}
		return alive;
	}

	public static boolean hasPlayerInside(ServerWorld world, CampDefinition camp) {
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (!player.isSpectator() && camp.contains(player.getBlockPos())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * "Reset" button: removes the living mobs of the camp (no loot) and leaves it ready, so it comes out again as
	 * soon as nobody is inside. Mobs in unloaded chunks cannot be removed; they rejoin the camp when loaded.
	 * Returns how many mobs were removed.
	 */
	public int reset(ServerWorld world, DungeonDefinition dungeon, CampDefinition camp) {
		int removed = 0;
		for (SpawnDefinition spawn : dungeon.getCampSpawns(camp.getId())) {
			for (Map.Entry<UUID, Long> entry : spawn.getTrackedEntities().entrySet()) {
				Entity entity = world.getEntity(entry.getKey());
				if (entity != null) {
					// Without the tag, unloading it does not track it again.
					entity.getCommandTags().remove(spawn.getTrackingTag());
					entity.discard();
					removed++;
				}
				spawn.forgetTrackedEntity(entry.getKey());
			}
		}
		camp.setActive(false);
		camp.setResetAt(0L);
		// The chests lock until the next wave is cleared.
		camp.startNewCycle();
		return removed;
	}
}
