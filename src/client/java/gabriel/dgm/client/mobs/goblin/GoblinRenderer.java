package gabriel.dgm.client.mobs.goblin;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin.geo.json, animations/entity/goblin.animation.json
 * and textures/entity/goblin.png. The "head" bone follows where the goblin looks.
 */
public class GoblinRenderer extends GeoEntityRenderer<GoblinEntity> {
	public GoblinRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin"), true));
		this.shadowRadius = 0.4F;
	}
}
