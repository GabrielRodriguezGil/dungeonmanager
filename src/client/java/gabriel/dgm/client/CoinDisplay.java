package gabriel.dgm.client;

import java.util.List;
import java.util.Locale;

import gabriel.dgm.blocks.AnvilCosts;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

/** How the mana forge and the mana anvil show a coin price: the icon of a coin and the value shortened with k / M. */
public final class CoinDisplay {
	private CoinDisplay() {
	}

	/** The highest coin that fits in the price, for the icon (forge and anvil take any coin). */
	public static ItemStack icon(long price) {
		List<AnvilCosts.Coin> coins = AnvilCosts.coins();
		for (AnvilCosts.Coin coin : coins) {
			if (coin.value() <= price) {
				return new ItemStack(Registries.ITEM.get(coin.item()));
			}
		}
		return coins.isEmpty() ? ItemStack.EMPTY : new ItemStack(Registries.ITEM.get(coins.get(coins.size() - 1).item()));
	}

	/** 9999, 10k, 566.5k, 10M… */
	public static String compact(long value) {
		if (value < 10_000L) {
			return Long.toString(value);
		}
		if (value < 10_000_000L) {
			return format(value / 1000.0D) + "k";
		}
		return format(value / 1_000_000.0D) + "M";
	}

	private static String format(double value) {
		String text = String.format(Locale.ROOT, "%.2f", value);
		return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
	}
}
