package gabriel.dgm.client.mobs.goblin.pyromancer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.pyromancer.GoblinPyromancerEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_pyromancer.geo.json, animations/entity/goblin_pyromancer.animation.json
 * and textures/entity/goblin_pyromancer.png. The red eyes and the flames in its hands glow in the dark through
 * textures/entity/goblin_pyromancer_glowmask.png.
 */
public class GoblinPyromancerRenderer extends GeoEntityRenderer<GoblinPyromancerEntity> {
	public GoblinPyromancerRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin_pyromancer"), true));
		this.shadowRadius = 0.4F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
