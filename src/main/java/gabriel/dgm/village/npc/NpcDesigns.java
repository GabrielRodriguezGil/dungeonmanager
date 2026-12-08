package gabriel.dgm.village.npc;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;

import gabriel.dgm.DungeonManager;

/**
 * Catalog of the NPC designs, read from {@code assets/dungeonmanager/npc/designs.json} inside the jar (the same file on
 * the server and on the client, because every design needs its texture in the jar anyway). Written by
 * tools/generate_npc_models.py.
 */
public final class NpcDesigns {
	public static final List<String> GROUPS = List.of("peasant", "middle", "upper", "monk", "nun", "adventurer");

	public static final class Design {
		public String id = "";
		public String group = "";
		public String model = "male";
		public List<String> accessories = new ArrayList<>();
		public String deity = "";

		public boolean female() {
			return model.equals("female") || model.equals("noble_female") || model.equals("nun");
		}
	}

	private static final class ModelInfo {
		List<String> accessories = new ArrayList<>();
	}

	private static final class Catalog {
		Map<String, ModelInfo> models = new LinkedHashMap<>();
		List<Design> designs = new ArrayList<>();
	}

	private static Map<String, Design> designs = Map.of();
	private static Map<String, List<String>> modelAccessories = Map.of();

	private NpcDesigns() {
	}

	public static synchronized void load() {
		if (!designs.isEmpty()) {
			return;
		}
		try (InputStream in = NpcDesigns.class.getResourceAsStream("/assets/dungeonmanager/npc/designs.json")) {
			if (in == null) {
				DungeonManager.LOGGER.warn("NPC design catalog not found.");
				return;
			}
			Catalog catalog = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Catalog.class);
			Map<String, Design> map = new LinkedHashMap<>();
			for (Design design : catalog.designs) {
				if (design != null && design.id != null && !design.id.isBlank() && GROUPS.contains(design.group)) {
					map.put(design.id, design);
				}
			}
			Map<String, List<String>> acc = new LinkedHashMap<>();
			catalog.models.forEach((name, info) -> acc.put(name, List.copyOf(info.accessories)));
			designs = Collections.unmodifiableMap(map);
			modelAccessories = Collections.unmodifiableMap(acc);
		} catch (Exception e) {
			DungeonManager.LOGGER.warn("Could not read the NPC design catalog.", e);
		}
	}

	public static Design get(String id) {
		load();
		return designs.get(id);
	}

	public static List<Design> all() {
		load();
		return List.copyOf(designs.values());
	}

	public static List<Design> group(String group) {
		return all().stream().filter(d -> d.group.equals(group)).toList();
	}

	/** Accessory bones of a model (hidden unless the design lists them). */
	public static List<String> accessories(String model) {
		load();
		return modelAccessories.getOrDefault(model, List.of());
	}

	/** Free designs of a group: not used by any resident of any village. */
	public static List<Design> free(String group, Set<String> used) {
		return group(group).stream().filter(d -> !used.contains(d.id)).toList();
	}
}
