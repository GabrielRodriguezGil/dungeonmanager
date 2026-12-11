package gabriel.dgm.village.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.util.math.BlockPos;

/** A village: its box, what was designated inside it with the wand and its residents. */
public final class Village {
	public String name = "";
	public String dimension = "minecraft:overworld";
	public Pos min;
	public Pos max;
	public List<House> houses = new ArrayList<>();
	public List<Zone> zones = new ArrayList<>();
	public List<Spot> spots = new ArrayList<>();
	public List<Resident> residents = new ArrayList<>();
	/** Name of the player who rings the church bell to call the NPCs to his mass (ops can always). */
	public String priest = "";
	/** Last game day a mass of the NPCs was held (-1 = never). */
	public long lastMassDay = -1L;
	/** Deity of the monk who leads the next mass (0-4, in the order of the Bible). */
	public int massDeity;
	public int nextId = 1;
	/** Today's market (phase 34e); null until the first purchase. */
	public MarketDay market;
	/** Bought building plots (phase 35c), by plot zone id. */
	public java.util.Map<String, Estate> estates = new java.util.LinkedHashMap<>();

	public java.util.Map<String, Estate> estates() {
		return estates == null ? (estates = new java.util.LinkedHashMap<>()) : estates;
	}

	public boolean contains(BlockPos pos) {
		return min != null && max != null
			&& pos.getX() >= min.x && pos.getX() <= max.x
			&& pos.getY() >= min.y && pos.getY() <= max.y
			&& pos.getZ() >= min.z && pos.getZ() <= max.z;
	}

	public String newId(String prefix) {
		return prefix + (nextId++);
	}

	public List<House> houses() {
		return houses == null ? (houses = new ArrayList<>()) : houses;
	}

	public List<Zone> zones() {
		return zones == null ? (zones = new ArrayList<>()) : zones;
	}

	public List<Spot> spots() {
		return spots == null ? (spots = new ArrayList<>()) : spots;
	}

	public List<Resident> residents() {
		return residents == null ? (residents = new ArrayList<>()) : residents;
	}

	public Optional<Resident> resident(String id) {
		return residents().stream().filter(r -> r.id.equals(id)).findFirst();
	}

	public Optional<House> house(String id) {
		return houses().stream().filter(h -> h.id.equals(id)).findFirst();
	}

	public Optional<Zone> zone(String id) {
		return zones().stream().filter(z -> z.id.equalsIgnoreCase(id)).findFirst();
	}

	public Optional<Zone> zoneAt(BlockPos pos, String type) {
		return zones().stream().filter(z -> z.type.equals(type) && z.contains(pos)).findFirst();
	}

	public Optional<Zone> firstZone(String type) {
		return zones().stream().filter(z -> z.type.equals(type)).findFirst();
	}

	public Optional<Spot> spot(String id) {
		return spots().stream().filter(s -> s.id.equals(id)).findFirst();
	}

	public BlockPos center() {
		return new BlockPos((min.x + max.x) / 2, (min.y + max.y) / 2, (min.z + max.z) / 2);
	}
}
