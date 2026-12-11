package gabriel.dgm.items.gear;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/**
 * Per-stack data of a piece of dungeon gear, in the {@value #KEY} compound of the stack NBT:
 * {@code {dungeonmanager_gear: {Level: 0, Wear: 0}}}. Missing data means level 0 (the forge makes pieces at level 0)
 * and no wear. The anvil of fase 25b raises the level; the stats of a level come from data, not from the stack.
 * {@code Wear} (fase 25d) is the number of hits already taken, not what is left, so pieces from before 25d load full
 * and a new maximum in the JSON applies at once ({@link GearDurability}).
 * {@code Fails} (fase 33) counts, per target level, the failed upgrade attempts since that level was last reached:
 * {@code Fails: {"12": 1}}. They raise the chance and count towards the pity of that level
 * ({@link gabriel.dgm.blocks.AnvilCosts#chance}). Missing means 0.
 */
public final class GearData {
	public static final String KEY = "dungeonmanager_gear";
	public static final String LEVEL = "Level";
	public static final String WEAR = "Wear";
	/** Single counter of failures of the first build of 1.39.0; only read (see {@link #getFails}). */
	public static final String STACKS = "Stacks";
	public static final String FAILS = "Fails";

	private GearData() {
	}

	public static int getLevel(ItemStack stack) {
		NbtCompound gear = stack.getSubNbt(KEY);
		return gear == null ? 0 : Math.max(0, gear.getInt(LEVEL));
	}

	public static void setLevel(ItemStack stack, int level) {
		stack.getOrCreateSubNbt(KEY).putInt(LEVEL, Math.max(0, level));
	}

	public static int getWear(ItemStack stack) {
		NbtCompound gear = stack.getSubNbt(KEY);
		return gear == null ? 0 : Math.max(0, gear.getInt(WEAR));
	}

	public static void setWear(ItemStack stack, int wear) {
		if (wear <= 0) {
			NbtCompound gear = stack.getSubNbt(KEY);
			if (gear != null) {
				gear.remove(WEAR);
			}
			return;
		}
		stack.getOrCreateSubNbt(KEY).putInt(WEAR, wear);
	}

	/**
	 * Failed attempts at reaching {@code targetLevel} since it was last reached (fase 33), kept per level: they raise
	 * the chance and count towards the hard pity of that level, and survive a downgrade. A piece upgraded with the
	 * first build of 1.39.0 may still have one {@code Stacks} counter: it counts as failures of its next level.
	 */
	public static int getFails(ItemStack stack, int targetLevel) {
		NbtCompound gear = stack.getSubNbt(KEY);
		if (gear == null) {
			return 0;
		}
		if (gear.contains(FAILS)) {
			return Math.max(0, gear.getCompound(FAILS).getInt(Integer.toString(targetLevel)));
		}
		return targetLevel == getLevel(stack) + 1 ? Math.max(0, gear.getInt(STACKS)) : 0;
	}

	public static void setFails(ItemStack stack, int targetLevel, int fails) {
		NbtCompound gear = stack.getOrCreateSubNbt(KEY);
		NbtCompound all = gear.contains(FAILS) ? gear.getCompound(FAILS) : migratedFails(stack, gear);
		gear.remove(STACKS);
		if (fails <= 0) {
			all.remove(Integer.toString(targetLevel));
		} else {
			all.putInt(Integer.toString(targetLevel), fails);
		}
		if (all.isEmpty()) {
			gear.remove(FAILS);
		} else {
			gear.put(FAILS, all);
		}
	}

	/** Every level with saved failures (level → failures), lowest level first. */
	public static java.util.SortedMap<Integer, Integer> allFails(ItemStack stack) {
		java.util.SortedMap<Integer, Integer> out = new java.util.TreeMap<>();
		NbtCompound gear = stack.getSubNbt(KEY);
		if (gear == null) {
			return out;
		}
		NbtCompound all = gear.contains(FAILS) ? gear.getCompound(FAILS) : migratedFails(stack, gear);
		for (String key : all.getKeys()) {
			try {
				int fails = all.getInt(key);
				if (fails > 0) {
					out.put(Integer.parseInt(key), fails);
				}
			} catch (NumberFormatException ignored) {
				// not a level
			}
		}
		return out;
	}

	private static NbtCompound migratedFails(ItemStack stack, NbtCompound gear) {
		NbtCompound all = new NbtCompound();
		int stacks = gear.getInt(STACKS);
		if (stacks > 0) {
			all.putInt(Integer.toString(getLevel(stack) + 1), stacks);
		}
		return all;
	}

	/**
	 * How a level is shown (fase 33): {@code +N}, or the name of the level in the lang file when it has one
	 * ({@code gear.dungeonmanager.level.11} = PRI … {@code .15} = PEN).
	 */
	public static Text levelLabel(int level) {
		return Text.translatableWithFallback("gear.dungeonmanager.level." + level, "+" + level);
	}
}
