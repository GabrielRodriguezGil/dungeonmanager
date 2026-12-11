package gabriel.dgm.client.mobs.goblin.miner;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.miner.GoblinMinerEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_miner.geo.json, animations/entity/goblin_miner.animation.json
 * and textures/entity/goblin_miner.png. The "head" bone follows where the goblin looks.
 */
public class GoblinMinerRenderer extends GeoEntityRenderer<GoblinMinerEntity> {
	public GoblinMinerRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin_miner"), true));
		this.shadowRadius = 0.4F;
	}
}
