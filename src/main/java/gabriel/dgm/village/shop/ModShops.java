package gabriel.dgm.village.shop;

import java.util.EnumMap;
import java.util.Map;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** Registers the five shop displays (phase 34c). */
public final class ModShops {
	public static final Map<ShopKind, ShopDisplayBlock> BLOCKS = new EnumMap<>(ShopKind.class);

	static {
		for (ShopKind kind : ShopKind.values()) {
			ShopDisplayBlock block = new ShopDisplayBlock(kind, AbstractBlock.Settings.create().strength(2.0F, 3_600_000.0F)
				.sounds(BlockSoundGroup.WOOD).nonOpaque().pistonBehavior(PistonBehavior.BLOCK));
			Identifier id = new Identifier(DungeonManager.MOD_ID, "shop_" + kind.id);
			Registry.register(Registries.BLOCK, id, block);
			Registry.register(Registries.ITEM, id, new BlockItem(block, new FabricItemSettings()));
			BLOCKS.put(kind, block);
		}
	}

	public static final BlockEntityType<ShopDisplayBlockEntity> DISPLAY_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
		new Identifier(DungeonManager.MOD_ID, "shop_display"),
		FabricBlockEntityTypeBuilder.create(ShopDisplayBlockEntity::new, BLOCKS.values().toArray(new Block[0])).build());

	private ModShops() {
	}

	public static void register() {
		ShopNetworking.register();
		ShopMail.register();
		// Second guard: only the owner and ops break a display, whatever the breaking speed says.
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) ->
			!(be instanceof ShopDisplayBlockEntity display) || ShopDisplayBlock.canManage(player, display));
	}
}
