package gabriel.dgm.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.NpcPhrases;
import gabriel.dgm.village.npc.NpcTask;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BellBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/**
 * Village-wide events (phase 34b):
 * <ul>
 * <li>Period changes (dawn, dusk, night, rain): interrupt what NPCs are doing so the routine sends them to bed, home or
 * to work.</li>
 * <li>The bell ringer rings the bell at dawn.</li>
 * <li>Every 7 game days, in the morning: the NPC mass, led by a monk or nun (a different god each week), with the
 * lines of the Bible of Aeternism.</li>
 * <li>The priest (an op or the village's priest player) rings a bell inside the church: everybody comes and sits in
 * silence until the bell is rung again or 20 minutes pass.</li>
 * </ul>
 * Nothing here is saved except the day of the last mass.
 */
public final class VillageEvents {
	private static final int LINE_TICKS = 150;
	private static final int GATHER_TICKS = 500;
	private static final int SILENCE_TICKS = 200;
	private static final int VACUO_TICKS = 700;
	private static final int PRIEST_TICKS = 20 * 60 * 20;
	private static final int MAX_SCAN = 200_000;

	enum Kind { MASS, PRIEST }

	static final class Event {
		Kind kind;
		String church;
		long started;
		int ticks;
		int line = -1;
		int lineEnd;
		String celebrant = "";
		Map<String, BlockPos> seats = new HashMap<>();
		List<BlockPos> freeSeats = new ArrayList<>();
		int touches;
		int nextTouch;
	}

	static final class Runtime {
		VillageRoutine.Period period;
		boolean raining;
		long dawnDay = -1L;
		Event event;
	}

	private static final Map<String, Runtime> RUNTIME = new HashMap<>();

	private VillageEvents() {
	}

