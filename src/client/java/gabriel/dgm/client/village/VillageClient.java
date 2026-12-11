package gabriel.dgm.client.village;

import gabriel.dgm.village.ModVillage;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

/** Client side of the villages (phase 34): NPC renderer, state from the server and the wand outlines. */
public final class VillageClient {
	private VillageClient() {
	}

	public static void init() {
		EntityRendererRegistry.register(ModVillage.VILLAGER_NPC, VillagerNpcRenderer::new);
		VillageClientState.register();
		VillageOutlineRenderer.register();
		WandHud.register();
		TavernMenuScreen.register();
		ShopScreen.register();
		GuildScreen.register();
		EstateScreen.register();
		net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(gabriel.dgm.village.guild.ModGuild.COUNTER,
			net.minecraft.client.render.RenderLayer.getCutout());
		for (gabriel.dgm.village.shop.ShopDisplayBlock block : gabriel.dgm.village.shop.ModShops.BLOCKS.values()) {
			net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(block, net.minecraft.client.render.RenderLayer.getCutout());
		}
		net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(gabriel.dgm.village.shop.ModShops.DISPLAY_ENTITY,
			ShopDisplayRenderer::new);
	}
}
