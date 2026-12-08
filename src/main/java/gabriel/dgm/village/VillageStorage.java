package gabriel.dgm.village;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.VillageData;

/**
 * Reads and writes {@code <world>/dungeon_manager_villages.json} (Gson). Kept apart from the dungeon file on purpose.
 * Every field has a default, so older files keep loading; {@code version} is there for future migrations. Writes go to
 * a temporary file first, so a crash while saving never leaves half a file.
 */
public final class VillageStorage {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private VillageStorage() {
	}

	public static VillageData load(Path path) {
		if (path == null || !Files.exists(path)) {
			return new VillageData();
		}
		try (Reader reader = Files.newBufferedReader(path)) {
			VillageData data = GSON.fromJson(reader, VillageData.class);
			if (data == null) {
				return new VillageData();
			}
			// Drop broken entries instead of failing the whole file.
			data.villages().removeIf(v -> v == null || v.name == null || v.name.isBlank() || v.min == null || v.max == null);
			for (Village v : data.villages()) {
				v.houses().removeIf(h -> h == null || h.door == null);
				v.zones().removeIf(z -> z == null || z.min == null || z.max == null);
				v.spots().removeIf(s -> s == null || s.pos == null);
				v.residents().removeIf(r -> r == null || r.id == null || r.design == null);
			}
			data.version = VillageData.CURRENT_VERSION;
			return data;
		} catch (IOException | RuntimeException e) {
			DungeonManager.LOGGER.error("Could not read {}; a backup copy is kept next to it.", path, e);
			try {
				Files.copy(path, path.resolveSibling(path.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// nothing else to do
			}
			return new VillageData();
		}
	}

	public static void save(Path path, VillageData data) throws IOException {
		Files.createDirectories(path.getParent());
		Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
		try (Writer writer = Files.newBufferedWriter(tmp)) {
			GSON.toJson(data, writer);
		}
		try {
			Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (java.nio.file.AtomicMoveNotSupportedException e) {
			Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
