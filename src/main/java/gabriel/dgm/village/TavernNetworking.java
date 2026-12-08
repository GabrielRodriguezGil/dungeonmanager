package gabriel.dgm.village;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Tavern packets (phase 34b2), open to every player (not only ops):
 * {@code tavern_menu} (server → client: the worker's entity id, the tavern name and the price of each dish) and
 * {@code tavern_order} (client → server: entity id and dish index; the server checks distance, duty, zone and coins).
 */
public final class TavernNetworking {
	public static final Identifier MENU = new Identifier(DungeonManager.MOD_ID, "tavern_menu");
	public static final Identifier ORDER = new Identifier(DungeonManager.MOD_ID, "tavern_order");

	private TavernNetworking() {
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(ORDER, (server, player, handler, buf, responseSender) -> {
			int entity = buf.readVarInt();
			int dish = buf.readVarInt();
			server.execute(() -> VillageTavern.order(player, entity, dish));
		});
	}

	static void sendMenu(ServerPlayerEntity player, VillagerNpcEntity npc, Village village, Zone zone) {
		if (!ServerPlayNetworking.canSend(player, MENU)) {
			return;
		}
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeVarInt(npc.getId());
		buf.writeString(zone.id, 64);
		buf.writeVarInt(TavernMenu.MENU.size());
		for (TavernMenu.Dish dish : TavernMenu.MENU) {
			buf.writeVarLong(TavernMenu.price(dish));
		}
		ServerPlayNetworking.send(player, MENU, buf);
	}
}
