package gabriel.dgm.client.mobs.goblin.crossbowman;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.crossbowman.GoblinCrossbowmanEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_crossbowman.geo.json, animations/entity/goblin_crossbowman.animation.json
 * and textures/entity/goblin_crossbowman.png. The yellow eyes and the green runes of the crossbow glow in the dark
 * through textures/entity/goblin_crossbowman_glowmask.png.
 */
public class GoblinCrossbowmanRenderer extends GeoEntityRenderer<GoblinCrossbowmanEntity> {
	public GoblinCrossbowmanRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "goblin_crossbowman"), true));
		this.shadowRadius = 0.4F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
