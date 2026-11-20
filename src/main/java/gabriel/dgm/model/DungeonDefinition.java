package gabriel.dgm.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import net.minecraft.util.math.BlockPos;

public class DungeonDefinition {
	private String name;
	private String dimension;
	private int minX;
	private int minY;
	private int minZ;
	private int maxX;
	private int maxY;
	private int maxZ;
	private final List<SpawnDefinition> spawns = new ArrayList<>();
	private List<MineDefinition> mines = new ArrayList<>();

	public DungeonDefinition() {
	}

	public DungeonDefinition(String name, String dimension, BlockPos first, BlockPos second) {
		this.name = name;
		this.dimension = dimension;
		this.minX = Math.min(first.getX(), second.getX());
		this.minY = Math.min(first.getY(), second.getY());
		this.minZ = Math.min(first.getZ(), second.getZ());
		this.maxX = Math.max(first.getX(), second.getX());
		this.maxY = Math.max(first.getY(), second.getY());
		this.maxZ = Math.max(first.getZ(), second.getZ());
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getDimension() {
		return dimension == null || dimension.isEmpty() ? "minecraft:overworld" : dimension;
	}

	public void setDimension(String dimension) {
		this.dimension = dimension;
	}

	public int getMinX() {
		return minX;
	}

	public void setMinX(int minX) {
		this.minX = minX;
	}

	public int getMinY() {
		return minY;
	}

	public void setMinY(int minY) {
		this.minY = minY;
	}

	public int getMinZ() {
		return minZ;
	}

	public void setMinZ(int minZ) {
		this.minZ = minZ;
	}

	public int getMaxX() {
		return maxX;
	}

	public void setMaxX(int maxX) {
		this.maxX = maxX;
	}

	public int getMaxY() {
		return maxY;
	}

	public void setMaxY(int maxY) {
		this.maxY = maxY;
	}

	public int getMaxZ() {
		return maxZ;
	}

	public void setMaxZ(int maxZ) {
		this.maxZ = maxZ;
	}

	public List<SpawnDefinition> getSpawns() {
		return spawns;
	}

	public void addSpawn(SpawnDefinition spawn) {
		Objects.requireNonNull(spawn, "spawn");
		this.spawns.add(spawn);
	}

	public void removeSpawn(String spawnId) {
		this.spawns.removeIf(spawn -> spawn.getId().equalsIgnoreCase(spawnId));
	}

	public Optional<SpawnDefinition> getSpawn(String spawnId) {
		return this.spawns.stream()
				.filter(spawn -> spawn.getId().equalsIgnoreCase(spawnId))
				.findFirst();
	}

	public List<MineDefinition> getMines() {
		if (mines == null) {
			// Files saved before mines existed.
			mines = new ArrayList<>();
		}
		return mines;
	}

	public void addMine(MineDefinition mine) {
		Objects.requireNonNull(mine, "mine");
		getMines().add(mine);
	}

	public void removeMine(String mineId) {
		getMines().removeIf(mine -> mine.getId().equalsIgnoreCase(mineId));
	}

	public Optional<MineDefinition> getMine(String mineId) {
		return getMines().stream()
				.filter(mine -> mine.getId().equalsIgnoreCase(mineId))
				.findFirst();
	}

	public boolean contains(BlockPos pos) {
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
	}

	public String getNormalizedName() {
		return name == null ? "" : name.toLowerCase(Locale.ROOT);
	}

	public String describe() {
		return "Dungeon{name='" + name + "', dimension='" + getDimension() + "', bounds=(" + minX + ", " + minY + ", " + minZ + ") to (" + maxX + ", " + maxY + ", " + maxZ + "), spawns=" + spawns.size() + "}";
	}
}
