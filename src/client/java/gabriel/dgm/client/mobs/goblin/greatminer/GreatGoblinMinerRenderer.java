package gabriel.dgm.client.mobs.goblin.greatminer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.greatminer.GreatGoblinMinerEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Uses assets/dungeonmanager/geo/entity/great_goblin_miner.geo.json,
 * animations/entity/great_goblin_miner.animation.json and textures/entity/great_goblin_miner.png.
 * The "head" bone follows where the goblin looks.
 */
public class GreatGoblinMinerRenderer extends GeoEntityRenderer<GreatGoblinMinerEntity> {
	public GreatGoblinMinerRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "great_goblin_miner"), true));
		this.shadowRadius = 0.85F;
	}
}
