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
 * Single command: {@code /dungeon} opens the management GUI on the player's client.
 * All dungeon and spawn management happens through the GUI.
 */
public final class DungeonCommand {
	private DungeonCommand() {
	}

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess registryAccess) {
		dispatcher.register(CommandManager.literal("dungeon")
			.requires(source -> source.hasPermissionLevel(2))
			.executes(DungeonCommand::openGui));
	}

	private static int openGui(CommandContext<ServerCommandSource> context) {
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
		DungeonNetworking.sendOpenGui(player);
		return 1;
	}
}
