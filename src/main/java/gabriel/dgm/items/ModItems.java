package gabriel.dgm.items;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.loot.LootItems;
import gabriel.dgm.items.manacore.ManaCoreGrade;
import gabriel.dgm.items.manacore.ManaCoreItem;
import gabriel.dgm.items.manacore.ManaCoreLootFunction;
import gabriel.dgm.items.manacore.ManaCoreSize;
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

    /** Mana cores, one per size × grade ({@code mana_core_<size>_<grade>}), registered by size and then by grade. */
    private static final ManaCoreItem[][] MANA_CORES = registerManaCores();

    private static ManaCoreItem[][] registerManaCores() {
        ManaCoreSize[] sizes = ManaCoreSize.values();
        ManaCoreGrade[] grades = ManaCoreGrade.values();
        ManaCoreItem[][] cores = new ManaCoreItem[sizes.length][grades.length];
        for (ManaCoreSize size : sizes) {
            for (ManaCoreGrade grade : grades) {
                cores[size.ordinal()][grade.ordinal()] = Registry.register(
                        Registries.ITEM,
                        new Identifier(DungeonManager.MOD_ID, "mana_core_" + size.id() + "_" + grade.id()),
                        new ManaCoreItem(size, grade, new FabricItemSettings()));
            }
        }
        return cores;
    }

    /** The mana core of that size and grade. */
    public static ManaCoreItem manaCore(ManaCoreSize size, ManaCoreGrade grade) {
        return MANA_CORES[size.ordinal()][grade.ordinal()];
    }

    /** Every mana core. */
    public static java.util.List<ManaCoreItem> manaCores() {
        java.util.List<ManaCoreItem> all = new java.util.ArrayList<>();
        for (ManaCoreItem[] bySize : MANA_CORES) {
            all.addAll(java.util.List.of(bySize));
        }
        return all;
    }

    public static void registerModItems() {
        ManaCoreLootFunction.register();
        LootItems.register();
        gabriel.dgm.items.farm.FarmItems.register();
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT)
                .register(entries -> entries.add(SIMPLESWORD));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS)
                .register(entries -> entries.add(MANA_SHARD));
    }

    private ModItems() {
    }
}


