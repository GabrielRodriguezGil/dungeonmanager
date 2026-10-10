package gabriel.dgm.client;

import java.util.List;

import gabriel.dgm.model.DungeonDefinition;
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

	private static void render(WorldRenderContext context) {
		if (!enabled || context.world() == null || context.consumers() == null || selectedDungeonName.isEmpty()) {
			return;
		}

		DungeonDefinition selectedDungeon = dungeons.stream()
			.filter(dungeon -> dungeon.getName().equalsIgnoreCase(selectedDungeonName))
			.findFirst()
			.orElse(null);
		if (selectedDungeon == null) {
			return;
		}

		Identifier dimension = Identifier.tryParse(selectedDungeon.getDimension());
		if (dimension == null || !context.world().getRegistryKey().getValue().equals(dimension)) {
			return;
		}

		double cameraX = context.camera().getPos().x;
		double cameraY = context.camera().getPos().y;
		double cameraZ = context.camera().getPos().z;
		float pulse = 0.72F + (float) Math.sin((context.world().getTime() + context.tickDelta()) * 0.15D) * 0.2F;

		for (SpawnDefinition spawn : selectedDungeon.getSpawns()) {
			BlockPos pos = BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ());
			Box blockBox = new Box(pos).offset(-cameraX, -cameraY, -cameraZ);
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				blockBox.expand(0.025D), 1.0F, 0.55F, 0.05F, pulse);
			WorldRenderer.drawBox(context.matrixStack(), context.consumers().getBuffer(RenderLayer.getLines()),
				blockBox.expand(0.055D), 1.0F, 0.9F, 0.25F, pulse * 0.45F);
		}
	}
}
