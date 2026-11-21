package gabriel.dgm.client;

import org.joml.Matrix4f;

import gabriel.dgm.blocks.HologramClockBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

/**
 * Floating text of the hologram clock: the state of its camp, with the respawn countdown done locally from the
 * milliseconds the server sent. Faces the camera like a name tag, always full-bright, hidden behind walls and
 * past {@link #VIEW_DISTANCE} blocks.
 */
public class HologramClockRenderer implements BlockEntityRenderer<HologramClockBlockEntity> {
	public static final int VIEW_DISTANCE = 16;
	private static final String KEY = "hologram_clock.dungeonmanager.";
	private static final float SCALE = 0.025F;
	private static final int RED = 0xFF5555;
	private static final int GREEN = 0x55FF55;
	private static final int YELLOW = 0xFFDD55;
	private static final int GRAY = 0xAAAAAA;

	private final TextRenderer textRenderer;

	public HologramClockRenderer(BlockEntityRendererFactory.Context context) {
		this.textRenderer = context.getTextRenderer();
	}

	@Override
	public void render(HologramClockBlockEntity clock, float tickDelta, MatrixStack matrices,
			VertexConsumerProvider vertexConsumers, int light, int overlay) {
		Text text;
		int color;
		switch (clock.getClientDisplay()) {
			case ACTIVE -> {
				text = Text.translatable(KEY + "active");
				color = RED;
			}
			case WAITING -> {
				long remaining = clock.getClientRemainingMillis(System.currentTimeMillis());
				if (remaining > 0L) {
					text = Text.translatable(KEY + "waiting", formatTime(remaining));
					color = GREEN;
				} else {
					// The local countdown is over; the server switches to READY within a second.
					text = Text.translatable(KEY + "ready");
					color = YELLOW;
				}
			}
			case READY -> {
				text = Text.translatable(KEY + "ready");
				color = YELLOW;
			}
			case PAUSED -> {
				text = Text.translatable(KEY + "paused");
				color = GRAY;
			}
			default -> {
				text = Text.translatable(KEY + "no_camp");
				color = GRAY;
			}
		}

		MinecraftClient client = MinecraftClient.getInstance();
		matrices.push();
		matrices.translate(0.5D, 1.0D, 0.5D);
		matrices.multiply(client.gameRenderer.getCamera().getRotation());
		matrices.scale(-SCALE, -SCALE, SCALE);
		Matrix4f matrix = matrices.peek().getPositionMatrix();
		int background = (int) (client.options.getTextBackgroundOpacity(0.25F) * 255.0F) << 24;
		float x = -textRenderer.getWidth(text) / 2.0F;
		textRenderer.draw(text, x, 0.0F, color, false, matrix, vertexConsumers, TextRenderer.TextLayerType.NORMAL,
			background, LightmapTextureManager.MAX_LIGHT_COORDINATE);
		matrices.pop();
	}

	/** m:ss, or h:mm:ss from one hour on (seconds rounded up, so it never shows 0:00 while waiting). */
	static String formatTime(long millis) {
		long seconds = (millis + 999L) / 1000L;
		long hours = seconds / 3600L;
		long minutes = seconds / 60L % 60L;
		long secs = seconds % 60L;
		return hours > 0L ? String.format("%d:%02d:%02d", hours, minutes, secs)
			: String.format("%d:%02d", minutes, secs);
	}

	@Override
	public boolean rendersOutsideBoundingBox(HologramClockBlockEntity clock) {
		return true;
	}

	@Override
	public int getRenderDistance() {
		return VIEW_DISTANCE;
	}
}
