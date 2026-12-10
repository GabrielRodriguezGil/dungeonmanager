package gabriel.dgm.items;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * Per-stack data of a piece of dungeon gear, in the {@value #KEY} compound of the stack NBT:
 * {@code {dungeonmanager_gear: {Level: 0, Wear: 0}}}. Missing data means level 0 (the forge makes pieces at level 0)
 * and no wear. The anvil of fase 25b raises the level; the stats of a level come from data, not from the stack.
 * {@code Wear} (fase 25d) is the number of hits already taken, not what is left, so pieces from before 25d load full
 * and a new maximum in the JSON applies at once ({@link GearDurability}).
 */
public final class GearData {
	public static final String KEY = "dungeonmanager_gear";
	public static final String LEVEL = "Level";
	public static final String WEAR = "Wear";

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
}
