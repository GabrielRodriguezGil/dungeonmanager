package gabriel.dgm.client.mobs.goblin.greatgoblin;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.greatgoblin.GreatGoblinEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Uses assets/dungeonmanager/geo/entity/great_goblin.geo.json, animations/entity/great_goblin.animation.json
 * and textures/entity/great_goblin.png. The "head" bone follows where the goblin looks.
 */
public class GreatGoblinRenderer extends GeoEntityRenderer<GreatGoblinEntity> {
	public GreatGoblinRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "great_goblin"), true));
		this.shadowRadius = 0.8F;
	}
}
