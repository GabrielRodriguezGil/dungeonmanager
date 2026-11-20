package gabriel.dgm.blocks;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.AmethystClusterBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** Blocks of the mod: the mana crystals (ores of the regenerating mines) and their depleted versions. */
public final class ModBlocks {
	// Depleted crystals: broken, dull stumps left in a mine while the crystal regenerates. They drop nothing.
	public static final Block DEPLETED_MANA_CRYSTAL_SMALL = register("depleted_mana_crystal_small",
		new AmethystClusterBlock(3, 4, depletedSettings()));
	public static final Block DEPLETED_MANA_CRYSTAL_MEDIUM = register("depleted_mana_crystal_medium",
		new AmethystClusterBlock(5, 3, depletedSettings()));
	public static final Block DEPLETED_MANA_CRYSTAL_LARGE = register("depleted_mana_crystal_large",
		new AmethystClusterBlock(7, 2, depletedSettings()));

	public static final Block MANA_CRYSTAL_SMALL = register("mana_crystal_small",
		new ManaCrystalBlock(7, 4, DEPLETED_MANA_CRYSTAL_SMALL, crystalSettings(4)));
	public static final Block MANA_CRYSTAL_MEDIUM = register("mana_crystal_medium",
		new ManaCrystalBlock(13, 3, DEPLETED_MANA_CRYSTAL_MEDIUM, crystalSettings(6)));
	public static final Block MANA_CRYSTAL_LARGE = register("mana_crystal_large",
		new LargeManaCrystalBlock(DEPLETED_MANA_CRYSTAL_LARGE, crystalSettings(9)));

	private ModBlocks() {
	}

	private static AbstractBlock.Settings crystalSettings(int light) {
		return AbstractBlock.Settings.create()
			.mapColor(MapColor.LIGHT_BLUE)
			.solid()
			.nonOpaque()
			.requiresTool()
			.strength(4.5F, 3.0F)
			.sounds(BlockSoundGroup.AMETHYST_CLUSTER)
			.luminance(state -> light)
			.pistonBehavior(PistonBehavior.DESTROY);
	}

	private static AbstractBlock.Settings depletedSettings() {
		return AbstractBlock.Settings.create()
			.mapColor(MapColor.STONE_GRAY)
			.solid()
			.nonOpaque()
			.strength(1.5F, 3.0F)
			.sounds(BlockSoundGroup.SMALL_AMETHYST_BUD)
			.dropsNothing()
			.pistonBehavior(PistonBehavior.DESTROY);
	}

	private static Block register(String name, Block block) {
		Identifier id = new Identifier(DungeonManager.MOD_ID, name);
		Registry.register(Registries.BLOCK, id, block);
		Registry.register(Registries.ITEM, id, new BlockItem(block, new FabricItemSettings()));
		return block;
	}

	public static void register() {
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries -> {
			entries.add(MANA_CRYSTAL_SMALL);
			entries.add(MANA_CRYSTAL_MEDIUM);
			entries.add(MANA_CRYSTAL_LARGE);
			entries.add(DEPLETED_MANA_CRYSTAL_SMALL);
			entries.add(DEPLETED_MANA_CRYSTAL_MEDIUM);
			entries.add(DEPLETED_MANA_CRYSTAL_LARGE);
		});
	}
}
