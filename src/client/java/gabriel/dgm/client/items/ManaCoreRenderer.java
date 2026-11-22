package gabriel.dgm.client.items;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.ManaCoreGrade;
import gabriel.dgm.items.ManaCoreItem;
import gabriel.dgm.items.ManaCoreSize;
import gabriel.dgm.items.ModItems;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.core.object.Color;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Renders the mana cores with their GeckoLib model, also as the inventory icon (the item models use
 * {@code builtin/entity}). One renderer per size: geo/item/mana_core_&lt;size&gt;.geo.json and a grey texture
 * (plus {@code _glowmask}) that are tinted with the colour of the grade. The glow is scaled by the grade, so a
 * Murky core barely shines and a Primordial one shines fully. Prismatic cycles its hue.
 */
public class ManaCoreRenderer extends GeoItemRenderer<ManaCoreItem> {
	/** Milliseconds per full turn of the Prismatic hue. */
	private static final float PRISMATIC_CYCLE_MS = 4000.0F;

	public ManaCoreRenderer(ManaCoreSize size) {
		super(new DefaultedItemGeoModel<>(new Identifier(DungeonManager.MOD_ID, "mana_core_" + size.id())));
		addRenderLayer(new GradeGlowLayer(this));
	}

	/** Registers one renderer per size for all its grades. */
	public static void register() {
		for (ManaCoreSize size : ManaCoreSize.values()) {
			ManaCoreRenderer renderer = new ManaCoreRenderer(size);
			for (ManaCoreGrade grade : ManaCoreGrade.values()) {
				BuiltinItemRendererRegistry.INSTANCE.register(ModItems.manaCore(size, grade), renderer::render);
			}
		}
	}

	/** Translucent, so the crystal looks like glass (the texture alpha sets how see-through each pixel is). */
	@Override
	public RenderLayer getRenderType(ManaCoreItem animatable, Identifier texture,
			@Nullable VertexConsumerProvider bufferSource, float partialTick) {
		return RenderLayer.getEntityTranslucent(texture);
	}

	@Override
	public Color getRenderColor(ManaCoreItem animatable, float partialTick, int packedLight) {
		return Color.ofOpaque(gradeColor(animatable.getGrade()));
	}

	/** RGB colour of the grade; Prismatic turns its hue over time. */
	static int gradeColor(ManaCoreGrade grade) {
		if (grade == ManaCoreGrade.PRISMATIC) {
			float hue = (Util.getMeasuringTimeMs() % (long) PRISMATIC_CYCLE_MS) / PRISMATIC_CYCLE_MS;
			return MathHelper.hsvToRgb(hue, 0.55F, 1.0F) & 0xFFFFFF;
		}
		return grade.color();
	}

	/** Glowmask tinted with the grade colour and scaled by its glow (the eyes layer is additive). */
	private static final class GradeGlowLayer extends AutoGlowingGeoLayer<ManaCoreItem> {
		GradeGlowLayer(ManaCoreRenderer renderer) {
			super(renderer);
		}

		@Override
		public void render(MatrixStack poseStack, ManaCoreItem animatable, BakedGeoModel bakedModel,
				RenderLayer renderType, VertexConsumerProvider bufferSource, VertexConsumer buffer,
				float partialTick, int packedLight, int packedOverlay) {
			ManaCoreGrade grade = animatable.getGrade();
			int rgb = gradeColor(grade);
			float glow = grade.glow();
			RenderLayer glowType = getRenderType(animatable);
			getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable, glowType,
				bufferSource.getBuffer(glowType), partialTick, 0xF00000, OverlayTexture.DEFAULT_UV,
				((rgb >> 16) & 0xFF) / 255.0F * glow, ((rgb >> 8) & 0xFF) / 255.0F * glow,
				(rgb & 0xFF) / 255.0F * glow, 1.0F);
		}
	}
}
