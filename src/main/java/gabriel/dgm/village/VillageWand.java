package gabriel.dgm.village;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.TavernTable;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * The village wand (ops only). Right-click on a block designates what the current mode says; clicking a door or a bed
 * switches to the mode that fits (house / bed). Sneak + right-click in the air opens the mode selector (client side);
 * sneak + left-click undoes the last change. It works through {@link UseBlockCallback}, before the block reacts, so
 * clicking a bed or a door never sleeps or opens it. Everything is checked here, on the server; the answer goes to the
 * action bar.
 */
public final class VillageWand {
	public enum Mode { CORNERS, HOUSE_LOW, HOUSE_MIDDLE, HOUSE_HIGH, BED, ALTAR, BAR, KITCHEN, TABLE, SEAT, JOB, POI, ENTRANCE, ERASE }

	public static final List<String> JOB_TYPES = List.of("bell_ringer", "guard", "sweeper", "fisher", "farmer", "tavernkeeper", "waiter");
	public static final List<String> POI_TYPES = List.of("fountain", "square", "market", "bench", "well", "garden", "dock");

	/** What each op is doing with the wand (not saved). */
	public static final class State {
		public Mode mode = Mode.CORNERS;
		public Pos cornerA;
		public Pos cornerB;
		public String dimension = "";
		public String jobType = JOB_TYPES.get(0);
		public String poiType = POI_TYPES.get(0);
		public String village = "";
		public String house = "";
		public String tableZone = "";
		public int table = -1;
		/** The house mode last used: a door clicked in another mode becomes a house of this class. */
		public Mode houseMode = Mode.HOUSE_LOW;
	}

	/** A village's designations before a change, for undo. */
	private record Snapshot(String village, String json) {
	}

	private static final int UNDO_DEPTH = 20;
	private static final Map<UUID, Deque<Snapshot>> UNDO = new HashMap<>();
	private static final Map<UUID, Long> LAST_UNDO = new HashMap<>();

	private static final Map<UUID, State> STATES = new HashMap<>();
	private static final Map<UUID, Integer> SENT_REVISION = new HashMap<>();

	private VillageWand() {
	}

