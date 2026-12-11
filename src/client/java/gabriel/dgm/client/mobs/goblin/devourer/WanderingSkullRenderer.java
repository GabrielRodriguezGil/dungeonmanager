package gabriel.dgm.client.mobs.goblin.devourer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.devourer.WanderingSkullEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Wandering skull of the Goblin Devourer: geo/entity/wandering_skull.geo.json (same UVs as the skulls on the boss's
 * back), animations/entity/wandering_skull.animation.json ("fly") and the boss's own texture, so the thrown skull
 * looks like the one that left its stick. Drawn bigger than on the back, full-bright and facing where it flies; the
 * green fire is made of particles spawned by the entity.
 */
public class WanderingSkullRenderer extends GeoEntityRenderer<WanderingSkullEntity> {
	private static final float SCALE = 1.75F;

	public WanderingSkullRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<WanderingSkullEntity>(
			new Identifier(DungeonManager.MOD_ID, "wandering_skull"))
			.withAltTexture(new Identifier(DungeonManager.MOD_ID, "goblin_devourer")));
		withScale(SCALE);
		this.shadowRadius = 0.2F;
	}

	@Override
	public void render(WanderingSkullEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
			VertexConsumerProvider bufferSource, int packedLight) {
		poseStack.push();
		float yaw = MathHelper.lerpAngleDegrees(partialTick, entity.prevYaw, entity.getYaw());
		poseStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - yaw));
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource,
			LightmapTextureManager.MAX_LIGHT_COORDINATE);
		poseStack.pop();
	}
}
