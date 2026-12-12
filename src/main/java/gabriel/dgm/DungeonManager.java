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

import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.ForgeRecipes;
import gabriel.dgm.blocks.ModBlocks;
import gabriel.dgm.camps.CampManager;
import gabriel.dgm.command.DungeonCommand;
import gabriel.dgm.items.ModItemGroup;
import gabriel.dgm.items.ModItems;
import gabriel.dgm.items.gear.GearDurability;
import gabriel.dgm.mobs.combat.Taunt;
import gabriel.dgm.items.gear.GearItems;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.HealthRegenHandler;
import gabriel.dgm.items.gear.stats.ModAttributes;
import gabriel.dgm.mines.MineManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.effects.ModEffects;
import gabriel.dgm.model.CampDefinition;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.DungeonSelection;
import gabriel.dgm.model.FloorScaling;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.PatrolPoint;
import gabriel.dgm.model.PatrolRoute;
import gabriel.dgm.model.SpawnDefinition;
import gabriel.dgm.model.SpawnStats;
import gabriel.dgm.network.DungeonNetworking;
import gabriel.dgm.patrols.PatrolManager;
import gabriel.dgm.storage.DungeonStorage;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resource.ResourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.brigadier.CommandDispatcher;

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
import net.minecraft.loot.LootDataType;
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
	private Path settingsPath;
	/** Global per-floor scaling, from {@code dungeon_manager_settings.json}. */
	private FloorScaling floorScaling = new FloorScaling();
	private boolean storageDirty;
	private final MineManager mineManager = new MineManager();
	private final CampManager campManager = new CampManager();
	private final PatrolManager patrolManager = new PatrolManager();
	private final CampManager.WaveSpawner waveSpawner = new CampManager.WaveSpawner() {
		@Override
		public boolean canSpawn(DungeonDefinition dungeon, SpawnDefinition spawn) {
			return resolveSpawnType(dungeon, spawn) != null;
		}

		@Override
		public void spawnWave(ServerWorld world, DungeonDefinition dungeon, SpawnDefinition spawn) {
			DungeonManager.this.spawnWave(world, dungeon, spawn);
		}
	};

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
		ServerTickEvents.END_SERVER_TICK.register(gabriel.dgm.portals.PortalManager::onServerTick);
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
		ModAttributes.register();
		ModBlocks.register();
		ModItems.registerModItems();
		GearItems.register();
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new GearRegistry.Loader());
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new ForgeRecipes.Loader());
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new AnvilCosts.Loader());
		ServerTickEvents.END_SERVER_TICK.register(HealthRegenHandler::onServerTick);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(GearDurability::onAllowDamage);
		ServerTickEvents.END_SERVER_TICK.register(GearDurability::onServerTick);
		Taunt.register();
		ServerTickEvents.END_SERVER_TICK.register(Taunt::onServerTick);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			GearRegistry.sendTo(handler.getPlayer());
			AnvilCosts.sendTo(handler.getPlayer());
		});
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) ->
			server.getPlayerManager().getPlayerList().forEach(player -> {
				GearRegistry.sendTo(player);
				AnvilCosts.sendTo(player);
			}));
		ModEffects.register();
		ModMobs.register();
		// Villages and NPCs (phase 34): their own package, registered before the creative tab lists the items.
		gabriel.dgm.village.VillageManager.init();
		ModItemGroup.register();
	}

	private void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess registryAccess, CommandManager.RegistrationEnvironment environment) {
		DungeonCommand.register(dispatcher, registryAccess);
	}

	private void onServerStarted(MinecraftServer server) {
		this.server = server;
		this.savePath = server.getSavePath(WorldSavePath.ROOT).resolve("dungeon_manager.json");
		this.settingsPath = server.getSavePath(WorldSavePath.ROOT).resolve("dungeon_manager_settings.json");
		load();
		LOGGER.info("Loaded {} dungeon definitions from {}.", dungeons.size(), savePath);
		floorScaling = DungeonStorage.loadScaling(settingsPath);
	}

	private void onServerStopping(MinecraftServer server) {
		refreshTrackedEntityLocations(server);
		campManager.clearBossBars();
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
			String dungeonName, String value1, String value2, String value3, String camp, String route, double x, double y,
			double z, int interval, int batchSize, SpawnStats stats) {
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
					response = updateGuiSpawn(action, dungeonName, value1, value2, value3, camp, route, x, y, z, interval, batchSize, stats);
					break;
				case "toggle_spawn":
					response = toggleGuiSpawn(dungeonName, value1);
					break;
				case "remove_spawn":
					response = removeGuiSpawn(dungeonName, value1);
					break;
				case "set_floor":
					response = setGuiFloor(dungeonName, value1);
					break;
				case "save_scaling":
					response = saveGuiScaling(value1, value2, value3);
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

	/** Empty text removes the floor; otherwise an integer between {@link FloorScaling#MIN_FLOOR} and MAX_FLOOR. */
	private GuiResult setGuiFloor(String dungeonName, String floorText) {
		Optional<DungeonDefinition> dungeon = getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			return GuiResult.error("Dungeon '" + dungeonName + "' does not exist.");
		}
		String text = floorText == null ? "" : floorText.trim();
		if (text.isEmpty()) {
			dungeon.get().setFloor(0);
			save();
			return GuiResult.ok("Dungeon '" + dungeonName + "' has no floor now.");
		}
		int floor;
		try {
			floor = Integer.parseInt(text);
		} catch (NumberFormatException exception) {
			floor = -1;
		}
		if (!FloorScaling.isValidFloor(floor)) {
			return GuiResult.error("Floor must be a whole number between " + FloorScaling.MIN_FLOOR + " and "
				+ FloorScaling.MAX_FLOOR + " (empty = no floor).");
		}
		dungeon.get().setFloor(floor);
		save();
		return GuiResult.ok("Dungeon '" + dungeonName + "' is now floor " + floor + ".");
	}

	private GuiResult saveGuiScaling(String healthText, String damageText, String regenText) {
		double health;
		double damage;
		double regen;
		try {
			health = Double.parseDouble(healthText.trim());
			damage = Double.parseDouble(damageText.trim());
			regen = Double.parseDouble(regenText.trim());
		} catch (NumberFormatException exception) {
			return GuiResult.error("Scaling percentages must be numbers.");
		}
		if (!FloorScaling.isValidPercent(health) || !FloorScaling.isValidPercent(damage)
				|| !FloorScaling.isValidPercent(regen)) {
			return GuiResult.error("Scaling percentages must be between " + SpawnStats.formatNumber(FloorScaling.MIN_PERCENT)
				+ " and " + SpawnStats.formatNumber(FloorScaling.MAX_PERCENT) + ".");
		}
		FloorScaling scaling = new FloorScaling(health, damage, regen);
		try {
			DungeonStorage.saveScaling(settingsPath, scaling);
		} catch (Exception exception) {
			LOGGER.warn("Failed to save the floor scaling.", exception);
			return GuiResult.error("The floor scaling could not be saved.");
		}
		floorScaling = scaling;
		return GuiResult.ok("Floor scaling saved. Mobs that spawn from now on use it.");
	}

	/** Global per-floor scaling of dungeonmanager mobs. */
	public FloorScaling getFloorScaling() {
		return floorScaling;
	}

	private GuiResult updateGuiSpawn(String action, String dungeonName, String spawnId, String entityId, String previousSpawnId,
			String campId, String routeId, double x, double y, double z, int interval, int batchSize, SpawnStats stats) {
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
		String camp = campId == null ? "" : campId.trim();
		if (!camp.isEmpty()) {
			Optional<CampDefinition> targetCamp = dungeon.getCamp(camp);
			if (targetCamp.isEmpty()) {
				return GuiResult.error("Camp '" + camp + "' does not exist in this dungeon.");
			}
			if (!targetCamp.get().contains(spawnPos)) {
				return GuiResult.error("Spawn position must be inside the area of camp '" + targetCamp.get().getId() + "'.");
			}
			camp = targetCamp.get().getId();
		}
		String route = routeId == null ? "" : routeId.trim();
		if (!route.isEmpty()) {
			Optional<PatrolRoute> targetRoute = dungeon.getRoute(route);
			if (targetRoute.isEmpty()) {
				return GuiResult.error("Route '" + route + "' does not exist in this dungeon.");
			}
			if (!camp.isEmpty()) {
				return GuiResult.error("A camp spawn cannot patrol: leave either the camp or the route empty.");
			}
			if (!ModMobs.isModEntity(entityIdentifier)) {
				return GuiResult.error("Only " + MOD_ID + " mobs can patrol a route.");
			}
			route = targetRoute.get().getId();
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
		// Mobs of the previous entity are still the spawn's wave: the new mob only comes once they are gone.
		boolean entityChanged = existing.isPresent() && !spawn.getEntityId().equals(entityIdentifier.toString());
		int previousAlive = entityChanged ? spawn.getTrackedEntities().size() : 0;
		spawn.setId(spawnId);
		spawn.setEntityId(entityIdentifier.toString());
		spawn.setDimension(dungeon.getDimension());
		spawn.setX(x);
		spawn.setY(y);
		spawn.setZ(z);
		spawn.setIntervalTicks(interval);
		spawn.setBatchSize(batchSize);
		spawn.setStats(stats);
		spawn.setCamp(camp);
		spawn.setRoute(route);
		if (existing.isEmpty()) {
			dungeon.addSpawn(spawn);
		}
		save();
		if (previousAlive > 0) {
			return GuiResult.ok("Spawn '" + spawnId + "' updated. " + previousAlive + " mob(s) of the previous entity are"
				+ " still alive: the new one appears once they die.");
		}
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

	/** Camp actions from the GUI (separate packet: a camp needs two corners). */
	public void handleCampAction(net.minecraft.server.network.ServerPlayerEntity player, String action, String dungeonName,
			String campId, String previousCampId, BlockPos first, BlockPos second, int cooldown, String lootTable,
			CampDefinition.Type type) {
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
					case "add_camp", "update_camp" -> updateGuiCamp(dungeon.get(), action, campId, previousCampId,
						first, second, cooldown, lootTable, type);
					case "toggle_camp" -> withCamp(dungeon.get(), campId, camp -> {
						camp.setEnabled(!camp.isEnabled());
						return GuiResult.ok("Camp '" + camp.getId() + "' is now " + (camp.isEnabled() ? "enabled." : "paused."));
					});
					case "reset_camp" -> withCamp(dungeon.get(), campId, camp -> {
						int removed = campManager.reset(world, dungeon.get(), camp);
						return GuiResult.ok("Camp '" + camp.getId() + "' reset: " + removed
							+ " mobs removed. It comes out again when nobody is inside.");
					});
					case "remove_camp" -> withCamp(dungeon.get(), campId, camp -> {
						for (SpawnDefinition spawn : dungeon.get().getCampSpawns(camp.getId())) {
							spawn.setCamp("");
						}
						dungeon.get().removeCamp(camp.getId());
						return GuiResult.ok("Camp '" + camp.getId() + "' removed; its spawns are standalone now.");
					});
					default -> GuiResult.error("Unknown GUI action.");
				};
				if (response.success()) {
					save();
				}
			}
		} catch (RuntimeException exception) {
			LOGGER.warn("Rejected invalid camp GUI request '{}'.", action, exception);
			response = GuiResult.error("The request could not be processed. Check the entered values.");
		}
		DungeonNetworking.sendState(player, response.success(), response.message());
	}

	private static GuiResult withCamp(DungeonDefinition dungeon, String campId,
			java.util.function.Function<CampDefinition, GuiResult> action) {
		Optional<CampDefinition> camp = dungeon.getCamp(campId);
		return camp.isEmpty() ? GuiResult.error("Camp '" + campId + "' does not exist.") : action.apply(camp.get());
	}

	private GuiResult updateGuiCamp(DungeonDefinition dungeon, String action, String campId, String previousCampId,
			BlockPos first, BlockPos second, int cooldown, String lootTableText, CampDefinition.Type type) {
		if (!SAFE_NAME.matcher(campId).matches()) {
			return GuiResult.error("Camp ID must use 1-32 letters, numbers, underscores, or hyphens.");
		}
		if (!dungeon.contains(first) || !dungeon.contains(second)) {
			return GuiResult.error("Both camp corners must be inside the dungeon bounds.");
		}
		if (cooldown < 20 || cooldown > 1_728_000) {
			return GuiResult.error("Camp respawn time must be between 1 second and 24 hours.");
		}
		String lootTable = lootTableText == null ? "" : lootTableText.trim();
		if (!lootTable.isEmpty()) {
			Identifier lootId = Identifier.tryParse(lootTable);
			if (lootId == null || server == null
					|| !server.getLootManager().getIds(LootDataType.LOOT_TABLES).contains(lootId)) {
				return GuiResult.error("Loot table '" + lootTable + "' does not exist.");
			}
			lootTable = lootId.toString();
		}
		boolean adding = action.equals("add_camp");
		Optional<CampDefinition> existing = adding ? Optional.empty() : dungeon.getCamp(previousCampId);
		Optional<CampDefinition> conflicting = dungeon.getCamp(campId);
		if (adding && conflicting.isPresent()) {
			return GuiResult.error("That camp ID already exists.");
		}
		if (!adding && existing.isEmpty()) {
			return GuiResult.error("The selected camp no longer exists.");
		}
		if (!adding && conflicting.isPresent() && conflicting.get() != existing.get()) {
			return GuiResult.error("Another camp already uses that ID.");
		}
		if (adding && dungeon.getCamps().size() >= CampManager.MAX_CAMPS_PER_DUNGEON) {
			return GuiResult.error("A dungeon can have at most " + CampManager.MAX_CAMPS_PER_DUNGEON + " camps.");
		}

		CampDefinition camp = existing.orElseGet(CampDefinition::new);
		List<SpawnDefinition> members = adding ? List.of() : dungeon.getCampSpawns(camp.getId());
		CampDefinition bounds = new CampDefinition();
		bounds.setBounds(first, second);
		int outside = 0;
		for (SpawnDefinition spawn : members) {
			if (!bounds.contains(spawn.getX(), spawn.getY(), spawn.getZ())) {
				outside++;
			}
		}
		if (outside > 0) {
			return GuiResult.error(outside + " spawns of this camp would be outside the new area. Move them first.");
		}
		camp.setBounds(first, second);
		camp.setId(campId);
		camp.setCooldownTicks(cooldown);
		camp.setLootTable(lootTable);
		camp.setType(type);
		if (adding) {
			// Locked until its first wave is cleared.
			camp.setClearedCycle(-1);
		}
		for (SpawnDefinition spawn : members) {
			spawn.setCamp(campId);
		}
		if (adding) {
			dungeon.addCamp(camp);
		}
		String kind = camp.isBossZone() ? "Boss zone" : "Camp";
		return GuiResult.ok(adding ? kind + " '" + campId + "' added. Assign spawns to it from the spawn form."
			: kind + " '" + campId + "' updated.");
	}

	/** Patrol route actions from the GUI (separate packet: a route carries its whole point list). */
	public void handleRouteAction(net.minecraft.server.network.ServerPlayerEntity player, String action, String dungeonName,
			String routeId, String previousRouteId, PatrolRoute.Mode mode, List<PatrolPoint> points) {
		if (!player.getCommandSource().hasPermissionLevel(2)) {
			DungeonNetworking.sendState(player, false, "You need operator permission to manage dungeons.");
			return;
		}
		GuiResult response;
		try {
			Optional<DungeonDefinition> dungeon = getDungeon(dungeonName);
			if (dungeon.isEmpty()) {
				response = GuiResult.error("Dungeon '" + dungeonName + "' does not exist.");
			} else {
				response = switch (action) {
					case "add_route", "update_route" -> updateGuiRoute(dungeon.get(), action, routeId, previousRouteId,
						mode, points);
					case "remove_route" -> {
						Optional<PatrolRoute> route = dungeon.get().getRoute(routeId);
						if (route.isEmpty()) {
							yield GuiResult.error("Route '" + routeId + "' does not exist.");
						}
						List<SpawnDefinition> users = dungeon.get().getRouteSpawns(route.get().getId());
						for (SpawnDefinition spawn : users) {
							spawn.setRoute("");
						}
						dungeon.get().removeRoute(route.get().getId());
						yield GuiResult.ok("Route '" + route.get().getId() + "' removed; " + users.size()
							+ " spawns no longer patrol.");
					}
					default -> GuiResult.error("Unknown GUI action.");
				};
				if (response.success()) {
					save();
				}
			}
		} catch (RuntimeException exception) {
			LOGGER.warn("Rejected invalid route GUI request '{}'.", action, exception);
			response = GuiResult.error("The request could not be processed. Check the entered values.");
		}
		DungeonNetworking.sendState(player, response.success(), response.message());
	}

	private GuiResult updateGuiRoute(DungeonDefinition dungeon, String action, String routeId, String previousRouteId,
			PatrolRoute.Mode mode, List<PatrolPoint> points) {
		if (!SAFE_NAME.matcher(routeId).matches()) {
			return GuiResult.error("Route ID must use 1-32 letters, numbers, underscores, or hyphens.");
		}
		if (points == null || points.size() < PatrolRoute.MIN_POINTS || points.size() > PatrolRoute.MAX_POINTS) {
			return GuiResult.error("A route needs between " + PatrolRoute.MIN_POINTS + " and " + PatrolRoute.MAX_POINTS
				+ " points.");
		}
		for (int i = 0; i < points.size(); i++) {
			PatrolPoint point = points.get(i);
			if (!Double.isFinite(point.getX()) || !Double.isFinite(point.getY()) || !Double.isFinite(point.getZ())
					|| !dungeon.contains(BlockPos.ofFloored(point.getX(), point.getY(), point.getZ()))) {
				return GuiResult.error("Point " + (i + 1) + " must be inside the dungeon bounds.");
			}
			if (i > 0) {
				PatrolPoint previous = points.get(i - 1);
				double dx = point.getX() - previous.getX();
				double dy = point.getY() - previous.getY();
				double dz = point.getZ() - previous.getZ();
				if (Math.sqrt(dx * dx + dy * dy + dz * dz) > PatrolRoute.MAX_SEGMENT_LENGTH) {
					return GuiResult.error("Points " + i + " and " + (i + 1) + " are more than "
						+ (int) PatrolRoute.MAX_SEGMENT_LENGTH + " blocks apart: add points in between.");
				}
			}
		}
		boolean adding = action.equals("add_route");
		Optional<PatrolRoute> existing = adding ? Optional.empty() : dungeon.getRoute(previousRouteId);
		Optional<PatrolRoute> conflicting = dungeon.getRoute(routeId);
		if (adding && conflicting.isPresent()) {
			return GuiResult.error("That route ID already exists.");
		}
		if (!adding && existing.isEmpty()) {
			return GuiResult.error("The selected route no longer exists.");
		}
		if (!adding && conflicting.isPresent() && conflicting.get() != existing.get()) {
			return GuiResult.error("Another route already uses that ID.");
		}
		if (adding && dungeon.getRoutes().size() >= PatrolRoute.MAX_ROUTES_PER_DUNGEON) {
			return GuiResult.error("A dungeon can have at most " + PatrolRoute.MAX_ROUTES_PER_DUNGEON + " routes.");
		}
		PatrolRoute route = existing.orElseGet(PatrolRoute::new);
		List<SpawnDefinition> users = adding ? List.of() : dungeon.getRouteSpawns(route.getId());
		route.setId(routeId);
		route.setMode(mode);
		route.setPoints(points);
		for (SpawnDefinition spawn : users) {
			spawn.setRoute(routeId);
		}
		if (adding) {
			dungeon.addRoute(route);
		}
		return GuiResult.ok(adding ? "Route '" + routeId + "' added. Assign it to a spawn from the spawn form."
			: "Route '" + routeId + "' updated.");
	}

	/** A dungeon and one of its camps. */
	public record CampAt(DungeonDefinition dungeon, CampDefinition camp) {
	}

	/** The camp whose area holds that position in that world, if any (used by the camp chests). */
	public Optional<CampAt> findCampAt(World world, BlockPos pos) {
		String dimension = world.getRegistryKey().getValue().toString();
		for (DungeonDefinition dungeon : dungeons.values()) {
			if (!dimension.equals(dungeon.getDimension()) || !dungeon.contains(pos)) {
				continue;
			}
			for (CampDefinition camp : dungeon.getCamps()) {
				if (camp.contains(pos)) {
					return Optional.of(new CampAt(dungeon, camp));
				}
			}
		}
		return Optional.empty();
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
				if (spawn.hasCamp() && dungeon.getCamp(spawn.getCamp()).isPresent()) {
					// Camp spawns never respawn on their own: the camp brings them back together.
					continue;
				}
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
				if (!spawn.isEnabled() || spawn.getNextRunAt() > now || resolveSpawnType(dungeon, spawn) == null) {
					continue;
				}
				if (!world.shouldTickEntity(BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ()))) {
					// Area not loaded (nobody nearby): never spawn into unloaded chunks. The wave is
					// "ready" and appears as soon as a player loads the area again.
					continue;
				}
				// The timer starts when this wave is cleared (see above), not now.
				spawnWave(world, dungeon, spawn);
			}
			if (campManager.tick(world, dungeon, now, tick, waveSpawner)) {
				storageDirty = true;
			}
			patrolManager.tick(world, dungeon, tick);
		}
		campManager.finishTick(tick);
	}

	/** Entity type of the spawn, or null when it cannot spawn (unknown entity or position outside the dungeon). */
	private static EntityType<?> resolveSpawnType(DungeonDefinition dungeon, SpawnDefinition spawn) {
		Identifier entityId = Identifier.tryParse(spawn.getEntityId());
		if (entityId == null || !Registries.ENTITY_TYPE.containsId(entityId)) {
			return null;
		}
		EntityType<?> entityType = Registries.ENTITY_TYPE.get(entityId);
		if (entityType == null || !entityType.isSummonable()) {
			return null;
		}
		return dungeon.contains(BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ())) ? entityType : null;
	}

	/** Creates one wave of the spawn and marks it active (the caller checks that the area is loaded). */
	private void spawnWave(ServerWorld world, DungeonDefinition dungeon, SpawnDefinition spawn) {
		Identifier entityId = Identifier.tryParse(spawn.getEntityId());
		if (entityId == null || !Registries.ENTITY_TYPE.containsId(entityId)) {
			return;
		}
		EntityType<?> entityType = Registries.ENTITY_TYPE.get(entityId);
		for (int i = 0; i < spawn.getBatchSize(); i++) {
			Entity entity = entityType.create(world);
			if (!(entity instanceof LivingEntity livingEntity)) {
				continue;
			}
			entity.refreshPositionAndAngles(spawn.getX(), spawn.getY(), spawn.getZ(), 0.0F, 0.0F);
			entity.addCommandTag(spawn.getTrackingTag());
			if (ModMobs.isModEntity(entityId) && entity instanceof DungeonMobEntity dungeonMob) {
				dungeonMob.applySpawnStats(spawn.getStats());
				// The spawn's stats are the base that the floor multiplies.
				dungeonMob.applyFloorScaling(dungeon.getFloor(), floorScaling);
			}
			if (world.spawnEntity(entity)) {
				spawn.trackLivingEntity(livingEntity.getUuid(), livingEntity.getBlockPos().getX() >> 4,
					livingEntity.getBlockPos().getZ() >> 4);
			}
		}
		spawn.setWaveActive(true);
		storageDirty = true;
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
