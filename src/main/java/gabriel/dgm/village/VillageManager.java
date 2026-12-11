package gabriel.dgm.village;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.VillageData;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.NpcDesigns;
import gabriel.dgm.village.npc.NpcNames;
import gabriel.dgm.village.npc.NpcTask;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

/**
 * Server side of the villages (phase 34): data, saving, the per-village tick (activity, respawn, routine events) and
 * the generation of residents. Entities are only ever created here, by {@link #materialize}, so there is a single place
 * where duplicates could appear; {@link #onEntityLoad} removes any copy that no longer matches its resident.
 */
public final class VillageManager {
	/** NPCs think only with a player this close to the village box. */
	public static final int ACTIVE_RANGE = 64;
	private static final VillageManager INSTANCE = new VillageManager();

	private MinecraftServer server;
	private Path savePath;
	private VillageData data = new VillageData();

	public VillageData data() {
		return data;
	}
	private boolean dirty;
	private final Map<String, BlockBox> boxes = new HashMap<>();
	private final Set<String> active = new HashSet<>();
	/** Bumped on every change, so the ops holding the wand get a fresh outline. */
	private int revision;
	private final Random random = Random.create();

	private VillageManager() {
	}

	public static VillageManager get() {
		return INSTANCE;
	}

	public static void init() {
		ModVillage.register();
		gabriel.dgm.village.shop.ModShops.register();
		gabriel.dgm.village.guild.ModGuild.register();
		gabriel.dgm.village.estate.ModEstate.register();
		VillageEconomy.register();
		VillageNetworking.registerServerReceivers();
		TavernNetworking.registerServerReceivers();
		ServerLifecycleEvents.SERVER_STARTED.register(INSTANCE::onStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(INSTANCE::onStopping);
		ServerTickEvents.END_SERVER_TICK.register(INSTANCE::onTick);
		ServerEntityEvents.ENTITY_LOAD.register(INSTANCE::onEntityLoad);
		VillageEvents.register();
		gabriel.dgm.village.npc.NpcDoors.register();
	}

	// ------------------------------------------------------------------ lifecycle and saving

	private void onStarted(MinecraftServer server) {
		this.server = server;
		this.savePath = server.getSavePath(WorldSavePath.ROOT).resolve("dungeon_manager_villages.json");
		this.data = VillageStorage.load(savePath);
		rebuildBoxes();
		DungeonManager.LOGGER.info("Loaded {} villages from {}.", data.villages().size(), savePath);
	}

	private void onStopping(MinecraftServer server) {
		refreshPositions();
		save();
		this.server = null;
	}

	public void markDirty() {
		dirty = true;
		revision++;
	}

	public int revision() {
		return revision;
	}

	public void save() {
		if (savePath == null) {
			return;
		}
		try {
			VillageStorage.save(savePath, data);
			dirty = false;
		} catch (Exception e) {
			DungeonManager.LOGGER.warn("Failed to save villages.", e);
		}
	}

	public MinecraftServer server() {
		return server;
	}

	public List<Village> villages() {
		return data.villages();
	}

	public Optional<Village> village(String name) {
		if (name == null) {
			return Optional.empty();
		}
		return data.villages().stream().filter(v -> v.name.equalsIgnoreCase(name)).findFirst();
	}

	public Optional<Village> villageAt(World world, BlockPos pos) {
		String dim = world.getRegistryKey().getValue().toString();
		return data.villages().stream().filter(v -> v.dimension.equals(dim) && v.contains(pos)).findFirst();
	}

	public void rebuildBoxes() {
		boxes.clear();
		for (Village v : data.villages()) {
			if (v.min != null && v.max != null) {
				boxes.put(v.name.toLowerCase(Locale.ROOT), new BlockBox(v.min.x, v.min.y, v.min.z, v.max.x, v.max.y, v.max.z));
			}
		}
	}

	public BlockBox boxOf(String village) {
		return village == null ? null : boxes.get(village.toLowerCase(Locale.ROOT));
	}

	public boolean isActive(String village) {
		return village != null && active.contains(village.toLowerCase(Locale.ROOT));
	}

	public ServerWorld worldOf(Village village) {
		if (server == null) {
			return null;
		}
		Identifier id = Identifier.tryParse(village.dimension);
		return id == null ? null : server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
	}

	/** Designs used by any resident of any village (a texture never repeats on the server). */
	public Set<String> usedDesigns() {
		Set<String> used = new HashSet<>();
		for (Village v : data.villages()) {
			for (Resident r : v.residents()) {
				used.add(r.design);
			}
		}
		return used;
	}

	// ------------------------------------------------------------------ tick

	private void onTick(MinecraftServer server) {
		long tick = server.getTicks();
		if (tick % 20L == 0L) {
			updateActive(server);
			if (dirty) {
				save();
			}
		}
		if (tick % 100L == 0L) {
			for (Village village : data.villages()) {
				if (isActive(village.name)) {
					reconcile(village);
				}
			}
		}
		for (Village village : data.villages()) {
			if (isActive(village.name)) {
				VillageEvents.tick(village, tick);
			}
		}
		VillageWand.tickOutlines(server, tick);
	}

	private void updateActive(MinecraftServer server) {
		Set<String> now = new HashSet<>();
		for (Village village : data.villages()) {
			ServerWorld world = worldOf(village);
			BlockBox box = boxOf(village.name);
			if (world == null || box == null) {
				continue;
			}
			BlockBox range = box.expand(ACTIVE_RANGE);
			boolean any = world.getPlayers().stream().anyMatch(p -> !p.isSpectator()
				&& range.contains(p.getBlockPos()));
			if (any) {
				now.add(village.name.toLowerCase(Locale.ROOT));
			}
			// Freeze or wake the residents (NoAI: no goals, no movement, nothing to compute).
			for (Resident resident : village.residents()) {
				VillagerNpcEntity npc = entityOf(world, resident);
				if (npc != null && npc.isAiDisabled() == any) {
					npc.setAiDisabled(!any);
					if (!any) {
						npc.getNavigation().stop();
					}
				}
			}
		}
		active.clear();
		active.addAll(now);
	}

	public VillagerNpcEntity entityOf(ServerWorld world, Resident resident) {
		if (world == null || resident.entity == null || resident.entity.isEmpty()) {
			return null;
		}
		try {
			Entity entity = world.getEntity(UUID.fromString(resident.entity));
			return entity instanceof VillagerNpcEntity npc && npc.isAlive() ? npc : null;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public Optional<VillagerNpcEntity> entityOf(Village village, Resident resident) {
		return Optional.ofNullable(entityOf(worldOf(village), resident));
	}

	/** Keeps the last known positions and brings back the residents whose entity is gone. */
	private void reconcile(Village village) {
		ServerWorld world = worldOf(village);
		if (world == null) {
			return;
		}
		for (Resident resident : new ArrayList<>(village.residents())) {
			VillagerNpcEntity npc = entityOf(world, resident);
			if (npc != null) {
				Pos pos = Pos.of(npc.getBlockPos());
				if (!pos.equals(resident.lastPos)) {
					resident.lastPos = pos;
					dirty = true;
				}
				continue;
			}
			if (VillageAdventurers.isAway(village, resident)) {
				continue;
			}
			BlockPos last = resident.lastPos != null ? resident.lastPos.toBlockPos() : homeOf(village, resident);
			BlockPos home = homeOf(village, resident);
			if (areaLoaded(world, last) && areaLoaded(world, home)) {
				materialize(world, village, resident, home);
			}
		}
	}

	/** True when the 3x3 chunks around the position have their entities loaded and ticking. */
	private static boolean areaLoaded(ServerWorld world, BlockPos pos) {
		ChunkPos c = new ChunkPos(pos);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (!world.shouldTickEntity(new BlockPos((c.x + dx) * 16 + 8, pos.getY(), (c.z + dz) * 16 + 8))) {
					return false;
				}
			}
		}
		return true;
	}

	/** Where a resident appears: next to its bed, or in the middle of the village. */
	public BlockPos homeOf(Village village, Resident resident) {
		if (resident.bed != null) {
			return resident.bed.toBlockPos();
		}
		BlockPos c = village.center();
		ServerWorld world = worldOf(village);
		if (world != null && world.isChunkLoaded(c)) {
			int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
			if (y > village.min.y && y <= village.max.y + 1) {
				return new BlockPos(c.getX(), y, c.getZ());
			}
		}
		return c;
	}

	/** Creates the entity of a resident (the only place that does). */
	public VillagerNpcEntity materialize(ServerWorld world, Village village, Resident resident, BlockPos at) {
		VillagerNpcEntity npc = ModVillage.VILLAGER_NPC.create(world);
		if (npc == null) {
			return null;
		}
		BlockPos spawn = standingSpot(world, at);
		npc.refreshPositionAndAngles(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, random.nextFloat() * 360.0F, 0.0F);
		npc.setResident(village.name, resident.id, resident.design);
		npc.setCustomName(displayName(resident));
		npc.setCustomNameVisible(false);
		VillageAdventurers.prepare(village, resident, npc);
		// The UUID goes in first: spawnEntity fires ENTITY_LOAD, whose anti-duplicate check would discard the new entity.
		String previous = resident.entity;
		resident.entity = npc.getUuidAsString();
		if (!world.spawnEntity(npc)) {
			resident.entity = previous;
			return null;
		}
		resident.lastPos = Pos.of(spawn);
		markDirty();
		return npc;
	}

	/** A free block to stand on next to {@code pos} (a bed itself is fine: they get off it). */
	private static BlockPos standingSpot(ServerWorld world, BlockPos pos) {
		for (BlockPos p : BlockPos.iterateOutwards(pos, 2, 1, 2)) {
			if (world.getBlockState(p).getCollisionShape(world, p).isEmpty()
					&& world.getBlockState(p.up()).getCollisionShape(world, p.up()).isEmpty()
					&& !world.getBlockState(p.down()).getCollisionShape(world, p.down()).isEmpty()) {
				return p.toImmutable();
			}
		}
		return pos.up();
	}

	public static Text displayName(Resident resident) {
		Text name = Text.literal(resident.name);
		if (resident.customNick != null && !resident.customNick.isBlank()) {
			return Text.literal(resident.name + " " + resident.customNick);
		}
		if (resident.nick != null && !resident.nick.isBlank()) {
			return Text.translatable("npc.dungeonmanager.full_name", name, Text.translatable("npc.dungeonmanager.nick." + resident.nick));
		}
		return name;
	}

	private void onEntityLoad(Entity entity, ServerWorld world) {
		if (!(entity instanceof VillagerNpcEntity npc)) {
			return;
		}
		Optional<Resident> resident = village(npc.getVillageName()).flatMap(v -> v.resident(npc.getResidentId()));
		if (resident.isEmpty() || !npc.getUuidAsString().equals(resident.get().entity)) {
			// A stale copy (its resident was deleted or recreated meanwhile): never keep two.
			npc.discard();
		}
	}

	/** Writes the position of every loaded NPC (before saving on stop). */
	private void refreshPositions() {
		for (Village village : data.villages()) {
			ServerWorld world = worldOf(village);
			for (Resident resident : village.residents()) {
				VillagerNpcEntity npc = entityOf(world, resident);
				if (npc != null) {
					resident.lastPos = Pos.of(npc.getBlockPos());
				}
			}
		}
	}

	public void removeEntity(Village village, Resident resident) {
		entityOf(village, resident).ifPresent(Entity::discard);
		resident.entity = "";
	}

	// ------------------------------------------------------------------ routine hooks

	public NpcTask nextTask(VillagerNpcEntity npc) {
		Optional<Village> village = village(npc.getVillageName());
		if (village.isEmpty()) {
			return null;
		}
		Optional<Resident> resident = village.get().resident(npc.getResidentId());
		return resident.map(r -> VillageRoutine.next(village.get(), r, npc)).orElse(null);
	}

	public void onNpcClicked(VillagerNpcEntity npc, ServerPlayerEntity player) {
		village(npc.getVillageName()).ifPresent(v -> v.resident(npc.getResidentId())
			.ifPresent(r -> VillageRoutine.onClicked(v, r, npc, player)));
	}

	// ------------------------------------------------------------------ villages and generation

	public void addVillage(Village village) {
		data.villages().add(village);
		rebuildBoxes();
		markDirty();
	}

	public void removeVillage(Village village) {
		for (Resident resident : village.residents()) {
			removeEntity(village, resident);
		}
		data.villages().remove(village);
		VillageEvents.forget(village.name);
		rebuildBoxes();
		markDirty();
	}

	/** Group → the beds where it can sleep. */
	public static List<Pos> bedsFor(Village village, String group) {
		List<Pos> beds = new ArrayList<>();
		switch (group) {
			case "monk", "nun" -> village.zones().stream().filter(z -> z.type.equals(Zone.CONVENT))
				.forEach(z -> beds.addAll(z.beds()));
			case "adventurer" -> village.zones().stream().filter(z -> z.type.equals(Zone.TAVERN))
				.forEach(z -> beds.addAll(z.beds()));
			default -> {
				String tier = switch (group) {
					case "middle" -> "MIDDLE";
					case "upper" -> "HIGH";
					default -> "LOW";
				};
				for (House house : village.houses()) {
					if (house.tier.equals(tier)) {
						beds.addAll(house.beds);
					}
				}
			}
		}
		return beds;
	}

	public static Optional<Pos> freeBed(Village village, String group) {
		Set<Pos> taken = new HashSet<>();
		village.residents().forEach(r -> {
			if (r.bed != null) {
				taken.add(r.bed);
			}
		});
		return bedsFor(village, group).stream().filter(b -> !taken.contains(b)).findFirst();
	}

	/**
	 * Generates residents from the free designs of the pool, each with a free bed of its class. Returns the messages for
	 * the op (how many were made and what was missing).
	 */
	public List<Text> generate(Village village, Map<String, Integer> wanted) {
		List<Text> report = new ArrayList<>();
		int made = 0;
		Set<String> used = usedDesigns();
		Set<String> names = new HashSet<>();
		village.residents().forEach(r -> names.add(r.name));
		for (Map.Entry<String, Integer> entry : wanted.entrySet()) {
			String group = entry.getKey();
			int want = Math.max(0, Math.min(VillageLimits.MAX_GENERATE, entry.getValue()));
			int missingBeds = 0;
			int missingDesigns = 0;
			for (int i = 0; i < want; i++) {
				if (village.residents().size() >= VillageLimits.MAX_RESIDENTS) {
					report.add(Text.translatable("village.dungeonmanager.msg.max_residents", VillageLimits.MAX_RESIDENTS));
					break;
				}
				List<NpcDesigns.Design> free = NpcDesigns.free(group, used);
				Optional<Pos> bed = freeBed(village, group);
				if (free.isEmpty()) {
					missingDesigns++;
					continue;
				}
				if (bed.isEmpty()) {
					missingBeds++;
					continue;
				}
				NpcDesigns.Design design = free.get(random.nextInt(free.size()));
				Resident resident = new Resident();
				resident.id = village.newId("r");
				resident.design = design.id;
				resident.group = group;
				String[] name = NpcNames.pick(design.female(), group, names, random);
				resident.name = name[0];
				resident.nick = name[1];
				resident.bed = bed.get();
				village.residents().add(resident);
				used.add(design.id);
				names.add(resident.name);
				made++;
			}
			if (missingBeds > 0) {
				report.add(Text.translatable("village.dungeonmanager.msg.missing_beds", missingBeds,
					Text.translatable("village.dungeonmanager.group." + group)));
			}
			if (missingDesigns > 0) {
				report.add(Text.translatable("village.dungeonmanager.msg.missing_designs", missingDesigns,
					Text.translatable("village.dungeonmanager.group." + group)));
			}
		}
		VillageRoutine.assignJobs(village);
		report.add(0, Text.translatable("village.dungeonmanager.msg.generated", made));
		markDirty();
		return report;
	}

	/** Gives a free bed of its class to every resident without one (after beds were added or broken). */
	public int reassignBeds(Village village) {
		int fixed = 0;
		Set<Pos> valid = new HashSet<>();
		for (String g : NpcDesigns.GROUPS) {
			valid.addAll(bedsFor(village, g));
		}
		for (Resident r : village.residents()) {
			if (r.bed != null && (!valid.contains(r.bed) || !bedsFor(village, r.group).contains(r.bed))) {
				r.bed = null;
			}
		}
		for (Resident r : village.residents()) {
			if (r.bed == null && !r.group.equals("adventurer")) {
				Optional<Pos> bed = freeBed(village, r.group);
				if (bed.isPresent()) {
					r.bed = bed.get();
					fixed++;
				}
			}
		}
		markDirty();
		return fixed;
	}
}
