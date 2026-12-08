package gabriel.dgm.client;

import java.util.List;

import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.PatrolPoint;
import gabriel.dgm.model.PatrolRoute;
import gabriel.dgm.model.SpawnDefinition;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class SpawnHighlightRenderer {
	/** Spawns farther than this from the camera (blocks) show no ID label, so big dungeons stay readable. */
	private static final double LABEL_RANGE = 48.0D;
	/** Scale of the ID label, the same as a vanilla name tag. */
	private static final float LABEL_SCALE = 0.025F;
	private static List<DungeonDefinition> dungeons = List.of();
	private static String selectedDungeonName = "";
	private static boolean enabled;
	private static BlockPos selectionFirst;
	private static BlockPos selectionSecond;
	private static String selectionDimension = "";
	private static BlockPos minePreviewFirst;
	private static BlockPos minePreviewSecond;
	/** Route being edited in the GUI (null = none), its selected point, its mode and the saved route it replaces. */
	private static List<PatrolPoint> routeDraft;
	private static int routeDraftSelected = -1;
	private static boolean routeDraftLoop;
	private static String routeDraftReplaces = "";

	private SpawnHighlightRenderer() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(SpawnHighlightRenderer::render);
	}

	public static void updateDungeons(List<DungeonDefinition> updatedDungeons) {
		dungeons = List.copyOf(updatedDungeons);
	}

	public static void selectDungeon(String dungeonName) {
		selectedDungeonName = dungeonName == null ? "" : dungeonName;
	}

	public static boolean toggle() {
		enabled = !enabled;
		return enabled;
	}

	public static boolean isEnabled() {
		return enabled;
	}

	/** Corners the player is selecting for a new dungeon (sent by the server with the GUI state). */
	public static void updateSelection(BlockPos first, BlockPos second, String dimension) {
		selectionFirst = first;
		selectionSecond = second;
		selectionDimension = dimension == null ? "" : dimension;
	}

	/** Corners typed in the mine or camp form while the GUI is open (null = nothing to preview). */
	public static void setAreaPreview(BlockPos first, BlockPos second) {
		minePreviewFirst = first;
		minePreviewSecond = second;
	}

	/** Route being edited in the routes section of the GUI (shown even with the highlight off); null hides it. */
	public static void setRouteDraft(List<PatrolPoint> points, int selected, boolean loop, String replacesRouteId) {
		routeDraft = points;
		routeDraftSelected = selected;
		routeDraftLoop = loop;
		routeDraftReplaces = replacesRouteId == null ? "" : replacesRouteId;
	}

	private static boolean isCurrentDimension(WorldRenderContext context, String dimensionId) {
		Identifier dimension = Identifier.tryParse(dimensionId);
		return dimension != null && context.world().getRegistryKey().getValue().equals(dimension);
	}

	private static void render(WorldRenderContext context) {
		if (context.world() == null || context.consumers() == null) {
			return;
		}
		if (selectedDungeonName.isEmpty()) {
			// No dungeon selected = "New dungeon" mode: always preview the selection being made.
			renderSelection(context);
			return;
		}
		DungeonDefinition selectedDungeon = dungeons.stream()
			.filter(dungeon -> dungeon.getName().equalsIgnoreCase(selectedDungeonName))
			.findFirst()
			.orElse(null);
		if (selectedDungeon == null || !isCurrentDimension(context, selectedDungeon.getDimension())) {
			return;
		}
		if (minePreviewFirst != null && minePreviewSecond != null) {
			// Mine or camp being edited in the GUI: shown even with the highlight off.
			Box preview = new Box(
				Math.min(minePreviewFirst.getX(), minePreviewSecond.getX()),
				Math.min(minePreviewFirst.getY(), minePreviewSecond.getY()),
				Math.min(minePreviewFirst.getZ(), minePreviewSecond.getZ()),
				Math.max(minePreviewFirst.getX(), minePreviewSecond.getX()) + 1,
				Math.max(minePreviewFirst.getY(), minePreviewSecond.getY()) + 1,
				Math.max(minePreviewFirst.getZ(), minePreviewSecond.getZ()) + 1)
				.offset(-context.camera().getPos().x, -context.camera().getPos().y, -context.camera().getPos().z);
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				preview.expand(0.02D), 1.0F, 0.95F, 0.6F, pulse(context));
		}
		if (routeDraft != null) {
			// Route being edited: shown even with the highlight off, instead of its saved version.
			renderRoute(context, routeDraft, routeDraftLoop, routeDraftSelected, true);
		}
		if (!enabled) {
			return;
		}
		for (PatrolRoute route : selectedDungeon.getRoutes()) {
			if (routeDraft != null && route.getId().equalsIgnoreCase(routeDraftReplaces)) {
				continue;
			}
			renderRoute(context, route.getPoints(), route.isLoop(), -1, false);
		}

		double cameraX = context.camera().getPos().x;
		double cameraY = context.camera().getPos().y;
		double cameraZ = context.camera().getPos().z;
		float pulse = pulse(context);

		// Dungeon area: the bounds are inclusive block coordinates, so the box ends at max + 1.
		Box area = new Box(selectedDungeon.getMinX(), selectedDungeon.getMinY(), selectedDungeon.getMinZ(),
			selectedDungeon.getMaxX() + 1, selectedDungeon.getMaxY() + 1, selectedDungeon.getMaxZ() + 1)
			.offset(-cameraX, -cameraY, -cameraZ);
		WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
			area.expand(0.01D), 0.35F, 0.75F, 1.0F, 0.9F);
		WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
			area.expand(0.04D), 0.55F, 0.85F, 1.0F, 0.35F);

		// Mines in gold
		for (MineDefinition mine : selectedDungeon.getMines()) {
			Box mineBox = new Box(mine.getMinX(), mine.getMinY(), mine.getMinZ(),
				mine.getMaxX() + 1, mine.getMaxY() + 1, mine.getMaxZ() + 1)
				.offset(-cameraX, -cameraY, -cameraZ);
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				mineBox.expand(0.015D), 1.0F, 0.78F, 0.2F, mine.isEnabled() ? 0.9F : 0.4F);
		}

		// Camps coloured by status: red = active, green = cleared or waiting, grey = paused.
		for (CampDefinition camp : selectedDungeon.getCamps()) {
			Box campBox = new Box(camp.getMinX(), camp.getMinY(), camp.getMinZ(),
				camp.getMaxX() + 1, camp.getMaxY() + 1, camp.getMaxZ() + 1)
				.offset(-cameraX, -cameraY, -cameraZ);
			float red;
			float green;
			float blue;
			switch (camp.getSummaryStatus()) {
				case ACTIVE -> {
					red = 1.0F;
					green = 0.25F;
					blue = 0.25F;
				}
				case PAUSED -> {
					red = 0.55F;
					green = 0.55F;
					blue = 0.6F;
				}
				default -> {
					red = 0.3F;
					green = 0.95F;
					blue = 0.4F;
				}
			}
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				campBox.expand(0.02D), red, green, blue, 0.9F);
			if (camp.isBossZone()) {
				// Boss zone: a purple outline around the status box.
				WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
					campBox.expand(0.12D), 0.78F, 0.49F, 1.0F, 0.9F);
			}
		}

		for (SpawnDefinition spawn : selectedDungeon.getSpawns()) {
			BlockPos pos = BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ());
			Box blockBox = new Box(pos).offset(-cameraX, -cameraY, -cameraZ);
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				blockBox.expand(0.025D), 1.0F, 0.55F, 0.05F, pulse);
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				blockBox.expand(0.055D), 1.0F, 0.9F, 0.25F, pulse * 0.45F);
		}
		// ID labels after every box: the text layers flush the line batch.
		for (SpawnDefinition spawn : selectedDungeon.getSpawns()) {
			renderSpawnLabel(context, spawn, cameraX, cameraY, cameraZ);
		}
	}

	/**
	 * ID of a spawn floating over its block like a name tag (phase 37), with its camp below in smaller letters. It is
	 * seen through walls, like the highlight boxes, and only within {@link #LABEL_RANGE} blocks.
	 */
	private static void renderSpawnLabel(WorldRenderContext context, SpawnDefinition spawn, double cameraX,
			double cameraY, double cameraZ) {
		double x = Math.floor(spawn.getX()) + 0.5D;
		double y = Math.floor(spawn.getY()) + 1.3D;
		double z = Math.floor(spawn.getZ()) + 0.5D;
		double dx = x - cameraX;
		double dy = y - cameraY;
		double dz = z - cameraZ;
		if (dx * dx + dy * dy + dz * dz > LABEL_RANGE * LABEL_RANGE) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		TextRenderer textRenderer = client.textRenderer;
		MatrixStack matrices = context.matrixStack();
		int background = (int) (client.options.getTextBackgroundOpacity(0.25F) * 255.0F) << 24;
		int color = spawn.isEnabled() ? 0xFFFFFFFF : 0xFF9A9DA3;
		matrices.push();
		matrices.translate(dx, dy, dz);
		matrices.multiply(context.camera().getRotation());
		matrices.scale(-LABEL_SCALE, -LABEL_SCALE, LABEL_SCALE);
		drawLabelLine(context, textRenderer, matrices, Text.literal(spawn.getId()), 0.0F, color, background);
		if (spawn.hasCamp()) {
			matrices.push();
			matrices.scale(0.75F, 0.75F, 0.75F);
			drawLabelLine(context, textRenderer, matrices, Text.literal("⌂ " + spawn.getCamp()), 14.0F,
				spawn.isEnabled() ? 0xFFB8C4D6 : 0xFF7E828A, background);
			matrices.pop();
		}
		matrices.pop();
	}

	/** One centred line: see-through with its background (visible behind blocks), then normal on top, like name tags. */
	private static void drawLabelLine(WorldRenderContext context, TextRenderer textRenderer, MatrixStack matrices,
			Text text, float lineY, int color, int background) {
		float lineX = -textRenderer.getWidth(text) / 2.0F;
		int dimmed = (color & 0x00FFFFFF) | 0x80000000;
		textRenderer.draw(text, lineX, lineY, dimmed, false, matrices.peek().getPositionMatrix(), context.consumers(),
			TextRenderer.TextLayerType.SEE_THROUGH, background, LightmapTextureManager.MAX_LIGHT_COORDINATE);
		textRenderer.draw(text, lineX, lineY, color, false, matrices.peek().getPositionMatrix(), context.consumers(),
			TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
	}

	/** Corner 1 in green, corner 2 in red, and the resulting area in white when both are set. */
	private static void renderSelection(WorldRenderContext context) {
		if ((selectionFirst == null && selectionSecond == null) || !isCurrentDimension(context, selectionDimension)) {
			return;
		}
		double cameraX = context.camera().getPos().x;
		double cameraY = context.camera().getPos().y;
		double cameraZ = context.camera().getPos().z;
		float pulse = pulse(context);
		var lines = context.consumers().getBuffer(RenderLayer.getLines());

		if (selectionFirst != null && selectionSecond != null) {
			Box area = new Box(
				Math.min(selectionFirst.getX(), selectionSecond.getX()),
				Math.min(selectionFirst.getY(), selectionSecond.getY()),
				Math.min(selectionFirst.getZ(), selectionSecond.getZ()),
				Math.max(selectionFirst.getX(), selectionSecond.getX()) + 1,
				Math.max(selectionFirst.getY(), selectionSecond.getY()) + 1,
				Math.max(selectionFirst.getZ(), selectionSecond.getZ()) + 1)
				.offset(-cameraX, -cameraY, -cameraZ);
			WorldRenderer.drawBox(context.matrixStack(), lines, area.expand(0.01D), 1.0F, 1.0F, 1.0F, 0.85F);
		}
		if (selectionFirst != null) {
			Box corner = new Box(selectionFirst).offset(-cameraX, -cameraY, -cameraZ);
			WorldRenderer.drawBox(context.matrixStack(), lines, corner.expand(0.03D), 0.35F, 0.9F, 0.45F, pulse);
		}
		if (selectionSecond != null) {
			Box corner = new Box(selectionSecond).offset(-cameraX, -cameraY, -cameraZ);
			WorldRenderer.drawBox(context.matrixStack(), lines, corner.expand(0.03D), 0.95F, 0.35F, 0.35F, pulse);
		}
	}

	/**
	 * A patrol route: a small cube on every point (the first one green), lines between consecutive points and, in a
	 * loop, the closing line. The route being edited is brighter and its selected point blinks in white.
	 */
	private static void renderRoute(WorldRenderContext context, List<PatrolPoint> points, boolean loop, int selected,
			boolean editing) {
		if (points.isEmpty()) {
			return;
		}
		double cameraX = context.camera().getPos().x;
		double cameraY = context.camera().getPos().y;
		double cameraZ = context.camera().getPos().z;
		float pulse = pulse(context);
		VertexConsumer lines = context.consumers().getBuffer(RenderLayer.getLines());
		MatrixStack matrices = context.matrixStack();
		float alpha = editing ? 0.95F : 0.6F;
		for (int i = 0; i < points.size(); i++) {
			PatrolPoint point = points.get(i);
			Box box = new Box(point.getX() - 0.2D, point.getY(), point.getZ() - 0.2D,
				point.getX() + 0.2D, point.getY() + 0.4D, point.getZ() + 0.2D)
				.offset(-cameraX, -cameraY, -cameraZ);
			if (i == selected) {
				WorldRenderer.drawBox(matrices, lines, box.expand(0.12D), 1.0F, 1.0F, 1.0F, pulse);
			}
			if (i == 0) {
				WorldRenderer.drawBox(matrices, lines, box, 0.3F, 0.95F, 0.4F, alpha);
			} else {
				WorldRenderer.drawBox(matrices, lines, box, 0.35F, 0.8F, 1.0F, alpha);
			}
		}
		int segments = loop && points.size() > 2 ? points.size() : points.size() - 1;
		for (int i = 0; i < segments; i++) {
			PatrolPoint from = points.get(i);
			PatrolPoint to = points.get((i + 1) % points.size());
			boolean closing = i == points.size() - 1;
			drawLine(matrices, lines,
				(float) (from.getX() - cameraX), (float) (from.getY() + 0.2D - cameraY), (float) (from.getZ() - cameraZ),
				(float) (to.getX() - cameraX), (float) (to.getY() + 0.2D - cameraY), (float) (to.getZ() - cameraZ),
				closing ? 0.6F : 0.35F, closing ? 0.6F : 0.8F, 1.0F, closing ? alpha * 0.6F : alpha);
		}
	}

	private static void drawLine(MatrixStack matrices, VertexConsumer lines, float x1, float y1, float z1,
			float x2, float y2, float z2, float red, float green, float blue, float alpha) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		float dz = z2 - z1;
		float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (length < 1.0E-4F) {
			return;
		}
		dx /= length;
		dy /= length;
		dz /= length;
		MatrixStack.Entry entry = matrices.peek();
		lines.vertex(entry.getPositionMatrix(), x1, y1, z1).color(red, green, blue, alpha)
			.normal(entry.getNormalMatrix(), dx, dy, dz).next();
		lines.vertex(entry.getPositionMatrix(), x2, y2, z2).color(red, green, blue, alpha)
			.normal(entry.getNormalMatrix(), dx, dy, dz).next();
	}

	private static float pulse(WorldRenderContext context) {
		return 0.72F + (float) Math.sin((context.world().getTime() + context.tickDelta()) * 0.15D) * 0.2F;
	}
}
