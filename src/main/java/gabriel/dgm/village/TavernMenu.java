package gabriel.dgm.village;

import java.util.List;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/**
 * The medieval menu of the tavern (phase 34b2). Everything is eaten or drunk on the spot: the player never gets an
 * item, so the tavern cannot be used to buy cheap and resell. Prices are in the smallest coin; the defaults (set in
 * the economy phase, 35b: a cheap treat, not a big coin sink) can be changed in the Prices tab ("tavern:&lt;id&gt;").
 */
public final class TavernMenu {
	public record Effect(StatusEffect effect, int ticks, int amplifier) {
	}

	public record Dish(String id, boolean drink, Item icon, long defaultPrice, int food, float saturation, List<Effect> effects) {
		public String priceKey() {
			return "tavern:" + id;
		}

		public ItemStack stack() {
			return new ItemStack(icon);
		}
	}

	public static final List<Dish> MENU = List.of(
		new Dish("water", true, Items.POTION, 6L, 0, 0.0F, List.of()),
		new Dish("beer", true, Items.HONEY_BOTTLE, 300L, 1, 0.1F,
			List.of(new Effect(StatusEffects.STRENGTH, 1200, 0), new Effect(StatusEffects.NAUSEA, 100, 0))),
		new Dish("mead", true, Items.HONEY_BOTTLE, 500L, 1, 0.1F, List.of(new Effect(StatusEffects.SPEED, 1200, 0))),
		new Dish("cider", true, Items.APPLE, 300L, 1, 0.1F, List.of(new Effect(StatusEffects.HASTE, 1200, 0))),
		new Dish("wine", true, Items.POTION, 1000L, 1, 0.1F, List.of(new Effect(StatusEffects.RESISTANCE, 2400, 0))),
		new Dish("spirits", true, Items.GLASS_BOTTLE, 1500L, 0, 0.0F,
			List.of(new Effect(StatusEffects.REGENERATION, 200, 0), new Effect(StatusEffects.NAUSEA, 200, 0))),
		new Dish("bread_cheese", false, Items.BREAD, 200L, 6, 0.6F, List.of()),
		new Dish("porridge", false, Items.MUSHROOM_STEW, 500L, 6, 0.6F, List.of(new Effect(StatusEffects.REGENERATION, 100, 0))),
		new Dish("onion_soup", false, Items.BEETROOT_SOUP, 300L, 6, 0.6F, List.of(new Effect(StatusEffects.FIRE_RESISTANCE, 600, 0))),
		new Dish("legume_stew", false, Items.MUSHROOM_STEW, 400L, 10, 1.0F, List.of()),
		new Dish("meat_stew", false, Items.RABBIT_STEW, 800L, 8, 0.8F, List.of(new Effect(StatusEffects.SATURATION, 1, 0))),
		new Dish("roast_leg", false, Items.COOKED_CHICKEN, 1000L, 8, 0.8F, List.of(new Effect(StatusEffects.STRENGTH, 300, 0))),
		new Dish("meat_pie", false, Items.PUMPKIN_PIE, 1200L, 12, 0.8F, List.of()),
		new Dish("apple_tart", false, Items.CAKE, 1500L, 8, 0.6F, List.of(new Effect(StatusEffects.ABSORPTION, 600, 0))));

	private TavernMenu() {
	}

	public static long price(Dish dish) {
		Long p = VillageManager.get().data().prices().get(dish.priceKey());
		return p == null || p < 0L ? dish.defaultPrice() : p;
	}

	public static Dish get(int index) {
		return index >= 0 && index < MENU.size() ? MENU.get(index) : null;
	}

	/** Eaten or drunk on the spot. */
	public static void consume(ServerPlayerEntity player, Dish dish) {
		if (dish.food() > 0) {
			player.getHungerManager().add(dish.food(), dish.saturation());
		}
		if (dish.id().equals("water")) {
			player.removeStatusEffect(StatusEffects.NAUSEA);
		}
		for (Effect e : dish.effects()) {
			player.addStatusEffect(new StatusEffectInstance(e.effect(), e.ticks(), e.amplifier()));
		}
		player.getWorld().playSound(null, player.getBlockPos(), dish.drink() ? SoundEvents.ENTITY_GENERIC_DRINK : SoundEvents.ENTITY_PLAYER_BURP,
			SoundCategory.PLAYERS, 0.8F, 1.0F);
	}
}
