package gabriel.dgm.client.gear;

import org.lwjgl.glfw.GLFW;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.weapons.DungeonShieldItem;
import gabriel.dgm.mobs.combat.Taunt;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

/**
 * Client side of the tank's taunt (fase 39): the "Taunt" key (mod category, no key by default: it is set in
 * Controls), which only asks the server ({@link Taunt#USE}; the server checks the shield and the cooldown), and a small
 * icon next to the hotbar while the taunt recharges ({@link Taunt#COOLDOWN}).
 */
public final class TauntClient {
	public static final Identifier ICON = new Identifier(DungeonManager.MOD_ID, "textures/misc/taunt_mark.png");
	private static KeyBinding key;
	/** Client tick at which the cooldown ends, and its full length (for the dial). */
	private static long cooldownEnd;
	private static int cooldownLength = Taunt.COOLDOWN_TICKS;
	private static long clientTicks;

	private TauntClient() {
	}

	public static void register() {
		key = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.dungeonmanager.taunt", InputUtil.Type.KEYSYM,
			GLFW.GLFW_KEY_UNKNOWN, // unbound by default to avoid clashes in large modpacks
			"category.dungeonmanager"));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			clientTicks++;
			while (key.wasPressed()) {
				if (client.player != null && client.currentScreen == null) {
					ClientPlayNetworking.send(Taunt.USE, PacketByteBufs.empty());
				}
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Taunt.COOLDOWN, (client, handler, buf, responseSender) -> {
			int ticks = Math.min(buf.readVarInt(), 20 * 60);
			client.execute(() -> {
				cooldownEnd = clientTicks + ticks;
				cooldownLength = Math.max(ticks, Taunt.COOLDOWN_TICKS);
			});
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> cooldownEnd = 0L);
		HudRenderCallback.EVENT.register(TauntClient::renderHud);
	}

	/** While the taunt recharges: the mark, greyed, with a dark dial and the seconds left, beside the off-hand slot. */
	private static void renderHud(DrawContext context, float tickDelta) {
		MinecraftClient client = MinecraftClient.getInstance();
		long left = cooldownEnd - clientTicks;
		if (left <= 0 || client.player == null || client.options.hudHidden || client.player.isSpectator()
				|| !(client.player.getOffHandStack().getItem() instanceof DungeonShieldItem)) {
			return;
		}
		int width = context.getScaledWindowWidth();
		int height = context.getScaledWindowHeight();
		// Outside the off-hand slot (left of the hotbar, or right of it for left-handed players).
		boolean leftHanded = client.player.getMainArm() == Arm.LEFT;
		int x = leftHanded ? width / 2 + 91 + 29 + 4 : width / 2 - 91 - 29 - 20;
		int y = height - 20;
		context.fill(x - 1, y - 1, x + 17, y + 17, 0x90000000);
		context.setShaderColor(0.55F, 0.55F, 0.55F, 1.0F);
		context.drawTexture(ICON, x, y, 0.0F, 0.0F, 16, 16, 16, 16);
		context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		int dark = (int) Math.ceil(16.0D * left / cooldownLength);
		context.fill(x, y + 16 - dark, x + 16, y + 16, 0x80000000);
		String seconds = Long.toString((left + 19) / 20);
		context.drawText(client.textRenderer, seconds, x + 17 - client.textRenderer.getWidth(seconds), y + 9,
			0xFFFFFF, true);
	}
}
