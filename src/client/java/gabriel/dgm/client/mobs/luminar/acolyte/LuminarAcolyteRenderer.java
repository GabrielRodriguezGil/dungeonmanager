package gabriel.dgm.client.mobs.luminar.acolyte;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.luminar.acolyte.LuminarAcolyteEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/luminar/luminar_acolyte.geo.json, its animations and texture under the same
 * luminar/ subfolder. The cross of the sceptre glows through luminar_acolyte_glowmask.png.
 */
public class LuminarAcolyteRenderer extends GeoEntityRenderer<LuminarAcolyteEntity> {
	public LuminarAcolyteRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "luminar/luminar_acolyte"), true));
		this.shadowRadius = 0.5F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
