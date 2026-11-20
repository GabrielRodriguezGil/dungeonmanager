package gabriel.dgm.items;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.ModBlocks;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Creative tab of the mod. Lists every item of the {@code dungeonmanager} namespace in
 * registration order, so new items, blocks and spawn eggs show up without touching this class.
 */
public final class ModItemGroup {
	public static final ItemGroup MAIN = Registry.register(
		Registries.ITEM_GROUP,
		new Identifier(DungeonManager.MOD_ID, "main"),
		FabricItemGroup.builder()
			.displayName(Text.translatable("itemGroup.dungeonmanager.main"))
			.icon(() -> new ItemStack(ModBlocks.MANA_CRYSTAL_LARGE))
			.entries((context, entries) -> {
				// Iterating the registry follows raw-id (registration) order; getIds() would not.
				for (Item item : Registries.ITEM) {
					if (DungeonManager.MOD_ID.equals(Registries.ITEM.getId(item).getNamespace())) {
						entries.add(item);
					}
				}
			})
			.build());

	/** Forces the class to load; call after items, blocks and mobs are registered. */
	public static void register() {
	}

	private ModItemGroup() {
	}
}
