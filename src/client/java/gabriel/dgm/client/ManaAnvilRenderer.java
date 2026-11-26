package gabriel.dgm.client;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.ManaAnvilBlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses geo/block/mana_anvil.geo.json, animations/block/mana_anvil.animation.json ({@code idle}, {@code upgrade}) and
 * textures/block/mana_anvil.png; the mana veins, the core, the runes and the hammer head glow through
 * mana_anvil_glowmask.png. Turned by the block's FACING (GeoBlockRenderer reads it).
 */
public class ManaAnvilRenderer extends GeoBlockRenderer<ManaAnvilBlockEntity> {
	public ManaAnvilRenderer(BlockEntityRendererFactory.Context context) {
		super(new DefaultedBlockGeoModel<>(new Identifier(DungeonManager.MOD_ID, "mana_anvil")));
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
