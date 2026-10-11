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

    public static void registerModItems() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT)
                .register(entries -> entries.add(SIMPLESWORD));
    }

    private ModItems() {
    }
}


