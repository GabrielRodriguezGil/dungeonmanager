package gabriel.dgm.items;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * Per-stack data of a piece of dungeon gear, in the {@value #KEY} compound of the stack NBT:
 * {@code {dungeonmanager_gear: {Level: 0}}}. Missing data means level 0 (the forge makes pieces at level 0).
 * The anvil of fase 25b will raise the level; the stats of a level come from data, not from the stack.
 */
public final class GearData {
	public static final String KEY = "dungeonmanager_gear";
	public static final String LEVEL = "Level";

	private GearData() {
	}

	public static int getLevel(ItemStack stack) {
		NbtCompound gear = stack.getSubNbt(KEY);
		return gear == null ? 0 : Math.max(0, gear.getInt(LEVEL));
	}

	public static void setLevel(ItemStack stack, int level) {
		stack.getOrCreateSubNbt(KEY).putInt(LEVEL, Math.max(0, level));
	}
}
