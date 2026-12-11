package gabriel.dgm.client.mobs.combat;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import gabriel.dgm.client.gear.TauntClient;
import gabriel.dgm.mobs.DungeonMobEntity;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * The mark over the head of a taunted mob (fase 39): a red shield with a "!" that always faces the camera, at full
 * brightness, bobbing a little. Every player sees it ({@link DungeonMobEntity#isTaunted} is synced to all clients).
 * Drawn after the entities for every taunted mob of the mod within {@link #MAX_DISTANCE} blocks.
 */
public final class TauntMarkRenderer {
	private static final double MAX_DISTANCE = 64.0D;
	private static final float SIZE = 0.3F;
	private static final RenderLayer LAYER = RenderLayer.getEntityCutoutNoCull(TauntClient.ICON);

	private TauntMarkRenderer() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(TauntMarkRenderer::render);
	}

	private static void render(WorldRenderContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null || client.options.hudHidden) {
			return;
		}
		Camera camera = context.camera();
		Vec3d cam = camera.getPos();
		float tickDelta = context.tickDelta();
		MatrixStack matrices = context.matrixStack();
		VertexConsumerProvider.Immediate consumers = client.getBufferBuilders().getEntityVertexConsumers();
		boolean drawn = false;
		for (Entity entity : client.world.getEntities()) {
			if (!(entity instanceof DungeonMobEntity mob) || !mob.isTaunted() || !mob.isAlive() || mob.isInvisible()
					|| mob.squaredDistanceTo(cam) > MAX_DISTANCE * MAX_DISTANCE) {
				continue;
			}
			double x = MathHelper.lerp(tickDelta, mob.prevX, mob.getX()) - cam.x;
			double y = MathHelper.lerp(tickDelta, mob.prevY, mob.getY()) + mob.getHeight() + 0.55D - cam.y;
			double z = MathHelper.lerp(tickDelta, mob.prevZ, mob.getZ()) - cam.z;
			float bob = MathHelper.sin((mob.age + tickDelta) * 0.15F) * 0.06F;
			matrices.push();
			matrices.translate(x, y + bob, z);
			matrices.multiply(camera.getRotation());
			quad(matrices, consumers.getBuffer(LAYER));
			matrices.pop();
			drawn = true;
		}
		if (drawn) {
			consumers.draw(LAYER);
		}
	}

	/** A square facing the camera: after the camera rotation +y is up and -x is right (as the name tags). */
	private static void quad(MatrixStack matrices, VertexConsumer buffer) {
		MatrixStack.Entry entry = matrices.peek();
		Matrix4f position = entry.getPositionMatrix();
		Matrix3f normal = entry.getNormalMatrix();
		vertex(buffer, position, normal, SIZE, SIZE, 0.0F, 0.0F);
		vertex(buffer, position, normal, SIZE, -SIZE, 0.0F, 1.0F);
		vertex(buffer, position, normal, -SIZE, -SIZE, 1.0F, 1.0F);
		vertex(buffer, position, normal, -SIZE, SIZE, 1.0F, 0.0F);
	}

	private static void vertex(VertexConsumer buffer, Matrix4f position, Matrix3f normal, float x, float y, float u,
			float v) {
		buffer.vertex(position, x, y, 0.0F).color(255, 255, 255, 255).texture(u, v).overlay(OverlayTexture.DEFAULT_UV)
			.light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(normal, 0.0F, 0.0F, 1.0F).next();
	}
}
