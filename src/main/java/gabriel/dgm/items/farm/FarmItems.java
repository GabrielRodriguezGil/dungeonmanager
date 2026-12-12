package gabriel.dgm.items.farm;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.farm.FarmBlocks;
import gabriel.dgm.items.loot.LoreItem;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.registry.CompostingChanceRegistry;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.AliasedBlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Language;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.StewItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Food and materials of the goblin cave farm (fase 40): the harvest of the four crops and the trees, the meat and
 * materials of the four livestock animals and the cooked dishes. Values in hunger points (2 = one drumstick); the
 * cave food is a little better than vanilla because the dungeon is harder to reach. Every item is the mod's own.
 */
public final class FarmItems {
	// ---- crops (the items that plant them are AliasedBlockItems, like the vanilla potato)
	public static final Item BLIND_POTATO = register("blind_potato",
		new PlantableItem(FarmBlocks.BLIND_POTATO_CROP, settings().food(food(1, 0.3F))));
	public static final Item BAKED_BLIND_POTATO = register("baked_blind_potato", new LoreItem(settings().food(food(6, 0.6F))));
	public static final Item FANGCAP = register("fangcap", new LoreItem(settings()));
	public static final Item FANGCAP_SPORES = register("fangcap_spores",
		new PlantableItem(FarmBlocks.FANGCAP_CROP, settings()));
	public static final Item PALE_WHEAT = register("pale_wheat", new LoreItem(settings()));
	public static final Item PALE_GRAIN = register("pale_grain", new PlantableItem(FarmBlocks.PALE_WHEAT_CROP, settings()));
	public static final Item PALE_FLOUR = register("pale_flour", new LoreItem(settings()));
	public static final Item PALE_BREAD = register("pale_bread", new LoreItem(settings().food(food(6, 0.6F))));
	public static final Item LANTERN_FRUIT = register("lantern_fruit",
		new PlantableItem(FarmBlocks.LANTERN_VINE_CROP, settings().food(food(3, 0.4F))));

	// ---- trees
	public static final Item BONE_BERRIES = register("bone_berries", new LoreItem(settings().food(food(2, 0.2F))));
	public static final Item MANA_TEAR = register("mana_tear",
		new LoreItem(settings().food(new FoodComponent.Builder().hunger(2).saturationModifier(0.3F).alwaysEdible().snack().build())));

	// ---- livestock
	public static final Item SPIRAL_RAM_CHOP = register("spiral_ram_chop", new LoreItem(settings().food(meat(2, 0.3F))));
	public static final Item COOKED_SPIRAL_RAM_CHOP = register("cooked_spiral_ram_chop", new LoreItem(settings().food(meat(7, 0.8F))));
	public static final Item AUROCHS_STEAK = register("aurochs_steak", new LoreItem(settings().food(meat(3, 0.3F))));
	public static final Item COOKED_AUROCHS_STEAK = register("cooked_aurochs_steak", new LoreItem(settings().food(meat(9, 0.8F))));
	public static final Item MOSSMAW_LOIN = register("mossmaw_loin", new LoreItem(settings().food(meat(3, 0.3F))));
	public static final Item COOKED_MOSSMAW_LOIN = register("cooked_mossmaw_loin", new LoreItem(settings().food(meat(8, 0.8F))));
	public static final Item PEAFOWL_DRUMSTICK = register("peafowl_drumstick", new LoreItem(settings().food(meat(2, 0.3F))));
	public static final Item COOKED_PEAFOWL_DRUMSTICK = register("cooked_peafowl_drumstick", new LoreItem(settings().food(meat(6, 0.6F))));
	/** Only for cooking: it is not thrown like a chicken egg. */
	public static final Item PEAFOWL_EGG = register("peafowl_egg", new LoreItem(settings().maxCount(16)));
	public static final Item COOKED_PEAFOWL_EGG = register("cooked_peafowl_egg", new LoreItem(settings().food(food(5, 0.6F))));
	public static final Item SPIRAL_WOOL = register("spiral_wool", new LoreItem(settings()));
	public static final Item SPIRAL_HORN = register("spiral_horn", new LoreItem(settings()));
	public static final Item AUROCHS_HIDE = register("aurochs_hide", new LoreItem(settings()));
	public static final Item AUROCHS_HORN = register("aurochs_horn", new LoreItem(settings()));
	public static final Item EYE_FEATHER = register("eye_feather", new LoreItem(settings()));

	// ---- dishes
	public static final Item GOBLIN_STEW = register("goblin_stew",
		new StewItem(settings().maxCount(1).food(food(10, 0.8F))));
	public static final Item AUROCHS_SKEWER = register("aurochs_skewer", new LoreItem(settings().food(meat(11, 0.8F))));

	private FarmItems() {
	}

	/** Item that plants its crop (like the vanilla potato) and shows its lore line, as {@link LoreItem} does. */
	private static final class PlantableItem extends AliasedBlockItem {
		PlantableItem(Block crop, Settings settings) {
			super(crop, settings);
		}

		@Override
		public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
			String loreKey = getTranslationKey() + ".lore";
			if (Language.getInstance().hasTranslation(loreKey)) {
				tooltip.add(Text.translatable(loreKey).formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
			}
		}
	}

	private static FabricItemSettings settings() {
		return new FabricItemSettings();
	}

	private static FoodComponent food(int hunger, float saturation) {
		return new FoodComponent.Builder().hunger(hunger).saturationModifier(saturation).build();
	}

	private static FoodComponent meat(int hunger, float saturation) {
		return new FoodComponent.Builder().hunger(hunger).saturationModifier(saturation).meat().build();
	}

	private static Item register(String name, Item item) {
		return Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, name), item);
	}

	/** Forces the class to load and registers composting. */
	public static void register() {
		CompostingChanceRegistry compost = CompostingChanceRegistry.INSTANCE;
		compost.add(BLIND_POTATO, 0.65F);
		compost.add(FANGCAP, 0.65F);
		compost.add(FANGCAP_SPORES, 0.3F);
		compost.add(PALE_WHEAT, 0.65F);
		compost.add(PALE_GRAIN, 0.3F);
		compost.add(LANTERN_FRUIT, 0.65F);
		compost.add(BONE_BERRIES, 0.3F);
		compost.add(PALE_BREAD, 0.85F);
		compost.add(BAKED_BLIND_POTATO, 0.85F);
		compost.add(FarmBlocks.OSARIO_LEAVES, 0.3F);
		compost.add(FarmBlocks.SOMBRERON_CAP, 0.65F);
		compost.add(FarmBlocks.SOMBRERON_GILLS, 0.65F);
		compost.add(FarmBlocks.LLORON_LEAVES, 0.3F);
		compost.add(FarmBlocks.OSARIO_SAPLING, 0.3F);
		compost.add(FarmBlocks.SOMBRERON_SPORE, 0.3F);
		compost.add(FarmBlocks.LLORON_SAPLING, 0.3F);
	}
}
