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
import gabriel.dgm.items.gear.stats.MagicSchool;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A staff of the dungeon (fase 29), of one {@link MagicSchool} (arcane, frost or fire since 1.55.0). Right click in the
 * main hand casts a {@link ManaOrbEntity} of its school that bursts on impact: the target it hits takes the caster's
 * spell power of that school ({@link SpellPowerCompat#spellPower}: {@code spell_power:<school>} with spell crits in
 * Prominence, {@link gabriel.dgm.items.gear.stats.ModAttributes#MAGIC_DAMAGE} elsewhere) and every other creature around takes
 * {@link ManaOrbEntity#SPLASH_FACTOR} of it. Then the staff cools down for {@link #COOLDOWN_TICKS}, shortened by spell
 * haste.
 * <p>
 * Stats from the datapack in the main hand ({@link GearRegistry#statsAt}), durability of the mod
 * ({@link GearDurability}): 1 per spell cast. Not damageable for vanilla (no {@code maxDamage}). In the hand it is
 * drawn by GeckoLib ({@code geo/item/<id>.geo.json}); the client fills {@link #RENDERER_FACTORY}.
 */
public class DungeonStaffItem extends Item implements GeoItem, DungeonGear {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	/** Stats of a staff in the main hand (spell power and any other). */
	private static final UUID STATS_UUID = UUID.fromString("5b1e8c2a-6f0d-4f6e-9a51-25a0d6c10030");
	/** Cooldown between two spells without spell haste, in ticks (1.5 s). */
	public static final int COOLDOWN_TICKS = 30;
	/** Shortest cooldown, whatever the haste. */
	private static final int MIN_COOLDOWN_TICKS = 8;
	/** Set by the client: gives GeckoLib the render provider of a staff. Null on a dedicated server. */
	public static BiConsumer<DungeonStaffItem, Consumer<Object>> RENDERER_FACTORY;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);
	private final MagicSchool school;

	public DungeonStaffItem(MagicSchool school, Settings settings) {
		super(settings);
		this.school = school;
	}

	public MagicSchool school() {
		return school;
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
			builder.put(attribute, new EntityAttributeModifier(STATS_UUID, "Dungeon staff " + stat.getKey(),
				stat.getValue(), GearStats.operation(stat.getKey())));
		}
		return builder.build();
	}

	// ------------------------------------------------------------------------------------------------ casting
	/**
	 * Casts the mana orb from the main hand. The vanilla item cooldown blocks the use while it lasts (checked by the
	 * game before {@code use}); it is set on the server and synced to the client.
	 */
	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
		ItemStack stack = player.getStackInHand(hand);
		if (hand != Hand.MAIN_HAND) {
			return TypedActionResult.pass(stack);
		}
		if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer) {
			double power = SpellPowerCompat.spellPower(player, school);
			Vec3d look = player.getRotationVec(1.0F);
			ManaOrbEntity orb = new ManaOrbEntity(world, player, power, school);
			orb.setPosition(player.getX() + look.x * 0.6D, player.getEyeY() - 0.15D + look.y * 0.6D,
				player.getZ() + look.z * 0.6D);
			orb.setVelocity(look.multiply(ManaOrbEntity.SPEED));
			world.spawnEntity(orb);
			int cooldown = (int) Math.round(COOLDOWN_TICKS / SpellPowerCompat.haste(player, school));
			player.getItemCooldownManager().set(this, Math.max(MIN_COOLDOWN_TICKS, cooldown));
			GearDurability.onRangedShot(serverPlayer, stack);
			player.incrementStat(Stats.USED.getOrCreateStat(this));
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_EVOKER_CAST_SPELL,
			SoundCategory.PLAYERS, 0.7F, 1.4F + world.getRandom().nextFloat() * 0.2F);
		return TypedActionResult.success(stack, world.isClient());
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
