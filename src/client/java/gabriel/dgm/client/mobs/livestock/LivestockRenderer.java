package gabriel.dgm.client.mobs.livestock;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.livestock.LivestockEntity;
import gabriel.dgm.mobs.livestock.SpiralRamEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Renderer of the cave livestock (fase 40). Uses assets/dungeonmanager/geo/entity/&lt;name&gt;.geo.json,
 * animations/entity/&lt;name&gt;.animation.json and textures/entity/&lt;name&gt;.png (made by
 * tools/generate_cave_farm.py); the "head" bone follows the look direction. Calves are drawn at half size. The
 * spiral ram hides its "wool" bone while sheared; the aurochs' mana band and the peafowl's tail eyes glow through
 * &lt;name&gt;_glowmask.png.
 */
public class LivestockRenderer<T extends LivestockEntity> extends GeoEntityRenderer<T> {
	public LivestockRenderer(EntityRendererFactory.Context context, String name, float shadow, boolean glows) {
		super(context, new LivestockModel<>(new Identifier(DungeonManager.MOD_ID, name)));
		this.shadowRadius = shadow;
		if (glows) {
			addRenderLayer(new AutoGlowingGeoLayer<>(this));
		}
	}

	@Override
	public void render(T entity, float entityYaw, float partialTick, MatrixStack poseStack,
			VertexConsumerProvider bufferSource, int packedLight) {
		if (entity.isBaby()) {
			poseStack.push();
			poseStack.scale(0.5F, 0.5F, 0.5F);
			super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
			poseStack.pop();
		} else {
			super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
		}
	}

	/** Default model with a head that turns, plus the sheared look of the ram. */
	private static final class LivestockModel<T extends LivestockEntity> extends DefaultedEntityGeoModel<T> {
		LivestockModel(Identifier id) {
			super(id, true);
		}

		@Override
		public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> animationState) {
			super.setCustomAnimations(animatable, instanceId, animationState);
			if (animatable instanceof SpiralRamEntity ram) {
				CoreGeoBone wool = getAnimationProcessor().getBone("wool");
				if (wool != null) {
					wool.setHidden(ram.isSheared());
				}
			}
		}
	}
}
