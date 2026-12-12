package gabriel.dgm.client.mobs.chitine;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.chitine.ChitineDaggerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Dagger thrown by the chitine: geo/entity/chitine_dagger.geo.json, animations/entity/chitine_dagger.animation.json
 * ("spin", end over end) and textures/entity/chitine_dagger.png. Turned towards where it flies.
 */
public class ChitineDaggerRenderer extends GeoEntityRenderer<ChitineDaggerEntity> {
	public ChitineDaggerRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "chitine_dagger")));
	}

	@Override
	public void render(ChitineDaggerEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
			VertexConsumerProvider bufferSource, int packedLight) {
		poseStack.push();
		// Projectile yaw is atan2(x, z); the renderer already turns the model half a circle, so its front is +z here.
		poseStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(
			MathHelper.lerpAngleDegrees(partialTick, entity.prevYaw, entity.getYaw())));
		poseStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(
			-MathHelper.lerp(partialTick, entity.prevPitch, entity.getPitch())));
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
		poseStack.pop();
	}
}
