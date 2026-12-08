package gabriel.dgm.village;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.model.Village;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Packets of the villages, apart from the dungeon ones.
 * <ul>
 *   <li>{@code village_action} (client → server): an action name and a small JSON object with its fields. The server
 *       checks the op level and every field ({@link VillageActions}).</li>
 *   <li>{@code village_state} (server → client): the whole village data plus the op's wand state, gzipped JSON. Sent
 *       when the screen opens, after each action and to ops holding the wand when something changes.</li>
 * </ul>
 */
public final class VillageNetworking {
	public static final Identifier ACTION = new Identifier(DungeonManager.MOD_ID, "village_action");
	public static final Identifier STATE = new Identifier(DungeonManager.MOD_ID, "village_state");
	public static final int MAX_ACTION_JSON = 16384;

	private VillageNetworking() {
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, responseSender) -> {
			String action = buf.readString(32);
			String json = buf.readString(MAX_ACTION_JSON);
			server.execute(() -> {
				JsonObject args;
				try {
					args = JsonParser.parseString(json).getAsJsonObject();
				} catch (RuntimeException e) {
					sendState(player, false, Text.literal("Bad request."));
					return;
				}
				VillageActions.handle(player, action, args);
			});
		});
	}

	public static void sendState(ServerPlayerEntity player, boolean success, Text message) {
		if (!player.hasPermissionLevel(2) || !ServerPlayNetworking.canSend(player, STATE)) {
			return;
		}
		JsonObject root = new JsonObject();
		root.addProperty("success", success);
		root.addProperty("message", message == null ? "" : Text.Serializer.toJson(message));
		JsonArray villages = new JsonArray();
		for (Village v : VillageManager.get().villages()) {
			JsonObject jv = VillageStorage.GSON.toJsonTree(v).getAsJsonObject();
			JsonArray loaded = new JsonArray();
			v.residents().forEach(r -> loaded.add(VillageManager.get().entityOf(v, r).isPresent()));
			jv.add("loaded", loaded);
			jv.addProperty("active", VillageManager.get().isActive(v.name));
			villages.add(jv);
		}
		root.add("villages", villages);
		root.add("wand", VillageStorage.GSON.toJsonTree(VillageWand.state(player)));
		VillageExtraState.write(root, player);
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeByteArray(gzip(root.toString()));
		ServerPlayNetworking.send(player, STATE, buf);
		VillageWand.markSent(player);
	}

	public static byte[] gzip(String text) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
			gz.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return out.toByteArray();
	}
}
