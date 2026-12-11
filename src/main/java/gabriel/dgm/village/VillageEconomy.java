package gabriel.dgm.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonObject;

import gabriel.dgm.items.gear.GearData;
import gabriel.dgm.village.model.MarketDay;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.npc.NpcTask;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import gabriel.dgm.village.shop.ShopDisplayBlockEntity;
import gabriel.dgm.village.shop.ShopMail;
import gabriel.dgm.village.shop.ShopNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/**
 * The NPC market (phase 34e). NPCs go shopping 1–3 times a day (morning and afternoon); each trip picks one offer of a
 * shop display of the village by what its class likes, its budget, the price against the reference price, the
 * village's demand left for that category and how often the item was already bought today. The unit is reserved,
 * the NPC walks there and the server checks everything again before the purchase. The coins come from nowhere, up to
 * a daily cap per village; the owner gets them in the display.
 * <p>
 * The numbers were fixed in the economy phase (35b) and can be changed in the Economy tab.
 */
public final class VillageEconomy {
	/** Defaults (phase 35b); the Economy tab overrides them. Order = order in the tab. */
	public static final Map<String, Double> DEFAULTS = new LinkedHashMap<>();
	public static final Map<String, Map<String, Double>> LIKES = new HashMap<>();

	static {
		// Phase 35b: numbers on the scale of the server (a good farm makes ~150 netherite coins a day). A village of ~30
		// NPCs spreads ~5–10 netherite coins a day among all its shops: a side income, not a farm.
		DEFAULTS.put("daily_cap", 1_000_000.0D);
		DEFAULTS.put("trips_min", 1.0D);
		DEFAULTS.put("trips_max", 3.0D);
		DEFAULTS.put("market_day", 3.0D);
		DEFAULTS.put("market_multiplier", 2.0D);
		DEFAULTS.put("export_price_factor", 0.6D);
		DEFAULTS.put("export_limit", 20.0D);
		DEFAULTS.put("saturation", 6.0D);
		DEFAULTS.put("budget.peasant", 3_000.0D);
		DEFAULTS.put("budget.monk", 2_000.0D);
		DEFAULTS.put("budget.nun", 2_000.0D);
		DEFAULTS.put("budget.middle", 15_000.0D);
		DEFAULTS.put("budget.upper", 60_000.0D);
		DEFAULTS.put("budget.adventurer", 40_000.0D);
		DEFAULTS.put("adventurer_level_factor", 3.0D);
		DEFAULTS.put("adventurers_per_day", 2.0D);
		DEFAULTS.put("demand.food", 40.0D);
		DEFAULTS.put("demand.fine_food", 10.0D);
		DEFAULTS.put("demand.wine", 15.0D);
		DEFAULTS.put("demand.fine_wine", 5.0D);
		DEFAULTS.put("demand.potion", 8.0D);
		DEFAULTS.put("demand.fine_potion", 3.0D);
		DEFAULTS.put("demand.weapon", 3.0D);
		DEFAULTS.put("demand.fine_weapon", 1.0D);
		DEFAULTS.put("demand.armor", 3.0D);
		DEFAULTS.put("demand.fine_armor", 1.0D);
		DEFAULTS.put("demand.tool", 3.0D);
		DEFAULTS.put("demand.other", 2.0D);
		DEFAULTS.put("enchant_factor", 0.08D);
		// Price factor of upgraded gear per level (+1…+10, then PRI…PEN as 11…15); level 0 = 1.
		double[] levels = {1.1D, 1.2D, 1.35D, 1.5D, 1.7D, 2.0D, 2.4D, 2.9D, 3.5D, 4.5D, 6.0D, 8.0D, 11.0D, 15.0D, 20.0D};
		for (int i = 0; i < levels.length; i++) {
			DEFAULTS.put("gear_level." + (i + 1), levels[i]);
		}
		// Investment in houses (35c): price per house, days to get it back in rent, investor houses per village, build time.
		DEFAULTS.put("estate.cost.low", 1_500_000.0D);
		DEFAULTS.put("estate.cost.middle", 4_000_000.0D);
		DEFAULTS.put("estate.cost.high", 10_000_000.0D);
		DEFAULTS.put("estate.payback_days", 30.0D);
		DEFAULTS.put("estate.max_houses", 40.0D);
		DEFAULTS.put("estate.build_hours", 24.0D);

		Map<String, Double> low = Map.of("food", 1.0D, "wine", 0.3D, "potion", 0.3D, "tool", 0.1D);
		LIKES.put("peasant", low);
		LIKES.put("monk", low);
		LIKES.put("nun", low);
		LIKES.put("middle", Map.of("food", 1.0D, "fine_food", 0.3D, "wine", 1.0D, "potion", 0.4D, "weapon", 0.25D, "armor", 0.25D,
			"tool", 0.3D, "other", 0.05D));
		LIKES.put("upper", Map.of("fine_food", 1.0D, "fine_wine", 1.0D, "food", 0.3D, "wine", 0.3D, "fine_potion", 0.4D,
			"potion", 0.2D, "fine_weapon", 0.15D, "fine_armor", 0.15D, "other", 0.05D));
		LIKES.put("adventurer", Map.of("weapon", 1.0D, "fine_weapon", 1.0D, "armor", 1.0D, "fine_armor", 1.0D, "potion", 1.0D,
			"fine_potion", 1.0D, "food", 0.3D));
	}

