package gabriel.dgm.village;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.npc.NpcDesigns;
import gabriel.dgm.village.npc.NpcNames;
import gabriel.dgm.village.npc.NpcPhrases;
import gabriel.dgm.village.npc.NpcTask;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

/**
 * Adventurers that come and go (phase 34f). By day an adventurer appears ~40 blocks outside an entrance of the village,
 * where no player sees it, walks in, sleeps at the inn, shops for 1–3 days (weapons, armour, potions) and leaves on
 * foot through an entrance, disappearing when nobody looks. Its design is free again once it is gone. They only come
 * with players near the village, never more than the free inn beds, and leave early (complaining) when the shops have
 * nothing for them.
 */
public final class VillageAdventurers {
	private static final double OUTSIDE = 40.0D;
	private static final Map<String, Integer> FAILED_TRIPS = new HashMap<>();
	private static final Map<String, ItemStack> BOUGHT = new HashMap<>();
	private static final Map<String, Long> LAST_ARRIVAL_DAY = new HashMap<>();
	private static final Map<String, Integer> ARRIVALS_TODAY = new HashMap<>();

	private VillageAdventurers() {
	}

	/** True while an adventurer is not in the village (its entity is not brought back). */
	public static boolean isAway(Village village, Resident resident) {
		return false;
	}

	/** Prepares a freshly created entity (adventurers arriving may walk outside). */
	public static void prepare(Village village, Resident resident, VillagerNpcEntity npc) {
	}

	/** An adventurer bought something: it carries it when it leaves. */
	public static void onBought(Village village, Resident resident, VillagerNpcEntity npc, ItemStack stack) {
		if (resident.group.equals("adventurer")) {
			BOUGHT.put(village.name + "/" + resident.id, stack.copy());
			FAILED_TRIPS.remove(village.name + "/" + resident.id);
		}
	}

	/** A shopping trip found nothing: after three, the adventurer leaves today and says why. */
	static void onNothingToBuy(Village village, Resident resident, VillagerNpcEntity npc) {
		if (!resident.group.equals("adventurer")) {
			return;
		}
		int fails = FAILED_TRIPS.merge(village.name + "/" + resident.id, 1, Integer::sum);
		if (fails >= 3) {
			long day = Math.floorDiv(npc.getWorld().getTimeOfDay(), 24000L);
			resident.leaveDay = Math.min(resident.leaveDay < 0 ? day : resident.leaveDay, day);
			VillageManager.get().markDirty();
			Text phrase = NpcPhrases.random("adventurer_complaint", npc.getRandom());
			if (phrase != null) {
				for (ServerPlayerEntity p : ((ServerWorld) npc.getWorld()).getPlayers(p -> p.squaredDistanceTo(npc) < 24.0D * 24.0D)) {
					p.sendMessage(Text.translatable("village.dungeonmanager.say", VillageManager.displayName(resident).copy().formatted(Formatting.GOLD),
						phrase));
				}
			}
		}
	}

	// ------------------------------------------------------------------ arrivals (every 10 s for active villages)

	static void tick(Village village, ServerWorld world) {
		long time = world.getTimeOfDay();
		long day = Math.floorDiv(time, 24000L);
		long t = Math.floorMod(time, 24000L);
		if (t < 1000L || t > 9000L || world.isRaining()) {
			return;
		}
		List<Spot> entrances = village.spots().stream().filter(s -> s.kind.equals(Spot.ENTRANCE)).toList();
		if (entrances.isEmpty()) {
			return;
		}
		if (LAST_ARRIVAL_DAY.getOrDefault(village.name, -1L) != day) {
			LAST_ARRIVAL_DAY.put(village.name, day);
			int max = (int) Math.round(VillageEconomy.get("adventurers_per_day"));
			ARRIVALS_TODAY.put(village.name, max <= 0 ? 0 : world.random.nextInt(max + 1));
		}
		if (ARRIVALS_TODAY.getOrDefault(village.name, 0) <= 0 || world.random.nextInt(6) != 0) {
			return;
		}
		Optional<Pos> bed = VillageManager.freeBed(village, "adventurer");
		if (bed.isEmpty() || village.residents().size() >= VillageLimits.MAX_RESIDENTS) {
			return;
		}
		List<NpcDesigns.Design> free = NpcDesigns.free("adventurer", VillageManager.get().usedDesigns());
		if (free.isEmpty()) {
			return;
		}
		Spot entrance = entrances.get(world.random.nextInt(entrances.size()));
		BlockPos start = hiddenSpot(world, village, entrance.pos.toBlockPos());
		if (start == null) {
			return;
		}
		NpcDesigns.Design design = free.get(world.random.nextInt(free.size()));
		Set<String> names = new HashSet<>();
		village.residents().forEach(r -> names.add(r.name));
		Resident r = new Resident();
		r.id = village.newId("a");
		r.design = design.id;
		r.group = "adventurer";
		String[] name = NpcNames.pick(design.female(), "adventurer", names, world.random);
		r.name = name[0];
		r.nick = name[1];
		r.bed = bed.get();
		r.level = world.random.nextInt(3);
		r.leaveDay = day + 1 + world.random.nextInt(3);
		village.residents().add(r);
		VillagerNpcEntity npc = VillageManager.get().materialize(world, village, r, start);
		if (npc == null) {
			village.residents().remove(r);
			return;
		}
		ARRIVALS_TODAY.merge(village.name, -1, Integer::sum);
		npc.setAllowedOutside(true);
		BlockPos in = entrance.pos.toBlockPos();
		npc.setTask(new NpcTask(NpcTask.Kind.ARRIVE, in).tolerance(3.0D).act(20).reachTimeout(20 * 120)
			.onDone(n -> n.setAllowedOutside(false)).onCancel(n -> {
				// Could not walk in: appear at the entrance (nobody is watching the road anyway, or the path is blocked).
				n.setAllowedOutside(false);
				VillageRoutine.teleportHome(n, in);
			}));
		VillageManager.get().markDirty();
	}

