package gabriel.dgm.client.village;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import gabriel.dgm.village.VillageNetworking;
import gabriel.dgm.village.VillageWand;
import gabriel.dgm.village.model.Village;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

/** What the client knows of the villages: the last state the server sent (ops only). */
public final class VillageClientState {
	private static final Gson GSON = new Gson();
	public static List<Village> villages = List.of();
	public static List<Boolean> loaded = List.of();
	public static List<List<Boolean>> loadedByVillage = List.of();
	public static List<Boolean> activeByVillage = List.of();
	public static VillageWand.State wand = new VillageWand.State();
	public static Text message = Text.empty();
	public static boolean success = true;
	/** Extra parts (prices, economy…) as raw JSON for the later screens. */
	public static JsonObject extra = new JsonObject();
	public static int version;

	private VillageClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(VillageNetworking.STATE, (client, handler, buf, sender) -> {
			byte[] data = buf.readByteArray(1 << 22);
			JsonObject root;
			try (var reader = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(data)), StandardCharsets.UTF_8)) {
				root = JsonParser.parseReader(reader).getAsJsonObject();
			} catch (Exception e) {
				return;
			}
			client.execute(() -> apply(root));
		});
	}

	private static void apply(JsonObject root) {
		List<Village> list = new ArrayList<>();
		List<List<Boolean>> loadedList = new ArrayList<>();
		List<Boolean> activeList = new ArrayList<>();
		for (JsonElement e : root.getAsJsonArray("villages")) {
			JsonObject jv = e.getAsJsonObject();
			list.add(GSON.fromJson(jv, Village.class));
			List<Boolean> flags = new ArrayList<>();
			JsonArray arr = jv.getAsJsonArray("loaded");
			if (arr != null) {
				arr.forEach(x -> flags.add(x.getAsBoolean()));
			}
			loadedList.add(flags);
			activeList.add(jv.has("active") && jv.get("active").getAsBoolean());
		}
		villages = list;
		loadedByVillage = loadedList;
		activeByVillage = activeList;
		if (root.has("wand")) {
			wand = GSON.fromJson(root.get("wand"), VillageWand.State.class);
		}
		success = root.get("success").getAsBoolean();
		String msg = root.get("message").getAsString();
		if (!msg.isEmpty()) {
			Text parsed = Text.Serializer.fromJson(msg);
			message = parsed == null ? Text.empty() : parsed;
		}
		extra = root;
		version++;
	}

	public static void send(String action, JsonObject args) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action, 32);
		buf.writeString(args.toString(), VillageNetworking.MAX_ACTION_JSON);
		ClientPlayNetworking.send(VillageNetworking.ACTION, buf);
	}

	public static void send(String action, Object... keyValues) {
		JsonObject a = new JsonObject();
		for (int i = 0; i + 1 < keyValues.length; i += 2) {
			Object v = keyValues[i + 1];
			if (v instanceof Number n) {
				a.addProperty((String) keyValues[i], n);
			} else if (v instanceof Boolean b) {
				a.addProperty((String) keyValues[i], b);
			} else {
				a.addProperty((String) keyValues[i], String.valueOf(v));
			}
		}
		send(action, a);
	}
}
