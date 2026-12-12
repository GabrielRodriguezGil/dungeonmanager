package gabriel.dgm.blocks.farm;

import java.util.function.Predicate;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.farm.FarmItems;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.fabricmc.fabric.api.registry.StrippableBlockRegistry;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/**
 * Farm blocks of the goblin cave, floors 1–5 (fase 40): the mana-fed soil and its four crops, and the three cave
 * trees with their wood. Everything grows without light; nothing generates naturally. Players can farm them anywhere
 * (also outside the dungeons).
 */
public final class FarmBlocks {
	/** Soil of the cave crops: 4 dirt around a mana shard. */
	public static final Block CAVE_FARMLAND = register("cave_farmland", new CaveFarmlandBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.DIRT_BROWN)
		.strength(0.6F)
		.sounds(BlockSoundGroup.GRAVEL)
		.blockVision((state, world, pos) -> true)
		.suffocates((state, world, pos) -> true)));

	// Crops: no item of their own; their seed item plants them (FarmItems).
	public static final Block BLIND_POTATO_CROP = registerBlock("blind_potato_crop",
		new CaveCropBlock(cropSettings(MapColor.PALE_YELLOW).luminance(state -> 0), () -> FarmItems.BLIND_POTATO, 3, 6, 9, 11));
	public static final Block FANGCAP_CROP = registerBlock("fangcap_crop",
		new CaveCropBlock(cropSettings(MapColor.DARK_RED), () -> FarmItems.FANGCAP_SPORES, 4, 7, 10, 14));
	public static final Block PALE_WHEAT_CROP = registerBlock("pale_wheat_crop",
		new CaveCropBlock(cropSettings(MapColor.PALE_YELLOW)
			.luminance(state -> state.get(CaveCropBlock.AGE) == CaveCropBlock.MAX_AGE ? 3 : 0),
			() -> FarmItems.PALE_GRAIN, 4, 8, 12, 16));
	/** The lantern vine: its fruits light up as they ripen (light 3 and then 7). */
	public static final Block LANTERN_VINE_CROP = registerBlock("lantern_vine_crop",
		new CaveCropBlock(cropSettings(MapColor.DARK_GREEN).luminance(state -> switch (state.get(CaveCropBlock.AGE)) {
			case 3 -> 7;
			case 2 -> 3;
			default -> 0;
		}), () -> FarmItems.LANTERN_FRUIT, 4, 9, 13, 16));

	// Osario: bone-white wood, crown with bone berries.
	public static final Block OSARIO_LOG = register("osario_log", log(MapColor.WHITE_GRAY, MapColor.PALE_YELLOW));
	public static final Block STRIPPED_OSARIO_LOG = register("stripped_osario_log", log(MapColor.PALE_YELLOW, MapColor.PALE_YELLOW));
	public static final Block OSARIO_PLANKS = register("osario_planks", planks(MapColor.PALE_YELLOW));
	public static final Block OSARIO_LEAVES = register("osario_leaves", leaves(MapColor.PALE_GREEN, 0));
	public static final Block OSARIO_SAPLING = register("osario_sapling", new CaveSaplingBlock(saplingSettings(),
		CaveTrees::growOsario, soil(), false));
	public static final Block BONE_BERRY_POD = registerBlock("bone_berry_pod", new BoneBerryBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.PALE_YELLOW)
		.ticksRandomly()
		.strength(0.2F, 3.0F)
		.sounds(BlockSoundGroup.BONE)
		.nonOpaque()
		.noCollision()
		.pistonBehavior(PistonBehavior.DESTROY)));

	// Sombreron: giant mushroom with an ochre spiral stem; the red cap and the glowing gills act as its leaves.
	public static final Block SOMBRERON_STEM = register("sombreron_stem", log(MapColor.ORANGE, MapColor.TERRACOTTA_ORANGE));
	public static final Block STRIPPED_SOMBRERON_STEM = register("stripped_sombreron_stem", log(MapColor.ORANGE, MapColor.ORANGE));
	public static final Block SOMBRERON_PLANKS = register("sombreron_planks", planks(MapColor.TERRACOTTA_ORANGE));
	public static final Block SOMBRERON_CAP = register("sombreron_cap", leaves(MapColor.RED, 0));
	public static final Block SOMBRERON_GILLS = register("sombreron_gills", leaves(MapColor.EMERALD_GREEN, 7));
	public static final Block SOMBRERON_SPORE = register("sombreron_spore", new CaveSaplingBlock(saplingSettings(),
		CaveTrees::growSombreron, soil().or(state -> state.isIn(BlockTags.BASE_STONE_OVERWORLD)), false));

	// Weeping lloron: black wood; planted under stone, grows downwards; its strands drop mana tears.
	public static final Block LLORON_LOG = register("lloron_log", log(MapColor.BLACK, MapColor.TERRACOTTA_BLACK));
	public static final Block STRIPPED_LLORON_LOG = register("stripped_lloron_log", log(MapColor.TERRACOTTA_BLACK, MapColor.TERRACOTTA_BLACK));
	public static final Block LLORON_PLANKS = register("lloron_planks", planks(MapColor.TERRACOTTA_BLACK));
	public static final Block LLORON_LEAVES = register("lloron_leaves", leaves(MapColor.PURPLE, 0));
	public static final Block LLORON_SAPLING = register("lloron_sapling", new CaveSaplingBlock(saplingSettings(),
		CaveTrees::growLloron, state -> state.isIn(BlockTags.BASE_STONE_OVERWORLD) || state.isOf(Blocks.COBBLESTONE)
			|| state.isOf(Blocks.MOSSY_COBBLESTONE), true));
	public static final Block LLORON_VINE = registerBlock("lloron_vine", new WeepingVineBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.PURPLE)
		.ticksRandomly()
		.noCollision()
		.breakInstantly()
		.sounds(BlockSoundGroup.WEEPING_VINES)
		.luminance(state -> state.get(WeepingVineBlock.TEAR) ? 8 : 0)
		.pistonBehavior(PistonBehavior.DESTROY)));

	private FarmBlocks() {
	}

	/** Dirt-like ground and the cave farmland. */
	private static Predicate<BlockState> soil() {
		return state -> state.isIn(BlockTags.DIRT) || state.isOf(CAVE_FARMLAND) || state.isOf(Blocks.FARMLAND);
	}

	private static AbstractBlock.Settings cropSettings(MapColor color) {
		return AbstractBlock.Settings.create()
			.mapColor(color)
			.noCollision()
			.ticksRandomly()
			.breakInstantly()
			.sounds(BlockSoundGroup.CROP)
			.pistonBehavior(PistonBehavior.DESTROY);
	}

	private static AbstractBlock.Settings saplingSettings() {
		return AbstractBlock.Settings.create()
			.mapColor(MapColor.DARK_GREEN)
			.noCollision()
			.ticksRandomly()
			.breakInstantly()
			.sounds(BlockSoundGroup.GRASS)
			.pistonBehavior(PistonBehavior.DESTROY);
	}

	private static Block log(MapColor top, MapColor side) {
		return new PillarBlock(AbstractBlock.Settings.create()
			.mapColor(state -> state.get(PillarBlock.AXIS) == net.minecraft.util.math.Direction.Axis.Y ? top : side)
			.strength(2.0F)
			.sounds(BlockSoundGroup.WOOD)
			.burnable());
	}

	private static Block planks(MapColor color) {
		return new Block(AbstractBlock.Settings.create()
			.mapColor(color)
			.strength(2.0F, 3.0F)
			.sounds(BlockSoundGroup.WOOD)
			.burnable());
	}

	private static Block leaves(MapColor color, int light) {
		return new LeavesBlock(AbstractBlock.Settings.create()
			.mapColor(color)
			.strength(0.2F)
			.ticksRandomly()
			.sounds(BlockSoundGroup.GRASS)
			.nonOpaque()
			.allowsSpawning((state, world, pos, type) -> false)
			.suffocates((state, world, pos) -> false)
			.blockVision((state, world, pos) -> false)
			.luminance(state -> light)
			.burnable()
			.pistonBehavior(PistonBehavior.DESTROY)
			.solidBlock((state, world, pos) -> false));
	}

	/** Block with its block item. */
	private static Block register(String name, Block block) {
		Identifier id = new Identifier(DungeonManager.MOD_ID, name);
		Registry.register(Registries.BLOCK, id, block);
		Registry.register(Registries.ITEM, id, new BlockItem(block, new FabricItemSettings()));
		return block;
	}

	/** Block without item (crops, berry clusters and strands come from other items or drops). */
	private static Block registerBlock(String name, Block block) {
		return Registry.register(Registries.BLOCK, new Identifier(DungeonManager.MOD_ID, name), block);
	}

	/** Forces the class to load (before the farm items) and registers stripping and flammability. */
	public static void register() {
		StrippableBlockRegistry.register(OSARIO_LOG, STRIPPED_OSARIO_LOG);
		StrippableBlockRegistry.register(SOMBRERON_STEM, STRIPPED_SOMBRERON_STEM);
		StrippableBlockRegistry.register(LLORON_LOG, STRIPPED_LLORON_LOG);
		FlammableBlockRegistry flammable = FlammableBlockRegistry.getDefaultInstance();
		for (Block log : new Block[] {OSARIO_LOG, STRIPPED_OSARIO_LOG, SOMBRERON_STEM, STRIPPED_SOMBRERON_STEM,
				LLORON_LOG, STRIPPED_LLORON_LOG}) {
			flammable.add(log, 5, 5);
		}
		for (Block planks : new Block[] {OSARIO_PLANKS, SOMBRERON_PLANKS, LLORON_PLANKS}) {
			flammable.add(planks, 5, 20);
		}
		for (Block leaves : new Block[] {OSARIO_LEAVES, SOMBRERON_CAP, SOMBRERON_GILLS, LLORON_LEAVES}) {
			flammable.add(leaves, 30, 60);
		}
		flammable.add(LLORON_VINE, 15, 100);
	}
}
