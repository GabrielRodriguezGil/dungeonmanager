package gabriel.dgm.village.shop;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.PlayerMaterials;
import gabriel.dgm.village.VillageManager;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Shop display packets (phase 34c), for every player:
 * {@code shop_open} (server → client: the display's offers, with the reference price of each item when there is one)
 * and {@code shop_action} (client → server: position, action, offer slot and a number). The server checks distance,
 * owner, the management lock, what the display accepts and the coins.
 */
public final class ShopNetworking {
	public static final Identifier OPEN = new Identifier(DungeonManager.MOD_ID, "shop_open");
	public static final Identifier ACTION = new Identifier(DungeonManager.MOD_ID, "shop_action");
	public static final long MAX_PRICE = 1_000_000_000L;

	private ShopNetworking() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, responseSender) -> {
			BlockPos pos = buf.readBlockPos();
			String action = buf.readString(16);
			int slot = buf.readVarInt();
			long value = buf.readVarLong();
			server.execute(() -> handle(player, pos, action, slot, value));
		});
	}

	/** Reference price of an item: the one set in the Prices tab (34d), else the automatic one (35b), else -1. */
	public static long referencePrice(ItemStack stack) {
		Long p = VillageManager.get().data().prices().get(Registries.ITEM.getId(stack.getItem()).toString());
		return p != null ? p : gabriel.dgm.village.AutoPrices.of(stack, gabriel.dgm.village.VillageEconomy.forgeCosts());
	}

	public static void open(ServerPlayerEntity player, ShopDisplayBlockEntity be, boolean manage) {
		if (manage && !be.lockFor(player.getUuid(), player.getWorld().getTime())) {
			player.sendMessage(Text.translatable("village.dungeonmanager.shop.busy").formatted(Formatting.RED), true);
			return;
		}
		send(player, be, manage, Text.empty(), true);
	}

	private static void send(ServerPlayerEntity player, ShopDisplayBlockEntity be, boolean manage, Text message, boolean ok) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBlockPos(be.getPos());
		buf.writeBoolean(manage);
		buf.writeVarInt(be.kind().ordinal());
		buf.writeString(be.ownerName(), 64);
		buf.writeVarLong(manage ? be.earnings() : 0L);
		buf.writeText(message);
		buf.writeBoolean(ok);
		ShopDisplayBlockEntity.Offer[] offers = be.offers();
		buf.writeVarInt(offers.length);
		for (ShopDisplayBlockEntity.Offer o : offers) {
			buf.writeItemStack(o.item);
			buf.writeVarLong(o.price);
			buf.writeVarInt(manage ? o.stock : o.available());
			buf.writeLong(o.isSet() ? gabriel.dgm.village.VillageEconomy.reference(o.item) : -1L);
		}
		ServerPlayNetworking.send(player, OPEN, buf);
	}

	private static void handle(ServerPlayerEntity player, BlockPos pos, String action, int slot, long value) {
		if (player.squaredDistanceTo(pos.toCenterPos()) > 8.0D * 8.0D
				|| !(player.getWorld().getBlockEntity(pos) instanceof ShopDisplayBlockEntity be)) {
			return;
		}
		if (action.equals("buy")) {
			buy(player, be, slot);
			return;
		}
		if (!ShopDisplayBlock.canManage(player, be)) {
			return;
		}
		if (action.equals("close")) {
			be.unlock(player.getUuid());
			return;
		}
		if (!be.lockFor(player.getUuid(), player.getWorld().getTime())) {
			player.sendMessage(Text.translatable("village.dungeonmanager.shop.busy").formatted(Formatting.RED), true);
			return;
		}
		ShopDisplayBlockEntity.Offer o = be.offer(slot);
		String result = action.equals("withdraw") ? withdraw(player, be) : o == null ? "bad" : switch (action) {
			case "set_item" -> setItem(player, be, o, slot);
			case "clear" -> {
				if (o.stock > 0) {
					yield "has_stock";
				}
				o.item = ItemStack.EMPTY;
				o.price = 0L;
				yield "saved";
			}
			case "set_count" -> {
				if (!o.isSet() || o.stock > 0) {
					yield o.isSet() ? "has_stock" : "no_item";
				}
				o.item = o.item.copyWithCount((int) Math.max(1L, Math.min(value, o.item.getMaxCount())));
				yield "saved";
			}
			case "set_price" -> {
				o.price = Math.max(0L, Math.min(MAX_PRICE, value));
				yield "saved";
			}
			case "add_stock" -> addStock(player, o);
			case "take_stock" -> takeStock(player, o);
			default -> "bad";
		};
		be.changed();
		boolean ok = result.equals("saved") || result.equals("withdrawn") || result.startsWith("stock");
		send(player, be, true, Text.translatable("village.dungeonmanager.shop." + result.split(":")[0],
			result.contains(":") ? result.split(":")[1] : ""), ok);
	}

	private static String setItem(ServerPlayerEntity player, ShopDisplayBlockEntity be, ShopDisplayBlockEntity.Offer o, int slot) {
		ItemStack held = player.getMainHandStack();
		if (held.isEmpty()) {
			return "hold_item";
		}
		if (!be.kind().accepts(held, slot)) {
			return "not_accepted";
		}
		if (o.stock > 0 && !ItemStack.canCombine(o.item, held)) {
			return "has_stock";
		}
		o.item = held.copyWithCount(Math.max(1, o.stock > 0 ? o.item.getCount() : 1));
		return "saved";
	}

	private static String addStock(ServerPlayerEntity player, ShopDisplayBlockEntity.Offer o) {
		if (!o.isSet()) {
			return "no_item";
		}
		PlayerInventory inv = player.getInventory();
		int have = 0;
		for (ItemStack s : inv.main) {
			if (ItemStack.canCombine(s, o.item)) {
				have += s.getCount();
			}
		}
		int units = Math.min(have / o.item.getCount(), ShopDisplayBlockEntity.MAX_STOCK - o.stock);
		if (units <= 0) {
			return "no_items";
		}
		int toTake = units * o.item.getCount();
		for (ItemStack s : inv.main) {
			if (toTake <= 0) {
				break;
			}
			if (ItemStack.canCombine(s, o.item)) {
				int n = Math.min(toTake, s.getCount());
				s.decrement(n);
				toTake -= n;
			}
		}
		o.stock += units;
		return "stock_added:" + units;
	}

	private static String takeStock(ServerPlayerEntity player, ShopDisplayBlockEntity.Offer o) {
		int units = o.available();
		if (!o.isSet() || units <= 0) {
			return "no_items";
		}
		java.util.List<ItemStack> out = new java.util.ArrayList<>();
		ShopMail.addUnits(out, o.item, units);
		o.stock -= units;
		out.forEach(player.getInventory()::offerOrDrop);
		return "stock_taken:" + units;
	}

	private static String withdraw(ServerPlayerEntity player, ShopDisplayBlockEntity be) {
		long coins = be.takeEarnings();
		if (coins <= 0L) {
			return "no_earnings";
		}
		AnvilCosts.change(coins).forEach(player.getInventory()::offerOrDrop);
		return "withdrawn";
	}

	private static void buy(ServerPlayerEntity player, ShopDisplayBlockEntity be, int slot) {
		ShopDisplayBlockEntity.Offer o = be.offer(slot);
		Text msg;
		boolean ok = false;
		if (o == null || !o.isSet() || o.price <= 0L) {
			msg = Text.translatable("village.dungeonmanager.shop.not_for_sale");
		} else if (player.getUuid().equals(be.owner())) {
			msg = Text.translatable("village.dungeonmanager.shop.own");
		} else if (o.available() <= 0) {
			msg = Text.translatable("village.dungeonmanager.shop.sold_out");
		} else {
			long overpaid = PlayerMaterials.payCoins(player.getInventory(), o.price);
			if (overpaid < 0L) {
				msg = Text.translatable("village.dungeonmanager.tavern.no_money");
			} else {
				if (overpaid > 0L) {
					AnvilCosts.change(overpaid).forEach(player.getInventory()::offerOrDrop);
				}
				o.stock--;
				be.addEarnings(o.price);
				player.getInventory().offerOrDrop(o.item.copy());
				ShopMail.recordSale(player.getWorld(), be.owner(), o.item, 1, o.price);
				msg = Text.translatable("village.dungeonmanager.shop.bought", o.item.getCount(), o.item.getName());
				ok = true;
			}
		}
		be.changed();
		send(player, be, false, msg, ok);
	}
}
