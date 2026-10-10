package gabriel.dgm.command;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.DungeonSelection;
import gabriel.dgm.model.SpawnDefinition;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class DungeonCommand {
	private DungeonCommand() {
	}

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess registryAccess) {
		var dungeonCommand = CommandManager.literal("dungeon").requires(source -> source.hasPermissionLevel(2));

		var pos1Command = CommandManager.literal("pos1")
			.executes(context -> setPosition(context, true, null));
		pos1Command = pos1Command.then(CommandManager.argument("x", IntegerArgumentType.integer())
			.then(CommandManager.argument("y", IntegerArgumentType.integer())
				.then(CommandManager.argument("z", IntegerArgumentType.integer())
					.executes(context -> setPosition(context, true, new BlockPos(
						IntegerArgumentType.getInteger(context, "x"),
						IntegerArgumentType.getInteger(context, "y"),
						IntegerArgumentType.getInteger(context, "z")))))));
		dungeonCommand.then(pos1Command);

		var pos2Command = CommandManager.literal("pos2")
			.executes(context -> setPosition(context, false, null));
		pos2Command = pos2Command.then(CommandManager.argument("x", IntegerArgumentType.integer())
			.then(CommandManager.argument("y", IntegerArgumentType.integer())
				.then(CommandManager.argument("z", IntegerArgumentType.integer())
					.executes(context -> setPosition(context, false, new BlockPos(
						IntegerArgumentType.getInteger(context, "x"),
						IntegerArgumentType.getInteger(context, "y"),
						IntegerArgumentType.getInteger(context, "z")))))));
		dungeonCommand.then(pos2Command);

		dungeonCommand.then(CommandManager.literal("create")
			.then(CommandManager.argument("name", StringArgumentType.word())
				.executes(context -> createDungeon(context, StringArgumentType.getString(context, "name")))));
		dungeonCommand.then(CommandManager.literal("list")
			.executes(DungeonCommand::listDungeons));
		dungeonCommand.then(CommandManager.literal("info")
			.then(CommandManager.argument("name", StringArgumentType.word())
				.executes(context -> showDungeon(context, StringArgumentType.getString(context, "name")))));
		dungeonCommand.then(CommandManager.literal("delete")
			.then(CommandManager.argument("name", StringArgumentType.word())
				.executes(context -> deleteDungeon(context, StringArgumentType.getString(context, "name")))));

		var spawnCommand = CommandManager.literal("spawn");
		var addSpawnCommand = CommandManager.literal("add")
			.then(CommandManager.argument("dungeon", StringArgumentType.word())
				.then(CommandManager.argument("spawnId", StringArgumentType.word())
					.then(CommandManager.argument("entityId", StringArgumentType.word())
						.executes(context -> addSpawn(
							context,
							StringArgumentType.getString(context, "dungeon"),
							StringArgumentType.getString(context, "spawnId"),
							StringArgumentType.getString(context, "entityId"))))));
		spawnCommand.then(addSpawnCommand);
		spawnCommand.then(CommandManager.literal("list")
			.then(CommandManager.argument("dungeon", StringArgumentType.word())
				.executes(context -> listSpawns(context, StringArgumentType.getString(context, "dungeon")))));
		var toggleSpawnCommand = CommandManager.literal("toggle");
		toggleSpawnCommand.then(CommandManager.argument("dungeon", StringArgumentType.word())
			.then(CommandManager.argument("spawnId", StringArgumentType.word())
				.executes(context -> toggleSpawn(context, StringArgumentType.getString(context, "dungeon"), StringArgumentType.getString(context, "spawnId")))));
		spawnCommand.then(toggleSpawnCommand);
		var removeSpawnCommand = CommandManager.literal("remove");
		removeSpawnCommand.then(CommandManager.argument("dungeon", StringArgumentType.word())
			.then(CommandManager.argument("spawnId", StringArgumentType.word())
				.executes(context -> removeSpawn(context, StringArgumentType.getString(context, "dungeon"), StringArgumentType.getString(context, "spawnId")))));
		spawnCommand.then(removeSpawnCommand);
		dungeonCommand.then(spawnCommand);

		dispatcher.register(dungeonCommand);
	}

	private static int setPosition(CommandContext<ServerCommandSource> context, boolean isFirst, BlockPos overridePos) {
		ServerCommandSource source = context.getSource();
		if (source.getPlayer() == null) {
			source.sendFeedback(() -> Text.literal("This command must be executed by a player."), false);
			return 0;
		}
		BlockPos pos = overridePos != null ? overridePos : source.getPlayer().getBlockPos();
		UUID playerId = source.getPlayer().getUuid();
		DungeonManager manager = DungeonManager.getInstance();
		DungeonSelection existing = manager.getSelection(playerId);
		BlockPos first = existing != null ? existing.getFirst() : null;
		BlockPos second = existing != null ? existing.getSecond() : null;
		RegistryKey<World> dimension = source.getWorld().getRegistryKey();
		if (isFirst) {
			first = pos;
		} else {
			second = pos;
		}
		manager.setSelection(playerId, new DungeonSelection(first, second, dimension));
		source.sendFeedback(() -> Text.literal("Selection " + (isFirst ? "pos1" : "pos2") + " set to " + pos + " in " + dimension.getValue()), false);
		return 1;
	}

	private static int createDungeon(CommandContext<ServerCommandSource> context, String name) {
		DungeonManager manager = DungeonManager.getInstance();
		ServerCommandSource source = context.getSource();
		if (source.getPlayer() == null) {
			source.sendFeedback(() -> Text.literal("Only players can create dungeons."), false);
			return 0;
		}
		DungeonSelection selection = manager.getSelection(source.getPlayer().getUuid());
		if (selection == null || !selection.isComplete()) {
			source.sendFeedback(() -> Text.literal("You need both selection points before creating a dungeon."), false);
			return 0;
		}
		if (manager.getDungeon(name).isPresent()) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + name + "' already exists."), false);
			return 0;
		}
		DungeonDefinition dungeon = new DungeonDefinition();
		dungeon.setName(name);
		dungeon.setDimension(selection.getDimension().getValue().toString());
		BlockPos first = selection.getFirst();
		BlockPos second = selection.getSecond();
		dungeon.setMinX(Math.min(first.getX(), second.getX()));
		dungeon.setMinY(Math.min(first.getY(), second.getY()));
		dungeon.setMinZ(Math.min(first.getZ(), second.getZ()));
		dungeon.setMaxX(Math.max(first.getX(), second.getX()));
		dungeon.setMaxY(Math.max(first.getY(), second.getY()));
		dungeon.setMaxZ(Math.max(first.getZ(), second.getZ()));
		manager.addDungeon(dungeon);
		source.sendFeedback(() -> Text.literal("Dungeon '" + name + "' created successfully."), false);
		return 1;
	}

	private static int listDungeons(CommandContext<ServerCommandSource> context) {
		ServerCommandSource source = context.getSource();
		List<DungeonDefinition> dungeons = DungeonManager.getInstance().getDungeons();
		if (dungeons.isEmpty()) {
			source.sendFeedback(() -> Text.literal("No dungeons registered."), false);
			return 0;
		}
		for (DungeonDefinition dungeon : dungeons) {
			source.sendFeedback(() -> Text.literal("- " + dungeon.getName() + " [" + dungeon.getDimension() + "]"), false);
		}
		return dungeons.size();
	}

	private static int showDungeon(CommandContext<ServerCommandSource> context, String name) {
		ServerCommandSource source = context.getSource();
		Optional<DungeonDefinition> dungeon = DungeonManager.getInstance().getDungeon(name);
		if (dungeon.isEmpty()) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + name + "' does not exist."), false);
			return 0;
		}
		DungeonDefinition value = dungeon.get();
		source.sendFeedback(() -> Text.literal(value.describe()), false);
		return 1;
	}

	private static int deleteDungeon(CommandContext<ServerCommandSource> context, String name) {
		ServerCommandSource source = context.getSource();
		if (DungeonManager.getInstance().removeDungeon(name)) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + name + "' deleted."), false);
			return 1;
		}
		source.sendFeedback(() -> Text.literal("Dungeon '" + name + "' was not found."), false);
		return 0;
	}

	private static int addSpawn(CommandContext<ServerCommandSource> context, String dungeonName, String spawnId, String entityId) {
		ServerCommandSource source = context.getSource();
		Optional<DungeonDefinition> dungeon = DungeonManager.getInstance().getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + dungeonName + "' does not exist."), false);
			return 0;
		}
		if (dungeon.get().getSpawn(spawnId).isPresent()) {
			source.sendFeedback(() -> Text.literal("Spawn '" + spawnId + "' already exists in dungeon '" + dungeonName + "'."), false);
			return 0;
		}
		SpawnDefinition spawn = new SpawnDefinition();
		spawn.setId(spawnId);
		spawn.setEntityId(entityId);
		spawn.setDimension(dungeon.get().getDimension());
		if (source.getPlayer() != null) {
			BlockPos pos = source.getPlayer().getBlockPos();
			spawn.setX(pos.getX() + 0.5D);
			spawn.setY(pos.getY() + 0.5D);
			spawn.setZ(pos.getZ() + 0.5D);
		}
		dungeon.get().addSpawn(spawn);
		DungeonManager.getInstance().save();
		source.sendFeedback(() -> Text.literal("Spawn '" + spawnId + "' added to dungeon '" + dungeonName + "'."), false);
		return 1;
	}

	private static int listSpawns(CommandContext<ServerCommandSource> context, String dungeonName) {
		ServerCommandSource source = context.getSource();
		Optional<DungeonDefinition> dungeon = DungeonManager.getInstance().getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + dungeonName + "' does not exist."), false);
			return 0;
		}
		List<SpawnDefinition> spawns = dungeon.get().getSpawns();
		if (spawns.isEmpty()) {
			source.sendFeedback(() -> Text.literal("No spawns registered in dungeon '" + dungeonName + "'."), false);
			return 0;
		}
		for (SpawnDefinition spawn : spawns) {
			source.sendFeedback(() -> Text.literal("- " + spawn.getId() + " -> " + spawn.getEntityId() + " enabled=" + spawn.isEnabled()), false);
		}
		return spawns.size();
	}

	private static int toggleSpawn(CommandContext<ServerCommandSource> context, String dungeonName, String spawnId) {
		ServerCommandSource source = context.getSource();
		Optional<DungeonDefinition> dungeon = DungeonManager.getInstance().getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + dungeonName + "' does not exist."), false);
			return 0;
		}
		Optional<SpawnDefinition> spawn = dungeon.get().getSpawn(spawnId);
		if (spawn.isEmpty()) {
			source.sendFeedback(() -> Text.literal("Spawn '" + spawnId + "' does not exist in dungeon '" + dungeonName + "'."), false);
			return 0;
		}
		spawn.get().setEnabled(!spawn.get().isEnabled());
		DungeonManager.getInstance().save();
		source.sendFeedback(() -> Text.literal("Spawn '" + spawnId + "' is now " + (spawn.get().isEnabled() ? "enabled" : "disabled") + "."), false);
		return 1;
	}

	private static int removeSpawn(CommandContext<ServerCommandSource> context, String dungeonName, String spawnId) {
		ServerCommandSource source = context.getSource();
		Optional<DungeonDefinition> dungeon = DungeonManager.getInstance().getDungeon(dungeonName);
		if (dungeon.isEmpty()) {
			source.sendFeedback(() -> Text.literal("Dungeon '" + dungeonName + "' does not exist."), false);
			return 0;
		}
		if (dungeon.get().getSpawn(spawnId).isEmpty()) {
			source.sendFeedback(() -> Text.literal("Spawn '" + spawnId + "' does not exist in dungeon '" + dungeonName + "'."), false);
			return 0;
		}
		dungeon.get().removeSpawn(spawnId);
		DungeonManager.getInstance().save();
		source.sendFeedback(() -> Text.literal("Spawn '" + spawnId + "' removed from dungeon '" + dungeonName + "'."), false);
		return 1;
	}
}
