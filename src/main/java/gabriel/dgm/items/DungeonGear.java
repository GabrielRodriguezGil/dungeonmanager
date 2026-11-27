package gabriel.dgm.items;

import org.jetbrains.annotations.Nullable;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

/**
 * A piece of dungeon gear the mana forge makes and the mana anvil upgrades and repairs: the armor pieces
 * ({@link DungeonArmorItem}) and the weapons ({@link DungeonWeaponItem}, from fase 26; {@link DungeonBowItem}, fase 28;
 * {@link DungeonStaffItem}, fase 29).
 */
public interface DungeonGear {
	/** The slot the piece works in: its armor slot, or the main hand for a weapon. */
	EquipmentSlot gearSlot();

	/** The slot of a stack of dungeon gear, or null if it is not dungeon gear. */
	@Nullable
	static EquipmentSlot slotOf(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem() instanceof DungeonGear gear ? gear.gearSlot() : null;
	}
}
