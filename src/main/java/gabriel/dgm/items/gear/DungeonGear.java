package gabriel.dgm.items.gear;

import org.jetbrains.annotations.Nullable;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

/**
 * A piece of dungeon gear the mana forge makes and the mana anvil upgrades and repairs: the armor pieces
 * ({@link gabriel.dgm.items.gear.armor.DungeonArmorItem}) and the weapons ({@link gabriel.dgm.items.gear.weapons.DungeonWeaponItem}, from fase 26; {@link gabriel.dgm.items.gear.weapons.DungeonBowItem}, fase 28;
 * {@link gabriel.dgm.items.gear.weapons.DungeonStaffItem}, fase 29).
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
