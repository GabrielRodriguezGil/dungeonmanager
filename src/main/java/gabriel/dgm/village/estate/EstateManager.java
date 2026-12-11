package gabriel.dgm.village.estate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.PlayerMaterials;
import gabriel.dgm.village.VillageEconomy;
import gabriel.dgm.village.VillageLimits;
import gabriel.dgm.village.VillageManager;
import gabriel.dgm.village.model.Estate;
import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;

/**
 * Investment in houses (phase 35c). Ops mark building plots (PLOT zones) in a village; a player buys one at an estate
 * board, choosing the class: the coins are gone (a sink) and the mod builds as many houses of that class as fit,
 * little by little over the build time (real hours). When they are finished they become houses of the village, new
 * neighbours move in and the owner gets a rent every real day: by default the price back in 30 days, and then profit.
 * The rent goes into the owner's Lightman's Currency bank account; if that is not possible, into their inventory, or it
 * waits for them to join.
 */
public final class EstateManager {
	public static final long DAY_MS = 86_400_000L;
	public static final List<String> TIERS = List.of("LOW", "MIDDLE", "HIGH");
	private static final int BLOCKS_PER_SECOND = 512;
	private static final Map<String, List<Map.Entry<BlockPos, BlockState>>> PLAN_CACHE = new HashMap<>();
	private static int ticks;

