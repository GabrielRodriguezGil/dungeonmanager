package gabriel.dgm.items.gear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.armor.DungeonArmorItem;
import gabriel.dgm.items.gear.armor.DungeonArmorMaterial;
import gabriel.dgm.items.gear.stats.MagicSchool;
import gabriel.dgm.items.gear.weapons.DungeonBowItem;
import gabriel.dgm.items.gear.weapons.DungeonShieldItem;
import gabriel.dgm.items.gear.weapons.DungeonStaffItem;
import gabriel.dgm.items.gear.weapons.DungeonWeaponItem;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

/**
 * Dungeon gear (armor and weapons), made in the mana forge. Ids: {@code <class>_t<tier>_<piece>}. Stats in
 * {@code data/dungeonmanager/dungeon_gear/}, recipes in {@code data/dungeonmanager/mana_forge/}.
 */
public final class GearItems {
	private static final List<Item> ALL = new ArrayList<>();

	// Tank, floors 1–5 (fase 25a)
	public static final DungeonArmorItem TANK_T1_HELMET = armor("tank_t1_helmet", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem TANK_T1_CHESTPLATE = armor("tank_t1_chestplate", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem TANK_T1_LEGGINGS = armor("tank_t1_leggings", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem TANK_T1_BOOTS = armor("tank_t1_boots", DungeonArmorMaterial.TANK_T1, ArmorItem.Type.BOOTS);
	// Tank weapons (fase 39): a one-handed hammer that barely hurts and a shield for the off hand that taunts
	public static final DungeonWeaponItem TANK_T1_HAMMER = weapon("tank_t1_hammer", 15);
	public static final DungeonShieldItem TANK_T1_SHIELD = shield("tank_t1_shield");

	// Warrior, floors 1–5 (fase 26): "Goblin Hunter"
	public static final DungeonArmorItem WARRIOR_T1_HELMET = armor("warrior_t1_helmet", DungeonArmorMaterial.WARRIOR_T1, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem WARRIOR_T1_CHESTPLATE = armor("warrior_t1_chestplate", DungeonArmorMaterial.WARRIOR_T1, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem WARRIOR_T1_LEGGINGS = armor("warrior_t1_leggings", DungeonArmorMaterial.WARRIOR_T1, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem WARRIOR_T1_BOOTS = armor("warrior_t1_boots", DungeonArmorMaterial.WARRIOR_T1, ArmorItem.Type.BOOTS);
	public static final DungeonWeaponItem WARRIOR_T1_GREATSWORD = weapon("warrior_t1_greatsword", 15);

	// Assassin, floors 1–5 (fase 27): "Cave Shadow"
	public static final DungeonArmorItem ASSASSIN_T1_HELMET = armor("assassin_t1_helmet", DungeonArmorMaterial.ASSASSIN_T1, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem ASSASSIN_T1_CHESTPLATE = armor("assassin_t1_chestplate", DungeonArmorMaterial.ASSASSIN_T1, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem ASSASSIN_T1_LEGGINGS = armor("assassin_t1_leggings", DungeonArmorMaterial.ASSASSIN_T1, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem ASSASSIN_T1_BOOTS = armor("assassin_t1_boots", DungeonArmorMaterial.ASSASSIN_T1, ArmorItem.Type.BOOTS);
	public static final DungeonWeaponItem ASSASSIN_T1_TWIN_BLADES = weapon("assassin_t1_twin_blades", 15);

	// Ranger, floors 1–5 (fase 28): "Thicket Stalker"
	public static final DungeonArmorItem RANGER_T1_HELMET = armor("ranger_t1_helmet", DungeonArmorMaterial.RANGER_T1, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem RANGER_T1_CHESTPLATE = armor("ranger_t1_chestplate", DungeonArmorMaterial.RANGER_T1, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem RANGER_T1_LEGGINGS = armor("ranger_t1_leggings", DungeonArmorMaterial.RANGER_T1, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem RANGER_T1_BOOTS = armor("ranger_t1_boots", DungeonArmorMaterial.RANGER_T1, ArmorItem.Type.BOOTS);
	public static final DungeonBowItem RANGER_T1_LONGBOW = bow("ranger_t1_longbow");

	// Mage, floors 1–5 (fase 29): "Cluster Sorcerer"
	public static final DungeonArmorItem MAGE_T1_HELMET = armor("mage_t1_helmet", DungeonArmorMaterial.MAGE_T1, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem MAGE_T1_CHESTPLATE = armor("mage_t1_chestplate", DungeonArmorMaterial.MAGE_T1, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem MAGE_T1_LEGGINGS = armor("mage_t1_leggings", DungeonArmorMaterial.MAGE_T1, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem MAGE_T1_BOOTS = armor("mage_t1_boots", DungeonArmorMaterial.MAGE_T1, ArmorItem.Type.BOOTS);
	public static final DungeonStaffItem MAGE_T1_STAFF = staff("mage_t1_staff", MagicSchool.ARCANE);

	// Frost and fire mages, floors 1–5 (1.55.0): the arcane set with another school, same recipes and stats
	public static final DungeonArmorItem MAGE_T1_FROST_HELMET = armor("mage_t1_frost_helmet", DungeonArmorMaterial.MAGE_T1_FROST, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem MAGE_T1_FROST_CHESTPLATE = armor("mage_t1_frost_chestplate", DungeonArmorMaterial.MAGE_T1_FROST, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem MAGE_T1_FROST_LEGGINGS = armor("mage_t1_frost_leggings", DungeonArmorMaterial.MAGE_T1_FROST, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem MAGE_T1_FROST_BOOTS = armor("mage_t1_frost_boots", DungeonArmorMaterial.MAGE_T1_FROST, ArmorItem.Type.BOOTS);
	public static final DungeonStaffItem MAGE_T1_FROST_STAFF = staff("mage_t1_frost_staff", MagicSchool.FROST);
	public static final DungeonArmorItem MAGE_T1_FIRE_HELMET = armor("mage_t1_fire_helmet", DungeonArmorMaterial.MAGE_T1_FIRE, ArmorItem.Type.HELMET);
	public static final DungeonArmorItem MAGE_T1_FIRE_CHESTPLATE = armor("mage_t1_fire_chestplate", DungeonArmorMaterial.MAGE_T1_FIRE, ArmorItem.Type.CHESTPLATE);
	public static final DungeonArmorItem MAGE_T1_FIRE_LEGGINGS = armor("mage_t1_fire_leggings", DungeonArmorMaterial.MAGE_T1_FIRE, ArmorItem.Type.LEGGINGS);
	public static final DungeonArmorItem MAGE_T1_FIRE_BOOTS = armor("mage_t1_fire_boots", DungeonArmorMaterial.MAGE_T1_FIRE, ArmorItem.Type.BOOTS);
	public static final DungeonStaffItem MAGE_T1_FIRE_STAFF = staff("mage_t1_fire_staff", MagicSchool.FIRE);

	private static DungeonShieldItem shield(String id) {
		DungeonShieldItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new DungeonShieldItem(new FabricItemSettings().maxCount(1).rarity(Rarity.EPIC)));
		ALL.add(item);
		return item;
	}

	private static DungeonStaffItem staff(String id, MagicSchool school) {
		DungeonStaffItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new DungeonStaffItem(school, new FabricItemSettings().maxCount(1).rarity(Rarity.EPIC)));
		ALL.add(item);
		return item;
	}

	private static DungeonBowItem bow(String id) {
		DungeonBowItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new DungeonBowItem(new FabricItemSettings().maxCount(1).rarity(Rarity.EPIC)));
		ALL.add(item);
		return item;
	}

	private static DungeonWeaponItem weapon(String id, int enchantability) {
		DungeonWeaponItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new DungeonWeaponItem(enchantability, new FabricItemSettings().rarity(Rarity.EPIC)));
		ALL.add(item);
		return item;
	}

	private static DungeonArmorItem armor(String id, DungeonArmorMaterial material, ArmorItem.Type type) {
		DungeonArmorItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new DungeonArmorItem(material, type, new FabricItemSettings().rarity(Rarity.EPIC)));
		ALL.add(item);
		return item;
	}

	public static List<Item> all() {
		return Collections.unmodifiableList(ALL);
	}

	/** Forces the class to load, which registers the items. */
	public static void register() {
	}

	private GearItems() {
	}
}