	/** A loaded, open-air spot ~40 blocks out from the entrance (away from the village centre) that no player sees. */
	private static BlockPos hiddenSpot(ServerWorld world, Village village, BlockPos entrance) {
		BlockPos c = village.center();
		Vec3d dir = new Vec3d(entrance.getX() - c.getX(), 0.0D, entrance.getZ() - c.getZ());
		if (dir.lengthSquared() < 1.0D) {
			dir = new Vec3d(1.0D, 0.0D, 0.0D);
		}
		dir = dir.normalize();
		for (int i = 0; i < 6; i++) {
			double angle = (world.random.nextDouble() - 0.5D) * 0.8D;
			Vec3d d = dir.rotateY((float) angle);
			int x = (int) Math.floor(entrance.getX() + d.x * OUTSIDE);
			int z = (int) Math.floor(entrance.getZ() + d.z * OUTSIDE);
			BlockPos probe = new BlockPos(x, entrance.getY(), z);
			if (!world.isChunkLoaded(probe) || !world.shouldTickEntity(probe)) {
				continue;
			}
			int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos p = new BlockPos(x, y, z);
			if (Math.abs(y - entrance.getY()) > 12 || !world.getFluidState(p.down()).isEmpty() || village.contains(p)) {
				continue;
			}
			if (!seen(world, Vec3d.ofBottomCenter(p))) {
				return p;
			}
		}
		return null;
	}

	/** Whether a player is close to or looking towards this point. */
	static boolean seen(ServerWorld world, Vec3d at) {
		for (ServerPlayerEntity p : world.getPlayers()) {
			if (p.isSpectator()) {
				continue;
			}
			Vec3d to = at.add(0.0D, 1.0D, 0.0D).subtract(p.getEyePos());
			double dist = to.length();
			if (dist < 24.0D) {
				return true;
			}
			if (dist < 96.0D && p.getRotationVec(1.0F).dotProduct(to.normalize()) > 0.45D) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ leaving

	/** The leaving walk on its last day, or null. */
	static NpcTask leaveTask(Village village, Resident resident, VillagerNpcEntity npc) {
		if (!resident.group.equals("adventurer") || resident.leaveDay < 0) {
			return null;
		}
		long time = npc.getWorld().getTimeOfDay();
		long day = Math.floorDiv(time, 24000L);
		long t = Math.floorMod(time, 24000L);
		if (day < resident.leaveDay || t < 1000L || t > 11000L) {
			return null;
		}
		List<Spot> entrances = village.spots().stream().filter(s -> s.kind.equals(Spot.ENTRANCE)).toList();
		if (entrances.isEmpty()) {
			return null;
		}
		Spot entrance = entrances.get(npc.getRandom().nextInt(entrances.size()));
		BlockPos c = village.center();
		BlockPos e = entrance.pos.toBlockPos();
		Vec3d dir = new Vec3d(e.getX() - c.getX(), 0.0D, e.getZ() - c.getZ());
		dir = dir.lengthSquared() < 1.0D ? new Vec3d(1.0D, 0.0D, 0.0D) : dir.normalize();
		BlockPos away = e.add((int) (dir.x * OUTSIDE), 0, (int) (dir.z * OUTSIDE));
		ItemStack bought = BOUGHT.getOrDefault(village.name + "/" + resident.id, ItemStack.EMPTY);
		npc.setAllowedOutside(true);
		return new NpcTask(NpcTask.Kind.LEAVE, away).tolerance(6.0D).held(bought).act(-1).reachTimeout(20 * 180)
			.onArrive(n -> tryVanish(village, resident, n)).onCancel(n -> tryVanish(village, resident, n));
	}

	/** Called every 10 s for leaving adventurers out of the village: gone as soon as nobody sees them. */
	static void tryVanish(Village village, Resident resident, Entity npc) {
		if (npc.isRemoved() || village.contains(npc.getBlockPos()) || seen((ServerWorld) npc.getWorld(), npc.getPos())) {
			return;
		}
		npc.discard();
		village.residents().remove(resident);
		BOUGHT.remove(village.name + "/" + resident.id);
		FAILED_TRIPS.remove(village.name + "/" + resident.id);
		VillageManager.get().markDirty();
	}

	/** Leaving adventurers that already are out of the village vanish when nobody looks. */
	static void tickLeaving(Village village, ServerWorld world) {
		for (Resident r : List.copyOf(village.residents())) {
			if (!r.group.equals("adventurer")) {
				continue;
			}
			VillagerNpcEntity npc = VillageManager.get().entityOf(world, r);
			if (npc != null && npc.getTask() != null && npc.getTask().kind() == NpcTask.Kind.LEAVE) {
				tryVanish(village, r, npc);
			}
		}
	}
}
