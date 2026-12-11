package gabriel.dgm.village.guild;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.PlayerMaterials;
import gabriel.dgm.village.VillageManager;
import gabriel.dgm.village.VillageNetworking;
import gabriel.dgm.village.model.VillageData;
import gabriel.dgm.village.shop.ShopMail;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The adventurers' guild (phase 35a): one per world. Players sell dungeon loot to it at a fixed base price that moves
 * with the guild's stock, and buy back only what other players sold, at a higher price. The margin is money that leaves
 * the economy. With {@code r = min(1, stock / target)}: the guild pays {@code base × (1.1 − 0.3r)} and asks
 * {@code base × 1.5 × (1.2 − 0.4r)}, so with the same stock it always asks at least 1.5 times what it pays.
 */
public final class Guild {
	public static final long MAX_PRICE = 1_000_000_000L;
	public static final int MAX_STOCK = 1_000_000;
	public static final int MAX_TARGET = 100_000;

	private Guild() {
	}

	private static VillageData.GuildState state() {
		return VillageManager.get().data().guild();
	}

	/** Every item the guild knows: the defaults plus the ones an op added. */
	public static List<String> catalog() {
		Set<String> ids = new LinkedHashSet<>(GuildCatalog.DEFAULTS.keySet());
		ids.addAll(state().prices().keySet());
		ids.removeIf(id -> {
			Identifier i = Identifier.tryParse(id);
			return i == null || !Registries.ITEM.containsId(i);
		});
		return new ArrayList<>(ids);
	}

	/** Base price of an item, or 0 when the guild does not buy it. */
	public static long base(String id) {
		Long p = state().prices().get(id);
		if (p != null) {
			return p;
		}
		GuildCatalog.Entry e = GuildCatalog.DEFAULTS.get(id);
		return e == null ? 0L : e.base();
	}

	public static int target(String id) {
		Integer t = state().targets().get(id);
		if (t != null) {
			return Math.max(1, t);
		}
		GuildCatalog.Entry e = GuildCatalog.DEFAULTS.get(id);
		return e == null ? 32 : Math.max(1, e.target());
	}

	public static int stock(String id) {
		return state().stock().getOrDefault(id, 0);
	}

	private static double ratio(String id, int stock) {
		return Math.min(1.0D, (double) Math.max(0, stock) / target(id));
	}

	/** What the guild pays for one unit when it holds {@code stock}. */
	public static long payPrice(String id, int stock) {
		long base = base(id);
		return base <= 0L ? 0L : Math.max(1L, Math.round(base * (1.1D - 0.3D * ratio(id, stock))));
	}

	/** What the guild asks for one unit when it holds {@code stock} (the unit sold is one of those). */
	public static long askPrice(String id, int stock) {
		long base = base(id);
		return base <= 0L ? 0L : Math.max(1L, Math.round(base * 1.5D * (1.2D - 0.4D * ratio(id, Math.max(0, stock - 1)))));
	}

	/** True when a stack is plain loot the guild can take: an item of the catalog, without NBT. */
	static boolean plain(ItemStack s, Item item) {
		return !s.isEmpty() && s.isOf(item) && !s.hasNbt();
	}

	public static int held(PlayerInventory inv, Item item) {
		int n = 0;
		for (ItemStack s : inv.main) {
			if (plain(s, item)) {
				n += s.getCount();
			}
		}
		return n;
	}

	/** Sells up to {@code count} units (-1 = all) from the player's inventory. Returns the message to show. */
	public static Result sell(ServerPlayerEntity player, String id, int count) {
		Item item = item(id);
		if (item == null || base(id) <= 0L) {
			return new Result(false, Text.translatable("village.dungeonmanager.guild.not_bought"));
		}
		PlayerInventory inv = player.getInventory();
		int have = held(inv, item);
		int stock = stock(id);
		int units = Math.min(count < 0 ? have : Math.min(count, have), MAX_STOCK - stock);
		if (units <= 0) {
			return new Result(false, Text.translatable("village.dungeonmanager.guild.nothing_to_sell"));
		}
		long total = 0L;
		for (int i = 0; i < units; i++) {
			total += payPrice(id, stock + i);
		}
		int toTake = units;
		for (ItemStack s : inv.main) {
			if (toTake <= 0) {
				break;
			}
			if (plain(s, item)) {
				int n = Math.min(toTake, s.getCount());
				s.decrement(n);
				toTake -= n;
			}
		}
		state().stock().put(id, stock + units);
		AnvilCosts.change(total).forEach(inv::offerOrDrop);
		VillageManager.get().markDirty();
		DungeonManager.LOGGER.debug("Guild: {} sold {} x {} for {}", player.getGameProfile().getName(), units, id, total);
		return new Result(true, Text.translatable("village.dungeonmanager.guild.sold", units, item.getName(), fmt(total)));
	}

