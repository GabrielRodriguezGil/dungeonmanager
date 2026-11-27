package gabriel.dgm.items;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import gabriel.dgm.blocks.AnvilCosts;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Language;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A piece of dungeon armor. Its stats are not in the code: they come from {@link GearRegistry} (datapack JSON) and
 * the upgrade level stored in the stack ({@link GearData}, raised by the mana anvil of fase 25b): base stats plus the
 * per-level pack of its class ({@link GearRegistry#statsAt}). Without data for the item it gives nothing (and says so
 * in the tooltip). The level shows as " +N" after the name and as a tooltip line.
 * <p>
 * Worn, it is drawn by GeckoLib ({@code geo/item/armor/<material>.geo.json}); the inventory icon is the pixel-art
 * sprite. The renderer is client only: the client fills {@link #RENDERER_FACTORY} at init, so this class never imports
 * client classes (on a dedicated server the factory stays null and nothing is created).
 */
public class DungeonArmorItem extends ArmorItem implements GeoItem {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	/** Set by the client: gives GeckoLib the render provider of a piece. Null on a dedicated server. */
	public static BiConsumer<DungeonArmorItem, Consumer<Object>> RENDERER_FACTORY;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);
	private final DungeonArmorMaterial dungeonMaterial;
	/** One modifier UUID per slot (the same UUID on different attributes is fine, as in vanilla). */
	private static final Map<EquipmentSlot, UUID> SLOT_UUIDS = Map.of(
		EquipmentSlot.HEAD, UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10001"),
		EquipmentSlot.CHEST, UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10002"),
		EquipmentSlot.LEGS, UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10003"),
		EquipmentSlot.FEET, UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10004"));

	public DungeonArmorItem(DungeonArmorMaterial material, Type type, Settings settings) {
		super(material, type, settings);
		this.dungeonMaterial = material;
	}

	/** The armor material of the piece; its name is also the GeckoLib model ({@code armor/<name>}). */
	public DungeonArmorMaterial getDungeonMaterial() {
		return dungeonMaterial;
	}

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

	/** Vanilla path without the stack: no stats (the stack-aware overload below is the one the game uses). */
	@Override
	public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
		return ImmutableMultimap.of();
	}

	@Override
	public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
		GearStats gear = GearRegistry.stats(this);
		if (slot != getSlotType() || gear == null) {
			return ImmutableMultimap.of();
		}
		UUID uuid = SLOT_UUIDS.get(slot);
		ImmutableMultimap.Builder<EntityAttribute, EntityAttributeModifier> builder = ImmutableMultimap.builder();
		for (Map.Entry<String, Double> stat : GearRegistry.statsAt(gear, GearData.getLevel(stack)).entrySet()) {
			EntityAttribute attribute = GearStats.attribute(stat.getKey());
			if (attribute != null && stat.getValue() != 0.0D) {
				builder.put(attribute, new EntityAttributeModifier(uuid, "Dungeon gear " + stat.getKey(),
					stat.getValue(), EntityAttributeModifier.Operation.ADDITION));
			}
		}
		return builder.build();
	}

	/** Durability bar of the mod (fase 25d): shown once the piece has taken a hit. */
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

	/** The name with the upgrade level: "Goblin Bulwark Helm +4" (nothing at +0). */
	@Override
	public Text getName(ItemStack stack) {
		Text name = super.getName(stack);
		int level = upgradeLevel(stack);
		return level > 0 ? Text.empty().append(name).append(" +" + level) : name;
	}

	/** The level the piece counts as: the stored one, capped to its tier. */
	public int upgradeLevel(ItemStack stack) {
		GearStats gear = GearRegistry.stats(this);
		int level = GearData.getLevel(stack);
		return gear == null ? level : AnvilCosts.clampLevel(gear.tier(), level);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		String loreKey = getTranslationKey() + ".lore";
		if (Language.getInstance().hasTranslation(loreKey)) {
			tooltip.add(Text.translatable(loreKey).formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
		}
		GearStats gear = GearRegistry.stats(this);
		if (gear == null) {
			tooltip.add(Text.translatable("gear.dungeonmanager.no_data").formatted(Formatting.RED));
			return;
		}
		tooltip.add(Text.translatable("gear.dungeonmanager.class_tier",
			Text.translatable("gear_class.dungeonmanager." + gear.gearClass()),
			GearStats.firstFloor(gear.tier()), GearStats.lastFloor(gear.tier())).formatted(Formatting.GOLD));
		AnvilCosts.Tier tier = AnvilCosts.tier(gear.tier());
		int level = upgradeLevel(stack);
		if (tier != null && tier.maxLevel() > 0) {
			tooltip.add(Text.translatable("gear.dungeonmanager.level", level, tier.maxLevel())
				.formatted(level >= tier.maxLevel() ? Formatting.LIGHT_PURPLE : Formatting.AQUA));
		} else if (level > 0) {
			tooltip.add(Text.translatable("gear.dungeonmanager.level_uncapped", level).formatted(Formatting.AQUA));
		}
		if (gear.durability() > 0) {
			tooltip.add(Text.translatable("gear.dungeonmanager.durability", GearDurability.remaining(stack),
				gear.durability()).formatted(GearDurability.color(stack)));
		}
		Optional<GearSet> set = GearRegistry.setOf(this);
		if (set.isPresent() && !set.get().bonus().isEmpty()) {
			tooltip.add(Text.translatable("gear.dungeonmanager.set_bonus", set.get().pieces().size())
				.formatted(Formatting.GRAY));
			for (Map.Entry<String, Double> bonus : set.get().bonus().entrySet()) {
				EntityAttribute attribute = GearStats.attribute(bonus.getKey());
				if (attribute != null) {
					tooltip.add(Text.literal(" +" + format(bonus.getValue()) + " ")
						.append(Text.translatable(attribute.getTranslationKey())).formatted(Formatting.DARK_AQUA));
				}
			}
		}
	}

	private static String format(double value) {
		return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.2f", value)
			.replaceAll("0+$", "");
	}
}
