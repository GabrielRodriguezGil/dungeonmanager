package gabriel.dgm.items.gear.weapons;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import gabriel.dgm.items.gear.DungeonGear;
import gabriel.dgm.items.gear.GearData;
import gabriel.dgm.items.gear.GearDurability;
import gabriel.dgm.items.gear.GearTooltip;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearStats;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ShieldItem;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A shield of the dungeon (fase 39). It blocks like the vanilla shield (it is a {@link ShieldItem}, so the game, the
 * player pose and the combat mods treat it as one) and works from the off hand: its stats ({@link GearRegistry#statsAt},
 * base plus upgrade level) only count there. It wears with the mod's own durability ({@link GearDurability}): 1 per
 * blocked hit ({@link GearDurability#onAllowDamage}). Vanilla sees it as not damageable ({@code maxDamage} 0), so
 * Mending, Unbreaking and the vanilla anvil cannot touch it, and the vanilla shield damage never applies.
 * <p>
 * With it in the off hand the player can taunt the mobs of the mod ({@link gabriel.dgm.mobs.combat.Taunt}).
 * <p>
 * In the hands it is drawn by GeckoLib ({@code geo/item/<id>.geo.json}); the client fills {@link #RENDERER_FACTORY}.
 */
public class DungeonShieldItem extends ShieldItem implements GeoItem, DungeonGear {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	/** Stats of a shield in the off hand. */
	private static final UUID STATS_UUID = UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10040");
	/** Set by the client: gives GeckoLib the render provider of a shield. Null on a dedicated server. */
	public static BiConsumer<DungeonShieldItem, Consumer<Object>> RENDERER_FACTORY;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);

	public DungeonShieldItem(Settings settings) {
		super(settings);
	}

	@Override
	public EquipmentSlot gearSlot() {
		return EquipmentSlot.OFFHAND;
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
		if (slot != EquipmentSlot.OFFHAND || gear == null) {
			return ImmutableMultimap.of();
		}
		ImmutableMultimap.Builder<EntityAttribute, EntityAttributeModifier> builder = ImmutableMultimap.builder();
		for (Map.Entry<String, Double> stat : GearRegistry.statsAt(gear, GearData.getLevel(stack)).entrySet()) {
			EntityAttribute attribute = GearStats.attribute(stat.getKey());
			if (attribute == null || stat.getValue() == 0.0D) {
				continue;
			}
			builder.put(attribute, new EntityAttributeModifier(STATS_UUID, "Dungeon shield " + stat.getKey(),
				stat.getValue(), GearStats.operation(stat.getKey())));
		}
		return builder.build();
	}

	/** Only the mana anvil repairs it. */
	@Override
	public boolean canRepair(ItemStack stack, ItemStack ingredient) {
		return false;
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
	/** Its own name, never the vanilla banner-shield key. */
	@Override
	public String getTranslationKey(ItemStack stack) {
		return getTranslationKey();
	}

	@Override
	public Text getName(ItemStack stack) {
		return GearTooltip.name(super.getName(stack), this, stack);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		GearTooltip.append(this, stack, tooltip);
		tooltip.add(Text.translatable("gear.dungeonmanager.taunt_hint").formatted(Formatting.RED));
		tooltip.add(Text.translatable("gear.dungeonmanager.taunt_hint2").formatted(Formatting.RED));
		tooltip.add(Text.translatable("gear.dungeonmanager.taunt_key").formatted(Formatting.DARK_GRAY));
	}
}
