package gabriel.dgm.client.mobs.goblin.shaman;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.shaman.GoblinShamanEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_shaman.geo.json, animations/entity/goblin_shaman.animation.json and
 * textures/entity/goblin_shaman.png. The staff gem and the eyes glow in the dark through
 * textures/entity/goblin_shaman_glowmask.png.
 */
public class GoblinShamanRenderer extends GeoEntityRenderer<GoblinShamanEntity> {
	public GoblinShamanRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin_shaman"), true));
		this.shadowRadius = 0.4F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
