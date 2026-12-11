package gabriel.dgm.village.estate;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.AnvilCosts;
import net.minecraft.item.ItemStack;

/**
 * Deposits coins into a player's Lightman's Currency bank account (phase 35c), by reflection: the mod does not depend
 * on Lightman's Currency to build or run. Calls {@code BankSaveData.GetBankAccount(false, uuid)},
 * {@code CoinValue.easyBuild1(coins…)} and {@code BankAccount.ServerGiveCoins(account, value)} (checked against
 * Lightman's Currency 1.0.2.4 for 1.20.1). If anything is missing or fails, {@link #deposit} returns false and the
 * caller keeps the coins for the player.
 */
public final class LightmansBank {
	private static boolean resolved;
	private static Method getAccount;
	private static Method build;
	private static Method give;

	private LightmansBank() {
	}

	private static synchronized void resolve() {
		if (resolved) {
			return;
		}
		resolved = true;
		try {
			Class<?> saveData = Class.forName("io.github.lightman314.lightmanscurrency.common.money.bank.BankSaveData");
			Class<?> account = Class.forName("io.github.lightman314.lightmanscurrency.common.money.bank.BankAccount");
			Class<?> value = Class.forName("io.github.lightman314.lightmanscurrency.common.money.CoinValue");
			getAccount = saveData.getMethod("GetBankAccount", boolean.class, UUID.class);
			build = value.getMethod("easyBuild1", ItemStack[].class);
			give = account.getMethod("ServerGiveCoins", account, value);
		} catch (ReflectiveOperationException | LinkageError e) {
			getAccount = null;
			DungeonManager.LOGGER.info("Lightman's Currency bank not available; rent is paid in coins instead.");
		}
	}

	/** True when the coins went into the player's bank account. */
	public static boolean deposit(UUID player, long amount) {
		if (amount <= 0L) {
			return true;
		}
		resolve();
		if (getAccount == null) {
			return false;
		}
		try {
			Object account = getAccount.invoke(null, false, player);
			if (account == null) {
				return false;
			}
			List<ItemStack> coins = AnvilCosts.change(amount);
			if (coins.isEmpty()) {
				return false;
			}
			Object value = build.invoke(null, (Object) coins.toArray(new ItemStack[0]));
			Object ok = give.invoke(null, account, value);
			return Boolean.TRUE.equals(ok);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			DungeonManager.LOGGER.warn("Could not deposit {} coins into the bank of {}", amount, player, e);
			return false;
		}
	}
}