	public static State state(PlayerEntity player) {
		return STATES.computeIfAbsent(player.getUuid(), id -> new State());
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			ItemStack stack = player.getStackInHand(hand);
			if (!stack.isOf(ModVillage.VILLAGE_WAND)) {
				return ActionResult.PASS;
			}
			if (!world.isClient && player instanceof ServerPlayerEntity sp && !player.isSneaking()) {
				designate(sp, world, hit.getBlockPos());
			}
			// Sneaking: the client opens the mode selector (VillageClient's own callback, so pass there).
			return world.isClient && player.isSneaking() ? ActionResult.PASS : ActionResult.SUCCESS;
		});
		UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getStackInHand(hand);
			if (!stack.isOf(ModVillage.VILLAGE_WAND) || world.isClient) {
				// On the client the selector screen is opened by VillageClient's own callback.
				return TypedActionResult.pass(stack);
			}
			return TypedActionResult.success(stack);
		});
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
			if (!player.getStackInHand(hand).isOf(ModVillage.VILLAGE_WAND)) {
				return ActionResult.PASS;
			}
			if (!world.isClient && player instanceof ServerPlayerEntity sp && player.isSneaking()) {
				undo(sp, world);
			}
			// Never breaks blocks (ops in creative); on the client SUCCESS still sends the click to the server.
			return ActionResult.SUCCESS;
		});
	}

	private static boolean isOp(ServerPlayerEntity player) {
		if (!player.hasPermissionLevel(2)) {
			player.sendMessage(Text.translatable("village.dungeonmanager.wand.ops_only").formatted(Formatting.RED), true);
			return false;
		}
		return true;
	}

	public static Text modeText(State s) {
		Text mode = Text.translatable("village.dungeonmanager.wand.mode." + s.mode.name().toLowerCase());
		if (s.mode == Mode.JOB) {
			mode = Text.translatable("village.dungeonmanager.wand.with", mode, Text.translatable("village.dungeonmanager.job." + s.jobType));
		} else if (s.mode == Mode.POI) {
			mode = Text.translatable("village.dungeonmanager.wand.with", mode, Text.translatable("village.dungeonmanager.poi." + s.poiType));
		}
		return Text.translatable("village.dungeonmanager.wand.mode", mode).formatted(Formatting.GOLD);
	}

	private static void say(ServerPlayerEntity player, boolean ok, String key, Object... args) {
		player.sendMessage(Text.translatable("village.dungeonmanager.wand." + key, args)
			.formatted(ok ? Formatting.GREEN : Formatting.RED), true);
	}

	private static void designate(ServerPlayerEntity player, World world, BlockPos pos) {
		if (!isOp(player)) {
			return;
		}
		State s = state(player);
		VillageManager vm = VillageManager.get();
		if (s.mode == Mode.CORNERS) {
			String dim = world.getRegistryKey().getValue().toString();
			if (s.cornerA == null || s.cornerB != null || !dim.equals(s.dimension)) {
				s.cornerA = Pos.of(pos);
				s.cornerB = null;
				s.dimension = dim;
				say(player, true, "corner", 1, pos.toShortString());
			} else {
				s.cornerB = Pos.of(pos);
				say(player, true, "corner", 2, pos.toShortString());
			}
			VillageNetworking.sendState(player, true, null);
			return;
		}
		Optional<Village> found = vm.villageAt(world, pos);
		if (found.isEmpty()) {
			say(player, false, "outside");
			return;
		}
		Village v = found.get();
		BlockState state = world.getBlockState(pos);
		autoMode(s, state);
		String before = VillageStorage.GSON.toJson(v);
		boolean changed = switch (s.mode) {
			case HOUSE_LOW -> house(player, s, v, state, pos, "LOW");
			case HOUSE_MIDDLE -> house(player, s, v, state, pos, "MIDDLE");
			case HOUSE_HIGH -> house(player, s, v, state, pos, "HIGH");
			case BED -> bed(player, s, v, state, pos);
			case ALTAR -> zonePoint(player, v, pos, Zone.CHURCH, "altar");
			case BAR -> zonePoint(player, v, pos, Zone.TAVERN, "bar");
			case KITCHEN -> zonePoint(player, v, pos, Zone.TAVERN, "kitchen");
			case TABLE -> table(player, s, v, pos);
			case SEAT -> seat(player, s, v, pos);
			case JOB -> spot(player, v, pos, Spot.JOB, s.jobType);
			case POI -> spot(player, v, pos, Spot.POI, s.poiType);
			case ENTRANCE -> spot(player, v, pos, Spot.ENTRANCE, "entrance");
			case ERASE -> erase(player, v, pos);
			default -> false;
		};
		if (changed) {
			Deque<Snapshot> undo = UNDO.computeIfAbsent(player.getUuid(), id -> new ArrayDeque<>());
			undo.push(new Snapshot(v.name, before));
			while (undo.size() > UNDO_DEPTH) {
				undo.removeLast();
			}
			vm.markDirty();
			VillageNetworking.sendState(player, true, null);
		}
	}

	/** Clicking a door or a bed picks the mode that fits, unless erasing. */
	private static void autoMode(State s, BlockState state) {
		if (s.mode == Mode.ERASE) {
			return;
		}
		boolean houseMode = s.mode == Mode.HOUSE_LOW || s.mode == Mode.HOUSE_MIDDLE || s.mode == Mode.HOUSE_HIGH;
		if (houseMode) {
			s.houseMode = s.mode;
		}
		if (state.getBlock() instanceof DoorBlock && !houseMode) {
			s.mode = s.houseMode;
		} else if (state.getBlock() instanceof BedBlock) {
			s.mode = Mode.BED;
		}
	}

	/** Puts back the designations (houses, zones, spots) of the village as they were before the last change. */
	private static void undo(ServerPlayerEntity player, World world) {
		if (!isOp(player)) {
			return;
		}
		long now = world.getTime();
		Long last = LAST_UNDO.get(player.getUuid());
		if (last != null && now - last < 8L) {
			return; // holding the button in creative fires again every few ticks
		}
		LAST_UNDO.put(player.getUuid(), now);
		Deque<Snapshot> undo = UNDO.get(player.getUuid());
		VillageManager vm = VillageManager.get();
		while (undo != null && !undo.isEmpty()) {
			Snapshot snap = undo.pop();
			Optional<Village> found = vm.village(snap.village());
			if (found.isEmpty()) {
				continue;
			}
			Village old;
			try {
				old = VillageStorage.GSON.fromJson(snap.json(), Village.class);
			} catch (RuntimeException e) {
				continue;
			}
			if (old == null) {
				continue;
			}
			Village v = found.get();
			v.houses().clear();
			v.houses().addAll(old.houses());
			v.zones().clear();
			v.zones().addAll(old.zones());
			v.spots().clear();
			v.spots().addAll(old.spots());
			Set<Pos> beds = new HashSet<>();
			v.houses().forEach(h -> beds.addAll(h.beds));
			v.zones().forEach(z -> beds.addAll(z.beds()));
			Set<String> spots = new HashSet<>();
			v.spots().forEach(sp -> spots.add(sp.id));
			for (Resident r : v.residents()) {
				if (r.bed != null && !beds.contains(r.bed)) {
					r.bed = null;
				}
				if (!r.job.isEmpty() && !spots.contains(r.job)) {
					r.job = "";
				}
			}
			VillageRoutine.assignJobs(v);
			vm.rebuildBoxes();
			vm.markDirty();
			say(player, true, "undone", undo.size());
			VillageNetworking.sendState(player, true, null);
			return;
		}
		say(player, false, "undo_empty");
	}

	private static BlockPos doorBase(BlockState state, BlockPos pos) {
		return state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
	}

	private static BlockPos bedHead(BlockState state, BlockPos pos) {
		return state.get(BedBlock.PART) == BedPart.FOOT ? pos.offset(state.get(BedBlock.FACING)) : pos;
	}

	private static boolean house(ServerPlayerEntity player, State s, Village v, BlockState state, BlockPos pos, String tier) {
		if (!(state.getBlock() instanceof DoorBlock)) {
			say(player, false, "not_door");
			return false;
		}
		BlockPos door = doorBase(state, pos);
		Optional<House> existing = v.houses().stream().filter(h -> h.door.is(door)).findFirst();
		if (existing.isPresent()) {
			House h = existing.get();
			h.tier = tier;
			s.village = v.name;
			s.house = h.id;
			say(player, true, "house_selected", Text.translatable("village.dungeonmanager.tier." + tier.toLowerCase()), h.beds.size());
			return true;
		}
		if (v.houses().size() >= VillageLimits.MAX_HOUSES) {
			say(player, false, "limit");
			return false;
		}
		House h = new House();
		h.id = v.newId("h");
		h.tier = tier;
		h.door = Pos.of(door);
		v.houses().add(h);
		s.village = v.name;
		s.house = h.id;
		say(player, true, "house_added", Text.translatable("village.dungeonmanager.tier." + tier.toLowerCase()));
		return true;
	}

	private static boolean bed(ServerPlayerEntity player, State s, Village v, BlockState state, BlockPos pos) {
		if (!(state.getBlock() instanceof BedBlock)) {
			say(player, false, "not_bed");
			return false;
		}
		Pos head = Pos.of(bedHead(state, pos));
		if (removeBed(v, head)) {
			say(player, true, "bed_removed");
			return true;
		}
		Optional<Zone> convent = v.zoneAt(head.toBlockPos(), Zone.CONVENT);
		Optional<Zone> tavern = v.zoneAt(head.toBlockPos(), Zone.TAVERN);
		if (convent.isPresent() || tavern.isPresent()) {
			Zone z = convent.orElseGet(tavern::get);
			if (z.beds().size() >= VillageLimits.MAX_BEDS_PER_ZONE) {
				say(player, false, "limit");
				return false;
			}
			z.beds().add(head);
			say(player, true, convent.isPresent() ? "bed_convent" : "bed_inn", z.beds().size());
			return true;
		}
		Optional<House> house = v.name.equalsIgnoreCase(s.village) ? v.house(s.house) : Optional.empty();
		if (house.isEmpty()) {
			say(player, false, "select_house");
			return false;
		}
		if (house.get().beds.size() >= VillageLimits.MAX_BEDS_PER_HOUSE) {
			say(player, false, "limit");
			return false;
		}
		house.get().beds.add(head);
		say(player, true, "bed_house", house.get().beds.size());
		return true;
	}

	private static boolean removeBed(Village v, Pos bed) {
		boolean removed = false;
		for (House h : v.houses()) {
			removed |= h.beds.remove(bed);
		}
		for (Zone z : v.zones()) {
			removed |= z.beds().remove(bed);
		}
		if (removed) {
			for (Resident r : v.residents()) {
				if (bed.equals(r.bed)) {
					r.bed = null;
				}
			}
		}
		return removed;
	}

	private static boolean zonePoint(ServerPlayerEntity player, Village v, BlockPos pos, String type, String what) {
		Optional<Zone> zone = v.zoneAt(pos, type);
		if (zone.isEmpty()) {
			say(player, false, "need_zone", Text.translatable("village.dungeonmanager.zone." + type.toLowerCase()));
			return false;
		}
		Zone z = zone.get();
		Pos p = Pos.of(pos);
		switch (what) {
			case "altar" -> z.altar = p.equals(z.altar) ? null : p;
			case "bar" -> z.bar = p.equals(z.bar) ? null : p;
			default -> z.kitchen = p.equals(z.kitchen) ? null : p;
		}
		say(player, true, "set_" + what);
		return true;
	}

	private static boolean table(ServerPlayerEntity player, State s, Village v, BlockPos pos) {
		Optional<Zone> zone = v.zoneAt(pos, Zone.TAVERN);
		if (zone.isEmpty()) {
			say(player, false, "need_zone", Text.translatable("village.dungeonmanager.zone.tavern"));
			return false;
		}
		Zone z = zone.get();
		Pos p = Pos.of(pos);
		for (int i = 0; i < z.tables().size(); i++) {
			if (p.equals(z.tables().get(i).pos)) {
				s.village = v.name;
				s.tableZone = z.id;
				s.table = i;
				say(player, true, "table_selected", i + 1, z.tables().get(i).seats.size());
				return true;
			}
		}
		if (z.tables().size() >= VillageLimits.MAX_TABLES) {
			say(player, false, "limit");
			return false;
		}
		TavernTable t = new TavernTable();
		t.pos = p;
		z.tables().add(t);
		s.village = v.name;
		s.tableZone = z.id;
		s.table = z.tables().size() - 1;
		say(player, true, "table_added", z.tables().size());
		return true;
	}

	private static boolean seat(ServerPlayerEntity player, State s, Village v, BlockPos pos) {
		Optional<Zone> zone = v.zoneAt(pos, Zone.TAVERN).or(() -> v.zoneAt(pos, Zone.CHURCH));
		if (zone.isEmpty() || !zone.get().type.equals(Zone.TAVERN)) {
			say(player, false, "need_zone", Text.translatable("village.dungeonmanager.zone.tavern"));
			return false;
		}
		Zone z = zone.get();
		Pos p = Pos.of(pos);
		for (TavernTable t : z.tables()) {
			if (t.seats.remove(p)) {
				say(player, true, "seat_removed");
				return true;
			}
		}
		TavernTable table = null;
		if (z.id.equalsIgnoreCase(s.tableZone) && s.table >= 0 && s.table < z.tables().size()) {
			table = z.tables().get(s.table);
		}
		if (table == null) {
			double best = 36.0D;
			for (TavernTable t : z.tables()) {
				double d = t.pos.toBlockPos().getSquaredDistance(pos);
				if (d <= best) {
					best = d;
					table = t;
				}
			}
		}
		if (table == null) {
			say(player, false, "select_table");
			return false;
		}
		if (table.seats.size() >= VillageLimits.MAX_SEATS) {
			say(player, false, "limit");
			return false;
		}
		table.seats.add(p);
		say(player, true, "seat_added", z.tables().indexOf(table) + 1, table.seats.size());
		return true;
	}

	private static boolean spot(ServerPlayerEntity player, Village v, BlockPos pos, String kind, String type) {
		Pos p = Pos.of(pos);
		Optional<Spot> existing = v.spots().stream().filter(sp -> sp.pos.equals(p) && sp.kind.equals(kind)).findFirst();
		if (existing.isPresent()) {
			v.spots().remove(existing.get());
			v.residents().forEach(r -> {
				if (r.job.equals(existing.get().id)) {
					r.job = "";
				}
			});
			say(player, true, "spot_removed");
			return true;
		}
		if (v.spots().size() >= VillageLimits.MAX_SPOTS) {
			say(player, false, "limit");
			return false;
		}
		Spot spot = new Spot();
		spot.id = v.newId(kind.equals(Spot.JOB) ? "j" : kind.equals(Spot.POI) ? "p" : "e");
		spot.kind = kind;
		spot.type = type;
		spot.pos = p;
		v.spots().add(spot);
		if (kind.equals(Spot.JOB)) {
			VillageRoutine.assignJobs(v);
		}
		say(player, true, "spot_added", Text.translatable(kind.equals(Spot.JOB) ? "village.dungeonmanager.job." + type
			: kind.equals(Spot.POI) ? "village.dungeonmanager.poi." + type : "village.dungeonmanager.wand.mode.entrance"));
		return true;
	}

	private static boolean erase(ServerPlayerEntity player, Village v, BlockPos pos) {
		Pos p = Pos.of(pos);
		BlockState state = player.getWorld().getBlockState(pos);
		if (state.getBlock() instanceof DoorBlock) {
			Pos door = Pos.of(doorBase(state, pos));
			Optional<House> h = v.houses().stream().filter(x -> x.door.equals(door)).findFirst();
			if (h.isPresent()) {
				for (Pos bed : h.get().beds) {
					v.residents().forEach(r -> {
						if (bed.equals(r.bed)) {
							r.bed = null;
						}
					});
				}
				v.houses().remove(h.get());
				say(player, true, "erased");
				return true;
			}
		}
		if (state.getBlock() instanceof BedBlock && removeBed(v, Pos.of(bedHead(state, pos)))) {
			say(player, true, "erased");
			return true;
		}
		for (Zone z : v.zones()) {
			boolean hit = false;
			if (p.equals(z.altar)) {
				z.altar = null;
				hit = true;
			}
			if (p.equals(z.bar)) {
				z.bar = null;
				hit = true;
			}
			if (p.equals(z.kitchen)) {
				z.kitchen = null;
				hit = true;
			}
			hit |= z.tables().removeIf(t -> p.equals(t.pos));
			for (TavernTable t : z.tables()) {
				hit |= t.seats.remove(p);
			}
			if (hit) {
				say(player, true, "erased");
				return true;
			}
		}
		Optional<Spot> spot = v.spots().stream().filter(sp -> sp.pos.equals(p)).findFirst();
		if (spot.isPresent()) {
			v.spots().remove(spot.get());
			say(player, true, "erased");
			return true;
		}
		say(player, false, "nothing");
		return false;
	}

	/** Sends the outline to ops holding the wand whenever something changed. */
	public static void tickOutlines(MinecraftServer server, long tick) {
		if (tick % 10L != 0L) {
			return;
		}
		int revision = VillageManager.get().revision();
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			boolean holding = player.getMainHandStack().isOf(ModVillage.VILLAGE_WAND)
				|| player.getOffHandStack().isOf(ModVillage.VILLAGE_WAND);
			if (!holding || !player.hasPermissionLevel(2)) {
				SENT_REVISION.remove(player.getUuid());
				continue;
			}
			Integer sent = SENT_REVISION.get(player.getUuid());
			if (sent == null || sent != revision) {
				VillageNetworking.sendState(player, true, null);
			}
		}
	}

	static void markSent(ServerPlayerEntity player) {
		SENT_REVISION.put(player.getUuid(), VillageManager.get().revision());
	}

	public static boolean holdsWand(PlayerEntity player, Hand hand) {
		return player.getStackInHand(hand).isOf(ModVillage.VILLAGE_WAND);
	}
}
