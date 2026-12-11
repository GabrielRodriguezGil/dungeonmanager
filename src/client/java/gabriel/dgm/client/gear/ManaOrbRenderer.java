package gabriel.dgm.client.gear;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.weapons.ManaOrbEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Mana orb of the mage staff (geo/entity/mana_orb.geo.json, fase 29), always drawn full-bright. */
public class ManaOrbRenderer extends GeoEntityRenderer<ManaOrbEntity> {
	public ManaOrbRenderer(EntityRendererFactory.Context context) {
		super(context, new DefaultedEntityGeoModel<>(new Identifier(DungeonManager.MOD_ID, "mana_orb")));
		this.shadowRadius = 0.0F;
	}

	@Override
	public void render(ManaOrbEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
			VertexConsumerProvider bufferSource, int packedLight) {
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightmapTextureManager.MAX_LIGHT_COORDINATE);
	}
}
