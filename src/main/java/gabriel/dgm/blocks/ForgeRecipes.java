package gabriel.dgm.blocks;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;
import net.minecraft.util.math.MathHelper;

/**
 * Server side: the infusion recipes of the mana forge ({@code data/<ns>/mana_forge/*.json}), reloaded with
 * {@code /reload}. A recipe with an unknown item is skipped with a warning. The client gets the list when it opens
 * a forge ({@link ManaForgeScreenHandler}).
 */
public final class ForgeRecipes {
	public static final int DEFAULT_DURATION = 100;
	private static volatile Map<Identifier, ForgeRecipe> recipes = Map.of();

	private ForgeRecipes() {
	}

	public static List<ForgeRecipe> all() {
		return List.copyOf(recipes.values());
	}

	@Nullable
	public static ForgeRecipe get(Identifier id) {
		return id == null ? null : recipes.get(id);
	}

	public static final class Loader implements SimpleSynchronousResourceReloadListener {
		@Override
		public Identifier getFabricId() {
			return new Identifier(DungeonManager.MOD_ID, "mana_forge");
		}

		@Override
		public void reload(ResourceManager manager) {
			Map<Identifier, ForgeRecipe> loaded = new LinkedHashMap<>();
			for (Map.Entry<Identifier, Resource> entry : manager.findResources("mana_forge",
					id -> id.getPath().endsWith(".json")).entrySet()) {
				Identifier file = entry.getKey();
				String path = file.getPath();
				Identifier id = new Identifier(file.getNamespace(),
					path.substring("mana_forge/".length(), path.length() - ".json".length()));
				try (Reader reader = entry.getValue().getReader()) {
					ForgeRecipe recipe = parse(id, JsonParser.parseReader(reader).getAsJsonObject());
					if (recipe != null) {
						loaded.put(id, recipe);
					}
				} catch (Exception e) {
					DungeonManager.LOGGER.warn("Skipping mana forge recipe {}: {}", file, e.getMessage());
				}
			}
			recipes = Map.copyOf(loaded);
			DungeonManager.LOGGER.info("Loaded {} mana forge recipes.", loaded.size());
		}
	}

	@Nullable
	private static ForgeRecipe parse(Identifier id, JsonObject json) {
		Identifier result = new Identifier(JsonHelper.getString(json, "result"));
		if (!Registries.ITEM.containsId(result)) {
			DungeonManager.LOGGER.warn("Mana forge recipe {}: unknown result {}", id, result);
			return null;
		}
		int duration = MathHelper.clamp(JsonHelper.getInt(json, "duration", DEFAULT_DURATION), 20, 20 * 600);
		long coins = Math.max(0L, JsonHelper.getLong(json, "coins", 0L));
		List<ForgeRecipe.Ingredient> ingredients = new ArrayList<>();
		for (JsonElement element : JsonHelper.getArray(json, "ingredients")) {
			JsonObject ingredient = element.getAsJsonObject();
			Identifier item = new Identifier(JsonHelper.getString(ingredient, "item"));
			if (!Registries.ITEM.containsId(item)) {
				DungeonManager.LOGGER.warn("Mana forge recipe {}: unknown ingredient {}", id, item);
				return null;
			}
			int count = MathHelper.clamp(JsonHelper.getInt(ingredient, "count", 1), 1, ForgeRecipe.MAX_COUNT);
			ingredients.add(new ForgeRecipe.Ingredient(item, count));
		}
		if (ingredients.isEmpty() || ingredients.size() > ForgeRecipe.MAX_INGREDIENTS) {
			DungeonManager.LOGGER.warn("Mana forge recipe {}: needs 1–{} ingredients", id, ForgeRecipe.MAX_INGREDIENTS);
			return null;
		}
		return new ForgeRecipe(id, result, duration, coins, ingredients);
	}
}
