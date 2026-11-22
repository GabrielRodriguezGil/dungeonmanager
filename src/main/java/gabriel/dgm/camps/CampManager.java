package gabriel.dgm.camps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.SpawnDefinition;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Camps: groups of spawns that come out together and reset together. Cycle: active (wave out) → cleared (every
 * mob dead) → real-time cooldown → reset, only while the area is loaded and no player is inside it.
 * The camp's spawns never respawn on their own; {@code DungeonManager} skips their individual timer.
 * <p>
 * Closed camps (phase 16): no mob of an active camp leaves its area. Dungeon mobs never path out of it (see
 * {@link DungeonMobEntity#isCampNodeAllowed}); a mob pushed out walks back, and is teleported to its spawn point when
 * it is still out after {@link #MAX_OUTSIDE_TICKS} or farther than {@link #MAX_OUTSIDE_DISTANCE} blocks. Mobs of
 * other namespaces keep their AI and only get the teleport. When no player is inside the area for
 * {@link #COMBAT_RESET_TICKS}, the fight resets: the mobs go back to their spawn point fully healed.
 */
public final class CampManager {
	public static final int MAX_CAMPS_PER_DUNGEON = 32;
	/** Players this close to the area (in blocks) while the wave is out take part in the clear (chest loot). */
	public static final int PARTICIPANT_MARGIN = 8;
	/** The containment of the camps runs every this many ticks. */
	private static final int CONTAINMENT_INTERVAL = 5;
	/** A mob outside its camp area for this long (3 s) is teleported back. */
	public static final int MAX_OUTSIDE_TICKS = 60;
	/** A mob farther than this (in blocks) from its camp area is teleported back at once. */
	public static final double MAX_OUTSIDE_DISTANCE = 4.0D;
	/** With no player inside the area for this long (10 s), the fight resets. */
	public static final int COMBAT_RESET_TICKS = 200;
	/** While the area stays empty, the reset is checked again this often (so shooting from outside is useless). */
	private static final int COMBAT_RESET_RECHECK_TICKS = 20;
	/** A mob farther than this (in blocks) from its spawn point is teleported home by a combat reset. */
	private static final double HOME_RADIUS = 2.0D;

	/** Ticks each camp mob has spent outside its area (weak keys: dead or unloaded mobs drop out by themselves). */
	private final Map<Entity, Integer> ticksOutside = new WeakHashMap<>();
	/** Ticks each active camp has been without players inside. */
	private final Map<CampDefinition, Integer> emptyTicks = new WeakHashMap<>();

	/** Creates the wave of one spawn (shared with standalone spawns). */
	public interface WaveSpawner {
		/** True when the spawn can produce mobs right now (valid entity, inside the dungeon). */
		boolean canSpawn(DungeonDefinition dungeon, SpawnDefinition spawn);

		void spawnWave(ServerWorld world, DungeonDefinition dungeon, SpawnDefinition spawn);
	}

	/** Advances every camp of the dungeon. Returns true when something that is saved changed. */
	public boolean tick(ServerWorld world, DungeonDefinition dungeon, long now, long tick, WaveSpawner spawner) {
		boolean changed = false;
		for (CampDefinition camp : dungeon.getCamps()) {
			changed |= tickCamp(world, dungeon, camp, now, spawner);
			if (camp.isBossZone() && camp.isActive()) {
				tickBossBars(world, dungeon, camp, tick);
			}
			if (camp.isActive() && tick % 20L == 0L) {
				changed |= recordParticipants(world, camp);
			}
			if (tick % CONTAINMENT_INTERVAL == 0L) {
				tickContainment(world, dungeon, camp);
			}
		}
		if (tick % 20L == 0L) {
			releaseStandaloneMobs(world, dungeon);
		}
		return changed;
	}

	// ------------------------------------------------------------------ boss zones

	/** Boss bar of one mob of a boss zone and the server tick it was last updated. */
	private static final class BossBarEntry {
		final ServerBossBar bar;
		long lastTick;

		BossBarEntry(ServerBossBar bar) {
			this.bar = bar;
		}
	}

	/** Boss bars by mob UUID (only mobs of active boss zones). */
	private final Map<UUID, BossBarEntry> bossBars = new HashMap<>();

	/**
	 * Every mob followed by the spawns of a boss zone gets a red boss bar (name, no number), shown to the players
	 * inside the zone. Bars not updated in a tick are dropped by {@link #finishTick}.
	 */
	private void tickBossBars(ServerWorld world, DungeonDefinition dungeon, CampDefinition camp, long tick) {
		List<ServerPlayerEntity> inside = new ArrayList<>();
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (!player.isSpectator() && camp.contains(player.getBlockPos())) {
				inside.add(player);
			}
		}
		for (SpawnDefinition spawn : dungeon.getCampSpawns(camp.getId())) {
			for (UUID uuid : spawn.getTrackedEntities().keySet()) {
				if (!(world.getEntity(uuid) instanceof LivingEntity mob) || !mob.isAlive()) {
					continue;
				}
				BossBarEntry entry = bossBars.computeIfAbsent(uuid, key -> new BossBarEntry(new ServerBossBar(
					mob.getDisplayName(), BossBar.Color.RED, BossBar.Style.PROGRESS)));
				entry.lastTick = tick;
				Text name = mob.getDisplayName();
				if (!name.equals(entry.bar.getName())) {
					entry.bar.setName(name);
				}
				float percent = MathHelper.clamp(mob.getHealth() / Math.max(1.0F, mob.getMaxHealth()), 0.0F, 1.0F);
				if (percent != entry.bar.getPercent()) {
					entry.bar.setPercent(percent);
				}
				for (ServerPlayerEntity player : new ArrayList<>(entry.bar.getPlayers())) {
					if (!inside.contains(player)) {
						entry.bar.removePlayer(player);
					}
				}
				for (ServerPlayerEntity player : inside) {
					entry.bar.addPlayer(player);
				}
			}
		}
	}

	/** End of a server tick: removes the bars of mobs that are gone (dead, unloaded, zone paused or changed). */
	public void finishTick(long tick) {
		Iterator<BossBarEntry> iterator = bossBars.values().iterator();
		while (iterator.hasNext()) {
			BossBarEntry entry = iterator.next();
			if (entry.lastTick != tick) {
				entry.bar.clearPlayers();
				iterator.remove();
			}
		}
	}

	/** Server stopping: hides every boss bar. */
	public void clearBossBars() {
		for (BossBarEntry entry : bossBars.values()) {
			entry.bar.clearPlayers();
		}
		bossBars.clear();
	}

	// ------------------------------------------------------------------ closed camps

	/** Keeps the mobs of an active camp inside its area and resets the fight when nobody is inside. */
	private void tickContainment(ServerWorld world, DungeonDefinition dungeon, CampDefinition camp) {
		if (!camp.isActive()) {
			emptyTicks.remove(camp);
			return;
		}
		int empty = 0;
		if (hasLivingPlayerInside(world, camp)) {
			emptyTicks.remove(camp);
		} else {
			empty = emptyTicks.merge(camp, CONTAINMENT_INTERVAL, Integer::sum);
		}
		boolean firstReset = empty == COMBAT_RESET_TICKS;
		boolean recheck = empty > COMBAT_RESET_TICKS && (empty - COMBAT_RESET_TICKS) % COMBAT_RESET_RECHECK_TICKS == 0;
		BlockBox area = camp.toBox();
		for (SpawnDefinition spawn : dungeon.getCampSpawns(camp.getId())) {
			Vec3d home = new Vec3d(spawn.getX(), spawn.getY(), spawn.getZ());
			for (UUID uuid : spawn.getTrackedEntities().keySet()) {
				if (!(world.getEntity(uuid) instanceof LivingEntity mob) || !mob.isAlive()) {
					continue;
				}
				DungeonMobEntity dungeonMob = mob instanceof DungeonMobEntity dm ? dm : null;
				if (dungeonMob != null) {
					dungeonMob.setCampLeash(area, home);
				}
				containMob(world, area, mob, dungeonMob, home);
				if (firstReset || recheck) {
					resetFight(world, mob, dungeonMob, home, firstReset);
				}
			}
		}
	}

	/** Walks back (dungeon mobs) or teleports a mob that is outside its camp area. */
	private void containMob(ServerWorld world, BlockBox area, LivingEntity mob, DungeonMobEntity dungeonMob, Vec3d home) {
		if (area.contains(mob.getBlockPos())) {
			ticksOutside.remove(mob);
			if (dungeonMob != null) {
				dungeonMob.setReturningToCamp(false);
			}
			return;
		}
		int outside = ticksOutside.merge(mob, CONTAINMENT_INTERVAL, Integer::sum);
		if (outside >= MAX_OUTSIDE_TICKS || distanceToArea(area, mob.getPos()) > MAX_OUTSIDE_DISTANCE) {
			teleportHome(world, mob, home);
			ticksOutside.remove(mob);
			if (dungeonMob != null) {
				dungeonMob.setReturningToCamp(false);
			}
		} else if (dungeonMob != null) {
			// Only our own mobs get their AI steered; vanilla and other mods' mobs just wait for the teleport.
			dungeonMob.setReturningToCamp(true);
		}
	}

	/**
	 * Combat reset of one mob: back to its spawn point, full health, no harmful effects nor fire, no target. The
	 * first reset (after {@link #COMBAT_RESET_TICKS} with nobody inside) affects every mob; the later checks only
	 * the mobs that got hurt again, so a player shooting from outside never wears the camp down.
	 */
	private void resetFight(ServerWorld world, LivingEntity mob, DungeonMobEntity dungeonMob, Vec3d home, boolean all) {
		boolean hurt = mob.getHealth() < mob.getMaxHealth() || mob.isOnFire() || hasHarmfulEffect(mob);
		if (!all && !hurt) {
			return;
		}
		if (mob.squaredDistanceTo(home) > HOME_RADIUS * HOME_RADIUS) {
			teleportHome(world, mob, home);
		}
		for (StatusEffectInstance effect : new ArrayList<>(mob.getStatusEffects())) {
			StatusEffect type = effect.getEffectType();
			if (type.getCategory() == StatusEffectCategory.HARMFUL) {
				mob.removeStatusEffect(type);
			}
		}
		mob.extinguish();
		mob.setHealth(mob.getMaxHealth());
		mob.setAttacker(null);
		if (mob instanceof MobEntity mobEntity) {
			mobEntity.setTarget(null);
		}
		if (mob instanceof Angerable angerable) {
			angerable.stopAnger();
		}
		if (dungeonMob != null) {
			dungeonMob.setReturningToCamp(false);
			dungeonMob.onCampCombatReset();
		}
		if (hurt) {
			world.spawnParticles(ParticleTypes.HEART, mob.getX(), mob.getBodyY(1.0D) + 0.3D, mob.getZ(), 5,
				0.4D, 0.3D, 0.4D, 0.0D);
			world.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
				SoundCategory.HOSTILE, 1.0F, 1.2F);
		}
	}

	private static boolean hasHarmfulEffect(LivingEntity mob) {
		for (StatusEffectInstance effect : mob.getStatusEffects()) {
			if (effect.getEffectType().getCategory() == StatusEffectCategory.HARMFUL) {
				return true;
			}
		}
		return false;
	}

	private static void teleportHome(ServerWorld world, LivingEntity mob, Vec3d home) {
		world.spawnParticles(ParticleTypes.PORTAL, mob.getX(), mob.getBodyY(0.5D), mob.getZ(), 32,
			0.4D, 0.6D, 0.4D, 0.4D);
		world.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ENTITY_ENDERMAN_TELEPORT,
			SoundCategory.HOSTILE, 1.0F, 1.0F);
		if (mob instanceof MobEntity mobEntity) {
			mobEntity.getNavigation().stop();
		}
		mob.stopRiding();
		mob.setVelocity(Vec3d.ZERO);
		mob.fallDistance = 0.0F;
		mob.requestTeleport(home.x, home.y, home.z);
		world.spawnParticles(ParticleTypes.PORTAL, home.x, home.y + mob.getHeight() / 2.0D, home.z, 32,
			0.4D, 0.6D, 0.4D, 0.4D);
		world.playSound(null, home.x, home.y, home.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE,
			1.0F, 1.0F);
	}

	/** Distance (in blocks) from a point to the area; 0 inside. */
	private static double distanceToArea(BlockBox area, Vec3d pos) {
		double dx = Math.max(Math.max(area.getMinX() - pos.x, 0.0D), pos.x - (area.getMaxX() + 1));
		double dy = Math.max(Math.max(area.getMinY() - pos.y, 0.0D), pos.y - (area.getMaxY() + 1));
		double dz = Math.max(Math.max(area.getMinZ() - pos.z, 0.0D), pos.z - (area.getMaxZ() + 1));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Mobs of spawns that are not in an active camp (removed from it, camp deleted...) lose their leash. */
	private static void releaseStandaloneMobs(ServerWorld world, DungeonDefinition dungeon) {
		for (SpawnDefinition spawn : dungeon.getSpawns()) {
			boolean leashed = spawn.hasCamp()
				&& dungeon.getCamp(spawn.getCamp()).map(CampDefinition::isActive).orElse(false);
			if (leashed) {
				continue;
			}
			for (UUID uuid : spawn.getTrackedEntities().keySet()) {
				if (world.getEntity(uuid) instanceof DungeonMobEntity mob && mob.getCampArea() != null) {
					mob.clearCampLeash();
				}
			}
		}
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
			spawner.spawnWave(world, dungeon, spawn);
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

	/** Like {@link #hasPlayerInside}, but dead players do not count (used by the combat reset). */
	public static boolean hasLivingPlayerInside(ServerWorld world, CampDefinition camp) {
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (!player.isSpectator() && player.isAlive() && camp.contains(player.getBlockPos())) {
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
		emptyTicks.remove(camp);
		camp.setActive(false);
		camp.setResetAt(0L);
		// The chests lock until the next wave is cleared.
		camp.startNewCycle();
		return removed;
	}
}
