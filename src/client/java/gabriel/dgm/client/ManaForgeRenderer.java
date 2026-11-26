package gabriel.dgm.client;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.ManaForgeBlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses geo/block/mana_forge.geo.json, animations/block/mana_forge.animation.json ({@code idle}, {@code infuse}) and
 * textures/block/mana_forge.png; the embers, the crucible and the mana runes glow through mana_forge_glowmask.png.
 * Turned by the block's FACING (GeoBlockRenderer reads it).
 */
public class ManaForgeRenderer extends GeoBlockRenderer<ManaForgeBlockEntity> {
	public ManaForgeRenderer(BlockEntityRendererFactory.Context context) {
		super(new DefaultedBlockGeoModel<>(new Identifier(DungeonManager.MOD_ID, "mana_forge")));
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
