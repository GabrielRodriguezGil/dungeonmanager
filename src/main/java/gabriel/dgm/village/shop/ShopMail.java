package gabriel.dgm.village.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.village.VillageManager;
import gabriel.dgm.village.model.VillageData;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

/**
 * Where a display's stock and coins go when it is broken (phase 34c), and the summary of sales an owner made while
 * offline. Contents of an offline owner wait in the village file until they join.
 */
public final class ShopMail {
	private ShopMail() {
	}

	public static void register() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> onJoin(handler.getPlayer())));
	}

	private static VillageData data() {
		return VillageManager.get().data();
	}

	/** Stock (as items) and earnings (as coins) of a display that is going away. */
	public static void returnContents(World world, ShopDisplayBlockEntity be) {
		List<ItemStack> stacks = new ArrayList<>();
		for (ShopDisplayBlockEntity.Offer o : be.offers()) {
			if (o.isSet() && o.stock > 0) {
				addUnits(stacks, o.item, o.stock);
				o.stock = 0;
			}
		}
		stacks.addAll(AnvilCosts.change(be.takeEarnings()));
		if (stacks.isEmpty()) {
			return;
		}
		UUID owner = be.owner();
		ServerPlayerEntity online = owner == null || world.getServer() == null ? null : world.getServer().getPlayerManager().getPlayer(owner);
		if (online != null) {
			stacks.forEach(online.getInventory()::offerOrDrop);
			online.sendMessage(Text.translatable("village.dungeonmanager.shop.returned").formatted(Formatting.YELLOW), true);
		} else if (owner != null) {
			List<String> mail = data().mail().computeIfAbsent(owner.toString(), k -> new ArrayList<>());
			for (ItemStack s : stacks) {
				mail.add(s.writeNbt(new NbtCompound()).toString());
			}
			VillageManager.get().markDirty();
		}
	}

	/** {@code units} sales of {@code template} (each of template.getCount() items), split in full stacks. */
	public static void addUnits(List<ItemStack> out, ItemStack template, int units) {
		long total = (long) units * template.getCount();
		while (total > 0L) {
			int n = (int) Math.min(total, template.getMaxCount());
			out.add(template.copyWithCount(n));
			total -= n;
		}
	}

	public static void recordSale(World world, UUID owner, ItemStack item, int units, long coins) {
		if (owner == null || world.getServer() == null) {
			return;
		}
		ServerPlayerEntity online = world.getServer().getPlayerManager().getPlayer(owner);
		if (online != null) {
			online.sendMessage(Text.translatable("village.dungeonmanager.shop.sold", units * item.getCount(), item.getName(), coins)
				.formatted(Formatting.GREEN), true);
			return;
		}
		VillageData.SalesSummary s = data().sales().computeIfAbsent(owner.toString(), k -> new VillageData.SalesSummary());
		s.items.merge(item.getName().getString(), units * item.getCount(), Integer::sum);
		s.coins += coins;
		VillageManager.get().markDirty();
	}

	private static void onJoin(ServerPlayerEntity player) {
		String id = player.getUuidAsString();
		List<String> mail = data().mail().remove(id);
		if (mail != null) {
			for (String snbt : mail) {
				try {
					ItemStack s = ItemStack.fromNbt(StringNbtReader.parse(snbt));
					if (!s.isEmpty()) {
						player.getInventory().offerOrDrop(s);
					}
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Could not give back a shop item to {}: {}", player.getGameProfile().getName(), snbt);
				}
			}
			player.sendMessage(Text.translatable("village.dungeonmanager.shop.mail").formatted(Formatting.YELLOW));
			VillageManager.get().markDirty();
		}
		VillageData.SalesSummary s = data().sales().remove(id);
		if (s != null && !s.items.isEmpty()) {
			player.sendMessage(Text.translatable("village.dungeonmanager.shop.summary", s.coins).formatted(Formatting.GOLD));
			int shown = 0;
			for (Map.Entry<String, Integer> e : s.items.entrySet()) {
				if (shown++ >= 10) {
					player.sendMessage(Text.literal("  …"));
					break;
				}
				player.sendMessage(Text.literal("  " + e.getValue() + " × " + e.getKey()).formatted(Formatting.GRAY));
			}
			VillageManager.get().markDirty();
		}
	}
}
