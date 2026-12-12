package gabriel.dgm.items.gear.armor;

import gabriel.dgm.DungeonManager;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/**
 * Armor material of a dungeon set. It only gives the worn texture
 * ({@code dungeonmanager:textures/models/armor/<name>_layer_1.png}; Fabric resolves the namespaced name), the
 * enchantability and the equip sound: protection, toughness and knockback are 0 here because every stat of the piece
 * comes from data ({@link gabriel.dgm.items.gear.stats.GearStats}) through {@link DungeonArmorItem#getAttributeModifiers}. No vanilla durability:
 * the pieces wear with the mod's own ({@link gabriel.dgm.items.gear.GearDurability}, fase 25d) and cannot be repaired with an item.
 */
public record DungeonArmorMaterial(String name, int enchantability, SoundEvent equipSound) implements ArmorMaterial {
	public static final DungeonArmorMaterial TANK_T1 = new DungeonArmorMaterial("tank_t1", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE);
	public static final DungeonArmorMaterial WARRIOR_T1 = new DungeonArmorMaterial("warrior_t1", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_CHAIN);
	public static final DungeonArmorMaterial ASSASSIN_T1 = new DungeonArmorMaterial("assassin_t1", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_LEATHER);
	public static final DungeonArmorMaterial RANGER_T1 = new DungeonArmorMaterial("ranger_t1", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_LEATHER);
	public static final DungeonArmorMaterial MAGE_T1 = new DungeonArmorMaterial("mage_t1", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_LEATHER);
	public static final DungeonArmorMaterial MAGE_T1_FROST = new DungeonArmorMaterial("mage_t1_frost", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_LEATHER);
	public static final DungeonArmorMaterial MAGE_T1_FIRE = new DungeonArmorMaterial("mage_t1_fire", 15,
		SoundEvents.ITEM_ARMOR_EQUIP_LEATHER);

	@Override
	public int getDurability(ArmorItem.Type type) {
		return 0;
	}

	@Override
	public int getProtection(ArmorItem.Type type) {
		return 0;
	}

	@Override
	public int getEnchantability() {
		return enchantability;
	}

	@Override
	public SoundEvent getEquipSound() {
		return equipSound;
	}

	@Override
	public Ingredient getRepairIngredient() {
		return Ingredient.EMPTY;
	}

	@Override
	public String getName() {
		return DungeonManager.MOD_ID + ":" + name;
	}

	@Override
	public float getToughness() {
		return 0.0F;
	}

	@Override
	public float getKnockbackResistance() {
		return 0.0F;
	}
}
