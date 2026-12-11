package gabriel.dgm.client.gear;

import gabriel.dgm.items.gear.weapons.DungeonBowItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * A dungeon bow (fase 28): the weapon renderer plus the draw. The bones of the model
 * ({@code tools/generate_ranger_gear.py}) are posed by code every frame from the draw of the player who is using
 * this very stack, so the bow bends for the local player and for everyone else:
 * <ul>
 * <li>{@code limb_upper} / {@code limb_lower}: pivot at the grip, bend back towards the archer.</li>
 * <li>{@code string_upper} / {@code string_lower}: children of the limbs, pivot at the tips; they turn and stretch
 * so that they meet at the nock.</li>
 * <li>{@code arrow}: hidden at rest, nocked and pulled back with the string.</li>
 * </ul>
 * Units are pixels. The values are in the render frame of the {@code bow} bone (GeckoLib mirrors the geo file on X
 * when it bakes it): the bow stands along +Y with the grip at the origin, the belly (where the arrow points) at -X
 * and the string at +X. GeckoLib translates a bone by {@code -posX}, so the arrow goes back with a negative posX.
 */
public class DungeonBowRenderer extends DungeonWeaponRenderer<DungeonBowItem> {
	/** Half length of the string at rest (tip to nock), in pixels. */
	private static final float STRING_HALF = 13.0F;
	/** How far back the nock goes at full draw, in pixels. */
	private static final float DRAW_DISTANCE = 7.0F;
	/** Distance from the limb pivot (grip) to the tip, in pixels. */
	private static final float LIMB_LENGTH = 10.5F;
	/** Bend of each limb at full draw, in radians. */
	private static final float LIMB_BEND = 0.20F;

	private float pull;

	public DungeonBowRenderer(Identifier itemId) {
		super(itemId);
	}

	@Override
	public void preRender(MatrixStack matrices, DungeonBowItem animatable,
			BakedGeoModel model, VertexConsumerProvider bufferSource,
			VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, float red,
			float green, float blue, float alpha) {
		if (!isReRender) {
			pull = pullOf(getCurrentItemStack(), partialTick);
		}
		super.preRender(matrices, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight,
			packedOverlay, red, green, blue, alpha);
	}

	@Override
	public void renderRecursively(MatrixStack matrices, DungeonBowItem animatable, GeoBone bone, RenderLayer renderType,
			VertexConsumerProvider bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
			int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		pose(bone, pull);
		super.renderRecursively(matrices, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick,
			packedLight, packedOverlay, red, green, blue, alpha);
	}

	private static void pose(GeoBone bone, float pull) {
		float bend = LIMB_BEND * pull;
		// The tips move back by about this much when the limbs bend.
		float tipBack = LIMB_LENGTH * MathHelper.sin(bend);
		float nockBack = DRAW_DISTANCE * pull;
		float stringAngle = (float) Math.atan2(nockBack - tipBack, STRING_HALF);
		float stringScale = MathHelper.sqrt(STRING_HALF * STRING_HALF
			+ (nockBack - tipBack) * (nockBack - tipBack)) / STRING_HALF;
		switch (bone.getName()) {
			case "limb_upper" -> bone.setRotZ(-bend);
			case "limb_lower" -> bone.setRotZ(bend);
			case "string_upper" -> {
				bone.setRotZ(stringAngle + bend);
				bone.setScaleY(stringScale);
			}
			case "string_lower" -> {
				bone.setRotZ(-stringAngle - bend);
				bone.setScaleY(stringScale);
			}
			case "arrow" -> {
				bone.setHidden(pull <= 0.0F);
				bone.setPosX(-nockBack);
			}
			default -> {
			}
		}
	}

	/** Draw (0..1, the vanilla curve) of the player using this stack, or 0 if nobody is drawing it. */
	private static float pullOf(ItemStack stack, float partialTick) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (stack == null || stack.isEmpty() || client.world == null) {
			return 0.0F;
		}
		for (PlayerEntity player : client.world.getPlayers()) {
			if (player.isUsingItem() && player.getStackInHand(player.getActiveHand()) == stack) {
				float ticks = player.getItemUseTime() + (client.isPaused() ? 0.0F : partialTick);
				float progress = BowItem.getPullProgress((int) ticks);
				// getPullProgress works on whole ticks; interpolate towards the next one for a smooth draw.
				float next = BowItem.getPullProgress((int) ticks + 1);
				return MathHelper.clamp(MathHelper.lerp(ticks - (int) ticks, progress, next), 0.0F, 1.0F);
			}
		}
		return 0.0F;
	}
}