	/** Loaded shop displays per world, kept by block entity load/unload events (no scanning). */
	private static final Map<RegistryKey<World>, Set<BlockPos>> DISPLAYS = new HashMap<>();

	private VillageEconomy() {
	}

	public static void register() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, world) -> {
			if (be instanceof ShopDisplayBlockEntity) {
				DISPLAYS.computeIfAbsent(world.getRegistryKey(), k -> new HashSet<>()).add(be.getPos().toImmutable());
			}
		});
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, world) -> {
			if (be instanceof ShopDisplayBlockEntity) {
				Set<BlockPos> set = DISPLAYS.get(world.getRegistryKey());
				if (set != null) {
					set.remove(be.getPos());
				}
			}
		});
	}

	public static double get(String key) {
		Double v = VillageManager.get().data().economy().get(key);
		return v != null ? v : DEFAULTS.getOrDefault(key, 0.0D);
	}

	// ------------------------------------------------------------------ the day

	private static MarketDay today(Village village, World world) {
		long day = Math.floorDiv(world.getTimeOfDay(), 24000L);
		if (village.market == null || village.market.day != day) {
			village.market = new MarketDay();
			village.market.day = day;
			VillageManager.get().markDirty();
		}
		return village.market;
	}

	private static boolean marketDay(World world) {
		int md = (int) get("market_day");
		long day = Math.floorDiv(world.getTimeOfDay(), 24000L);
		return md >= 0 && md <= 6 && Math.floorMod(day, 7L) == md;
	}

	private static int demandLimit(String category, World world) {
		double d = get("demand." + category);
		return (int) Math.round(marketDay(world) ? d * get("market_multiplier") : d);
	}

	public static long budget(Resident r) {
		double b = get("budget." + r.group);
		if (r.group.equals("adventurer")) {
			b *= Math.pow(Math.max(1.0D, get("adventurer_level_factor")), Math.max(0, r.level));
		}
		return Math.max(0L, Math.round(b));
	}

	/** Reference price of this exact stack: base price × upgrade level × enchantments; -1 = no price. */
	public static long reference(ItemStack stack) {
		long base = ShopNetworking.referencePrice(stack);
		if (base < 0L) {
			return -1L;
		}
		int level = GearData.getLevel(stack);
		int enchants = EnchantmentHelper.get(stack).values().stream().mapToInt(Integer::intValue).sum();
		double f = levelFactor(level) * (1.0D + get("enchant_factor") * enchants);
		return Math.max(1L, Math.round(base * f));
	}

	/** Price factor of an upgrade level (table of the Economy tab); past the last level it keeps growing by a third. */
	public static double levelFactor(int level) {
		if (level <= 0) {
			return 1.0D;
		}
		int last = 15;
		if (level <= last) {
			return Math.max(0.0D, get("gear_level." + level));
		}
		return get("gear_level." + last) * Math.pow(4.0D / 3.0D, level - last);
	}

	/** Forge result item id → coins its recipe charges: the automatic price of the mod's gear (35b). */
	public static Map<String, Long> forgeCosts() {
		Map<String, Long> m = new HashMap<>();
		for (gabriel.dgm.blocks.ForgeRecipe r : gabriel.dgm.blocks.ForgeRecipes.all()) {
			if (r.coins() > 0L) {
				m.merge(r.result().toString(), r.coins(), Math::min);
			}
		}
		return m;
	}

	/** Chance to buy against price / reference: ≤0.8 → 100 %, 1 → 80 %, 1.5 → 45 %, 2 → 20 %, ≥3 → never. */
	public static double priceChance(double ratio) {
		double[][] pts = {{0.8D, 1.0D}, {1.0D, 0.8D}, {1.5D, 0.45D}, {2.0D, 0.2D}, {3.0D, 0.0D}};
		if (ratio <= pts[0][0]) {
			return 1.0D;
		}
		for (int i = 1; i < pts.length; i++) {
			if (ratio <= pts[i][0]) {
				double t = (ratio - pts[i - 1][0]) / (pts[i][0] - pts[i - 1][0]);
				return pts[i - 1][1] + t * (pts[i][1] - pts[i - 1][1]);
			}
		}
		return 0.0D;
	}

	// ------------------------------------------------------------------ a shopping trip

	private record Candidate(BlockPos pos, int slot, ItemStack snapshot, long price, String category, boolean export, double weight) {
	}

	/** A shopping trip for this resident, or null (no trips left, no budget, nothing it wants). */
	static NpcTask shopTask(Village village, Resident resident, VillagerNpcEntity npc) {
		ServerWorld world = (ServerWorld) npc.getWorld();
		MarketDay day = today(village, world);
		Random random = npc.getRandom();
		int planned = day.plannedTrips.computeIfAbsent(resident.id, k -> {
			int min = (int) get("trips_min");
			int max = Math.max(min, (int) get("trips_max"));
			return min + random.nextInt(max - min + 1);
		});
		if (day.trips.getOrDefault(resident.id, 0) >= planned) {
			return null;
		}
		long budgetLeft = budget(resident) - day.spentBy.getOrDefault(resident.id, 0L);
		long capLeft = Math.round(get("daily_cap")) - day.spent;
		long money = Math.min(budgetLeft, capLeft);
		Map<String, Double> likes = LIKES.getOrDefault(resident.group, Map.of());
		if (money <= 0L || likes.isEmpty()) {
			return null;
		}
		List<Candidate> candidates = candidates(village, world, day, likes, money);
		// The trip counts even if nothing is bought: the NPC looked and did not like the prices.
		day.trips.merge(resident.id, 1, Integer::sum);
		VillageManager.get().markDirty();
		if (candidates.isEmpty()) {
			VillageAdventurers.onNothingToBuy(village, resident, npc);
			return null;
		}
		double total = candidates.stream().mapToDouble(Candidate::weight).sum();
		double r = random.nextDouble() * total;
		Candidate pick = candidates.get(candidates.size() - 1);
		for (Candidate c : candidates) {
			r -= c.weight();
			if (r <= 0.0D) {
				pick = c;
				break;
			}
		}
		return reserveAndGo(village, resident, world, pick);
	}

	private static List<Candidate> candidates(Village village, ServerWorld world, MarketDay day, Map<String, Double> likes, long money) {
		List<Candidate> out = new ArrayList<>();
		Set<BlockPos> displays = DISPLAYS.getOrDefault(world.getRegistryKey(), Set.of());
		double sat = Math.max(1.0D, get("saturation"));
		for (BlockPos pos : displays) {
			if (!village.contains(pos) || !(world.getBlockEntity(pos) instanceof ShopDisplayBlockEntity be)) {
				continue;
			}
			ShopDisplayBlockEntity.Offer[] offers = be.offers();
			for (int i = 0; i < offers.length; i++) {
				ShopDisplayBlockEntity.Offer o = offers[i];
				if (!o.isSet() || o.available() <= 0 || o.price <= 0L || o.price > money) {
					continue;
				}
				long ref = reference(o.item);
				if (ref <= 0L) {
					continue;
				}
				String cat = PriceCategories.of(o.item.getItem());
				double like = likes.getOrDefault(cat, 0.0D);
				if (like <= 0.0D) {
					continue;
				}
				double ratio = (double) o.price / (ref * Math.max(1, o.item.getCount()));
				boolean export = false;
				if (day.demandUsed.getOrDefault(cat, 0) >= demandLimit(cat, world)) {
					// Demand used up: only cheap surplus leaves the village (export), up to a daily limit.
					if (day.exported >= (int) get("export_limit") || ratio > get("export_price_factor")) {
						continue;
					}
					export = true;
				}
				double chance = priceChance(ratio);
				if (chance <= 0.0D) {
					continue;
				}
				String key = o.item.getItem().toString();
				double saturation = 1.0D / (1.0D + day.itemCounts.getOrDefault(key, 0) / sat);
				out.add(new Candidate(pos.toImmutable(), i, o.item.copy(), o.price, cat, export, like * chance * saturation));
			}
		}
		return out;
	}

	private static NpcTask reserveAndGo(Village village, Resident resident, ServerWorld world, Candidate c) {
		if (!(world.getBlockEntity(c.pos()) instanceof ShopDisplayBlockEntity be)) {
			return null;
		}
		ShopDisplayBlockEntity.Offer offer = be.offer(c.slot());
		if (offer == null || offer.available() <= 0) {
			return null;
		}
		offer.reserved++;
		boolean[] released = {false};
		Runnable release = () -> {
			if (!released[0]) {
				released[0] = true;
				if (world.getBlockEntity(c.pos()) instanceof ShopDisplayBlockEntity b && b.offer(c.slot()) != null) {
					b.offer(c.slot()).reserved = Math.max(0, b.offer(c.slot()).reserved - 1);
				}
			}
		};
		// The reservation lasts at most 60 s: the reach timeout cancels the task, which releases it.
		return new NpcTask(NpcTask.Kind.SHOP, c.pos()).tolerance(2.5D).lookAt(c.pos()).act(60).reachTimeout(20 * 60)
			.onArrive(n -> {
				release.run();
				buy(village, resident, n, world, c);
			}).onCancel(n -> release.run()).onDone(n -> release.run());
	}

	/** At the display: everything is checked again, then the purchase is done in one go. */
	private static void buy(Village village, Resident resident, VillagerNpcEntity npc, ServerWorld world, Candidate c) {
		if (!(world.getBlockEntity(c.pos()) instanceof ShopDisplayBlockEntity be)) {
			return;
		}
		ShopDisplayBlockEntity.Offer o = be.offer(c.slot());
		MarketDay day = today(village, world);
		long budgetLeft = budget(resident) - day.spentBy.getOrDefault(resident.id, 0L);
		long capLeft = Math.round(get("daily_cap")) - day.spent;
		if (o == null || !ItemStack.canCombine(o.item, c.snapshot()) || o.item.getCount() != c.snapshot().getCount()
				|| o.price != c.price() || o.available() <= 0 || o.price > budgetLeft || o.price > capLeft) {
			return;
		}
		o.stock--;
		be.addEarnings(o.price);
		day.spent += o.price;
		day.spentBy.merge(resident.id, o.price, Long::sum);
		day.itemCounts.merge(o.item.getItem().toString(), 1, Integer::sum);
		if (c.export()) {
			day.exported++;
		} else {
			day.demandUsed.merge(c.category(), 1, Integer::sum);
		}
		VillageManager.get().markDirty();
		ShopMail.recordSale(world, be.owner(), o.item, 1, o.price);
		npc.setHeld(o.item.copyWithCount(1));
		npc.playTemporary(VillagerNpcEntity.ANIM_WAVE, 20);
		VillageAdventurers.onBought(village, resident, npc, o.item.copyWithCount(1));
	}

	// ------------------------------------------------------------------ Economy tab

	static void writeState(JsonObject root) {
		JsonObject eco = new JsonObject();
		for (String key : DEFAULTS.keySet()) {
			eco.addProperty(key, get(key));
		}
		root.add("economy", eco);
		JsonObject days = new JsonObject();
		for (Village v : VillageManager.get().villages()) {
			if (v.market == null) {
				continue;
			}
			JsonObject d = new JsonObject();
			d.addProperty("day", v.market.day);
			d.addProperty("spent", v.market.spent);
			d.addProperty("exported", v.market.exported);
			JsonObject used = new JsonObject();
			v.market.demandUsed.forEach(used::addProperty);
			d.add("demand", used);
			days.add(v.name, d);
		}
		root.add("market", days);
		JsonObject forge = new JsonObject();
		forgeCosts().forEach(forge::addProperty);
		root.add("forge_costs", forge);
	}

	static boolean handleAction(ServerPlayerEntity player, String action, JsonObject a) {
		if (!action.equals("set_economy") && !action.equals("reset_economy")) {
			return false;
		}
		Text result;
		if (action.equals("reset_economy")) {
			VillageManager.get().data().economy().clear();
			result = Text.translatable("village.dungeonmanager.msg.saved");
		} else {
			String key = a.has("key") ? a.get("key").getAsString() : "";
			double value = a.has("value") ? a.get("value").getAsDouble() : Double.NaN;
			if (!DEFAULTS.containsKey(key) || Double.isNaN(value) || Double.isInfinite(value) || value < -1.0D || value > 1.0E9D) {
				result = Text.translatable("village.dungeonmanager.msg.bad_item");
			} else {
				VillageManager.get().data().economy().put(key, value);
				result = Text.translatable("village.dungeonmanager.msg.saved");
			}
		}
		VillageManager.get().markDirty();
		VillageNetworking.sendState(player, true, result);
		return true;
	}
}
