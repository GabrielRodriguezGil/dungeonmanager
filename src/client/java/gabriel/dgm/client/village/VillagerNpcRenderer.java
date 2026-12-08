package gabriel.dgm.client.village;

import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

/**
 * Renders the village NPCs at player size (the models are 2 blocks tall, scaled like a player). Draws the item it
 * carries in its right hand and, above its head, the order bubble of the tavern.
 */
public class VillagerNpcRenderer extends GeoEntityRenderer<VillagerNpcEntity> {
	public VillagerNpcRenderer(EntityRendererFactory.Context context) {
		super(context, new VillagerNpcModel());
		withScale(0.9375F);
		this.shadowRadius = 0.45F;
		addRenderLayer(new BlockAndItemGeoLayer<>(this) {
			@Override
			protected ItemStack getStackForBone(GeoBone bone, VillagerNpcEntity npc) {
				return switch (bone.getName()) {
					case "held_item" -> npc.getHeld().isEmpty() ? null : npc.getHeld();
					case "bubble" -> npc.getBubble().isEmpty() ? null : npc.getBubble();
					default -> null;
				};
			}

			@Override
			protected ModelTransformationMode getTransformTypeForStack(GeoBone bone, ItemStack stack, VillagerNpcEntity npc) {
				return bone.getName().equals("bubble") ? ModelTransformationMode.GROUND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
			}

			@Override
			protected void renderStackForBone(MatrixStack poseStack, GeoBone bone, ItemStack stack, VillagerNpcEntity npc,
					net.minecraft.client.render.VertexConsumerProvider bufferSource, float partialTick, int packedLight, int packedOverlay) {
				poseStack.push();
				if (bone.getName().equals("bubble")) {
					float spin = (npc.age + partialTick) * 3.0F;
					poseStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin));
					poseStack.scale(1.2F, 1.2F, 1.2F);
				} else {
					poseStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
					poseStack.translate(0.0D, 0.1D, -0.05D);
				}
				super.renderStackForBone(poseStack, bone, stack, npc, bufferSource, partialTick, packedLight, packedOverlay);
				poseStack.pop();
			}
		});
	}
}