	private static Runtime runtime(Village v) {
		return RUNTIME.computeIfAbsent(v.name, k -> new Runtime());
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world.isClient || !(player instanceof ServerPlayerEntity sp)) {
				return ActionResult.PASS;
			}
			BlockPos pos = hit.getBlockPos();
			if (!(world.getBlockState(pos).getBlock() instanceof BellBlock)) {
				return ActionResult.PASS;
			}
			VillageManager vm = VillageManager.get();
			for (Village v : vm.villages()) {
				if (!v.dimension.equals(world.getRegistryKey().getValue().toString()) || !v.contains(pos)) {
					continue;
				}
				Optional<Zone> church = v.zoneAt(pos, Zone.CHURCH);
				if (church.isPresent() && isPriest(v, sp)) {
					togglePriestCall(v, church.get(), sp);
				}
				break;
			}
			// The bell still rings as usual.
			return ActionResult.PASS;
		});
	}

	static boolean isPriest(Village v, ServerPlayerEntity player) {
		return player.hasPermissionLevel(2) || (!v.priest.isBlank() && v.priest.equalsIgnoreCase(player.getGameProfile().getName()));
	}

	private static void togglePriestCall(Village v, Zone church, ServerPlayerEntity player) {
		Runtime rt = runtime(v);
		if (rt.event != null && rt.event.kind == Kind.PRIEST) {
			end(v, rt);
			player.sendMessage(Text.translatable("village.dungeonmanager.priest.end", v.name).formatted(Formatting.GOLD), true);
			return;
		}
		if (rt.event != null) {
			end(v, rt);
		}
		ServerWorld world = VillageManager.get().worldOf(v);
		if (world == null) {
			return;
		}
		Event e = new Event();
		e.kind = Kind.PRIEST;
		e.church = church.id;
		e.started = world.getTime();
		e.freeSeats = findSeats(world, church);
		rt.event = e;
		interruptAll(v, world);
		player.sendMessage(Text.translatable("village.dungeonmanager.priest.call", v.name).formatted(Formatting.GOLD), true);
	}

	/** Called every tick for active villages. */
	public static void tick(Village village, long tick) {
		ServerWorld world = VillageManager.get().worldOf(village);
		if (world == null) {
			return;
		}
		Runtime rt = runtime(village);
		if (rt.event != null) {
			tickEvent(village, world, rt);
		}
		if (tick % 10L == 0L) {
			VillageTavern.tick(village, world);
		}
		if (tick % 200L == 0L) {
			VillageAdventurers.tick(village, world);
			VillageAdventurers.tickLeaving(village, world);
		}
		if (tick % 20L != 0L) {
			return;
		}
		long time = world.getTimeOfDay();
		long day = Math.floorDiv(time, 24000L);
		long t = Math.floorMod(time, 24000L);
		VillageRoutine.Period period = VillageRoutine.period(time);
		boolean raining = world.isRaining();
		if (rt.period != null && (rt.period != period || rt.raining != raining)) {
			if (rt.event == null) {
				interruptRoutine(village, world, period == VillageRoutine.Period.MORNING && rt.period == VillageRoutine.Period.NIGHT);
			}
		}
		rt.period = period;
		rt.raining = raining;
		// Dawn bell.
		if (t < 1000L && rt.dawnDay != day) {
			rt.dawnDay = day;
			ringBellRinger(village, world, 2);
		}
		// Mass every 7 days, in the morning.
		if (rt.event == null && Math.floorMod(day, 7L) == 0L && village.lastMassDay != day && t >= 1000L && t < 4000L) {
			village.lastMassDay = day;
			VillageManager.get().markDirty();
			startMass(village, world, day);
		}
	}

	/** Interrupts what NPCs were doing when the period changes (and at dawn, wakes them). */
	private static void interruptRoutine(Village village, ServerWorld world, boolean dawn) {
		for (Resident r : village.residents()) {
			VillagerNpcEntity npc = VillageManager.get().entityOf(world, r);
			if (npc == null || npc.getTask() == null) {
				continue;
			}
			NpcTask.Kind k = npc.getTask().kind();
			boolean routine = k == NpcTask.Kind.WANDER || k == NpcTask.Kind.VISIT || k == NpcTask.Kind.TALK
				|| k == NpcTask.Kind.WORK || k == NpcTask.Kind.PRAY || k == NpcTask.Kind.HOME || k == NpcTask.Kind.TAVERN
				|| k == NpcTask.Kind.SIT || k == NpcTask.Kind.SHOP;
			if (routine || (dawn && k == NpcTask.Kind.SLEEP)) {
				npc.interrupt();
			}
		}
	}

	private static void interruptAll(Village village, ServerWorld world) {
		for (Resident r : village.residents()) {
			VillagerNpcEntity npc = VillageManager.get().entityOf(world, r);
			if (npc != null && npc.getTask() != null && npc.getTask().kind() != NpcTask.Kind.LEAVE
					&& npc.getTask().kind() != NpcTask.Kind.ARRIVE) {
				npc.interrupt();
			}
		}
	}

	// ------------------------------------------------------------------ bell

	private static void ringBellRinger(Village village, ServerWorld world, int times) {
		Optional<Spot> spot = village.spots().stream().filter(s -> s.kind.equals(Spot.JOB) && s.type.equals("bell_ringer")).findFirst();
		BlockPos at = null;
		if (spot.isPresent()) {
			at = findBell(world, spot.get().pos.toBlockPos(), 4);
			if (at == null) {
				at = spot.get().pos.toBlockPos();
			}
		} else {
			Optional<Zone> church = village.firstZone(Zone.CHURCH);
			if (church.isPresent()) {
				at = findBellIn(world, church.get());
			}
		}
		if (at != null) {
			ringAt(world, at, times);
		}
	}

	static void ringAt(ServerWorld world, BlockPos at, int times) {
		for (int i = 0; i < times; i++) {
			float pitch = 1.0F - i * 0.05F;
			world.playSound(null, at, SoundEvents.BLOCK_BELL_USE, SoundCategory.BLOCKS, 3.0F, pitch);
		}
	}

	private static BlockPos findBell(ServerWorld world, BlockPos center, int r) {
		for (BlockPos p : BlockPos.iterate(center.add(-r, -r, -r), center.add(r, r, r))) {
			if (world.getBlockState(p).getBlock() instanceof BellBlock) {
				return p.toImmutable();
			}
		}
		return null;
	}

	private static BlockPos findBellIn(ServerWorld world, Zone z) {
		if (volume(z) > MAX_SCAN) {
			return null;
		}
		for (BlockPos p : BlockPos.iterate(z.min.toBlockPos(), z.max.toBlockPos())) {
			if (world.isChunkLoaded(p) && world.getBlockState(p).getBlock() instanceof BellBlock) {
				return p.toImmutable();
			}
		}
		return null;
	}

	private static long volume(Zone z) {
		return (long) (z.max.x - z.min.x + 1) * (z.max.y - z.min.y + 1) * (z.max.z - z.min.z + 1);
	}

	/** Stairs (lower half) and bottom slabs with room above, nearest to the altar first. */
	static List<BlockPos> findSeats(ServerWorld world, Zone z) {
		List<BlockPos> seats = new ArrayList<>();
		if (volume(z) > MAX_SCAN) {
			return seats;
		}
		for (BlockPos p : BlockPos.iterate(z.min.toBlockPos(), z.max.toBlockPos())) {
			if (!world.isChunkLoaded(p)) {
				continue;
			}
			BlockState s = world.getBlockState(p);
			boolean seat = (s.getBlock() instanceof StairsBlock && s.get(StairsBlock.HALF) == BlockHalf.BOTTOM)
				|| (s.getBlock() instanceof SlabBlock && s.get(SlabBlock.TYPE) == SlabType.BOTTOM);
			if (seat && world.getBlockState(p.up()).getCollisionShape(world, p.up()).isEmpty()
					&& world.getBlockState(p.up(2)).getCollisionShape(world, p.up(2)).isEmpty()) {
				seats.add(p.toImmutable());
			}
		}
		BlockPos altar = z.altar != null ? z.altar.toBlockPos() : VillageRoutine.zoneCenter(z);
		seats.sort((a, b) -> Double.compare(a.getSquaredDistance(altar), b.getSquaredDistance(altar)));
		return seats;
	}

	// ------------------------------------------------------------------ mass

	private static void startMass(Village village, ServerWorld world, long day) {
		Optional<Zone> church = village.firstZone(Zone.CHURCH);
		if (church.isEmpty()) {
			return;
		}
		String deity = NpcPhrases.DEITIES.get((int) Math.floorMod(day / 7L, 5L));
		Resident celebrant = pickCelebrant(village, world, deity);
		if (celebrant == null) {
			return;
		}
		Runtime rt = runtime(village);
		Event e = new Event();
		e.kind = Kind.MASS;
		e.church = church.get().id;
		e.started = world.getTime();
		e.celebrant = celebrant.id;
		e.freeSeats = findSeats(world, church.get());
		rt.event = e;
		interruptAll(village, world);
		ringBellRinger(village, world, 3);
		broadcast(village, world, Text.translatable("village.dungeonmanager.mass.started", village.name).formatted(Formatting.GOLD));
	}

	private static Resident pickCelebrant(Village village, ServerWorld world, String deity) {
		Resident any = null;
		for (String group : List.of("monk", "nun")) {
			for (Resident r : village.residents()) {
				if (!r.group.equals(group) || VillageManager.get().entityOf(world, r) == null) {
					continue;
				}
				if (deity.equals(NpcPhrases.deityOf(r))) {
					return r;
				}
				if (any == null) {
					any = r;
				}
			}
		}
		return any;
	}

	private static void tickEvent(Village village, ServerWorld world, Runtime rt) {
		Event e = rt.event;
		e.ticks++;
		Optional<Zone> church = village.zone(e.church);
		if (church.isEmpty()) {
			end(village, rt);
			return;
		}
		if (e.kind == Kind.PRIEST) {
			if (e.ticks > PRIEST_TICKS) {
				end(village, rt);
			}
			return;
		}
		if (e.ticks < GATHER_TICKS || e.ticks < e.lineEnd) {
			if (e.line >= 0 && script(e.line) == 'V') {
				tickTouches(village, world, church.get(), e);
			}
			return;
		}
		e.line++;
		String script = NpcPhrases.massScript();
		if (e.line >= script.length()) {
			end(village, rt);
			return;
		}
		char c = script.charAt(e.line);
		VillagerNpcEntity celebrant = village.resident(e.celebrant).map(r -> VillageManager.get().entityOf(world, r)).orElse(null);
		Text name = village.resident(e.celebrant).map(VillageManager::displayName).orElse(Text.literal("?"));
		switch (c) {
			case 'S' -> e.lineEnd = e.ticks + SILENCE_TICKS;
			case 'A' -> {
				sayMass(village, world, Text.translatable("village.dungeonmanager.mass.all"), Text.translatable("village.dungeonmanager.mass." + e.line));
				e.lineEnd = e.ticks + LINE_TICKS;
			}
			case 'K' -> {
				String deity = NpcPhrases.DEITIES.get(world.random.nextInt(5));
				Text line = NpcPhrases.random("deity." + deity, world.random);
				if (line != null) {
					sayMass(village, world, name, line);
					talk(celebrant);
				}
				e.lineEnd = e.ticks + LINE_TICKS;
			}
			case 'V' -> {
				sayMass(village, world, name, Text.translatable("village.dungeonmanager.mass." + e.line));
				talk(celebrant);
				e.touches = 0;
				e.nextTouch = e.ticks + 40;
				e.lineEnd = e.ticks + VACUO_TICKS;
			}
			default -> {
				sayMass(village, world, name, Text.translatable("village.dungeonmanager.mass." + e.line));
				talk(celebrant);
				e.lineEnd = e.ticks + LINE_TICKS;
			}
		}
	}

	private static char script(int line) {
		String s = NpcPhrases.massScript();
		return line >= 0 && line < s.length() ? s.charAt(line) : ' ';
	}

	private static void talk(VillagerNpcEntity npc) {
		if (npc != null) {
			npc.playTemporary(VillagerNpcEntity.ANIM_TALK, LINE_TICKS - 20);
		}
	}

	/** The Vacuo part: the faithful walk up one by one and touch the altar. */
	private static void tickTouches(Village village, ServerWorld world, Zone church, Event e) {
		if (e.ticks < e.nextTouch || church.altar == null) {
			return;
		}
		e.nextTouch = e.ticks + 70;
		List<Resident> seated = new ArrayList<>();
		for (Resident r : village.residents()) {
			if (!r.id.equals(e.celebrant) && e.seats.containsKey(r.id)) {
				seated.add(r);
			}
		}
		if (e.touches >= seated.size()) {
			return;
		}
		Resident r = seated.get(e.touches++);
		VillagerNpcEntity npc = VillageManager.get().entityOf(world, r);
		if (npc == null) {
			return;
		}
		BlockPos altar = church.altar.toBlockPos();
		boolean say = e.touches <= 3;
		npc.setTask(new NpcTask(NpcTask.Kind.MASS, altar).tolerance(2.0D).anim(VillagerNpcEntity.ANIM_WORK).lookAt(altar).act(30)
			.reachTimeout(20 * 15).onArrive(n -> {
				if (say) {
					sayMass(village, world, VillageManager.displayName(r), Text.translatable("village.dungeonmanager.mass.faithful"));
				}
			}));
	}

	private static void sayMass(Village village, ServerWorld world, Text speaker, Text line) {
		broadcast(village, world, Text.translatable("village.dungeonmanager.mass.speaker", speaker, line).formatted(Formatting.YELLOW));
	}

	/** Sends a chat line to the players in or near the church. */
	private static void broadcast(Village village, ServerWorld world, Text text) {
		Runtime rt = runtime(village);
		Optional<Zone> church = rt.event == null ? village.firstZone(Zone.CHURCH) : village.zone(rt.event.church);
		if (church.isEmpty()) {
			return;
		}
		Zone z = church.get();
		Box box = new Box(z.min.x, z.min.y, z.min.z, z.max.x + 1, z.max.y + 1, z.max.z + 1).expand(24.0D);
		for (ServerPlayerEntity p : world.getPlayers()) {
			if (box.contains(p.getPos())) {
				p.sendMessage(text);
			}
		}
	}

	private static void end(Village village, Runtime rt) {
		rt.event = null;
		ServerWorld world = VillageManager.get().worldOf(village);
		if (world == null) {
			return;
		}
		for (Resident r : village.residents()) {
			VillagerNpcEntity npc = VillageManager.get().entityOf(world, r);
			if (npc != null && npc.getTask() != null && npc.getTask().kind() == NpcTask.Kind.MASS) {
				npc.interrupt();
			}
		}
	}

	public static boolean eventRunning(Village village) {
		Runtime rt = RUNTIME.get(village.name);
		return rt != null && rt.event != null;
	}

	/** Forgets the runtime state of a deleted village. */
	public static void forget(String village) {
		RUNTIME.remove(village);
		VillageTavern.forget(village);
	}

	// ------------------------------------------------------------------ tasks during an event

	/** The task of a resident while an event runs (sit in church, lead the mass), or null. */
	static NpcTask taskFor(Village village, Resident resident, VillagerNpcEntity npc) {
		Runtime rt = RUNTIME.get(village.name);
		if (rt == null || rt.event == null) {
			return null;
		}
		Event e = rt.event;
		Optional<Zone> church = village.zone(e.church);
		if (church.isEmpty()) {
			return null;
		}
		Zone z = church.get();
		BlockPos altar = z.altar != null ? z.altar.toBlockPos() : VillageRoutine.zoneCenter(z);
		if (resident.id.equals(e.celebrant)) {
			return new NpcTask(NpcTask.Kind.MASS, altar).tolerance(2.5D).anim(VillagerNpcEntity.ANIM_PRAY).act(-1).reachTimeout(20 * 90);
		}
		BlockPos seat = e.seats.get(resident.id);
		if (seat == null && !e.freeSeats.isEmpty()) {
			seat = e.freeSeats.remove(0);
			e.seats.put(resident.id, seat);
		}
		if (seat != null) {
			return new NpcTask(NpcTask.Kind.MASS, seat).tolerance(1.5D).snap().anim(VillagerNpcEntity.ANIM_SIT).lookAt(altar)
				.act(-1).reachTimeout(20 * 90);
		}
		// No seat left: stand somewhere in the church.
		e.seats.put(resident.id, altar);
		BlockPos stand = VillageRoutine.zoneCenter(z).add(npc.getRandom().nextInt(5) - 2, 0, npc.getRandom().nextInt(5) - 2);
		return new NpcTask(NpcTask.Kind.MASS, stand).tolerance(3.0D).lookAt(altar).act(-1).reachTimeout(20 * 90);
	}
}
