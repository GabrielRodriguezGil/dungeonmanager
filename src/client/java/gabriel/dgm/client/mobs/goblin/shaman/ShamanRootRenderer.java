package gabriel.dgm.client.mobs.goblin.shaman;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.shaman.ShamanRootEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/shaman_root.geo.json, animations/entity/shaman_root.animation.json and
 * textures/entity/shaman_root.png; the mint tips glow through shaman_root_glowmask.png.
 */
public class ShamanRootRenderer extends GeoEntityRenderer<ShamanRootEntity> {
	public ShamanRootRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "shaman_root")));
		this.shadowRadius = 0.0F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}
}
