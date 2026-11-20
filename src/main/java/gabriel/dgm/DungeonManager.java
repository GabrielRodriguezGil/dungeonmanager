package gabriel.dgm;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import gabriel.dgm.blocks.ModBlocks;
import gabriel.dgm.items.ModItemGroup;
import gabriel.dgm.items.ModItems;
import gabriel.dgm.mines.MineManager;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModEffects;
import gabriel.dgm.mobs.ModMobs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.brigadier.CommandDispatcher;

import gabriel.dgm.command.DungeonCommand;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.DungeonSelection;
import gabriel.dgm.model.SpawnDefinition;
import gabriel.dgm.model.SpawnStats;
import gabriel.dgm.network.DungeonNetworking;
import gabriel.dgm.storage.DungeonStorage;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;

public class DungeonManager implements ModInitializer {
	public static final String MOD_ID = "dungeonmanager";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static DungeonManager INSTANCE;
	private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

	private final Map<String, DungeonDefinition> dungeons = new LinkedHashMap<>();
	private final Map<UUID, DungeonSelection> playerSelections = new LinkedHashMap<>();
	private final List<LoadedChunk> pendingChunkReconciliations = new ArrayList<>();
	private MinecraftServer server;
	private Path savePath;
	private boolean storageDirty;
	private final MineManager mineManager = new MineManager();

