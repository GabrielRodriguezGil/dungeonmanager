package gabriel.dgm.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import gabriel.dgm.network.DungeonNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * Single command: {@code /dungeon} opens a small menu with two buttons (dungeon / village and NPCs);
 * {@code /dungeon dungeon} opens the dungeon GUI and {@code /dungeon npcs} the village and NPC GUI (phase 34).
 * All management happens through the GUIs.
 */
public final class DungeonCommand {
	private DungeonCommand() {
	}

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess registryAccess) {
		dispatcher.register(CommandManager.literal("dungeon")
			.requires(source -> source.hasPermissionLevel(2))
			.executes(context -> openGui(context, DungeonNetworking.SCREEN_MENU))
			.then(CommandManager.literal("dungeon").executes(context -> openGui(context, DungeonNetworking.SCREEN_DUNGEON)))
			.then(CommandManager.literal("npcs").executes(context -> openGui(context, DungeonNetworking.SCREEN_NPCS))));
	}

	private static int openGui(CommandContext<ServerCommandSource> context, int screen) {
		ServerCommandSource source = context.getSource();
		ServerPlayerEntity player = source.getPlayer();
		if (player == null) {
			source.sendError(Text.literal("This command must be executed by a player."));
			return 0;
		}
		if (!ServerPlayNetworking.canSend(player, DungeonNetworking.OPEN_GUI)) {
			source.sendError(Text.literal("Dungeon Manager must be installed on your client to open the GUI."));
			return 0;
		}
		DungeonNetworking.sendOpenGui(player, screen);
		return 1;
	}
}
