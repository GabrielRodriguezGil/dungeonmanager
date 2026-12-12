package gabriel.dgm.client.mobs.chitine;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.chitine.ChitineEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/chitine.geo.json, animations/entity/chitine.animation.json and
 * textures/entity/chitine.png (tools/generate_chitine.py). The four eyes glow through chitine_glowmask.png. The "head"
 * bone follows the look direction.
 */
public class ChitineRenderer extends GeoEntityRenderer<ChitineEntity> {
	/** The skull ends up at about 1.7 blocks, the scale of its camp props. */
	private static final float SCALE = 0.85F;

	public ChitineRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "chitine"), true));
		withScale(SCALE);
		this.shadowRadius = 0.5F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
