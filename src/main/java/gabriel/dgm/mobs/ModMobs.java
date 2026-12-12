package gabriel.dgm.mobs;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.weapons.ManaOrbEntity;
import gabriel.dgm.mobs.chitine.ChitineDaggerEntity;
import gabriel.dgm.mobs.chitine.ChitineEntity;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import gabriel.dgm.mobs.goblin.archer.GoblinArcherEntity;
import gabriel.dgm.mobs.goblin.archer.GoblinArrowEntity;
import gabriel.dgm.mobs.goblin.berserker.BerserkerAxeEntity;
import gabriel.dgm.mobs.goblin.berserker.GoblinBerserkerEntity;
import gabriel.dgm.mobs.goblin.crossbowman.GoblinBoltEntity;
import gabriel.dgm.mobs.goblin.crossbowman.GoblinCrossbowmanEntity;
import gabriel.dgm.mobs.goblin.devourer.CrystalPillarEntity;
import gabriel.dgm.mobs.goblin.devourer.DevourerCrystalEntity;
import gabriel.dgm.mobs.goblin.devourer.GoblinDevourerEntity;
import gabriel.dgm.mobs.goblin.devourer.WanderingSkullEntity;
import gabriel.dgm.mobs.goblin.greatgoblin.GreatGoblinEntity;
import gabriel.dgm.mobs.goblin.greatminer.GreatGoblinMinerEntity;
import gabriel.dgm.mobs.goblin.miner.GoblinMinerEntity;
import gabriel.dgm.mobs.goblin.pyromancer.GoblinPyromancerEntity;
import gabriel.dgm.mobs.goblin.pyromancer.PyromancerFireballEntity;
import gabriel.dgm.mobs.goblin.shaman.GoblinShamanEntity;
import gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity;
import gabriel.dgm.mobs.goblin.shaman.ShamanRootEntity;
import gabriel.dgm.mobs.goblin.wolfrider.GoblinWolfRiderEntity;
import gabriel.dgm.mobs.luminar.acolyte.LightBoltEntity;
import gabriel.dgm.mobs.luminar.acolyte.LuminarAcolyteEntity;
import gabriel.dgm.mobs.livestock.HornedAurochsEntity;
import gabriel.dgm.mobs.livestock.ManaPeafowlEntity;
import gabriel.dgm.mobs.livestock.MossmawEntity;
import gabriel.dgm.mobs.livestock.SpiralRamEntity;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Registers the mod's mobs. No natural (biome) spawns are added on purpose:
 * these mobs only appear through dungeon spawns or spawn eggs.
 */
public final class ModMobs {
	public static final EntityType<GoblinEntity> GOBLIN = Registry.register(Registries.ENTITY_TYPE,
		id("goblin"),
		EntityType.Builder.create(GoblinEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.2F)
			.maxTrackingRange(8)
			.build("goblin"));

	public static final Item GOBLIN_SPAWN_EGG = Registry.register(Registries.ITEM, id("goblin_spawn_egg"),
		new SpawnEggItem(GOBLIN, 0x4E7A2E, 0x7A4F2A, new FabricItemSettings()));

