package gabriel.dgm.items;

import java.util.List;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Mana core: every mob of the mod drops one when it dies. One item per size × grade, so the server economy can
 * price each one. The size depends on the rank of the mob and the grade on the floor where it spawned (see
 * {@link ManaCoreLootFunction}).
 * <p>
 * Rendered as a GeckoLib cube model (one per size, tinted with the grade colour, with a glowmask). It implements
 * {@link GeoAnimatable} but not {@code GeoItem}: the renderer is registered on the client through Fabric's
 * {@code BuiltinItemRendererRegistry}, so this class never references client-only code. It has no animations.
 */
public class ManaCoreItem extends Item implements GeoAnimatable {
	private final ManaCoreSize size;
	private final ManaCoreGrade grade;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public ManaCoreItem(ManaCoreSize size, ManaCoreGrade grade, Settings settings) {
		super(settings);
		this.size = size;
		this.grade = grade;
	}

	public ManaCoreSize getSize() {
		return size;
	}

	public ManaCoreGrade getGrade() {
		return grade;
	}

	/** The name takes the colour of the grade (the vanilla rarities only have four colours). */
	@Override
	public Text getName(ItemStack stack) {
		return super.getName(stack).copy().styled(style -> style.withColor(grade.color()));
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		tooltip.add(Text.translatable("item.dungeonmanager.mana_core.grade",
				Text.translatable(grade.translationKey()), grade.firstFloor(), grade.lastFloor())
			.formatted(Formatting.GRAY));
		tooltip.add(Text.translatable("item.dungeonmanager.mana_core.lore")
			.formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	@Override
	public double getTick(Object object) {
		return 0;
	}
}
