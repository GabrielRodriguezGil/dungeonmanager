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

	/** Special Let's Do Vinery wines (rare recipes or aged), the "fine" ones (phase 35b). */
	public static final java.util.Set<String> FINE_WINES = java.util.Set.of("aegis_wine", "bolvar_wine", "bottle_mojang_noir",
		"chenet_wine", "chorus_wine", "clark_wine", "creepers_crush", "cristel_wine", "eiswein", "glowing_wine", "jellie_wine",
		"jo_special_mixture", "lilitu_wine", "magnetic_wine", "mellohi_wine", "noir_wine", "solaris_wine", "stal_wine", "strad_wine",
		"villagers_fright");

	/**
	 * A drink of the wine market: Vinery wines, ciders, mead and juices, or anything with "wine" in its id that is not a
	 * wine rack, a wine box or an empty bottle (phase 35b; before, every Vinery item counted as wine, planks included).
	 */
	public static boolean isDrink(Identifier id) {
		String p = id.getPath();
		if (p.contains("rack") || p.contains("box") || p.equals("wine_bottle") || p.contains("winemaker") || p.contains("barrel")) {
			return false;
		}
		boolean vinery = id.getNamespace().equals("vinery");
		return p.endsWith("_wine") || p.equals("eiswein") || (vinery && (p.contains("cider") || p.equals("mead") || p.contains("juice")
			|| FINE_WINES.contains(p)));
	}

	public static boolean isJuice(String id) {
		return id.contains("juice");
	}

	public static String of(Item item) {
		String id = Registries.ITEM.getId(item).toString();
		String set = VillageManager.get().data().categories().get(id);
		return set != null && ALL.contains(set) ? set : guess(item);
	}

	public static String guess(Item item) {
		Identifier id = Registries.ITEM.getId(item);
		String path = id.getPath().toLowerCase(Locale.ROOT);
		if (isDrink(id)) {
			return FINE_WINES.contains(path) ? "fine_wine" : "wine";
		}
		if (item instanceof PotionItem) {
			return "potion";
		}
		if (item.isFood()) {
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
