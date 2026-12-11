package gabriel.dgm.items.loot;

import java.util.List;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Language;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Plain item of the dungeon loot (pixel-art sprite, {@code item/generated} or {@code item/handheld}). If the lang
 * has {@code item.dungeonmanager.<id>.lore}, it is shown in the tooltip.
 */
public class LoreItem extends Item {
	public LoreItem(Settings settings) {
		super(settings);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		String loreKey = getTranslationKey() + ".lore";
		if (Language.getInstance().hasTranslation(loreKey)) {
			tooltip.add(Text.translatable(loreKey).formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
		}
	}
}
