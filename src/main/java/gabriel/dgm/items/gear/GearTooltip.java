package gabriel.dgm.items.gear;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearSet;
import gabriel.dgm.items.gear.stats.GearStats;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Language;

/** Name and tooltip shared by every piece of dungeon gear (armor and weapons). */
public final class GearTooltip {
	private GearTooltip() {
	}

	/** The level the piece counts as: the stored one, capped to its tier. */
	public static int upgradeLevel(Item item, ItemStack stack) {
		GearStats gear = GearRegistry.stats(item);
		int level = GearData.getLevel(stack);
		return gear == null ? level : AnvilCosts.clampLevel(gear.tier(), level);
	}

	/** The name with the upgrade level: "Goblin Bulwark Helm +4", "… PRI" (nothing at +0). */
	public static Text name(Text name, Item item, ItemStack stack) {
		int level = upgradeLevel(item, stack);
		return level > 0 ? Text.empty().append(name).append(" ").append(GearData.levelLabel(level)) : name;
	}

	/** Lore, class and floors, upgrade level, durability and set bonus. */
	public static void append(Item item, ItemStack stack, List<Text> tooltip) {
		String loreKey = item.getTranslationKey() + ".lore";
		if (Language.getInstance().hasTranslation(loreKey)) {
			tooltip.add(Text.translatable(loreKey).formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
		}
		GearStats gear = GearRegistry.stats(item);
		if (gear == null) {
			tooltip.add(Text.translatable("gear.dungeonmanager.no_data").formatted(Formatting.RED));
			return;
		}
		tooltip.add(Text.translatable("gear.dungeonmanager.class_tier",
			Text.translatable("gear_class.dungeonmanager." + gear.gearClass()),
			GearStats.firstFloor(gear.tier()), GearStats.lastFloor(gear.tier())).formatted(Formatting.GOLD));
		AnvilCosts.Tier tier = AnvilCosts.tier(gear.tier());
		int level = upgradeLevel(item, stack);
		if (tier != null && tier.maxLevel() > 0) {
			tooltip.add(Text.translatable("gear.dungeonmanager.level", GearData.levelLabel(level),
				GearData.levelLabel(tier.maxLevel()))
				.formatted(level >= tier.maxLevel() ? Formatting.LIGHT_PURPLE : Formatting.AQUA));
		} else if (level > 0) {
			tooltip.add(Text.translatable("gear.dungeonmanager.level_uncapped", GearData.levelLabel(level))
				.formatted(Formatting.AQUA));
		}
		Map<Integer, Integer> fails = GearData.allFails(stack);
		if (!fails.isEmpty()) {
			Text line = Text.empty();
			boolean first = true;
			for (Map.Entry<Integer, Integer> entry : fails.entrySet()) {
				AnvilCosts.Level odds = AnvilCosts.level(gear.tier(), entry.getKey());
				String count = odds != null && odds.pity() > 0 ? Math.min(entry.getValue(), odds.pity() - 1) + "/" + (odds.pity() - 1)
					: Integer.toString(entry.getValue());
				line = Text.empty().append(line).append(first ? "" : " · ").append(GearData.levelLabel(entry.getKey()))
					.append(" " + count);
				first = false;
			}
			tooltip.add(Text.translatable("gear.dungeonmanager.fails", line).formatted(Formatting.YELLOW));
		}
		if (gear.durability() > 0) {
			tooltip.add(Text.translatable("gear.dungeonmanager.durability", GearDurability.remaining(stack),
				gear.durability()).formatted(GearDurability.color(stack)));
		}
		Optional<GearSet> set = GearRegistry.setOf(item);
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
