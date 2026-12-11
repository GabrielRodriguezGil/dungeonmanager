package gabriel.dgm.items.gear.weapons;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import gabriel.dgm.items.gear.DungeonGear;
import gabriel.dgm.items.gear.GearData;
import gabriel.dgm.items.gear.GearDurability;
import gabriel.dgm.items.gear.GearTooltip;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearStats;
import org.jetbrains.annotations.Nullable;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.recipe.Ingredient;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A melee weapon of the dungeon (fase 26). Like {@link gabriel.dgm.items.gear.armor.DungeonArmorItem}, its stats come from the datapack
 * ({@link GearRegistry#statsAt}: base plus upgrade level) and it wears with the mod's own durability
 * ({@link GearDurability}): 1 per hit dealt, at most 1 per tick (Better Combat may hit several targets at once).
 * <p>
 * It is a {@link SwordItem} so that sword enchantments (Sharpness…) and the combat mods recognise it, but with a tool
 * material of durability 0: vanilla sees it as not damageable, so Mending and the vanilla anvil cannot repair it.
 * The damage and speed go on the vanilla modifier UUIDs, so the vanilla tooltip shows the total ("13 Attack Damage",
 * the JSON holding 12 on top of the player's base 1).
 * <p>
 * In the hand it is drawn by GeckoLib ({@code geo/item/<id>.geo.json}); the client fills {@link #RENDERER_FACTORY}.
 */
public class DungeonWeaponItem extends SwordItem implements GeoItem, DungeonGear {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	/** Other stats of a weapon (health, regeneration…) in the main hand. */
	private static final UUID EXTRA_UUID = UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10010");
	/** Set by the client: gives GeckoLib the render provider of a weapon. Null on a dedicated server. */
	public static BiConsumer<DungeonWeaponItem, Consumer<Object>> RENDERER_FACTORY;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);

	public DungeonWeaponItem(int enchantability, Settings settings) {
		super(new Material(enchantability), 0, 0.0F, settings);
	}

	@Override
	public EquipmentSlot gearSlot() {
		return EquipmentSlot.MAINHAND;
	}

	// ------------------------------------------------------------------------------------------------ GeckoLib
	@Override
	public void createRenderer(Consumer<Object> consumer) {
		if (RENDERER_FACTORY != null) {
			RENDERER_FACTORY.accept(this, consumer);
		}
	}

	@Override
	public Supplier<Object> getRenderProvider() {
		return renderProvider;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "idle", 10, state -> state.setAndContinue(IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	// ------------------------------------------------------------------------------------------------ stats
	/** Vanilla path without the stack: no stats (the stack-aware overload below is the one the game uses). */
	@Override
	public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
		return ImmutableMultimap.of();
	}

	@Override
	public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
		GearStats gear = GearRegistry.stats(this);
		if (slot != EquipmentSlot.MAINHAND || gear == null) {
			return ImmutableMultimap.of();
		}
		ImmutableMultimap.Builder<EntityAttribute, EntityAttributeModifier> builder = ImmutableMultimap.builder();
		for (Map.Entry<String, Double> stat : GearRegistry.statsAt(gear, GearData.getLevel(stack)).entrySet()) {
			EntityAttribute attribute = GearStats.attribute(stat.getKey());
			if (attribute == null || stat.getValue() == 0.0D) {
				continue;
			}
			UUID uuid = switch (stat.getKey()) {
				case "attack_damage" -> ATTACK_DAMAGE_MODIFIER_ID;
				case "attack_speed" -> ATTACK_SPEED_MODIFIER_ID;
				default -> EXTRA_UUID;
			};
			builder.put(attribute, new EntityAttributeModifier(uuid, "Dungeon weapon " + stat.getKey(),
				stat.getValue(), GearStats.operation(stat.getKey())));
		}
		return builder.build();
	}

	/** A hit that landed: wears the weapon (vanilla would damage the stack here; it is not damageable). */
	@Override
	public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker instanceof ServerPlayerEntity player) {
			GearDurability.onWeaponHit(player, stack);
		}
		return true;
	}

	// ------------------------------------------------------------------------------------------------ durability
	@Override
	public boolean isItemBarVisible(ItemStack stack) {
		return GearDurability.isWorn(stack);
	}

	@Override
	public int getItemBarStep(ItemStack stack) {
		return GearDurability.barStep(stack);
	}

	@Override
	public int getItemBarColor(ItemStack stack) {
		return GearDurability.barColor(stack);
	}

	// ------------------------------------------------------------------------------------------------ name and tooltip
	@Override
	public Text getName(ItemStack stack) {
		return GearTooltip.name(super.getName(stack), this, stack);
	}

	public int upgradeLevel(ItemStack stack) {
		return GearTooltip.upgradeLevel(this, stack);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		GearTooltip.append(this, stack, tooltip);
	}

	/** Tool material without durability, damage or repair item: everything comes from the datapack. */
	private record Material(int enchantability) implements ToolMaterial {
		@Override
		public int getDurability() {
			return 0;
		}

		@Override
		public float getMiningSpeedMultiplier() {
			return 1.0F;
		}

		@Override
		public float getAttackDamage() {
			return 0.0F;
		}

		@Override
		public int getMiningLevel() {
			return 0;
		}

		@Override
		public int getEnchantability() {
			return enchantability;
		}

		@Override
		public Ingredient getRepairIngredient() {
			return Ingredient.EMPTY;
		}
	}
}
