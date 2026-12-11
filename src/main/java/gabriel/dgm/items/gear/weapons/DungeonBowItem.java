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
import gabriel.dgm.items.gear.stats.ModAttributes;
import org.jetbrains.annotations.Nullable;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ArrowItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A bow of the dungeon (fase 28). Its arrows deal the player's ranged damage at full draw
 * ({@link ModAttributes#rangedDamage}: {@code ranged_weapon:damage} in Prominence, with the talents, jewelry and other
 * gear of the modpack; the mod's own attribute elsewhere), scaled by the draw as vanilla does with the arrow speed.
 * Stats from the datapack ({@link GearRegistry#statsAt}), durability of the mod ({@link GearDurability}): 1 per arrow
 * shot.
 * <p>
 * It is a {@link BowItem} so that the bow enchantments (Power, Flame, Punch, Infinity) and other mods recognise it, but
 * {@link #onStoppedUsing} is the mod's own and never calls {@code super}: the vanilla shot is reproduced and the arrow
 * damage is set from the attribute. That way the injections other mods make into {@code BowItem.onStoppedUsing} (in
 * Prominence, Ranged Weapon API rescales the arrow with its own attribute) do not run for this bow, and the damage is
 * applied once. Not damageable for vanilla (no {@code maxDamage}): no Mending, no vanilla anvil repair.
 * <p>
 * In the hand it is drawn by GeckoLib ({@code geo/item/<id>.geo.json}); the client fills {@link #RENDERER_FACTORY}
 * and bends the bow with the draw.
 */
public class DungeonBowItem extends BowItem implements GeoItem, DungeonGear {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	/** Stats of a bow in the main hand (ranged damage and any other). */
	private static final UUID STATS_UUID = UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10020");
	/** Vanilla arrow speed at full draw: the damage set on the arrow is divided by it. */
	private static final float FULL_SPEED = 3.0F;
	/** Set by the client: gives GeckoLib the render provider of a bow. Null on a dedicated server. */
	public static BiConsumer<DungeonBowItem, Consumer<Object>> RENDERER_FACTORY;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);

	public DungeonBowItem(Settings settings) {
		super(settings);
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
	/** Vanilla path without the stack: no stats (also drops what other mods add to every ranged weapon). */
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
			builder.put(attribute, new EntityAttributeModifier(STATS_UUID, "Dungeon bow " + stat.getKey(),
				stat.getValue(), GearStats.operation(stat.getKey())));
		}
		return builder.build();
	}

	/** Ranged damage of the bow alone (base plus upgrade level), for a bow shot from the off hand. */
	private double ownRangedDamage(ItemStack stack) {
		GearStats gear = GearRegistry.stats(this);
		if (gear == null) {
			return 0.0D;
		}
		Double value = GearRegistry.statsAt(gear, GearData.getLevel(stack)).get("ranged_damage");
		return value == null ? 0.0D : value;
	}

	// ------------------------------------------------------------------------------------------------ shooting
	/** The vanilla shot ({@code BowItem#onStoppedUsing}) with the arrow damage of the mod. Never calls super. */
	@Override
	public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
		if (!(user instanceof PlayerEntity player)) {
			return;
		}
		boolean creative = player.getAbilities().creativeMode;
		boolean infinite = creative || EnchantmentHelper.getLevel(Enchantments.INFINITY, stack) > 0;
		ItemStack ammo = player.getProjectileType(stack);
		if (ammo.isEmpty() && !infinite) {
			return;
		}
		if (ammo.isEmpty()) {
			ammo = new ItemStack(Items.ARROW);
		}
		float pull = getPullProgress(getMaxUseTime(stack) - remainingUseTicks);
		if (pull < 0.1F) {
			return;
		}
		boolean freeArrow = infinite && ammo.isOf(Items.ARROW);
		if (!world.isClient) {
			ArrowItem arrowItem = (ArrowItem) (ammo.getItem() instanceof ArrowItem ? ammo.getItem() : Items.ARROW);
			PersistentProjectileEntity arrow = arrowItem.createArrow(world, ammo, player);
			arrow.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, pull * FULL_SPEED, 1.0F);
			if (pull == 1.0F) {
				arrow.setCritical(true);
			}
			double damage = player.getAttributeValue(ModAttributes.rangedDamage());
			if (player.getMainHandStack() != stack) {
				damage += ownRangedDamage(stack);
			}
			if (damage > 0.0D) {
				// Vanilla hit damage = arrow speed (pull × 3) × damage: at full draw the arrow deals the attribute.
				arrow.setDamage(damage / FULL_SPEED);
			}
			int power = EnchantmentHelper.getLevel(Enchantments.POWER, stack);
			if (power > 0) {
				arrow.setDamage(arrow.getDamage() + power * 0.5D + 0.5D);
			}
			int punch = EnchantmentHelper.getLevel(Enchantments.PUNCH, stack);
			if (punch > 0) {
				arrow.setPunch(punch);
			}
			if (EnchantmentHelper.getLevel(Enchantments.FLAME, stack) > 0) {
				arrow.setOnFireFor(100);
			}
			if (freeArrow || creative && (ammo.isOf(Items.SPECTRAL_ARROW) || ammo.isOf(Items.TIPPED_ARROW))) {
				arrow.pickupType = PersistentProjectileEntity.PickupPermission.CREATIVE_ONLY;
			}
			world.spawnEntity(arrow);
			if (player instanceof ServerPlayerEntity serverPlayer) {
				GearDurability.onRangedShot(serverPlayer, stack);
			}
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_ARROW_SHOOT,
			SoundCategory.PLAYERS, 1.0F, 1.0F / (world.getRandom().nextFloat() * 0.4F + 1.2F) + pull * 0.5F);
		if (!freeArrow && !creative) {
			ammo.decrement(1);
			if (ammo.isEmpty()) {
				player.getInventory().removeOne(ammo);
			}
		}
		player.incrementStat(Stats.USED.getOrCreateStat(this));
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

	@Override
	public int getEnchantability() {
		return 15;
	}

	// ------------------------------------------------------------------------------------------------ name and tooltip
	@Override
	public Text getName(ItemStack stack) {
		return GearTooltip.name(super.getName(stack), this, stack);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		GearTooltip.append(this, stack, tooltip);
	}
}
