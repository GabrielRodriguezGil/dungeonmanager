package gabriel.dgm.client.mobs.goblin.shaman;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws the goblin shaman's magic circle: two flat, full-bright layers on the ground (outer ring of runes and inner
 * hexagram) spinning in opposite directions. While it charges it grows in, pulses and spins faster and faster; when
 * the spell resolves it flashes and fades out. Warning circles ({@code Kind.WARNING}) use the same layers tinted red.
 * The goblin pyromancer's circles ({@code Kind.FLAME_POOL}, {@code Kind.EMBER}) use their own orange layers; a flame
 * pool stays lit, flickering, while the ground burns. The Goblin Devourer's crystal circles ({@code Kind.CRYSTAL_ROW},
 * {@code Kind.CRYSTAL_FALL}) use the mint layers tinted cyan.
 */
public class ShamanCircleRenderer extends EntityRenderer<ShamanCircleEntity> {
	private static final Identifier OUTER =
		new Identifier(DungeonManager.MOD_ID, "textures/effect/shaman_circle_outer.png");
	private static final Identifier INNER =
		new Identifier(DungeonManager.MOD_ID, "textures/effect/shaman_circle_inner.png");
	private static final Identifier FIRE_OUTER =
		new Identifier(DungeonManager.MOD_ID, "textures/effect/pyromancer_circle_outer.png");
	private static final Identifier FIRE_INNER =
		new Identifier(DungeonManager.MOD_ID, "textures/effect/pyromancer_circle_inner.png");
	/** Ticks the circle takes to grow to full size. */
	private static final float GROW_TICKS = 6.0F;
	private static final int[] WHITE = {255, 255, 255};
	/** Multiplies the mint textures into a bright red. */
	private static final int[] RED = {255, 40, 30};
	/** Multiplies the mint textures into the cyan of the Goblin Devourer's mana crystals. */
	private static final int[] CYAN = {90, 235, 255};

	public ShamanCircleRenderer(EntityRendererFactory.Context context) {
		super(context);
		this.shadowRadius = 0.0F;
	}

	@Override
	public void render(ShamanCircleEntity entity, float yaw, float tickDelta, MatrixStack matrices,
			VertexConsumerProvider vertexConsumers, int light) {
		float t = entity.age + tickDelta;
		float warmup = Math.max(1, entity.getWarmup());
		float radius = entity.getRadius();
		ShamanCircleEntity.Kind kind = entity.getKind();
		float burn = kind == ShamanCircleEntity.Kind.FLAME_POOL ? ShamanCircleEntity.BURN_TICKS : 0.0F;
		float scale;
		float alpha;
		float spin;
		if (t < warmup) {
			float progress = t / warmup;
			float grow = MathHelper.clamp(t / GROW_TICKS, 0.0F, 1.0F);
			scale = 0.2F + 0.8F * (1.0F - (1.0F - grow) * (1.0F - grow));
			alpha = 0.55F + 0.15F * MathHelper.sin(t * 0.8F) + 0.3F * progress * progress;
			// Angle grows faster and faster towards the end of the charge.
			spin = 2.0F * t + 6.0F * warmup * progress * progress * progress;
		} else if (t < warmup + burn) {
			// Burning flame pool: full size, flickering, slow spin.
			scale = 1.0F;
			alpha = 0.75F + 0.15F * MathHelper.sin(t * 1.3F) + 0.1F * MathHelper.sin(t * 3.1F);
			spin = 2.0F * warmup + 6.0F * warmup + 1.5F * (t - warmup);
		} else {
			float after = t - warmup - burn;
			float fade = MathHelper.clamp(after / ShamanCircleEntity.FADE_TICKS, 0.0F, 1.0F);
			scale = 1.0F + 0.12F * fade;
			alpha = 1.0F - fade * fade;
			spin = 2.0F * warmup + 6.0F * warmup + 1.5F * burn + 4.0F * after;
		}
		alpha = MathHelper.clamp(alpha, 0.0F, 1.0F);
		float size = radius * scale;

		int[] tint = kind == ShamanCircleEntity.Kind.WARNING ? RED : kind.isCrystal() ? CYAN : WHITE;
		boolean fire = kind.isFire();
		matrices.push();
		drawLayer(matrices, vertexConsumers, fire ? FIRE_OUTER : OUTER, 0.02F, spin, size, alpha, tint);
		drawLayer(matrices, vertexConsumers, fire ? FIRE_INNER : INNER, 0.03F, -spin * 1.4F, size, alpha, tint);
		matrices.pop();
		super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
	}

	private static void drawLayer(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Identifier texture,
			float height, float angle, float size, float alpha, int[] tint) {
		matrices.push();
		matrices.translate(0.0F, height, 0.0F);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(angle));
		MatrixStack.Entry entry = matrices.peek();
		Matrix4f position = entry.getPositionMatrix();
		Matrix3f normal = entry.getNormalMatrix();
		VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucentEmissive(texture));
		int a = (int) (alpha * 255.0F);
		// Facing up (counter-clockwise seen from above).
		vertex(consumer, position, normal, -size, -size, 0.0F, 0.0F, a, tint);
		vertex(consumer, position, normal, -size, size, 0.0F, 1.0F, a, tint);
		vertex(consumer, position, normal, size, size, 1.0F, 1.0F, a, tint);
		vertex(consumer, position, normal, size, -size, 1.0F, 0.0F, a, tint);
		matrices.pop();
	}

	private static void vertex(VertexConsumer consumer, Matrix4f position, Matrix3f normal, float x, float z,
			float u, float v, int alpha, int[] tint) {
		consumer.vertex(position, x, 0.0F, z)
			.color(tint[0], tint[1], tint[2], alpha)
			.texture(u, v)
			.overlay(OverlayTexture.DEFAULT_UV)
			.light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
			.normal(normal, 0.0F, 1.0F, 0.0F)
			.next();
	}

	@Override
	public Identifier getTexture(ShamanCircleEntity entity) {
		return OUTER;
	}
}
