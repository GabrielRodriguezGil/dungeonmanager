package gabriel.dgm.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import gabriel.dgm.blocks.ManaAnvilBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

/**
 * The chance wheel of the mana anvil screen (fase 33). A disc with a green sector as wide as the chance and the rest
 * red, a fixed pointer on top. It only animates what the server decides: it spins while the anvil works, and once
 * the server has rolled ({@link ManaAnvilBlockEntity#getOutcome}) it slows down onto a random angle inside the
 * sector of the outcome. Pure client state, one per open screen.
 */
public final class AnvilWheel {
	/** Degrees per tick while spinning. */
	private static final float SPIN_SPEED = 30.0F;
	/** Degrees the wheel still turns while slowing down (at least; plus what it takes to reach the target). */
	private static final float SLOWDOWN_MIN = 300.0F;
	private static final int SEGMENTS = 90;
	private static final int GREEN = 0xFF3FBF5A;
	private static final int GREEN_DARK = 0xFF2C8A40;
	private static final int RED = 0xFFB8443A;
	private static final int RED_DARK = 0xFF85302A;
	private static final int RIM = 0xFF4E5A6E;
	private static final int HUB = 0xFF1B1820;

	private final Random random = Random.create();
	/** Angle of the wheel, in degrees, clockwise. */
	private float angle;
	private boolean revealing;
	private float revealStart;
	private float revealTarget;
	private int lastTickSector = Integer.MIN_VALUE;

	/** Spinning phase: the wheel turns at a fixed speed. */
	public void spin(float spinTicks) {
		revealing = false;
		angle = spinTicks * SPIN_SPEED;
		clicks();
	}

	/**
	 * Reveal phase: picks once the final angle inside the sector of the outcome and eases out onto it
	 * ({@code progress} 0..1).
	 */
	public void reveal(double chance, boolean success, float progress) {
		if (!revealing) {
			revealing = true;
			revealStart = angle;
			float green = (float) (MathHelper.clamp(chance, 0.0D, 100.0D) * 3.6D);
			float local;
			if (success) {
				float margin = Math.min(4.0F, green / 4.0F);
				local = margin + random.nextFloat() * Math.max(0.0F, green - 2.0F * margin);
			} else {
				float red = 360.0F - green;
				float margin = Math.min(4.0F, red / 4.0F);
				local = green + margin + random.nextFloat() * Math.max(0.0F, red - 2.0F * margin);
			}
			// The pointer (top) reads the wheel-local angle -angle: the wheel must end at -local (mod 360).
			float target = -local;
			float min = revealStart + SLOWDOWN_MIN;
			target += (float) Math.ceil((min - target) / 360.0F) * 360.0F;
			revealTarget = target;
		}
		float u = MathHelper.clamp(progress, 0.0F, 1.0F);
		float eased = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);
		angle = revealStart + (revealTarget - revealStart) * eased;
		clicks();
	}

	/** Back to rest for the next upgrade. */
	public void reset() {
		revealing = false;
		angle = 0.0F;
	}

	/** A soft click every time a notch (every 30°) passes the pointer. */
	private void clicks() {
		int sector = (int) Math.floor(angle / 30.0F);
		if (lastTickSector != Integer.MIN_VALUE && sector != lastTickSector) {
			MinecraftClient.getInstance().getSoundManager()
				.play(PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 1.6F, 0.15F));
		}
		lastTickSector = sector;
	}

	/** Draws the wheel centred on (cx, cy) with this radius, the chance in the hub and the pointer on top. */
	public void draw(DrawContext context, TextRenderer textRenderer, int cx, int cy, int radius, double chance) {
		Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
		float green = (float) (MathHelper.clamp(chance, 0.0D, 100.0D) * 3.6D);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableCull();
		RenderSystem.setShader(GameRenderer::getPositionColorProgram);
		disc(matrix, cx, cy, radius + 2, 0.0F, 360.0F, RIM);
		if (green > 0.0F) {
			disc(matrix, cx, cy, radius, angle, angle + green, GREEN);
			disc(matrix, cx, cy, radius * 0.55F, angle, angle + green, GREEN_DARK);
		}
		if (green < 360.0F) {
			disc(matrix, cx, cy, radius, angle + green, angle + 360.0F, RED);
			disc(matrix, cx, cy, radius * 0.55F, angle + green, angle + 360.0F, RED_DARK);
		}
		disc(matrix, cx, cy, radius * 0.38F, 0.0F, 360.0F, RIM);
		disc(matrix, cx, cy, radius * 0.38F - 1.0F, 0.0F, 360.0F, HUB);
		RenderSystem.enableCull();
		RenderSystem.disableBlend();

		// Pointer: a small triangle pointing down onto the rim.
		for (int row = 0; row < 6; row++) {
			int half = 5 - row;
			context.fill(cx - half, cy - radius - 7 + row, cx + half + 1, cy - radius - 6 + row, 0xFFFFE070);
		}
		String text = formatChance(chance);
		context.drawText(textRenderer, text, cx - textRenderer.getWidth(text) / 2, cy - 4, 0xFFFFFF, true);
	}

	/** A pie slice from {@code from} to {@code to} degrees (clockwise from the top). */
	private static void disc(Matrix4f matrix, float cx, float cy, float radius, float from, float to, int color) {
		float a = (color >>> 24 & 255) / 255.0F;
		float r = (color >> 16 & 255) / 255.0F;
		float g = (color >> 8 & 255) / 255.0F;
		float b = (color & 255) / 255.0F;
		BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
		buffer.vertex(matrix, cx, cy, 0.0F).color(r, g, b, a).next();
		int steps = Math.max(2, (int) Math.ceil((to - from) / 360.0F * SEGMENTS));
		// Counter-clockwise on screen (y down) so the fan faces the camera: from "to" back to "from".
		for (int i = 0; i <= steps; i++) {
			float deg = to - (to - from) * i / steps;
			double rad = Math.toRadians(deg);
			buffer.vertex(matrix, cx + (float) Math.sin(rad) * radius, cy - (float) Math.cos(rad) * radius, 0.0F)
				.color(r, g, b, a).next();
		}
		BufferRenderer.drawWithGlobalProgram(buffer.end());
	}

	public static String formatChance(double chance) {
		double rounded = Math.round(chance * 10.0D) / 10.0D;
		return (rounded == Math.floor(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded)) + "%";
	}
}
