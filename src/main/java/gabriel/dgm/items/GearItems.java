package gabriel.dgm.items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.ArmorItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

/**
 * Dungeon gear, made in the mana forge. Ids: {@code <class>_t<tier>_<piece>}. Stats in
 * {@code data/dungeonmanager/dungeon_gear/}, recipes in {@code data/dungeonmanager/mana_forge/}.
 */
public final class GearItems {
	private static final List<DungeonArmorItem> ALL = new ArrayList<>();

	// Tank, floors 1–5 (fase 25a)
	public static final DungeonArmorItem TANK_T1_HELMET = armor("tank_t1_helmet", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem TANK_T1_CHESTPLATE = armor("tank_t1_chestplate", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem TANK_T1_LEGGINGS = armor("tank_t1_leggings", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem TANK_T1_BOOTS = armor("tank_t1_boots", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.BOOTS);

	private static DungeonArmorItem armor(String id, DungeonArmorMaterial material, ArmorItem.Type type) {
		DungeonArmorItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new DungeonArmorItem(material, type, new FabricItemSettings().rarity(Rarity.EPIC)));
		ALL.add(item);
		return item;
	}

	public static List<DungeonArmorItem> all() {
		return Collections.unmodifiableList(ALL);
	}

	/** Forces the class to load, which registers the items. */
	public static void register() {
	}

	private GearItems() {
	}
}
