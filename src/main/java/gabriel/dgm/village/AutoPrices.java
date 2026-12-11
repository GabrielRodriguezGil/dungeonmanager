package gabriel.dgm.village;

import java.util.Map;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.LingeringPotionItem;
import net.minecraft.item.SplashPotionItem;
import net.minecraft.potion.PotionUtil;
import net.minecraft.registry.Registries;

/**
 * Automatic reference prices (phase 35b), in the smallest coin, for every item without a price set by hand in the
 * Prices tab. Only market goods get one (food, wine, potions, weapons, armour, tools); blocks and the rest stay without
 * price, so NPCs never buy them. The same code runs on the client (Prices tab) and the server.
 * <ul>
 * <li>Mod gear: the coins its mana forge recipe charges.</li>
 * <li>Food: 50 × hunger × (1 + 2 × saturation); Farmer's Delight dishes × 1.5.</li>
 * <li>Wine: 2 000, the special Vinery wines 10 000, juices 600.</li>
 * <li>Potions: 300 without effects, else 3 000 per effect level and per 3 minutes; splash × 1.2, lingering × 1.5.</li>
 * <li>Weapons, armour and tools: by durability, damage, protection and toughness; fireproof gear (netherite) × 3.</li>
 * </ul>
 */
public final class AutoPrices {
	private AutoPrices() {
	}

	/** Automatic price of a stack, or -1 when it has none. {@code forgeCosts}: result item id → forge coins. */
	public static long of(ItemStack stack, Map<String, Long> forgeCosts) {
		if (stack.isEmpty()) {
			return -1L;
		}
		Item item = stack.getItem();
		String id = Registries.ITEM.getId(item).toString();
		Long forge = forgeCosts.get(id);
		if (forge != null && forge > 0L) {
			return forge;
		}
		String cat = PriceCategories.guess(item);
		double v = switch (cat) {
			case "food", "fine_food" -> food(item, id);
			case "wine" -> PriceCategories.isJuice(id) ? 600.0D : 2_000.0D;
			case "fine_wine" -> 10_000.0D;
			case "potion", "fine_potion" -> potion(stack);
			case "weapon", "fine_weapon" -> weapon(stack);
			case "armor", "fine_armor" -> armor(item);
			case "tool" -> tool(stack);
			default -> -1.0D;
		};
		if (v <= 0.0D) {
			return -1L;
		}
		if (item.isFireproof() && !cat.contains("food") && !cat.contains("wine") && !cat.contains("potion")) {
			v *= 3.0D;
		}
		return round(v);
	}

	private static long round(double v) {
		if (v < 100.0D) {
			return Math.max(1L, Math.round(v));
		}
		long step = v < 10_000.0D ? 10L : v < 100_000.0D ? 100L : 1_000L;
		return Math.round(v / step) * step;
	}

	private static double food(Item item, String id) {
		FoodComponent f = item.getFoodComponent();
		if (f == null || f.getHunger() <= 0) {
			return -1.0D;
		}
		double v = 50.0D * f.getHunger() * (1.0D + 2.0D * f.getSaturationModifier());
		if (id.startsWith("farmersdelight:") || id.contains("delight")) {
			v *= 1.5D;
		}
		return v;
	}

	private static double potion(ItemStack stack) {
		double v = 0.0D;
		for (StatusEffectInstance e : PotionUtil.getPotionEffects(stack)) {
			double minutes3 = Math.max(1.0D, e.getDuration() / 3_600.0D);
			v += 3_000.0D * (e.getAmplifier() + 1) * (e.getEffectType().isInstant() ? 1.0D : minutes3);
		}
		if (v <= 0.0D) {
			v = 300.0D;
		}
		if (stack.getItem() instanceof LingeringPotionItem) {
			v *= 1.5D;
		} else if (stack.getItem() instanceof SplashPotionItem) {
			v *= 1.2D;
		}
		return v;
	}

	private static double attackDamage(ItemStack stack) {
		double d = 0.0D;
		for (EntityAttributeModifier m : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(EntityAttributes.GENERIC_ATTACK_DAMAGE)) {
			if (m.getOperation() == EntityAttributeModifier.Operation.ADDITION) {
				d += m.getValue();
			}
		}
		return Math.max(0.0D, d + 1.0D);
	}

	private static double weapon(ItemStack stack) {
		int durability = stack.getItem().getMaxDamage();
		return 20.0D * Math.max(60, durability) + 400.0D * attackDamage(stack);
	}

	private static double tool(ItemStack stack) {
		int durability = stack.getItem().getMaxDamage();
		return 10.0D * Math.max(60, durability) + 200.0D * attackDamage(stack);
	}

	private static double armor(Item item) {
		if (!(item instanceof ArmorItem a)) {
			return -1.0D;
		}
		return 15.0D * Math.max(50, item.getMaxDamage()) + 600.0D * a.getProtection() + 2_000.0D * a.getToughness();
	}
}
