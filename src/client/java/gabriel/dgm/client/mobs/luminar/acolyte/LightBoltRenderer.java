package gabriel.dgm.client.mobs.luminar.acolyte;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.luminar.acolyte.LightBoltEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Light bolt of the Luminar acolyte (geo/entity/luminar/light_bolt.geo.json), always drawn full-bright. */
public class LightBoltRenderer extends GeoEntityRenderer<LightBoltEntity> {
	public LightBoltRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "luminar/light_bolt")));
		this.shadowRadius = 0.0F;
	}

	@Override
	public void render(LightBoltEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
			VertexConsumerProvider bufferSource, int packedLight) {
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightmapTextureManager.MAX_LIGHT_COORDINATE);
	}
}
