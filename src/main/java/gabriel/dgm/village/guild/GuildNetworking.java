package gabriel.dgm.village.guild;

import java.util.List;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Guild counter packets (phase 35a), for every player: {@code guild_open} (server → client: one row per item the
 * player carries or the guild holds, with the next unit's prices) and {@code guild_action} (client → server: counter
 * position, "sell"/"buy", item id and amount). The server checks the distance, the counter, the item and the coins.
 */
public final class GuildNetworking {
	public static final Identifier OPEN = new Identifier(DungeonManager.MOD_ID, "guild_open");
	public static final Identifier ACTION = new Identifier(DungeonManager.MOD_ID, "guild_action");
	public static final int MAX_ROWS = 200;

	private GuildNetworking() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, responseSender) -> {
			BlockPos pos = buf.readBlockPos();
			String action = buf.readString(8);
			String id = buf.readString(128);
			int count = buf.readVarInt();
			server.execute(() -> handle(player, pos, action, id, count));
		});
	}

	public static void open(ServerPlayerEntity player, BlockPos pos, Text message, boolean ok) {
		List<String> ids = Guild.visibleFor(player);
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBlockPos(pos);
		buf.writeText(message);
		buf.writeBoolean(ok);
		int n = Math.min(ids.size(), MAX_ROWS);
		buf.writeVarInt(n);
		for (int i = 0; i < n; i++) {
			String id = ids.get(i);
			Item item = Guild.item(id);
			int stock = Guild.stock(id);
			buf.writeString(id, 128);
			buf.writeItemStack(new ItemStack(item));
			buf.writeVarInt(Guild.held(player.getInventory(), item));
			buf.writeVarInt(stock);
			buf.writeVarLong(Guild.payPrice(id, stock));
			buf.writeVarLong(stock > 0 ? Guild.askPrice(id, stock) : 0L);
		}
		ServerPlayNetworking.send(player, OPEN, buf);
	}

	private static void handle(ServerPlayerEntity player, BlockPos pos, String action, String id, int count) {
		if (player.squaredDistanceTo(pos.toCenterPos()) > 8.0D * 8.0D
				|| !player.getWorld().getBlockState(pos).isOf(ModGuild.COUNTER)) {
			return;
		}
		if (action.equals("close")) {
			return;
		}
		int amount = count < 0 ? -1 : Math.max(1, Math.min(count, 64 * 36));
		Guild.Result r = switch (action) {
			case "sell" -> Guild.sell(player, id, amount);
			case "buy" -> Guild.buy(player, id, Math.max(1, amount));
			default -> null;
		};
		if (r != null) {
			open(player, pos, r.message(), r.ok());
		}
	}
}
