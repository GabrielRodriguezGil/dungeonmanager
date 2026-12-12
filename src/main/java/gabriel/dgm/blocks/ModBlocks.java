package gabriel.dgm.blocks;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.AmethystClusterBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

/** Blocks of the mod: the mana crystals (ores of the regenerating mines), their depleted versions, the decorative block of mana crystal, the camp chest, the hologram clock, the mana forge, the mana anvil, the spiked barricade and the goblin and chitine camp props. */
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

	/**
	 * Block of mana crystal (phase 37): a full cube, only for decoration. It is not a {@link DepletableOre}, so the
	 * mines never capture it, and it drops itself (no shards).
	 */
	public static final Block MANA_CRYSTAL_BLOCK = register("mana_crystal_block", new Block(AbstractBlock.Settings.create()
		.mapColor(MapColor.CYAN)
		.strength(1.5F, 6.0F)
		.sounds(BlockSoundGroup.AMETHYST_BLOCK)
		.luminance(state -> 5)));

	/** Reward chest of a camp: unbreakable in survival, locked until the camp is cleared, loot per player. */
	public static final Block CAMP_CHEST = register("camp_chest", new CampChestBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.OAK_TAN)
		.nonOpaque()
		.strength(-1.0F, 3_600_000.0F)
		.dropsNothing()
		.sounds(BlockSoundGroup.WOOD)
		.pistonBehavior(PistonBehavior.BLOCK)));
	public static final BlockEntityType<CampChestBlockEntity> CAMP_CHEST_ENTITY = Registry.register(
		Registries.BLOCK_ENTITY_TYPE, new Identifier(DungeonManager.MOD_ID, "camp_chest"),
		FabricBlockEntityTypeBuilder.create(CampChestBlockEntity::new, CAMP_CHEST).build());

	/** Projector that shows the state of its camp and the countdown to the respawn. Unbreakable in survival. */
	public static final Block HOLOGRAM_CLOCK = register("hologram_clock", new HologramClockBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.CYAN)
		.nonOpaque()
		.strength(-1.0F, 3_600_000.0F)
		.dropsNothing()
		.luminance(state -> 7)
		.sounds(BlockSoundGroup.STONE)
		.pistonBehavior(PistonBehavior.BLOCK)));
	public static final BlockEntityType<HologramClockBlockEntity> HOLOGRAM_CLOCK_ENTITY = Registry.register(
		Registries.BLOCK_ENTITY_TYPE, new Identifier(DungeonManager.MOD_ID, "hologram_clock"),
		FabricBlockEntityTypeBuilder.create(HologramClockBlockEntity::new, HOLOGRAM_CLOCK).build());

	/** Infusion forge of the blacksmiths (fase 25a). Creative only, unbreakable in survival, not movable by pistons. */
	public static final Block MANA_FORGE = register("mana_forge", new ManaForgeBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.DEEPSLATE_GRAY)
		.nonOpaque()
		.strength(-1.0F, 3_600_000.0F)
		.dropsNothing()
		.luminance(state -> 9)
		.sounds(BlockSoundGroup.ANVIL)
		.pistonBehavior(PistonBehavior.BLOCK)));
	public static final BlockEntityType<ManaForgeBlockEntity> MANA_FORGE_ENTITY = Registry.register(
		Registries.BLOCK_ENTITY_TYPE, new Identifier(DungeonManager.MOD_ID, "mana_forge"),
		FabricBlockEntityTypeBuilder.create(ManaForgeBlockEntity::new, MANA_FORGE).build());
	public static final ScreenHandlerType<ManaForgeScreenHandler> MANA_FORGE_SCREEN = Registry.register(
		Registries.SCREEN_HANDLER, new Identifier(DungeonManager.MOD_ID, "mana_forge"),
		new ExtendedScreenHandlerType<>(ManaForgeScreenHandler::new));

	/** Upgrade anvil of the blacksmiths (fase 25b). Creative only, unbreakable in survival, not movable by pistons. */
	public static final Block MANA_ANVIL = register("mana_anvil", new ManaAnvilBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.IRON_GRAY)
		.nonOpaque()
		.strength(-1.0F, 3_600_000.0F)
		.dropsNothing()
		.luminance(state -> 7)
		.sounds(BlockSoundGroup.ANVIL)
		.pistonBehavior(PistonBehavior.BLOCK)));
	public static final BlockEntityType<ManaAnvilBlockEntity> MANA_ANVIL_ENTITY = Registry.register(
		Registries.BLOCK_ENTITY_TYPE, new Identifier(DungeonManager.MOD_ID, "mana_anvil"),
		FabricBlockEntityTypeBuilder.create(ManaAnvilBlockEntity::new, MANA_ANVIL).build());
	public static final ScreenHandlerType<ManaAnvilScreenHandler> MANA_ANVIL_SCREEN = Registry.register(
		Registries.SCREEN_HANDLER, new Identifier(DungeonManager.MOD_ID, "mana_anvil"),
		new ExtendedScreenHandlerType<>(ManaAnvilScreenHandler::new));

	/** Barricade of stakes and barbed wire for the goblin camps (fase 31). Hurts on contact; creative only, unbreakable in survival. */
	public static final Block SPIKED_BARRICADE = register("spiked_barricade", new SpikedBarricadeBlock(AbstractBlock.Settings.create()
		.mapColor(MapColor.SPRUCE_BROWN)
		.nonOpaque()
		.strength(-1.0F, 3_600_000.0F)
		.dropsNothing()
		.sounds(BlockSoundGroup.WOOD)
		.pistonBehavior(PistonBehavior.BLOCK)));

	// Goblin camp props (fase 32): decorations, creative only and unbreakable in survival. Shapes in pixels, facing north.
	public static final Block GOBLIN_TOTEM = register("goblin_totem", new GoblinTallPropBlock(
		propSettings(MapColor.SPRUCE_BROWN, BlockSoundGroup.WOOD).luminance(state -> 7),
		box(1, 0, 1, 15, 16, 15), VoxelShapes.union(box(1, 0, 1, 15, 2, 15), box(4, 0, 4, 12, 16, 12)),
		box(2, 0, 2, 14, 16, 14), box(4, 0, 4, 12, 16, 12)));
	public static final Block GOBLIN_STOOL = register("goblin_stool", new GoblinPropBlock(
		propSettings(MapColor.SPRUCE_BROWN, BlockSoundGroup.WOOD),
		box(3.5, 0, 3, 13, 9, 13), box(3.5, 0, 3, 13, 8, 13)));
	public static final Block GOBLIN_TABLE = register("goblin_table", new GoblinPropBlock(
		propSettings(MapColor.OAK_TAN, BlockSoundGroup.WOOD),
		box(0, 0, 0.5, 16, 12, 15.5), box(0, 0, 0.5, 16, 11, 15.5)));
	public static final Block GOBLIN_COT = register("goblin_cot", new GoblinCotBlock(
		propSettings(MapColor.YELLOW, BlockSoundGroup.GRASS),
		box(0, 0, 0, 16, 6, 16), box(0, 0, 0, 16, 5, 16)));
	public static final Block GOBLIN_STEW_POT = register("goblin_stew_pot", new GoblinPropBlock(
		propSettings(MapColor.IRON_GRAY, BlockSoundGroup.METAL).luminance(state -> 5),
		box(1, 0, 1, 15, 16, 15), box(3.5, 0, 3.5, 12.5, 13, 12.5)));
	public static final Block GOBLIN_SKULL_PIKE = register("goblin_skull_pike", new GoblinTallPropBlock(
		propSettings(MapColor.SPRUCE_BROWN, BlockSoundGroup.WOOD),
		box(6, 0, 6, 10, 16, 10), box(6.5, 0, 6.5, 9.5, 16, 9.5),
		box(3.5, 0, 4.5, 12.5, 12, 11.5), VoxelShapes.union(box(6.5, 0, 6.5, 9.5, 4, 9.5), box(4.5, 3, 4.5, 11.5, 10, 11.5))));
	public static final Block GOBLIN_BANNER = register("goblin_banner", new GoblinTallPropBlock(
		propSettings(MapColor.DARK_RED, BlockSoundGroup.WOOL),
		box(1, 0, 5, 15, 16, 11), box(6.5, 0, 6.5, 9.5, 16, 9.5),
		box(0, 0, 5, 16, 16, 11), box(6.5, 0, 6.5, 9.5, 16, 9.5)));
	public static final Block GOBLIN_LOOT_SACK = register("goblin_loot_sack", new GoblinPropBlock(
		propSettings(MapColor.BROWN, BlockSoundGroup.WOOL),
		box(2.5, 0, 3, 13.5, 14, 13), box(2.5, 0, 3, 13.5, 12, 13)));
	public static final Block GOBLIN_BONE_PILE = register("goblin_bone_pile", new GoblinPropBlock(
		propSettings(MapColor.PALE_YELLOW, BlockSoundGroup.BONE).noCollision(),
		box(1, 0, 1, 15, 4, 15), VoxelShapes.empty()));

	// Chitine camp props (fase 43): same block classes and rules as the goblin ones. In the tall ones and the rack-like
	// ones only the solid part collides (the threads, legs and bobbins around it do not).
	public static final Block CHITINE_IDOL = register("chitine_idol", new GoblinTallPropBlock(
		propSettings(MapColor.DEEPSLATE_GRAY, BlockSoundGroup.STONE).luminance(state -> 7),
		box(0.5, 0, 0.5, 15.5, 16, 15.5), VoxelShapes.union(box(1, 0, 1, 15, 2, 15), box(4.5, 0, 4.5, 11.5, 16, 11.5)),
		box(0.5, 0, 2.5, 15.5, 11, 11.5), box(4, 0, 4, 12, 11, 12)));
	public static final Block CHITINE_COCOON = register("chitine_cocoon", new GoblinTallPropBlock(
		propSettings(MapColor.WHITE_GRAY, BlockSoundGroup.WOOL),
		box(0.5, 0, 0.5, 15, 16, 15.5), box(4, 0, 4, 12, 16, 12),
		box(2.5, 0, 4, 12, 16, 12), box(4, 0, 4, 12, 13, 12)));
	public static final Block CHITINE_EGG_SACK = register("chitine_egg_sack", new GoblinPropBlock(
		propSettings(MapColor.PALE_YELLOW, BlockSoundGroup.WOOL).luminance(state -> 3),
		box(1, 0, 1, 15, 10, 15), box(2, 0, 2, 14, 8, 14)));
	public static final Block CHITINE_SILK_NEST = register("chitine_silk_nest", new GoblinCotBlock(
		propSettings(MapColor.WHITE_GRAY, BlockSoundGroup.WOOL),
		box(0, 0, 0, 16, 5.5, 16), box(0, 0, 0, 16, 4, 16)));
	public static final Block CHITINE_LOOM = register("chitine_loom", new GoblinPropBlock(
		propSettings(MapColor.SPRUCE_BROWN, BlockSoundGroup.WOOD),
		box(0.5, 0, 1.5, 15, 15, 13.5), box(0.5, 0, 9, 15, 15, 13.5)));
	public static final Block CHITINE_DAGGER_RACK = register("chitine_dagger_rack", new GoblinPropBlock(
		propSettings(MapColor.SPRUCE_BROWN, BlockSoundGroup.WOOD),
		box(0.5, 0, 3.5, 15.5, 14, 11), box(0.5, 0, 7.5, 15.5, 14, 11)));
	public static final Block CHITINE_LARDER = register("chitine_larder", new GoblinTallPropBlock(
		propSettings(MapColor.SPRUCE_BROWN, BlockSoundGroup.WOOD),
		box(1, 0, 2.5, 15, 16, 14.5), box(4, 0, 5, 12, 16, 11),
		box(2, 0, 5.5, 14, 15, 11.5), box(4, 0, 5.5, 12, 15, 11)));
	public static final Block CHITINE_WRAPPED_REMAINS = register("chitine_wrapped_remains", new GoblinPropBlock(
		propSettings(MapColor.WHITE_GRAY, BlockSoundGroup.BONE).noCollision(),
		box(0.5, 0, 1, 15.5, 3.5, 15), VoxelShapes.empty()));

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

	private static AbstractBlock.Settings propSettings(MapColor color, BlockSoundGroup sounds) {
		return AbstractBlock.Settings.create()
			.mapColor(color)
			.nonOpaque()
			.strength(-1.0F, 3_600_000.0F)
			.dropsNothing()
			.sounds(sounds)
			.pistonBehavior(PistonBehavior.BLOCK);
	}

	private static VoxelShape box(double x1, double y1, double z1, double x2, double y2, double z2) {
		return Block.createCuboidShape(x1, y1, z1, x2, y2, z2);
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

	/** Frame of a portal between floors (phase 41): unbreakable in survival, like the End portal frame. */
	public static final Block PORTAL_FRAME = register("portal_frame", new gabriel.dgm.blocks.portal.PortalFrameBlock(
		AbstractBlock.Settings.create()
			.mapColor(MapColor.DEEPSLATE_GRAY)
			.strength(-1.0F, 3_600_000.0F)
			.sounds(BlockSoundGroup.DEEPSLATE_BRICKS)
			.luminance(state -> state.get(gabriel.dgm.blocks.portal.PortalFrameBlock.FILLED) ? 7 : 1)
			.nonOpaque()
			.dropsNothing()
			.pistonBehavior(PistonBehavior.BLOCK)));

	/** Surface of an open portal (phase 41): placed and removed by the portal itself, so it has no item. */
	public static final Block DUNGEON_PORTAL = Registry.register(Registries.BLOCK,
		new Identifier(DungeonManager.MOD_ID, "dungeon_portal"), new gabriel.dgm.blocks.portal.DungeonPortalBlock(
			AbstractBlock.Settings.create()
				.mapColor(MapColor.PURPLE)
				.noCollision()
				.strength(-1.0F, 3_600_000.0F)
				.sounds(BlockSoundGroup.GLASS)
				.luminance(state -> 11)
				.dropsNothing()
				.nonOpaque()
				.pistonBehavior(PistonBehavior.BLOCK)));

	private static Block register(String name, Block block) {
		Identifier id = new Identifier(DungeonManager.MOD_ID, name);
		Registry.register(Registries.BLOCK, id, block);
		Registry.register(Registries.ITEM, id, new BlockItem(block, new FabricItemSettings()));
		return block;
	}

	public static void register() {
		gabriel.dgm.blocks.farm.FarmBlocks.register();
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
