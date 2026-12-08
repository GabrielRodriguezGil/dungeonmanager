package gabriel.dgm.village;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

/** Registers what the villages add: the NPC entity and the village wand. */
public final class ModVillage {
	public static final EntityType<VillagerNpcEntity> VILLAGER_NPC = Registry.register(Registries.ENTITY_TYPE,
		new Identifier(DungeonManager.MOD_ID, "villager_npc"),
		EntityType.Builder.create(VillagerNpcEntity::new, SpawnGroup.MISC)
			.setDimensions(0.6F, 1.8F)
			.makeFireImmune()
			.maxTrackingRange(10)
			.build("villager_npc"));

	public static final Item VILLAGE_WAND = Registry.register(Registries.ITEM,
		new Identifier(DungeonManager.MOD_ID, "village_wand"),
		new Item(new FabricItemSettings().maxCount(1).rarity(Rarity.EPIC)));

	private ModVillage() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(VILLAGER_NPC, VillagerNpcEntity.createAttributes());
		VillageWand.register();
	}
}
