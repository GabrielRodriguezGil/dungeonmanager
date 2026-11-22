package gabriel.dgm.storage;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.FloorScaling;

public final class DungeonStorage {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type DUNGEON_LIST_TYPE = new TypeToken<List<DungeonDefinition>>() {}.getType();

	private DungeonStorage() {
	}

	public static void save(Path path, List<DungeonDefinition> dungeons) throws IOException {
		if (path == null) {
			return;
		}
		Path parent = path.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		try (Writer writer = Files.newBufferedWriter(path)) {
			GSON.toJson(dungeons, writer);
		}
	}

	/** Global settings (floor scaling) in their own file, next to the dungeon list. */
	public static void saveScaling(Path path, FloorScaling scaling) throws IOException {
		if (path == null) {
			return;
		}
		Path parent = path.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		try (Writer writer = Files.newBufferedWriter(path)) {
			GSON.toJson(scaling, writer);
		}
	}

	/** Defaults when the file does not exist or cannot be read. */
	public static FloorScaling loadScaling(Path path) {
		if (path == null || !Files.exists(path)) {
			return new FloorScaling();
		}
		try (Reader reader = Files.newBufferedReader(path)) {
			FloorScaling scaling = GSON.fromJson(reader, FloorScaling.class);
			return scaling == null ? new FloorScaling() : scaling;
		} catch (IOException | RuntimeException e) {
			return new FloorScaling();
		}
	}

	public static List<DungeonDefinition> load(Path path) {
		if (path == null || !Files.exists(path)) {
			return Collections.emptyList();
		}
		try (Reader reader = Files.newBufferedReader(path)) {
			List<DungeonDefinition> dungeons = GSON.fromJson(reader, DUNGEON_LIST_TYPE);
			return dungeons == null ? new ArrayList<>() : dungeons;
		} catch (IOException e) {
			return new ArrayList<>();
		}
	}
}
