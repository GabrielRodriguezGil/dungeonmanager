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
	private List<CampDefinition> camps = new ArrayList<>();
	/** Patrol routes (phase 24); missing in older saves. */
	private List<PatrolRoute> routes = new ArrayList<>();
	/** Portals between floors (phase 41); missing in older saves. */
	private List<PortalDefinition> portals = new ArrayList<>();
	/** Floor of the dungeon (mana cluster); null = no floor (saves from before phase 19), mobs do not scale. */
	private Integer floor;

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

	/** Floor number, or 0 when the dungeon has no floor. */
	public int getFloor() {
		return floor == null || floor < 1 ? 0 : floor;
	}

	public boolean hasFloor() {
		return getFloor() > 0;
	}

	/** 0 (or less) removes the floor. */
	public void setFloor(int floor) {
		this.floor = floor > 0 ? floor : null;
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

	public List<PortalDefinition> getPortals() {
		if (portals == null) {
			portals = new ArrayList<>();
		}
		return portals;
	}

	public Optional<PortalDefinition> getPortal(String portalId) {
		return getPortals().stream().filter(portal -> portal.getId().equalsIgnoreCase(portalId)).findFirst();
	}

	public List<CampDefinition> getCamps() {
		if (camps == null) {
			// Files saved before camps existed.
			camps = new ArrayList<>();
		}
		return camps;
	}

	public void addCamp(CampDefinition camp) {
		Objects.requireNonNull(camp, "camp");
		getCamps().add(camp);
	}

	public void removeCamp(String campId) {
		getCamps().removeIf(camp -> camp.getId().equalsIgnoreCase(campId));
	}

	public Optional<CampDefinition> getCamp(String campId) {
		if (campId == null || campId.isEmpty()) {
			return Optional.empty();
		}
		return getCamps().stream()
				.filter(camp -> camp.getId().equalsIgnoreCase(campId))
				.findFirst();
	}

	/** The spawns assigned to that camp. */
	public List<SpawnDefinition> getCampSpawns(String campId) {
		List<SpawnDefinition> result = new ArrayList<>();
		for (SpawnDefinition spawn : spawns) {
			if (spawn.getCamp().equalsIgnoreCase(campId)) {
				result.add(spawn);
			}
		}
		return result;
	}

	public List<PatrolRoute> getRoutes() {
		if (routes == null) {
			// Files saved before routes existed.
			routes = new ArrayList<>();
		}
		return routes;
	}

	public void addRoute(PatrolRoute route) {
		Objects.requireNonNull(route, "route");
		getRoutes().add(route);
	}

	public void removeRoute(String routeId) {
		getRoutes().removeIf(route -> route.getId().equalsIgnoreCase(routeId));
	}

	public Optional<PatrolRoute> getRoute(String routeId) {
		if (routeId == null || routeId.isEmpty()) {
			return Optional.empty();
		}
		return getRoutes().stream()
				.filter(route -> route.getId().equalsIgnoreCase(routeId))
				.findFirst();
	}

	/** The spawns that patrol that route. */
	public List<SpawnDefinition> getRouteSpawns(String routeId) {
		List<SpawnDefinition> result = new ArrayList<>();
		for (SpawnDefinition spawn : spawns) {
			if (spawn.getRoute().equalsIgnoreCase(routeId)) {
				result.add(spawn);
			}
		}
		return result;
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
