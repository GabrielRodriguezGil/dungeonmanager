package gabriel.dgm.client.mobs.goblin.pyromancer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.pyromancer.PyromancerFireballEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Fireball of the goblin pyromancer (geo/entity/pyromancer_fireball.geo.json): a white-hot core inside a broken
 * shell of fire, always drawn full-bright. The trail is made of particles spawned by
 * the entity.
 */
public class PyromancerFireballRenderer extends GeoEntityRenderer<PyromancerFireballEntity> {
	public PyromancerFireballRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "pyromancer_fireball")));
		this.shadowRadius = 0.0F;
	}

	@Override
	public void render(PyromancerFireballEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
			VertexConsumerProvider bufferSource, int packedLight) {
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource,
			LightmapTextureManager.MAX_LIGHT_COORDINATE);
	}
}
