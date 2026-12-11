package gabriel.dgm.village;

import java.util.Map;

import com.google.gson.JsonObject;

import net.minecraft.server.network.ServerPlayerEntity;

/** Extra parts of the village state for the later screens: prices and categories (34d), economy (34e), guild (35a). */
public final class VillageExtraState {
	private VillageExtraState() {
	}

	public static void write(JsonObject root, ServerPlayerEntity player) {
		JsonObject prices = new JsonObject();
		for (Map.Entry<String, Long> e : VillageManager.get().data().prices().entrySet()) {
			prices.addProperty(e.getKey(), e.getValue());
		}
		root.add("prices", prices);
		JsonObject cats = new JsonObject();
		VillageManager.get().data().categories().forEach(cats::addProperty);
		root.add("categories", cats);
		VillageEconomy.writeState(root);
		gabriel.dgm.village.guild.Guild.writeState(root);
	}
}
