package gabriel.dgm.client.mobs.goblin.berserker;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.berserker.BerserkerAxeEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Boomerang axe of the Goblin Berserker: geo/entity/berserker_axe.geo.json (same UVs as the axes of the big model),
 * animations/entity/berserker_axe.animation.json ("spin") and the berserker's own texture, so the thrown axe looks
 * exactly like the one in its hand.
 */
public class BerserkerAxeRenderer extends GeoEntityRenderer<BerserkerAxeEntity> {
	public BerserkerAxeRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<BerserkerAxeEntity>(
			new Identifier(DungeonManager.MOD_ID, "berserker_axe"))
			.withAltTexture(new Identifier(DungeonManager.MOD_ID, "goblin_berserker")));
		this.shadowRadius = 0.2F;
	}
}
