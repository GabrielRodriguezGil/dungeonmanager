package gabriel.dgm.village.shop;

import java.util.Locale;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** The five shop displays (phase 34c) and what each one takes. */
public enum ShopKind {
	MANNEQUIN("mannequin", 4),
	SWORD_RACK("sword_rack", 3),
	WALL_RACK("wall_rack", 3),
	SHELF("shelf", 9),
	BOTTLE_RACK("bottle_rack", 9);

	public static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	public final String id;
	public final int offers;

	ShopKind(String id, int offers) {
		this.id = id;
		this.offers = offers;
	}

	/** Whether this display takes the item in offer slot {@code slot}. */
	public boolean accepts(ItemStack stack, int slot) {
		if (stack.isEmpty()) {
			return false;
		}
		Identifier id = Registries.ITEM.getId(stack.getItem());
		String path = id.getPath().toLowerCase(Locale.ROOT);
		return switch (this) {
			case MANNEQUIN -> stack.getItem() instanceof ArmorItem armor && slot >= 0 && slot < 4
				&& armor.getSlotType() == ARMOR_SLOTS[slot];
			case SWORD_RACK -> !isRanged(stack, path)
				&& stack.getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(EntityAttributes.GENERIC_ATTACK_DAMAGE);
			case WALL_RACK -> isRanged(stack, path);
			case SHELF -> stack.getItem().isFood() || id.getNamespace().equals("farmersdelight");
			case BOTTLE_RACK -> stack.getItem() instanceof PotionItem || id.getNamespace().equals("vinery")
				|| path.contains("wine") || path.contains("potion") || path.contains("flask") || path.contains("bottle");
		};
	}

	private static boolean isRanged(ItemStack stack, String path) {
		return stack.getItem() instanceof RangedWeaponItem || path.contains("bow") || path.contains("staff")
			|| path.contains("wand") || path.contains("scepter");
	}
}
