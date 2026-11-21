package gabriel.dgm.client;

import java.util.List;

import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.SpawnDefinition;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class SpawnHighlightRenderer {
	private static List<DungeonDefinition> dungeons = List.of();
	private static String selectedDungeonName = "";
	private static boolean enabled;
	private static BlockPos selectionFirst;
	private static BlockPos selectionSecond;
	private static String selectionDimension = "";
	private static BlockPos minePreviewFirst;
	private static BlockPos minePreviewSecond;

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
		if (!enabled) {
			return;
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

	private static float pulse(WorldRenderContext context) {
		return 0.72F + (float) Math.sin((context.world().getTime() + context.tickDelta()) * 0.15D) * 0.2F;
	}
}
