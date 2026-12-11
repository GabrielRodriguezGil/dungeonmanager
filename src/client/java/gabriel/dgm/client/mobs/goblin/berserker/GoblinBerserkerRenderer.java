package gabriel.dgm.client.mobs.goblin.berserker;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.berserker.GoblinBerserkerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Uses assets/dungeonmanager/geo/entity/goblin_berserker.geo.json, animations/entity/goblin_berserker.animation.json
 * and textures/entity/goblin_berserker.png. The "head" bone follows where the goblin looks.
 * <ul>
 *   <li>The left axe ({@code axe_left} bone) is hidden while it flies as a boomerang.</li>
 *   <li>When enraged, the eyes glow red through textures/entity/goblin_berserker_glowmask.png.</li>
 * </ul>
 */
public class GoblinBerserkerRenderer extends GeoEntityRenderer<GoblinBerserkerEntity> {
	public GoblinBerserkerRenderer(EntityRendererFactory.Context context) {
		super(context, new Model());
		this.shadowRadius = 1.0F;
		addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(MatrixStack poseStack, GoblinBerserkerEntity animatable, BakedGeoModel bakedModel,
					RenderLayer renderType, VertexConsumerProvider bufferSource, VertexConsumer buffer,
					float partialTick, int packedLight, int packedOverlay) {
				if (animatable.isEnraged()) {
					super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer, partialTick,
						packedLight, packedOverlay);
				}
			}
		});
	}

	private static final class Model extends DefaultedEntityGeoModel<GoblinBerserkerEntity> {
		Model() {
			super(new Identifier(DungeonManager.MOD_ID, "goblin_berserker"), true);
		}

		@Override
		public void setCustomAnimations(GoblinBerserkerEntity animatable, long instanceId,
				AnimationState<GoblinBerserkerEntity> animationState) {
			super.setCustomAnimations(animatable, instanceId, animationState);
			CoreGeoBone axe = getAnimationProcessor().getBone("axe_left");
			if (axe != null) {
				axe.setHidden(animatable.isAxeThrown());
			}
		}
	}
}