	public DungeonManager() {
		INSTANCE = this;
	}

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register(this::registerCommands);
		ServerLifecycleEvents.SERVER_STARTED.register(this::onServerStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(this::onServerStopping);
		ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
			if (storageDirty) {
				save();
			}
		});
		ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
			int chunkX = chunk.getPos().x;
			int chunkZ = chunk.getPos().z;
			pendingChunkReconciliations.add(new LoadedChunk(world, chunkX, chunkZ));
		});
		ServerTickEvents.END_SERVER_TICK.register(this::onServerTick);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (untrackLivingEntity(entity)) {
				storageDirty = true;
			}
		});
		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, keepEquipment) -> {
			if (transferLivingEntity(previous, converted)) {
				storageDirty = true;
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (trackLoadedEntity(entity)) {
				storageDirty = true;
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
			if (entity instanceof LivingEntity livingEntity) {
				if (livingEntity.isDead()) {
					if (untrackLivingEntity(livingEntity)) {
						storageDirty = true;
					}
				} else if (trackLoadedEntity(livingEntity)) {
					storageDirty = true;
				}
			}
		});
		PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
			if (!(world instanceof ServerWorld serverWorld)) {
				return;
			}
			String dimension = world.getRegistryKey().getValue().toString();
			long now = System.currentTimeMillis();
			for (DungeonDefinition dungeon : dungeons.values()) {
				if (dimension.equals(dungeon.getDimension()) && dungeon.contains(pos)
						&& mineManager.onBlockBroken(serverWorld, dungeon, pos, state, player.isCreative(), now)) {
					storageDirty = true;
				}
			}
		});
		DungeonNetworking.registerServerReceivers();
		LOGGER.info("Dungeon Manager initialized.");
		ModBlocks.register();
		ModItems.registerModItems();
		ModEffects.register();
		ModMobs.register();
		ModItemGroup.register();
	}

	private void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess registryAccess, CommandManager.RegistrationEnvironment environment) {
		DungeonCommand.register(dispatcher, registryAccess);
	}

	private void onServerStarted(MinecraftServer server) {
		this.server = server;
		this.savePath = server.getSavePath(WorldSavePath.ROOT).resolve("dungeon_manager.json");
		load();
		LOGGER.info("Loaded {} dungeon definitions from {}.", dungeons.size(), savePath);
	}

	private void onServerStopping(MinecraftServer server) {
		refreshTrackedEntityLocations(server);
		save();
	}

	public static DungeonManager getInstance() {
		return INSTANCE;
	}

	public void setSelection(UUID playerId, DungeonSelection selection) {
		if (selection == null) {
			playerSelections.remove(playerId);
			return;
		}
		playerSelections.put(playerId, selection);
	}

	public DungeonSelection getSelection(UUID playerId) {
		return playerSelections.get(playerId);
	}

	public void handleGuiAction(net.minecraft.server.network.ServerPlayerEntity player, String action,
			String dungeonName, String value1, String value2, String value3, double x, double y, double z,
			int interval, int batchSize, SpawnStats stats) {
		if (!player.getCommandSource().hasPermissionLevel(2)) {
			DungeonNetworking.sendState(player, false, "You need operator permission to manage dungeons.");
			return;
		}

		GuiResult response;
		try {
			switch (action) {
				case "refresh":
					response = GuiResult.ok("Dungeon data refreshed.");
					break;
				case "pos1":
				case "pos2":
				case "pos1_coords":
				case "pos2_coords":
					DungeonSelection previous = getSelection(player.getUuid());
					RegistryKey<World> dimension = player.getWorld().getRegistryKey();
					boolean explicitCoordinates = action.endsWith("_coords");
					if (explicitCoordinates && (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
							|| Math.abs(x) > 30_000_000D || Math.abs(z) > 30_000_000D || y < -2048D || y > 2048D)) {
						response = GuiResult.error("Selection coordinates are outside the allowed range.");
						break;
					}
					BlockPos position = explicitCoordinates ? BlockPos.ofFloored(x, y, z) : player.getBlockPos();
					BlockPos first = previous != null && previous.getDimension().equals(dimension) ? previous.getFirst() : null;
					BlockPos second = previous != null && previous.getDimension().equals(dimension) ? previous.getSecond() : null;
					if (action.startsWith("pos1")) {
						first = position;
					} else {
						second = position;
					}
					setSelection(player.getUuid(), new DungeonSelection(first, second, dimension));
					response = GuiResult.ok(action + " set to " + position + ".");
					break;
				case "create":
					if (!SAFE_NAME.matcher(dungeonName).matches()) {
						response = GuiResult.error("Dungeon name must use 1-32 letters, numbers, underscores, or hyphens.");
						break;
					}
					DungeonSelection selection = getSelection(player.getUuid());
					if (selection == null || !selection.isComplete()) {
						response = GuiResult.error("Set both region corners before creating a dungeon.");
						break;
					}
					if (getDungeon(dungeonName).isPresent()) {
						response = GuiResult.error("A dungeon with that name already exists.");
						break;
					}
					if (!selection.getDimension().equals(player.getWorld().getRegistryKey())) {
						response = GuiResult.error("The selection belongs to a different dimension.");
						break;
					}
					DungeonDefinition newDungeon = new DungeonDefinition(
						dungeonName, selection.getDimension().getValue().toString(),
						selection.getFirst(), selection.getSecond());
					addDungeon(newDungeon);
					response = GuiResult.ok("Dungeon '" + dungeonName + "' created.");
					break;
				case "delete":
					response = removeDungeon(dungeonName)
						? GuiResult.ok("Dungeon '" + dungeonName + "' deleted.")
						: GuiResult.error("Dungeon '" + dungeonName + "' was not found.");
					break;
				case "add_spawn":
				case "update_spawn":
					response = updateGuiSpawn(action, dungeonName, value1, value2, value3, x, y, z, interval, batchSize, stats);
					break;
				case "toggle_spawn":
					response = toggleGuiSpawn(dungeonName, value1);
					break;
				case "remove_spawn":
					response = removeGuiSpawn(dungeonName, value1);
					break;
				default:
					response = GuiResult.error("Unknown GUI action.");
					break;
			}
		} catch (RuntimeException exception) {
			LOGGER.warn("Rejected invalid dungeon GUI request '{}'.", action, exception);
			response = GuiResult.error("The request could not be processed. Check the entered values.");
		}
		DungeonNetworking.sendState(player, response.success(), response.message());
	}

	private GuiResult updateGuiSpawn(String action, String dungeonName, String spawnId, String entityId, String previousSpawnId,
			double x, double y, double z, int interval, int batchSize, SpawnStats stats) {
		if (!SAFE_NAME.matcher(spawnId).matches()) {
			return GuiResult.error("Spawn ID must use 1-32 letters, numbers, underscores, or hyphens.");
		}
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
				|| x < -30_000_000D || x > 30_000_000D || z < -30_000_000D || z > 30_000_000D
				|| y < -2048D || y > 2048D) {
			return GuiResult.error("Spawn coordinates are outside the allowed range.");
		}
		if (interval < 1 || interval > 1_728_000 || batchSize < 1 || batchSize > 64) {
			return GuiResult.error("Interval must be between 0.05 seconds and 24 hours, and amount between 1 and 64.");
		}
		Identifier entityIdentifier = Identifier.tryParse(entityId);
		if (entityIdentifier == null || !Registries.ENTITY_TYPE.containsId(entityIdentifier)
				|| !Registries.ENTITY_TYPE.get(entityIdentifier).isSummonable()) {
			return GuiResult.error("Entity type is not a valid summonable registered entity.");
		}
		String statsError = validateStats(entityIdentifier, stats);
		if (statsError != null) {
			return GuiResult.error(statsError);
		}

		Optional<DungeonDefinition> selectedDungeon = getDungeon(dungeonName);
		if (selectedDungeon.isEmpty()) {
			return GuiResult.error("Dungeon '" + dungeonName + "' does not exist.");
		}
		DungeonDefinition dungeon = selectedDungeon.get();
		BlockPos spawnPos = BlockPos.ofFloored(x, y, z);
		if (!dungeon.contains(spawnPos)) {
			return GuiResult.error("Spawn position must be inside the dungeon bounds.");
		}

		Optional<SpawnDefinition> existing = action.equals("update_spawn")
			? dungeon.getSpawn(previousSpawnId)
			: Optional.empty();
		Optional<SpawnDefinition> conflicting = dungeon.getSpawn(spawnId);
		if (action.equals("add_spawn") && conflicting.isPresent()) {
			return GuiResult.error("That spawn ID already exists.");
		}
		if (action.equals("update_spawn") && existing.isEmpty()) {
			return GuiResult.error("The selected spawn no longer exists.");
		}
		if (action.equals("update_spawn") && conflicting.isPresent()
				&& conflicting.get() != existing.orElseThrow()) {
			return GuiResult.error("Another spawn already uses that ID.");
		}

		SpawnDefinition spawn = existing.orElseGet(SpawnDefinition::new);
		spawn.setId(spawnId);
		spawn.setEntityId(entityIdentifier.toString());
		spawn.setDimension(dungeon.getDimension());
		spawn.setX(x);
		spawn.setY(y);
		spawn.setZ(z);
		spawn.setIntervalTicks(interval);
		spawn.setBatchSize(batchSize);
		spawn.setStats(stats);
		if (existing.isEmpty()) {
			dungeon.addSpawn(spawn);
		}
		save();
		return GuiResult.ok(action.equals("add_spawn") ? "Spawn '" + spawnId + "' added." : "Spawn '" + spawnId + "' updated.");
	}

	/** Returns an error message, or null when the stat overrides are acceptable for that entity. */
	private static String validateStats(Identifier entityId, SpawnStats stats) {
		if (stats == null || stats.isEmpty()) {
			return null;
		}
		if (!ModMobs.isModEntity(entityId)) {
			return "Custom stats are only allowed for " + MOD_ID + " mobs.";
		}
		for (SpawnStats.Stat stat : SpawnStats.Stat.values()) {
			Double value = stats.get(stat);
			if (value != null && !stat.isValid(value)) {
				return "Stat '" + stat.key() + "' must be between " + SpawnStats.formatNumber(stat.min())
					+ " and " + SpawnStats.formatNumber(stat.max()) + ".";
			}
		}
		String name = stats.getCustomName();
		if (name != null && (name.length() > SpawnStats.MAX_NAME_LENGTH || name.indexOf('§') >= 0)) {
			return "Custom name must have at most " + SpawnStats.MAX_NAME_LENGTH + " characters and no formatting codes.";
		}
		return null;
	}

	private GuiResult toggleGuiSpawn(String dungeonName, String spawnId) {
		Optional<DungeonDefinition> dungeon = getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			return GuiResult.error("Dungeon '" + dungeonName + "' does not exist.");
		}
		Optional<SpawnDefinition> spawn = dungeon.get().getSpawn(spawnId);
		if (spawn.isEmpty()) {
			return GuiResult.error("Spawn '" + spawnId + "' does not exist.");
		}
		spawn.get().setEnabled(!spawn.get().isEnabled());
		save();
		return GuiResult.ok("Spawn '" + spawnId + "' is now " + (spawn.get().isEnabled() ? "enabled." : "disabled."));
	}

	private GuiResult removeGuiSpawn(String dungeonName, String spawnId) {
		Optional<DungeonDefinition> dungeon = getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			return GuiResult.error("Dungeon '" + dungeonName + "' does not exist.");
		}
		if (dungeon.get().getSpawn(spawnId).isEmpty()) {
			return GuiResult.error("Spawn '" + spawnId + "' does not exist.");
		}
		dungeon.get().removeSpawn(spawnId);
		save();
		return GuiResult.ok("Spawn '" + spawnId + "' removed.");
	}

	private ServerWorld getWorld(DungeonDefinition dungeon) {
		Identifier identifier = Identifier.tryParse(dungeon.getDimension());
		if (server == null || identifier == null) {
			return null;
		}
		return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, identifier));
	}

	/** Mine actions from the GUI (separate packet: a mine needs two corners). */
	public void handleMineAction(net.minecraft.server.network.ServerPlayerEntity player, String action, String dungeonName,
			String mineId, String previousMineId, String filler, String extraBlocks, BlockPos first, BlockPos second, int interval) {
		if (!player.getCommandSource().hasPermissionLevel(2)) {
			DungeonNetworking.sendState(player, false, "You need operator permission to manage dungeons.");
			return;
		}
		GuiResult response;
		try {
			Optional<DungeonDefinition> dungeon = getDungeon(dungeonName);
			ServerWorld world = dungeon.map(this::getWorld).orElse(null);
			if (dungeon.isEmpty()) {
				response = GuiResult.error("Dungeon '" + dungeonName + "' does not exist.");
			} else if (world == null) {
				response = GuiResult.error("The dungeon's dimension is not loaded.");
			} else {
				response = switch (action) {
					case "add_mine", "update_mine" -> updateGuiMine(world, dungeon.get(), action, mineId, previousMineId,
						filler, extraBlocks, first, second, interval);
					case "capture_mine" -> withMine(dungeon.get(), mineId, mine -> {
						String error = mineManager.capture(world, mine);
						return error != null ? GuiResult.error(error)
							: GuiResult.ok("Mine '" + mine.getId() + "' captured: " + mine.getOreCount() + " ores.");
					});
					case "toggle_mine" -> withMine(dungeon.get(), mineId, mine -> {
						mine.setEnabled(!mine.isEnabled());
						return GuiResult.ok("Mine '" + mine.getId() + "' is now " + (mine.isEnabled() ? "enabled." : "paused."));
					});
					case "restore_mine" -> withMine(dungeon.get(), mineId, mine -> {
						int restored = mineManager.restoreAll(world, mine);
						int left = mine.getDepletedCount();
						return GuiResult.ok("Mine '" + mine.getId() + "': " + restored + " ores regenerated"
							+ (left > 0 ? ", " + left + " still waiting (unloaded or occupied)." : "."));
					});
					case "remove_mine" -> withMine(dungeon.get(), mineId, mine -> {
						mineManager.restoreAll(world, mine);
						dungeon.get().removeMine(mine.getId());
						return GuiResult.ok("Mine '" + mine.getId() + "' removed.");
					});
					default -> GuiResult.error("Unknown GUI action.");
				};
				if (response.success()) {
					save();
				}
			}
		} catch (RuntimeException exception) {
			LOGGER.warn("Rejected invalid mine GUI request '{}'.", action, exception);
			response = GuiResult.error("The request could not be processed. Check the entered values.");
		}
		DungeonNetworking.sendState(player, response.success(), response.message());
	}

	private static GuiResult withMine(DungeonDefinition dungeon, String mineId,
			java.util.function.Function<MineDefinition, GuiResult> action) {
		Optional<MineDefinition> mine = dungeon.getMine(mineId);
		return mine.isEmpty() ? GuiResult.error("Mine '" + mineId + "' does not exist.") : action.apply(mine.get());
	}

	private GuiResult updateGuiMine(ServerWorld world, DungeonDefinition dungeon, String action, String mineId,
			String previousMineId, String filler, String extraBlocksText, BlockPos first, BlockPos second, int interval) {
		if (!SAFE_NAME.matcher(mineId).matches()) {
			return GuiResult.error("Mine ID must use 1-32 letters, numbers, underscores, or hyphens.");
		}
		if (!dungeon.contains(first) || !dungeon.contains(second)) {
			return GuiResult.error("Both mine corners must be inside the dungeon bounds.");
		}
		int side = MineManager.MAX_CAPTURE_SIDE;
		if (Math.abs(first.getX() - second.getX()) >= side || Math.abs(first.getY() - second.getY()) >= side
				|| Math.abs(first.getZ() - second.getZ()) >= side) {
			return GuiResult.error("A mine can be at most " + side + "x" + side + "x" + side + " blocks.");
		}
		if (interval < 20 || interval > 1_728_000) {
			return GuiResult.error("Mine interval must be between 1 second and 24 hours.");
		}
		String fillerError = mineManager.validateFiller(filler);
		if (fillerError != null) {
			return GuiResult.error(fillerError);
		}
		List<String> extraBlocks = new ArrayList<>();
		String extraError = MineManager.parseExtraBlocks(extraBlocksText, extraBlocks);
		if (extraError != null) {
			return GuiResult.error(extraError);
		}

		boolean adding = action.equals("add_mine");
		Optional<MineDefinition> existing = adding ? Optional.empty() : dungeon.getMine(previousMineId);
		Optional<MineDefinition> conflicting = dungeon.getMine(mineId);
		if (adding && conflicting.isPresent()) {
			return GuiResult.error("That mine ID already exists.");
		}
		if (!adding && existing.isEmpty()) {
			return GuiResult.error("The selected mine no longer exists.");
		}
		if (!adding && conflicting.isPresent() && conflicting.get() != existing.get()) {
			return GuiResult.error("Another mine already uses that ID.");
		}
		if (adding && dungeon.getMines().size() >= MineManager.MAX_MINES_PER_DUNGEON) {
			return GuiResult.error("A dungeon can have at most " + MineManager.MAX_MINES_PER_DUNGEON + " mines.");
		}

		MineDefinition mine = existing.orElseGet(MineDefinition::new);
		BlockPos oldMin = mine.getMin();
		BlockPos oldMax = mine.getMax();
		List<String> oldExtra = new ArrayList<>(mine.getExtraBlocks());
		mine.setBounds(first, second);
		mine.setExtraBlocks(extraBlocks);
		boolean recapture = adding || !oldMin.equals(mine.getMin()) || !oldMax.equals(mine.getMax())
			|| !oldExtra.equals(extraBlocks);
		if (recapture) {
			String captureError = mineManager.capture(world, mine);
			if (captureError != null) {
				mine.setBounds(oldMin, oldMax);
				mine.setExtraBlocks(oldExtra);
				return GuiResult.error(captureError);
			}
		}
		mine.setId(mineId);
		mine.setIntervalTicks(interval);
		mine.setFiller(filler == null ? "" : filler.trim());
		if (adding) {
			dungeon.addMine(mine);
		}
		return GuiResult.ok((adding ? "Mine '" + mineId + "' added: " : "Mine '" + mineId + "' updated: ")
			+ mine.getOreCount() + " ores" + (recapture ? " captured." : "."));
	}

	public List<DungeonDefinition> getDungeons() {
		return Collections.unmodifiableList(new ArrayList<>(dungeons.values()));
	}

	public Optional<DungeonDefinition> getDungeon(String name) {
		if (name == null) {
			return Optional.empty();
		}
		String normalized = name.toLowerCase(Locale.ROOT);
		return Optional.ofNullable(dungeons.get(normalized));
	}

	public void addDungeon(DungeonDefinition dungeon) {
		if (dungeon == null || dungeon.getName() == null || dungeon.getName().isBlank()) {
			return;
		}
		dungeons.put(dungeon.getNormalizedName(), dungeon);
		save();
	}

	public boolean removeDungeon(String name) {
		if (name == null) {
			return false;
		}
		DungeonDefinition dungeon = dungeons.get(name.toLowerCase(Locale.ROOT));
		ServerWorld world = dungeon == null ? null : getWorld(dungeon);
		if (world != null) {
			mineManager.restoreDungeon(world, dungeon);
		}
		boolean removed = dungeons.remove(name.toLowerCase(Locale.ROOT)) != null;
		if (removed) {
			save();
		}
		return removed;
	}

	public void save() {
		if (server == null || savePath == null) {
			return;
		}
		try {
			DungeonStorage.save(savePath, new ArrayList<>(dungeons.values()));
			storageDirty = false;
		} catch (Exception e) {
			LOGGER.warn("Failed to save dungeons.", e);
		}
	}

	public void load() {
		if (server == null || savePath == null) {
			return;
		}
		dungeons.clear();
		for (DungeonDefinition dungeon : DungeonStorage.load(savePath)) {
			if (dungeon != null && dungeon.getName() != null && !dungeon.getName().isBlank()) {
				for (SpawnDefinition spawn : dungeon.getSpawns()) {
					spawn.clearLegacyTracking();
					if (spawn.hasLivingEntities()) {
						// Saves from before waveActive existed: a wave still alive must start the timer when it dies.
						spawn.setWaveActive(true);
					}
				}
				dungeons.put(dungeon.getNormalizedName(), dungeon);
			}
		}
	}

	private void onServerTick(MinecraftServer server) {
		if (server == null) {
			return;
		}
		for (LoadedChunk loadedChunk : pendingChunkReconciliations) {
			reconcileLoadedChunk(loadedChunk.world(), loadedChunk.chunkX(), loadedChunk.chunkZ());
		}
		pendingChunkReconciliations.clear();

		long tick = server.getTicks();
		long now = System.currentTimeMillis();
		if (storageDirty && tick % 20L == 0L) {
			save();
		}
		for (DungeonDefinition dungeon : dungeons.values()) {
			String dimension = dungeon.getDimension();
			Identifier identifier = Identifier.tryParse(dimension);
			if (identifier == null) {
				continue;
			}
			RegistryKey<World> worldKey = RegistryKey.of(RegistryKeys.WORLD, identifier);
			ServerWorld world = server.getWorld(worldKey);
			if (world == null) {
				continue;
			}
			if (tick % 20L == 0L && mineManager.tick(world, dungeon, now)) {
				storageDirty = true;
			}
			for (SpawnDefinition spawn : dungeon.getSpawns()) {
				reconcileTrackedEntities(world, spawn);
				if (spawn.hasLivingEntities()) {
					continue;
				}
				if (spawn.isWaveActive()) {
					// The last mob of the wave is gone: the respawn timer starts now (real time).
					spawn.setWaveActive(false);
					spawn.setNextRunAt(now + spawn.getIntervalMillis());
					storageDirty = true;
					continue;
				}
				if (!spawn.isEnabled() || spawn.getNextRunAt() > now) {
					continue;
				}
				Identifier entityId = Identifier.tryParse(spawn.getEntityId());
				if (entityId == null || !Registries.ENTITY_TYPE.containsId(entityId)) {
					continue;
				}
				EntityType<?> entityType = Registries.ENTITY_TYPE.get(entityId);
				if (entityType == null || !entityType.isSummonable()) {
					continue;
				}
				BlockPos pos = new BlockPos((int) Math.floor(spawn.getX()), (int) Math.floor(spawn.getY()), (int) Math.floor(spawn.getZ()));
				if (!dungeon.contains(pos)) {
					continue;
				}
				if (!world.shouldTickEntity(pos)) {
					// Area not loaded (nobody nearby): never spawn into unloaded chunks. The wave is
					// "ready" and appears as soon as a player loads the area again.
					continue;
				}
				for (int i = 0; i < spawn.getBatchSize(); i++) {
					Entity entity = entityType.create(world);
					if (!(entity instanceof LivingEntity livingEntity)) {
						continue;
					}
					entity.refreshPositionAndAngles(spawn.getX(), spawn.getY(), spawn.getZ(), 0.0F, 0.0F);
					entity.addCommandTag(spawn.getTrackingTag());
					if (ModMobs.isModEntity(entityId) && entity instanceof DungeonMobEntity dungeonMob) {
						dungeonMob.applySpawnStats(spawn.getStats());
					}
					if (world.spawnEntity(entity)) {
						spawn.trackLivingEntity(livingEntity.getUuid(), livingEntity.getBlockPos().getX() >> 4,
							livingEntity.getBlockPos().getZ() >> 4);
						storageDirty = true;
					}
				}
				// The timer starts when this wave is cleared (see above), not now.
				spawn.setWaveActive(true);
				storageDirty = true;
			}
		}
	}

	private void reconcileLoadedChunk(ServerWorld world, int chunkX, int chunkZ) {
		boolean changed = refreshTrackedEntityLocations(world);
		Identifier dimension = world.getRegistryKey().getValue();
		for (DungeonDefinition dungeon : dungeons.values()) {
			if (!dimension.toString().equals(dungeon.getDimension())) {
				continue;
			}
			for (SpawnDefinition spawn : dungeon.getSpawns()) {
				for (Map.Entry<UUID, Long> entry : spawn.getTrackedEntities().entrySet()) {
					if (SpawnDefinition.unpackChunkX(entry.getValue()) == chunkX
							&& SpawnDefinition.unpackChunkZ(entry.getValue()) == chunkZ
							&& world.getEntity(entry.getKey()) == null) {
						changed |= spawn.forgetTrackedEntity(entry.getKey());
					}
				}
			}
		}
		if (changed) {
			storageDirty = true;
			save();
		}
	}

	private boolean refreshTrackedEntityLocations(MinecraftServer server) {
		boolean changed = false;
		for (ServerWorld world : server.getWorlds()) {
			changed |= refreshTrackedEntityLocations(world);
		}
		return changed;
	}

	private record LoadedChunk(ServerWorld world, int chunkX, int chunkZ) {
	}

	/** Result of a GUI action: whether it succeeded and the message shown in the status bar. */
	private record GuiResult(boolean success, String message) {
		static GuiResult ok(String message) {
			return new GuiResult(true, message);
		}

		static GuiResult error(String message) {
			return new GuiResult(false, message);
		}
	}

	private boolean refreshTrackedEntityLocations(ServerWorld world) {
		boolean changed = false;
		for (Entity entity : world.iterateEntities()) {
			changed |= trackLoadedEntity(entity);
		}
		return changed;
	}

	private boolean untrackLivingEntity(LivingEntity entity) {
		boolean changed = false;
		for (DungeonDefinition dungeon : dungeons.values()) {
			for (SpawnDefinition spawn : dungeon.getSpawns()) {
				changed |= spawn.untrackLivingEntity(entity.getUuid());
				if (entity.getCommandTags().contains(spawn.getTrackingTag())) {
					entity.getCommandTags().remove(spawn.getTrackingTag());
					changed = true;
				}
			}
		}
		return changed;
	}

	private boolean trackLoadedEntity(Entity entity) {
		if (!(entity instanceof LivingEntity livingEntity)) {
			return false;
		}
		boolean changed = false;
		for (DungeonDefinition dungeon : dungeons.values()) {
			for (SpawnDefinition spawn : dungeon.getSpawns()) {
				if (livingEntity.getCommandTags().contains(spawn.getTrackingTag())) {
					changed |= spawn.trackLivingEntity(livingEntity.getUuid(),
						livingEntity.getBlockPos().getX() >> 4, livingEntity.getBlockPos().getZ() >> 4);
				}
			}
		}
		return changed;
	}

	private boolean transferLivingEntity(LivingEntity previous, LivingEntity converted) {
		for (DungeonDefinition dungeon : dungeons.values()) {
			for (SpawnDefinition spawn : dungeon.getSpawns()) {
				if (spawn.untrackLivingEntity(previous.getUuid())
						|| previous.getCommandTags().contains(spawn.getTrackingTag())) {
					previous.getCommandTags().remove(spawn.getTrackingTag());
					converted.addCommandTag(spawn.getTrackingTag());
					spawn.trackLivingEntity(converted.getUuid(),
						converted.getBlockPos().getX() >> 4, converted.getBlockPos().getZ() >> 4);
					return true;
				}
			}
		}
		return false;
	}

	private void reconcileTrackedEntities(ServerWorld world, SpawnDefinition spawn) {
		for (Map.Entry<UUID, Long> entry : spawn.getTrackedEntities().entrySet()) {
			Entity entity = world.getEntity(entry.getKey());
			if (entity instanceof LivingEntity livingEntity && livingEntity.isAlive()) {
				if (spawn.trackLivingEntity(livingEntity.getUuid(),
						livingEntity.getBlockPos().getX() >> 4, livingEntity.getBlockPos().getZ() >> 4)) {
					storageDirty = true;
				}
				continue;
			}
			if (entry.getValue() == null) {
				spawn.forgetTrackedEntity(entry.getKey());
				storageDirty = true;
				continue;
			}
			int chunkX = SpawnDefinition.unpackChunkX(entry.getValue());
			int chunkZ = SpawnDefinition.unpackChunkZ(entry.getValue());
			if (world.isChunkLoaded(chunkX, chunkZ)) {
				spawn.forgetTrackedEntity(entry.getKey());
				storageDirty = true;
			}
		}
	}
}
