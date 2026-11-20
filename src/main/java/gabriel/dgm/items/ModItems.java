package gabriel.dgm.items;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ModItems {
    public static final Item SIMPLESWORD = Registry.register(
            Registries.ITEM,
            new Identifier(DungeonManager.MOD_ID, "simplesword"),
            new SwordItem(
                    ToolMaterials.WOOD,
                    4,
                    -2.4F,
                    new FabricItemSettings()
            )
    );

    /** Fragment of mana crystal, dropped by the mana crystals of the mines. Crafting material. */
    public static final Item MANA_SHARD = Registry.register(
            Registries.ITEM,
            new Identifier(DungeonManager.MOD_ID, "mana_shard"),
            new Item(new FabricItemSettings())
    );

    public static void registerModItems() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT)
                .register(entries -> entries.add(SIMPLESWORD));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS)
                .register(entries -> entries.add(MANA_SHARD));
    }

    private ModItems() {
    }
}