	private EstateManager() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(EstateManager::tick);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> payMail(handler.getPlayer())));
	}

	// ------------------------------------------------------------------ numbers

	public static long costPerHouse(String tier) {
		return Math.max(0L, Math.round(VillageEconomy.get("estate.cost." + tier.toLowerCase())));
	}

	public static double paybackDays() {
		return Math.max(1.0D, VillageEconomy.get("estate.payback_days"));
	}

	public static int maxHouses() {
		return (int) Math.max(0.0D, VillageEconomy.get("estate.max_houses"));
	}

	public static double buildHours() {
		return Math.max(0.0D, VillageEconomy.get("estate.build_hours"));
	}

	public static String group(String tier) {
		return switch (tier) {
			case "MIDDLE" -> "middle";
			case "HIGH" -> "upper";
			default -> "peasant";
		};
	}

	/** Investor houses already in the village (bought plots). */
	public static int investedHouses(Village v) {
		return v.estates().values().stream().mapToInt(e -> e.houses).sum();
	}

	// ------------------------------------------------------------------ layout

	/** Where the fronts of the houses of a plot face: towards the centre of the village. */
	public static Direction facing(Village v, Zone z) {
		BlockPos c = v.center();
		double dx = c.getX() - (z.min.x + z.max.x) / 2.0D;
		double dz = c.getZ() - (z.min.z + z.max.z) / 2.0D;
		if (Math.abs(dx) > Math.abs(dz)) {
			return dx > 0 ? Direction.EAST : Direction.WEST;
		}
		return dz > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	private static int[] footprint(String tier, Direction front) {
		int[] s = HouseDesigns.size(tier);
		return front.getAxis() == Direction.Axis.X ? new int[] {s[1], s[0]} : s;
	}

	/** Corners (lowest x/z, floor y) of the houses that fit in a plot, roof overhang and a 1-block gap included. */
	public static List<BlockPos> lots(Zone z, String tier, Direction front) {
		int[] f = footprint(tier, front);
		int sx = z.max.x - z.min.x + 1;
		int sz = z.max.z - z.min.z + 1;
		int cols = Math.max(0, (sx + 1) / (f[0] + 3));
		int rows = Math.max(0, (sz + 1) / (f[1] + 3));
		List<BlockPos> out = new ArrayList<>();
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				out.add(new BlockPos(z.min.x + 1 + c * (f[0] + 3), z.min.y, z.min.z + 1 + r * (f[1] + 3)));
			}
		}
		return out;
	}

	/** How many houses of a class a buyer would get on a free plot now (fit and village limit). */
	public static int capacity(Village v, Zone z, String tier) {
		int room = Math.max(0, maxHouses() - investedHouses(v));
		room = Math.min(room, VillageLimits.MAX_HOUSES - v.houses().size());
		return Math.max(0, Math.min(room, lots(z, tier, facing(v, z)).size()));
	}

	private static BlockPos world(BlockPos corner, BlockPos local, HouseDesigns.Design d, BlockRotation rot) {
		return corner.add(HouseDesigns.rotate(local, d.width(), d.depth(), rot));
	}

	/** Every block of the build of an estate, in order (cached). */
	private static List<Map.Entry<BlockPos, BlockState>> plan(Village v, Zone z, Estate e) {
		String key = v.name + "/" + z.id + "/" + e.tier + "/" + e.facing + "/" + e.houses + "/" + z.min.x + "," + z.min.y + "," + z.min.z;
		return PLAN_CACHE.computeIfAbsent(key, k -> {
			Direction front = Direction.byName(e.facing.toLowerCase());
			BlockRotation rot = HouseDesigns.rotationFor(front == null ? Direction.NORTH : front);
			HouseDesigns.Design d = HouseDesigns.build(e.tier);
			List<BlockPos> lots = lots(z, e.tier, front == null ? Direction.NORTH : front);
			List<Map.Entry<BlockPos, BlockState>> out = new ArrayList<>();
			for (int i = 0; i < Math.min(e.houses, lots.size()); i++) {
				BlockPos corner = lots.get(i);
				for (Map.Entry<BlockPos, BlockState> b : d.blocks().entrySet()) {
					out.add(Map.entry(world(corner, b.getKey(), d, rot), b.getValue().rotate(rot)));
				}
			}
			return out;
		});
	}

	// ------------------------------------------------------------------ buying

	public record Result(boolean ok, Text message) {
	}

	public static Result buy(ServerPlayerEntity player, Village v, String zoneId, String tier) {
		Zone z = v.zone(zoneId).orElse(null);
		if (z == null || !z.type.equals(Zone.PLOT) || !TIERS.contains(tier)) {
			return new Result(false, Text.translatable("village.dungeonmanager.estate.bad_plot"));
		}
		if (v.estates().containsKey(z.id)) {
			return new Result(false, Text.translatable("village.dungeonmanager.estate.taken"));
		}
		int n = capacity(v, z, tier);
		if (n <= 0) {
			return new Result(false, Text.translatable("village.dungeonmanager.estate.no_room"));
		}
		long cost = costPerHouse(tier) * n;
		long overpaid = PlayerMaterials.payCoins(player.getInventory(), cost);
		if (overpaid < 0L) {
			return new Result(false, Text.translatable("village.dungeonmanager.estate.no_money", fmt(cost)));
		}
		if (overpaid > 0L) {
			AnvilCosts.change(overpaid).forEach(player.getInventory()::offerOrDrop);
		}
		long now = System.currentTimeMillis();
		Estate e = new Estate();
		e.tier = tier;
		e.owner = player.getUuidAsString();
		e.ownerName = player.getGameProfile().getName();
		e.facing = facing(v, z).getName().toUpperCase();
		e.houses = n;
		e.cost = cost;
		e.rentPerDay = Math.round(cost / paybackDays());
		e.buildStart = now;
		e.buildEnd = now + Math.round(buildHours() * 3_600_000.0D);
		v.estates().put(z.id, e);
		z.owner = e.owner;
		z.ownerName = e.ownerName;
		VillageManager.get().markDirty();
		return new Result(true, Text.translatable("village.dungeonmanager.estate.bought", n,
			Text.translatable("village.dungeonmanager.tier." + tier.toLowerCase()), fmt(cost), fmt(e.rentPerDay)));
	}

	// ------------------------------------------------------------------ building and rent

	private static void tick(MinecraftServer server) {
		if (++ticks % 20 != 0) {
			return;
		}
		boolean rentTime = ticks % 1200 == 0;
		long now = System.currentTimeMillis();
		for (Village v : VillageManager.get().villages()) {
			for (Map.Entry<String, Estate> en : v.estates().entrySet()) {
				Estate e = en.getValue();
				if (!e.built) {
					v.zone(en.getKey()).ifPresent(z -> build(server, v, z, e, now));
				} else if (rentTime) {
					rent(server, e, now);
				}
			}
		}
	}

	private static void build(MinecraftServer server, Village v, Zone z, Estate e, long now) {
		ServerWorld world = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, new Identifier(v.dimension)));
		if (world == null) {
			return;
		}
		List<Map.Entry<BlockPos, BlockState>> plan = plan(v, z, e);
		double t = e.buildEnd <= e.buildStart ? 1.0D : Math.min(1.0D, (double) (now - e.buildStart) / (e.buildEnd - e.buildStart));
		int target = (int) Math.ceil(plan.size() * t);
		int limit = Math.min(target, e.placed + BLOCKS_PER_SECOND);
		boolean changed = false;
		while (e.placed < limit) {
			Map.Entry<BlockPos, BlockState> b = plan.get(e.placed);
			BlockPos pos = b.getKey();
			if (!world.isChunkLoaded(ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4))) {
				break;
			}
			world.setBlockState(pos, b.getValue(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
			e.placed++;
			changed = true;
		}
		if (e.placed >= plan.size()) {
			finish(server, world, v, z, e, now);
			changed = true;
		}
		if (changed) {
			VillageManager.get().markDirty();
		}
	}

	private static void finish(MinecraftServer server, ServerWorld world, Village v, Zone z, Estate e, long now) {
		e.built = true;
		e.lastRent = now;
		Direction front = Direction.byName(e.facing.toLowerCase());
		BlockRotation rot = HouseDesigns.rotationFor(front == null ? Direction.NORTH : front);
		HouseDesigns.Design d = HouseDesigns.build(e.tier);
		List<BlockPos> lots = lots(z, e.tier, front == null ? Direction.NORTH : front);
		int beds = 0;
		for (int i = 0; i < Math.min(e.houses, lots.size()) && v.houses().size() < VillageLimits.MAX_HOUSES; i++) {
			House h = new House();
			h.id = v.newId("h");
			h.tier = e.tier;
			h.owner = e.owner;
			h.door = Pos.of(world(lots.get(i), d.door(), d, rot));
			for (BlockPos bed : d.beds()) {
				h.beds.add(Pos.of(world(lots.get(i), bed, d, rot)));
				beds++;
			}
			v.houses().add(h);
			e.houseIds().add(h.id);
		}
		List<Text> report = VillageManager.get().generate(v, Map.of(group(e.tier), beds));
		ServerPlayerEntity owner = player(server, e.owner);
		if (owner != null) {
			owner.sendMessage(Text.translatable("village.dungeonmanager.estate.finished", e.houses, v.name).formatted(Formatting.GOLD));
			report.forEach(owner::sendMessage);
		}
	}

	private static void rent(MinecraftServer server, Estate e, long now) {
		long days = (now - e.lastRent) / DAY_MS;
		if (days <= 0L) {
			return;
		}
		long amount = e.rentPerDay * days;
		e.lastRent += days * DAY_MS;
		e.rentPaid += amount;
		pay(server, e.owner, amount);
		VillageManager.get().markDirty();
	}

	/** Pays coins to a player: bank account, else inventory if online, else mail for their next join. */
	private static void pay(MinecraftServer server, String uuid, long amount) {
		UUID id;
		try {
			id = UUID.fromString(uuid);
		} catch (IllegalArgumentException ex) {
			return;
		}
		ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
		if (LightmansBank.deposit(id, amount)) {
			if (p != null) {
				p.sendMessage(Text.translatable("village.dungeonmanager.estate.rent_bank", fmt(amount)).formatted(Formatting.GOLD));
			}
			return;
		}
		if (p != null) {
			AnvilCosts.change(amount).forEach(p.getInventory()::offerOrDrop);
			p.sendMessage(Text.translatable("village.dungeonmanager.estate.rent_coins", fmt(amount)).formatted(Formatting.GOLD));
			return;
		}
		VillageManager.get().data().rentMail().merge(uuid, amount, Long::sum);
	}

	private static void payMail(ServerPlayerEntity player) {
		Long amount = VillageManager.get().data().rentMail().remove(player.getUuidAsString());
		if (amount == null || amount <= 0L) {
			return;
		}
		VillageManager.get().markDirty();
		pay(player.getServer(), player.getUuidAsString(), amount);
	}

	private static ServerPlayerEntity player(MinecraftServer server, String uuid) {
		try {
			return server.getPlayerManager().getPlayer(UUID.fromString(uuid));
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	/** Build progress of an estate, 0–100. */
	public static int progress(Village v, Zone z, Estate e) {
		if (e.built) {
			return 100;
		}
		int total = plan(v, z, e).size();
		return total <= 0 ? 100 : Math.min(99, e.placed * 100 / total);
	}

	static String fmt(long v) {
		return String.format(java.util.Locale.ROOT, "%,d", v).replace(',', ' ');
	}
}