	/** Buys up to {@code count} units from the guild's stock. */
	public static Result buy(ServerPlayerEntity player, String id, int count) {
		Item item = item(id);
		int stock = stock(id);
		if (item == null || base(id) <= 0L || stock <= 0) {
			return new Result(false, Text.translatable("village.dungeonmanager.guild.sold_out"));
		}
		int units = Math.max(1, Math.min(count, stock));
		long total = 0L;
		for (int i = 0; i < units; i++) {
			total += askPrice(id, stock - i);
		}
		PlayerInventory inv = player.getInventory();
		long overpaid = PlayerMaterials.payCoins(inv, total);
		if (overpaid < 0L) {
			return new Result(false, Text.translatable("village.dungeonmanager.guild.no_money", fmt(total)));
		}
		if (overpaid > 0L) {
			AnvilCosts.change(overpaid).forEach(inv::offerOrDrop);
		}
		if (stock - units <= 0) {
			state().stock().remove(id);
		} else {
			state().stock().put(id, stock - units);
		}
		List<ItemStack> out = new ArrayList<>();
		ShopMail.addUnits(out, new ItemStack(item), units);
		out.forEach(inv::offerOrDrop);
		VillageManager.get().markDirty();
		return new Result(true, Text.translatable("village.dungeonmanager.guild.bought", units, item.getName(), fmt(total)));
	}

	static String fmt(long v) {
		return String.format(java.util.Locale.ROOT, "%,d", v).replace(',', ' ');
	}

	public record Result(boolean ok, Text message) {
	}

	static Item item(String id) {
		Identifier i = Identifier.tryParse(id);
		return i != null && Registries.ITEM.containsId(i) ? Registries.ITEM.get(i) : null;
	}

	/** Only items of the mod can be traded at the guild: it is the dungeon's market. */
	static boolean validId(String id) {
		Identifier i = Identifier.tryParse(id);
		return i != null && DungeonManager.MOD_ID.equals(i.getNamespace()) && Registries.ITEM.containsId(i);
	}

	// ----- Guild tab of /dungeon npcs (ops) -----

	public static void writeState(JsonObject root) {
		JsonObject g = new JsonObject();
		for (String id : catalog()) {
			JsonObject e = new JsonObject();
			e.addProperty("base", base(id));
			e.addProperty("target", target(id));
			e.addProperty("stock", stock(id));
			e.addProperty("custom", state().prices().containsKey(id) || state().targets().containsKey(id));
			g.add(id, e);
		}
		root.add("guild", g);
	}

	/** Admin actions of the Guild tab. Returns false when the action is not a guild one. */
	public static boolean handleAction(ServerPlayerEntity player, String action, JsonObject a) {
		if (!action.startsWith("guild_")) {
			return false;
		}
		String id = a.has("item") ? a.get("item").getAsString().trim() : "";
		Text result = Text.translatable("village.dungeonmanager.msg.saved");
		switch (action) {
			case "guild_set_price" -> {
				long price = a.has("price") ? a.get("price").getAsLong() : -1L;
				if (!validId(id) || price < 0L) {
					result = Text.translatable("village.dungeonmanager.msg.bad_item");
				} else {
					state().prices().put(id, Math.min(MAX_PRICE, price));
				}
			}
			case "guild_set_target" -> {
				long target = a.has("target") ? a.get("target").getAsLong() : -1L;
				if (!validId(id) || target < 1L) {
					result = Text.translatable("village.dungeonmanager.msg.bad_item");
				} else {
					state().targets().put(id, (int) Math.min(MAX_TARGET, target));
				}
			}
			case "guild_reset_item" -> {
				state().prices().remove(id);
				state().targets().remove(id);
			}
			case "guild_reset_all" -> {
				state().prices().clear();
				state().targets().clear();
			}
			default -> result = Text.translatable("village.dungeonmanager.msg.bad_item");
		}
		VillageManager.get().markDirty();
		VillageNetworking.sendState(player, true, result);
		return true;
	}

	/** Entries the counter screen shows to a player: what they carry and what the guild holds. */
	static List<String> visibleFor(ServerPlayerEntity player) {
		List<String> out = new ArrayList<>();
		for (String id : catalog()) {
			Item item = item(id);
			if (item == null || base(id) <= 0L) {
				continue;
			}
			if (stock(id) > 0 || held(player.getInventory(), item) > 0) {
				out.add(id);
			}
		}
		return out;
	}
}
