package gabriel.dgm.client.village;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.client.ui.UiTheme;
import gabriel.dgm.village.ModVillage;
import gabriel.dgm.village.VillageWand;
import gabriel.dgm.village.VillageWand.Mode;
import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.TavernTable;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;

/**
 * While the village wand is held: a fixed panel with the mode, the village you stand in, the selected house or table
 * and the next step; sneak + right-click opens {@link WandModeScreen}.
 */
public final class WandHud {
	private static final String K = "village.dungeonmanager.wand.";
	private static boolean openSelector;

	private WandHud() {
	}

	public static void register() {
		HudRenderCallback.EVENT.register(WandHud::render);
		UseItemCallback.EVENT.register((player, world, hand) -> {
			if (world.isClient && player.isSneaking() && player.getStackInHand(hand).isOf(ModVillage.VILLAGE_WAND)) {
				openSelector = true;
				return TypedActionResult.success(player.getStackInHand(hand));
			}
			return TypedActionResult.pass(player.getStackInHand(hand));
		});
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world.isClient && player.isSneaking() && player.getStackInHand(hand).isOf(ModVillage.VILLAGE_WAND)) {
				openSelector = true;
				return ActionResult.SUCCESS;
			}
			return ActionResult.PASS;
		});
		// Opened on the next tick, outside the input handling.
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (openSelector) {
				openSelector = false;
				if (client.currentScreen == null) {
					client.setScreen(new WandModeScreen());
				}
			}
		});
	}

	static boolean holding(PlayerEntity player) {
		return player != null && (player.getMainHandStack().isOf(ModVillage.VILLAGE_WAND) || player.getOffHandStack().isOf(ModVillage.VILLAGE_WAND));
	}

	private static void render(DrawContext ctx, float tickDelta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.options.hudHidden || client.currentScreen != null || !holding(client.player)) {
			return;
		}
		VillageWand.State w = VillageClientState.wand;
		List<Text> lines = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		lines.add(VillageWand.modeText(w));
		colors.add(UiTheme.ACCENT);
		Village here = villageAt(client.player.getBlockPos());
		lines.add(here == null ? Text.translatable(K + "hud.outside") : Text.translatable(K + "hud.village", here.name));
		colors.add(here == null ? UiTheme.TEXT_DIM : UiTheme.TEXT);
		Text selected = selected(w);
		if (selected != null) {
			lines.add(selected);
			colors.add(UiTheme.SUCCESS);
		}
		lines.add(Text.literal("➜ ").append(hint(w, selected != null)));
		colors.add(UiTheme.TEXT);
		lines.add(Text.translatable(K + "hud.controls"));
		colors.add(UiTheme.TEXT_DIM);
		TextRenderer tr = client.textRenderer;
		int width = 0;
		for (Text t : lines) {
			width = Math.max(width, tr.getWidth(t));
		}
		width = Math.min(width, ctx.getScaledWindowWidth() / 2);
		int x = 6, y = 6;
		ctx.fill(x - 3, y - 3, x + width + 3, y + lines.size() * 11 + 1, 0x90000000);
		for (int i = 0; i < lines.size(); i++) {
			UiTheme.drawTrimmed(ctx, tr, lines.get(i), x, y + i * 11, width, colors.get(i));
		}
	}

	static Village villageAt(BlockPos p) {
		String dim = MinecraftClient.getInstance().world == null ? "" : MinecraftClient.getInstance().world.getRegistryKey().getValue().toString();
		for (Village v : VillageClientState.villages) {
			if (v.min != null && v.max != null && v.dimension.equals(dim) && p.getX() >= v.min.x && p.getX() <= v.max.x
					&& p.getY() >= v.min.y - 2 && p.getY() <= v.max.y + 2 && p.getZ() >= v.min.z && p.getZ() <= v.max.z) {
				return v;
			}
		}
		return null;
	}

	private static Village village(String name) {
		for (Village v : VillageClientState.villages) {
			if (v.name.equalsIgnoreCase(name)) {
				return v;
			}
		}
		return null;
	}

	/** The selected house (house and bed modes) or table (table and seat modes). */
	private static Text selected(VillageWand.State w) {
		Village v = village(w.village);
		if (v == null) {
			return null;
		}
		if (w.mode == Mode.BED || w.mode == Mode.HOUSE_LOW || w.mode == Mode.HOUSE_MIDDLE || w.mode == Mode.HOUSE_HIGH) {
			for (House h : v.houses()) {
				if (h.id.equals(w.house)) {
					return Text.translatable(K + "hud.house", h.id, Text.translatable("village.dungeonmanager.tier." + h.tier.toLowerCase()), h.beds.size());
				}
			}
		}
		if (w.mode == Mode.TABLE || w.mode == Mode.SEAT) {
			for (Zone z : v.zones()) {
				if (z.id.equalsIgnoreCase(w.tableZone) && w.table >= 0 && w.table < z.tables().size()) {
					TavernTable t = z.tables().get(w.table);
					return Text.translatable(K + "hud.table", w.table + 1, t.seats.size());
				}
			}
		}
		return null;
	}

	private static Text hint(VillageWand.State w, boolean selected) {
		if (w.mode == Mode.CORNERS) {
			return Text.translatable(K + (w.cornerA == null ? "hint.corners_1" : w.cornerB == null ? "hint.corners_2" : "hint.corners_done"));
		}
		if (w.mode == Mode.BED && selected) {
			return Text.translatable(K + "hint.bed_house");
		}
		return Text.translatable(K + "hint." + w.mode.name().toLowerCase());
	}
}