	public static final EntityType<GoblinArcherEntity> GOBLIN_ARCHER = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_archer"),
		EntityType.Builder.create(GoblinArcherEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.2F)
			.maxTrackingRange(8)
			.build("goblin_archer"));

	public static final Item GOBLIN_ARCHER_SPAWN_EGG = Registry.register(Registries.ITEM, id("goblin_archer_spawn_egg"),
		new SpawnEggItem(GOBLIN_ARCHER, 0x4E7A2E, 0x2F3D22, new FabricItemSettings()));

	/** Heavy ranged goblin of floor 2+: slow, aimed crossbow shots that partly ignore defences. */
	public static final EntityType<GoblinCrossbowmanEntity> GOBLIN_CROSSBOWMAN = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_crossbowman"),
		EntityType.Builder.create(GoblinCrossbowmanEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.2F)
			.maxTrackingRange(8)
			.build("goblin_crossbowman"));

	public static final Item GOBLIN_CROSSBOWMAN_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("goblin_crossbowman_spawn_egg"),
		new SpawnEggItem(GOBLIN_CROSSBOWMAN, 0x6E9B3A, 0x3B2A1E, new FabricItemSettings()));

	/** Fire mage goblin of floor 2+: fireballs, flame pools and a rare ember rain, thrown from its bare hands. */
	public static final EntityType<GoblinPyromancerEntity> GOBLIN_PYROMANCER = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_pyromancer"),
		EntityType.Builder.create(GoblinPyromancerEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.2F)
			.makeFireImmune()
			.maxTrackingRange(8)
			.build("goblin_pyromancer"));

	public static final Item GOBLIN_PYROMANCER_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("goblin_pyromancer_spawn_egg"),
		new SpawnEggItem(GOBLIN_PYROMANCER, 0x6E9B3A, 0xE0601C, new FabricItemSettings()));

	/** Corridor patroller of floors 3-5: a goblin with a spear riding a big wolf (one single entity and model). */
	public static final EntityType<GoblinWolfRiderEntity> GOBLIN_WOLF_RIDER = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_wolf_rider"),
		EntityType.Builder.create(GoblinWolfRiderEntity::new, SpawnGroup.MONSTER)
			.setDimensions(1.3F, 2.0F)
			.maxTrackingRange(10)
			.build("goblin_wolf_rider"));

	public static final Item GOBLIN_WOLF_RIDER_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("goblin_wolf_rider_spawn_egg"),
		new SpawnEggItem(GOBLIN_WOLF_RIDER, 0x8A8A8A, 0x6E9B3A, new FabricItemSettings()));

	/** Mini boss of the goblin camps. */
	public static final EntityType<GreatGoblinEntity> GREAT_GOBLIN = Registry.register(Registries.ENTITY_TYPE,
		id("great_goblin"),
		EntityType.Builder.create(GreatGoblinEntity::new, SpawnGroup.MONSTER)
			.setDimensions(1.0F, 2.1F)
			.maxTrackingRange(10)
			.build("great_goblin"));

	public static final Item GREAT_GOBLIN_SPAWN_EGG = Registry.register(Registries.ITEM, id("great_goblin_spawn_egg"),
		new SpawnEggItem(GREAT_GOBLIN, 0x3E5F28, 0x6B4426, new FabricItemSettings()));

	/** Miniboss of the first floor: huge goblin with an axe in each hand (single spawn in its own room). */
	public static final EntityType<GoblinBerserkerEntity> GOBLIN_BERSERKER = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_berserker"),
		EntityType.Builder.create(GoblinBerserkerEntity::new, SpawnGroup.MONSTER)
			.setDimensions(1.4F, 2.8F)
			.maxTrackingRange(10)
			.build("goblin_berserker"));

	public static final Item GOBLIN_BERSERKER_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("goblin_berserker_spawn_egg"),
		new SpawnEggItem(GOBLIN_BERSERKER, 0x3E5F28, 0x5A5F66, new FabricItemSettings()));

	/** Boomerang axe thrown by the Goblin Berserker. Not summonable and without attributes. */
	public static final EntityType<BerserkerAxeEntity> BERSERKER_AXE = Registry.register(Registries.ENTITY_TYPE,
		id("berserker_axe"),
		EntityType.Builder.<BerserkerAxeEntity>create(BerserkerAxeEntity::new, SpawnGroup.MISC)
			.setDimensions(0.5F, 0.5F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(6)
			.trackingTickInterval(1)
			.build("berserker_axe"));

	/** Boss of floor 5 (fase 30a): an old goblin shaman that devours a mana core at half health and mutates. */
	public static final EntityType<GoblinDevourerEntity> GOBLIN_DEVOURER = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_devourer"),
		EntityType.Builder.create(GoblinDevourerEntity::new, SpawnGroup.MONSTER)
			.setDimensions(3.0F, 4.8F)
			.maxTrackingRange(10)
			.build("goblin_devourer"));

	public static final Item GOBLIN_DEVOURER_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("goblin_devourer_spawn_egg"),
		new SpawnEggItem(GOBLIN_DEVOURER, 0x7A1E1A, 0x6CFF4A, new FabricItemSettings()));

	/** Wandering skull thrown by the Goblin Devourer. Not summonable and without attributes. */
	public static final EntityType<WanderingSkullEntity> WANDERING_SKULL = Registry.register(Registries.ENTITY_TYPE,
		id("wandering_skull"),
		EntityType.Builder.<WanderingSkullEntity>create(WanderingSkullEntity::new, SpawnGroup.MISC)
			.setDimensions(0.6F, 0.6F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(6)
			.trackingTickInterval(1)
			.build("wandering_skull"));

	/**
	 * Crystal pillar raised by the Goblin Devourer in its phase 2 (fase 30b). A living entity (players break it), but
	 * not summonable, so it cannot be put in a spawn.
	 */
	public static final EntityType<CrystalPillarEntity> CRYSTAL_PILLAR = Registry.register(Registries.ENTITY_TYPE,
		id("crystal_pillar"),
		EntityType.Builder.<CrystalPillarEntity>create(CrystalPillarEntity::new, SpawnGroup.MISC)
			.setDimensions(1.2F, 2.8F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(10)
			.build("crystal_pillar"));

	/** Crystal spike / falling crystal of the Goblin Devourer's phase 2 (visual only). Not summonable. */
	public static final EntityType<DevourerCrystalEntity> DEVOURER_CRYSTAL = Registry.register(Registries.ENTITY_TYPE,
		id("devourer_crystal"),
		EntityType.Builder.<DevourerCrystalEntity>create(DevourerCrystalEntity::new, SpawnGroup.MISC)
			.setDimensions(1.0F, 1.5F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(8)
			.build("devourer_crystal"));

	/**
	 * Head of the Goblin Devourer's crystal hook (hotfix 1.49.0): the same visual-only crystal, but synced every tick
	 * because the boss moves it.
	 */
	public static final EntityType<DevourerCrystalEntity> DEVOURER_HOOK = Registry.register(Registries.ENTITY_TYPE,
		id("devourer_hook"),
		EntityType.Builder.<DevourerCrystalEntity>create(DevourerCrystalEntity::new, SpawnGroup.MISC)
			.setDimensions(0.6F, 0.6F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(8)
			.trackingTickInterval(1)
			.build("devourer_hook"));

	/** Poor goblin miner with a pickaxe (mine zones). */
	public static final EntityType<GoblinMinerEntity> GOBLIN_MINER = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_miner"),
		EntityType.Builder.create(GoblinMinerEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.2F)
			.maxTrackingRange(8)
			.build("goblin_miner"));

	public static final Item GOBLIN_MINER_SPAWN_EGG = Registry.register(Registries.ITEM, id("goblin_miner_spawn_egg"),
		new SpawnEggItem(GOBLIN_MINER, 0x4E7A2E, 0x7F7F7F, new FabricItemSettings()));

	/** Mini boss of the mine zones, with a drill in each hand. */
	public static final EntityType<GreatGoblinMinerEntity> GREAT_GOBLIN_MINER = Registry.register(Registries.ENTITY_TYPE,
		id("great_goblin_miner"),
		EntityType.Builder.create(GreatGoblinMinerEntity::new, SpawnGroup.MONSTER)
			.setDimensions(1.0F, 2.1F)
			.maxTrackingRange(10)
			.build("great_goblin_miner"));

	public static final Item GREAT_GOBLIN_MINER_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("great_goblin_miner_spawn_egg"),
		new SpawnEggItem(GREAT_GOBLIN_MINER, 0x4E7A2E, 0x6A3E9A, new FabricItemSettings()));

	/** Earth mage goblin: keeps its distance and casts spells marked by a magic circle on the ground. */
	public static final EntityType<GoblinShamanEntity> GOBLIN_SHAMAN = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_shaman"),
		EntityType.Builder.create(GoblinShamanEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.2F)
			.maxTrackingRange(8)
			.build("goblin_shaman"));

	public static final Item GOBLIN_SHAMAN_SPAWN_EGG = Registry.register(Registries.ITEM, id("goblin_shaman_spawn_egg"),
		new SpawnEggItem(GOBLIN_SHAMAN, 0x4E7A2E, 0x7FE0C0, new FabricItemSettings()));

	/**
	 * Magic circle of the goblin shaman's spells. Not summonable and without attributes, so it is never offered as
	 * a spawn. The box covers the widest circle so it is not culled while its centre is off screen.
	 */
	public static final EntityType<ShamanCircleEntity> SHAMAN_CIRCLE = Registry.register(Registries.ENTITY_TYPE,
		id("shaman_circle"),
		EntityType.Builder.<ShamanCircleEntity>create(ShamanCircleEntity::new, SpawnGroup.MISC)
			.setDimensions(5.0F, 0.25F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(8)
			.trackingTickInterval(Integer.MAX_VALUE)
			.build("shaman_circle"));

	/** Roots of the goblin shaman's root spell (purely visual + one hit, see ShamanRootEntity). */
	public static final EntityType<ShamanRootEntity> SHAMAN_ROOT = Registry.register(Registries.ENTITY_TYPE,
		id("shaman_root"),
		EntityType.Builder.<ShamanRootEntity>create(ShamanRootEntity::new, SpawnGroup.MISC)
			.setDimensions(2.0F, 1.5F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(8)
			.trackingTickInterval(Integer.MAX_VALUE)
			.build("shaman_root"));

	/** Arrow shot by goblin archers (own type so other mods' arrow tweaks do not apply). */
	public static final EntityType<GoblinArrowEntity> GOBLIN_ARROW = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_arrow"),
		EntityType.Builder.<GoblinArrowEntity>create(GoblinArrowEntity::new, SpawnGroup.MISC)
			.setDimensions(0.5F, 0.5F)
			.maxTrackingRange(4)
			.trackingTickInterval(20)
			.build("goblin_arrow"));

	/** Slow fireball thrown by goblin pyromancers. Not summonable and without attributes. */
	public static final EntityType<PyromancerFireballEntity> PYROMANCER_FIREBALL = Registry.register(Registries.ENTITY_TYPE,
		id("pyromancer_fireball"),
		EntityType.Builder.<PyromancerFireballEntity>create(PyromancerFireballEntity::new, SpawnGroup.MISC)
			.setDimensions(0.5F, 0.5F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(6)
			.trackingTickInterval(1)
			.build("pyromancer_fireball"));

	/** Armour-piercing bolt shot by goblin crossbowmen. Not summonable and without attributes. */
	public static final EntityType<GoblinBoltEntity> GOBLIN_BOLT = Registry.register(Registries.ENTITY_TYPE,
		id("goblin_bolt"),
		EntityType.Builder.<GoblinBoltEntity>create(GoblinBoltEntity::new, SpawnGroup.MISC)
			.setDimensions(0.5F, 0.5F)
			.disableSummon()
			.maxTrackingRange(6)
			.trackingTickInterval(20)
			.build("goblin_bolt"));

	/** Four-armed cave creature of floor 5 (fase 42): silk ambushes and thrown daggers, in big camps of its own kind. */
	public static final EntityType<ChitineEntity> CHITINE = Registry.register(Registries.ENTITY_TYPE,
		id("chitine"),
		EntityType.Builder.create(ChitineEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.7F, 1.75F)
			.maxTrackingRange(8)
			.build("chitine"));

	public static final Item CHITINE_SPAWN_EGG = Registry.register(Registries.ITEM, id("chitine_spawn_egg"),
		new SpawnEggItem(CHITINE, 0x3A3A40, 0xE3DCC6, new FabricItemSettings()));

	/** Dagger thrown by chitines. Not summonable and without attributes. */
	public static final EntityType<ChitineDaggerEntity> CHITINE_DAGGER = Registry.register(Registries.ENTITY_TYPE,
		id("chitine_dagger"),
		EntityType.Builder.<ChitineDaggerEntity>create(ChitineDaggerEntity::new, SpawnGroup.MISC)
			.setDimensions(0.4F, 0.4F)
			.disableSummon()
			.maxTrackingRange(6)
			.trackingTickInterval(20)
			.build("chitine_dagger"));

	/** "Acólito de la Luz": ranged caster of the Luminar small dungeon. */
	public static final EntityType<LuminarAcolyteEntity> LUMINAR_ACOLYTE = Registry.register(Registries.ENTITY_TYPE,
		id("luminar_acolyte"),
		EntityType.Builder.create(LuminarAcolyteEntity::new, SpawnGroup.MONSTER)
			.setDimensions(0.6F, 1.95F)
			.maxTrackingRange(8)
			.build("luminar_acolyte"));

	public static final Item LUMINAR_ACOLYTE_SPAWN_EGG = Registry.register(Registries.ITEM,
		id("luminar_acolyte_spawn_egg"),
		new SpawnEggItem(LUMINAR_ACOLYTE, 0xECE6F0, 0xDDAA3C, new FabricItemSettings()));

	/** Light bolt shot by Luminar acolytes. Not summonable and without attributes, so it is never offered as a spawn. */
	public static final EntityType<LightBoltEntity> LIGHT_BOLT = Registry.register(Registries.ENTITY_TYPE,
		id("light_bolt"),
		EntityType.Builder.<LightBoltEntity>create(LightBoltEntity::new, SpawnGroup.MISC)
			.setDimensions(0.4F, 0.4F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(6)
			.trackingTickInterval(1)
			.build("light_bolt"));

	/** Mana orb cast by the mage staff of the players (fase 29). Not summonable and without attributes. */
	public static final EntityType<ManaOrbEntity> MANA_ORB = Registry.register(Registries.ENTITY_TYPE,
		id("mana_orb"),
		EntityType.Builder.<ManaOrbEntity>create(ManaOrbEntity::new, SpawnGroup.MISC)
			.setDimensions(0.5F, 0.5F)
			.disableSummon()
			.makeFireImmune()
			.maxTrackingRange(6)
			.trackingTickInterval(1)
			.build("mana_orb"));

	/** Frost orb of the frost staff (1.55.0): the mana orb with the look of its school. */
	public static final EntityType<ManaOrbEntity> FROST_ORB = orbType("frost_orb");

	/** Fire orb of the fire staff (1.55.0): the mana orb with the look of its school. */
	public static final EntityType<ManaOrbEntity> FIRE_ORB = orbType("fire_orb");

	private static EntityType<ManaOrbEntity> orbType(String name) {
		return Registry.register(Registries.ENTITY_TYPE, id(name),
			EntityType.Builder.<ManaOrbEntity>create(ManaOrbEntity::new, SpawnGroup.MISC)
				.setDimensions(0.5F, 0.5F)
				.disableSummon()
				.makeFireImmune()
				.maxTrackingRange(6)
				.trackingTickInterval(1)
				.build(name));
	}

	// Peaceful livestock of the goblin cave (fase 40). MISC group: they never spawn naturally nor count against the
	// vanilla animal cap; they come from spawn eggs and then breed.
	public static final EntityType<SpiralRamEntity> SPIRAL_RAM = Registry.register(Registries.ENTITY_TYPE,
		id("spiral_ram"),
		EntityType.Builder.create(SpiralRamEntity::new, SpawnGroup.MISC)
			.setDimensions(0.9F, 1.3F)
			.maxTrackingRange(10)
			.build("spiral_ram"));

	public static final Item SPIRAL_RAM_SPAWN_EGG = Registry.register(Registries.ITEM, id("spiral_ram_spawn_egg"),
		new SpawnEggItem(SPIRAL_RAM, 0xEDE4CF, 0x3A3330, new FabricItemSettings()));

	public static final EntityType<HornedAurochsEntity> HORNED_AUROCHS = Registry.register(Registries.ENTITY_TYPE,
		id("horned_aurochs"),
		EntityType.Builder.create(HornedAurochsEntity::new, SpawnGroup.MISC)
			.setDimensions(1.2F, 1.6F)
			.maxTrackingRange(10)
			.build("horned_aurochs"));

	public static final Item HORNED_AUROCHS_SPAWN_EGG = Registry.register(Registries.ITEM, id("horned_aurochs_spawn_egg"),
		new SpawnEggItem(HORNED_AUROCHS, 0x8A4A2A, 0xECE3CC, new FabricItemSettings()));

	public static final EntityType<MossmawEntity> MOSSMAW = Registry.register(Registries.ENTITY_TYPE,
		id("mossmaw"),
		EntityType.Builder.create(MossmawEntity::new, SpawnGroup.MISC)
			.setDimensions(1.2F, 1.15F)
			.maxTrackingRange(10)
			.build("mossmaw"));

	public static final Item MOSSMAW_SPAWN_EGG = Registry.register(Registries.ITEM, id("mossmaw_spawn_egg"),
		new SpawnEggItem(MOSSMAW, 0x5C6066, 0x557530, new FabricItemSettings()));

	public static final EntityType<ManaPeafowlEntity> MANA_PEAFOWL = Registry.register(Registries.ENTITY_TYPE,
		id("mana_peafowl"),
		EntityType.Builder.create(ManaPeafowlEntity::new, SpawnGroup.MISC)
			.setDimensions(0.7F, 1.2F)
			.maxTrackingRange(10)
			.build("mana_peafowl"));

	public static final Item MANA_PEAFOWL_SPAWN_EGG = Registry.register(Registries.ITEM, id("mana_peafowl_spawn_egg"),
		new SpawnEggItem(MANA_PEAFOWL, 0x7A4A2A, 0x7FF5C4, new FabricItemSettings()));

	private ModMobs() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(GOBLIN, GoblinEntity.createGoblinAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_ARCHER, GoblinArcherEntity.createGoblinArcherAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_CROSSBOWMAN,
			GoblinCrossbowmanEntity.createGoblinCrossbowmanAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_PYROMANCER,
			GoblinPyromancerEntity.createGoblinPyromancerAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_WOLF_RIDER,
			GoblinWolfRiderEntity.createGoblinWolfRiderAttributes());
		FabricDefaultAttributeRegistry.register(GREAT_GOBLIN, GreatGoblinEntity.createGreatGoblinAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_BERSERKER,
			GoblinBerserkerEntity.createGoblinBerserkerAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_DEVOURER,
			GoblinDevourerEntity.createGoblinDevourerAttributes());
		FabricDefaultAttributeRegistry.register(CRYSTAL_PILLAR, CrystalPillarEntity.createCrystalPillarAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_MINER, GoblinMinerEntity.createGoblinMinerAttributes());
		FabricDefaultAttributeRegistry.register(GREAT_GOBLIN_MINER,
			GreatGoblinMinerEntity.createGreatGoblinMinerAttributes());
		FabricDefaultAttributeRegistry.register(GOBLIN_SHAMAN, GoblinShamanEntity.createGoblinShamanAttributes());
		FabricDefaultAttributeRegistry.register(CHITINE, ChitineEntity.createChitineAttributes());
		FabricDefaultAttributeRegistry.register(LUMINAR_ACOLYTE, LuminarAcolyteEntity.createLuminarAcolyteAttributes());
		FabricDefaultAttributeRegistry.register(SPIRAL_RAM, SpiralRamEntity.createSpiralRamAttributes());
		FabricDefaultAttributeRegistry.register(HORNED_AUROCHS, HornedAurochsEntity.createHornedAurochsAttributes());
		FabricDefaultAttributeRegistry.register(MOSSMAW, MossmawEntity.createMossmawAttributes());
		FabricDefaultAttributeRegistry.register(MANA_PEAFOWL, ManaPeafowlEntity.createManaPeafowlAttributes());
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> {
			entries.add(GOBLIN_SPAWN_EGG);
			entries.add(GOBLIN_ARCHER_SPAWN_EGG);
			entries.add(GOBLIN_CROSSBOWMAN_SPAWN_EGG);
			entries.add(GOBLIN_PYROMANCER_SPAWN_EGG);
			entries.add(GOBLIN_WOLF_RIDER_SPAWN_EGG);
			entries.add(GREAT_GOBLIN_SPAWN_EGG);
			entries.add(GOBLIN_BERSERKER_SPAWN_EGG);
			entries.add(GOBLIN_DEVOURER_SPAWN_EGG);
			entries.add(GOBLIN_MINER_SPAWN_EGG);
			entries.add(GREAT_GOBLIN_MINER_SPAWN_EGG);
			entries.add(GOBLIN_SHAMAN_SPAWN_EGG);
			entries.add(CHITINE_SPAWN_EGG);
			entries.add(LUMINAR_ACOLYTE_SPAWN_EGG);
			entries.add(SPIRAL_RAM_SPAWN_EGG);
			entries.add(HORNED_AUROCHS_SPAWN_EGG);
			entries.add(MOSSMAW_SPAWN_EGG);
			entries.add(MANA_PEAFOWL_SPAWN_EGG);
		});
	}

	/** True for entities registered by this mod (namespace {@code dungeonmanager}). */
	public static boolean isModEntity(Identifier entityId) {
		return entityId != null && DungeonManager.MOD_ID.equals(entityId.getNamespace());
	}

	private static Identifier id(String path) {
		return new Identifier(DungeonManager.MOD_ID, path);
	}
}
