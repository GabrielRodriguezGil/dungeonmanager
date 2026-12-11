package gabriel.dgm.village;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import gabriel.dgm.village.model.VillageData;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;

/** Actions of the later subphases: prices and categories (34d), economy (34e). Returns true when it handled the action. */
public final class VillageExtraActions {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	public static final long MAX_PRICE = 1_000_000_000L;

	private VillageExtraActions() {
	}

	private static final class PriceFile {
		Map<String, Long> prices = new LinkedHashMap<>();
		Map<String, String> categories = new LinkedHashMap<>();
	}

	public static boolean handle(ServerPlayerEntity player, String action, JsonObject a) {
		VillageData data = VillageManager.get().data();
		Text result;
		switch (action) {
			case "set_price" -> {
				String key = a.has("item") ? a.get("item").getAsString() : "";
				long price = a.has("price") ? a.get("price").getAsLong() : -1L;
				if (!validKey(key)) {
					result = Text.translatable("village.dungeonmanager.msg.bad_item");
				} else {
					if (price < 0L) {
						data.prices().remove(key);
					} else {
						data.prices().put(key, Math.min(MAX_PRICE, price));
					}
					result = Text.translatable("village.dungeonmanager.msg.saved");
				}
			}
			case "set_category" -> {
				String key = a.has("item") ? a.get("item").getAsString() : "";
				String cat = a.has("category") ? a.get("category").getAsString() : "";
				if (!validKey(key) || key.startsWith("tavern:") || !(cat.isEmpty() || PriceCategories.ALL.contains(cat))) {
					result = Text.translatable("village.dungeonmanager.msg.bad_item");
				} else {
					if (cat.isEmpty()) {
						data.categories().remove(key);
					} else {
						data.categories().put(key, cat);
					}
					result = Text.translatable("village.dungeonmanager.msg.saved");
				}
			}
			case "export_prices" -> {
				Path path = file(player);
				PriceFile f = new PriceFile();
				f.prices.putAll(data.prices());
				f.categories.putAll(data.categories());
				try (Writer w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
					GSON.toJson(f, w);
					result = Text.translatable("village.dungeonmanager.msg.exported", path.getFileName().toString());
				} catch (IOException e) {
					result = Text.translatable("village.dungeonmanager.msg.io_error");
				}
			}
			case "import_prices" -> {
				Path path = file(player);
				try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
					PriceFile f = GSON.fromJson(r, PriceFile.class);
					int n = 0;
					if (f != null && f.prices != null) {
						for (Map.Entry<String, Long> e : f.prices.entrySet()) {
							if (validKey(e.getKey()) && e.getValue() != null && e.getValue() >= 0L) {
								data.prices().put(e.getKey(), Math.min(MAX_PRICE, e.getValue()));
								n++;
							}
						}
					}
					if (f != null && f.categories != null) {
						f.categories.forEach((k, v) -> {
							if (validKey(k) && PriceCategories.ALL.contains(v)) {
								data.categories().put(k, v);
							}
						});
					}
					result = Text.translatable("village.dungeonmanager.msg.imported", n);
				} catch (IOException | RuntimeException e) {
					result = Text.translatable("village.dungeonmanager.msg.io_error");
				}
			}
			default -> {
				return gabriel.dgm.village.guild.Guild.handleAction(player, action, a) || VillageEconomy.handleAction(player, action, a);
			}
		}
		VillageManager.get().markDirty();
		VillageNetworking.sendState(player, true, result);
		return true;
	}

	private static Path file(ServerPlayerEntity player) {
		return player.getServer().getSavePath(WorldSavePath.ROOT).resolve("dungeon_manager_prices.json");
	}

	/** An item id of the registry or a tavern dish. */
	static boolean validKey(String key) {
		if (key.startsWith("tavern:")) {
			String dish = key.substring(7);
			return TavernMenu.MENU.stream().anyMatch(d -> d.id().equals(dish));
		}
		Identifier id = Identifier.tryParse(key);
		return id != null && Registries.ITEM.containsId(id);
	}
}
