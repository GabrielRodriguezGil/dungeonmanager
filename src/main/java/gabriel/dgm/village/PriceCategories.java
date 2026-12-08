package gabriel.dgm.village;

import java.util.List;
import java.util.Locale;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MiningToolItem;
import net.minecraft.item.PotionItem;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Market categories of the Prices tab (phase 34d). What each class of NPC buys (34e) goes by category; "fine_"
 * categories are the expensive ones the upper class and veteran adventurers look for. The guess from the item type
 * can be changed per item.
 */
public final class PriceCategories {
	public static final List<String> ALL = List.of("food", "fine_food", "wine", "fine_wine", "potion", "fine_potion",
		"weapon", "fine_weapon", "armor", "fine_armor", "tool", "other");

	private PriceCategories() {
	}

	public static String of(Item item) {
		String id = Registries.ITEM.getId(item).toString();
		String set = VillageManager.get().data().categories().get(id);
		return set != null && ALL.contains(set) ? set : guess(item);
	}

	public static String guess(Item item) {
		Identifier id = Registries.ITEM.getId(item);
		String path = id.getPath().toLowerCase(Locale.ROOT);
		if (id.getNamespace().equals("vinery") || path.contains("wine")) {
			return "wine";
		}
		if (item instanceof PotionItem) {
			return "potion";
		}
		if (item.isFood() || id.getNamespace().equals("farmersdelight")) {
			return item.getFoodComponent() != null && item.getFoodComponent().getHunger() >= 8 ? "fine_food" : "food";
		}
		if (item instanceof ArmorItem) {
			return "armor";
		}
		if (item instanceof RangedWeaponItem || path.contains("staff") || path.contains("bow")) {
			return "weapon";
		}
		if (item instanceof MiningToolItem) {
			return "tool";
		}
		if (new ItemStack(item).getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(EntityAttributes.GENERIC_ATTACK_DAMAGE)) {
			return "weapon";
		}
		return "other";
	}
}
