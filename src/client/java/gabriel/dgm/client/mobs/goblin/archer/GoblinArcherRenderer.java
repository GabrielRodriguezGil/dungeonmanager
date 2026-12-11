package gabriel.dgm.client.mobs.goblin.archer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.archer.GoblinArcherEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_archer.geo.json, animations/entity/goblin_archer.animation.json
 * and textures/entity/goblin_archer.png. The bow is part of the model; the vanilla bow the entity holds for its
 * AI is not rendered.
 */
public class GoblinArcherRenderer extends GeoEntityRenderer<GoblinArcherEntity> {
	public GoblinArcherRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin_archer"), true));
		this.shadowRadius = 0.4F;
	}
}
