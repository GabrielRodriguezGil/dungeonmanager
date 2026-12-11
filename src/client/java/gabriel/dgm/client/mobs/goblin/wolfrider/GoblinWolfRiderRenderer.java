package gabriel.dgm.client.mobs.goblin.wolfrider;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.wolfrider.GoblinWolfRiderEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_wolf_rider.geo.json, animations/entity/goblin_wolf_rider.animation.json
 * and textures/entity/goblin_wolf_rider.png (wolf and rider in one model). The wolf's pale eyes glow faintly through
 * textures/entity/goblin_wolf_rider_glowmask.png. The "head" bone (the goblin's) follows the look direction.
 */
public class GoblinWolfRiderRenderer extends GeoEntityRenderer<GoblinWolfRiderEntity> {
	public GoblinWolfRiderRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin_wolf_rider"), true));
		this.shadowRadius = 0.8F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
