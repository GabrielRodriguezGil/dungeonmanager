package gabriel.dgm.blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Counts and takes materials and coins straight from a player's main inventory (the 36 slots: no armor, no
 * offhand), for the mana forge and the mana anvil. The server always uses this on the real inventory; the client
 * only uses {@link #count} and {@link #coinValue} to draw the screens.
 */
public final class PlayerMaterials {
	private PlayerMaterials() {
	}

	/** How many of this item the player carries. */
	public static int count(PlayerInventory inventory, Identifier item) {
		Item target = Registries.ITEM.get(item);
		int total = 0;
		for (ItemStack stack : inventory.main) {
			if (!stack.isEmpty() && stack.isOf(target)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	/** Takes up to {@code amount} of this item (last slots first, so the hotbar goes last); returns how many. */
	public static int take(PlayerInventory inventory, Identifier item, int amount) {
		Item target = Registries.ITEM.get(item);
		int left = amount;
		for (int i = inventory.main.size() - 1; i >= 0 && left > 0; i--) {
			ItemStack stack = inventory.main.get(i);
			if (!stack.isEmpty() && stack.isOf(target)) {
				int taken = Math.min(left, stack.getCount());
				stack.decrement(taken);
				left -= taken;
				if (stack.isEmpty()) {
					inventory.main.set(i, ItemStack.EMPTY);
				}
			}
		}
		if (left != amount) {
			inventory.markDirty();
		}
		return amount - left;
	}

	/** Total value of the currency coins the player carries. */
	public static long coinValue(PlayerInventory inventory) {
		long total = 0L;
		for (ItemStack stack : inventory.main) {
			if (!stack.isEmpty()) {
				total += AnvilCosts.coinValue(stack.getItem()) * stack.getCount();
			}
		}
		return total;
	}

	/**
	 * Takes coins worth at least {@code price}: smallest coins first until the price is covered, then the small
	 * coins that are not needed go back (so one emerald pays 340 instead of 5 copper plus the emerald). Returns how
	 * much was overpaid (the caller gives it back as change), or -1 if the player cannot pay; then nothing is taken.
	 */
	public static long payCoins(PlayerInventory inventory, long price) {
		if (price <= 0L) {
			return 0L;
		}
		if (coinValue(inventory) < price) {
			return -1L;
		}
		Map<Identifier, Integer> available = new LinkedHashMap<>();
		for (ItemStack stack : inventory.main) {
			if (!stack.isEmpty() && AnvilCosts.coinValue(stack.getItem()) > 0L) {
				available.merge(Registries.ITEM.getId(stack.getItem()), stack.getCount(), Integer::sum);
			}
		}
		List<AnvilCosts.Coin> ascending = new ArrayList<>(AnvilCosts.coins());
		ascending.sort(Comparator.comparingLong(AnvilCosts.Coin::value));
		Map<Identifier, Integer> taken = new LinkedHashMap<>();
		long sum = 0L;
		for (AnvilCosts.Coin coin : ascending) {
			if (sum >= price) {
				break;
			}
			int have = available.getOrDefault(coin.item(), 0);
			if (have <= 0) {
				continue;
			}
			long needed = (price - sum + coin.value() - 1L) / coin.value();
			int count = (int) Math.min(have, needed);
			taken.put(coin.item(), count);
			sum += count * coin.value();
		}
		// Give back the small coins that the bigger ones already cover.
		for (AnvilCosts.Coin coin : ascending) {
			int count = taken.getOrDefault(coin.item(), 0);
			while (count > 0 && sum - coin.value() >= price) {
				count--;
				sum -= coin.value();
			}
			taken.put(coin.item(), count);
		}
		taken.forEach((item, count) -> {
			if (count > 0) {
				take(inventory, item, count);
			}
		});
		return sum - price;
	}
}
