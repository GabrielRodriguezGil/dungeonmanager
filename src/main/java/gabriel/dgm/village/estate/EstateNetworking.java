package gabriel.dgm.village.estate;

import java.util.ArrayList;
import java.util.List;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.VillageManager;
import gabriel.dgm.village.model.Estate;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Estate board packets (phase 35c), for every player: {@code estate_open} (server → client: the plots of the
 * board's village with their state, and the prices) and {@code estate_action} (client → server: board position, plot
 * id and class to buy). The server checks distance, the board, the village, the plot, the room and the coins.
 */
public final class EstateNetworking {
	public static final Identifier OPEN = new Identifier(DungeonManager.MOD_ID, "estate_open");
	public static final Identifier ACTION = new Identifier(DungeonManager.MOD_ID, "estate_action");
	public static final int MAX_PLOTS = 64;

	private EstateNetworking() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, responseSender) -> {
			BlockPos pos = buf.readBlockPos();
			String zone = buf.readString(32);
			String tier = buf.readString(8);
			server.execute(() -> handle(player, pos, zone, tier));
		});
	}

	static Village villageAt(ServerPlayerEntity player, BlockPos pos) {
		String dim = player.getWorld().getRegistryKey().getValue().toString();
		for (Village v : VillageManager.get().villages()) {
			if (v.dimension.equals(dim) && v.contains(pos)) {
				return v;
			}
		}
		return null;
	}

	public static void open(ServerPlayerEntity player, BlockPos pos, Text message, boolean ok) {
		Village v = villageAt(player, pos);
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBlockPos(pos);
		buf.writeString(v == null ? "" : v.name, 64);
		buf.writeText(message);
		buf.writeBoolean(ok);
		for (String tier : EstateManager.TIERS) {
			buf.writeVarLong(EstateManager.costPerHouse(tier));
		}
		buf.writeDouble(EstateManager.paybackDays());
		buf.writeDouble(EstateManager.buildHours());
		List<Zone> plots = new ArrayList<>();
		if (v != null) {
			v.zones().stream().filter(z -> z.type.equals(Zone.PLOT)).limit(MAX_PLOTS).forEach(plots::add);
		}
		buf.writeVarInt(plots.size());
		for (Zone z : plots) {
			Estate e = v.estates().get(z.id);
			buf.writeString(z.id, 32);
			buf.writeVarInt(z.max.x - z.min.x + 1);
			buf.writeVarInt(z.max.z - z.min.z + 1);
			buf.writeBoolean(e != null);
			if (e != null) {
				buf.writeString(e.ownerName, 64);
				buf.writeString(e.tier, 8);
				buf.writeVarInt(e.houses);
				buf.writeVarLong(e.rentPerDay);
				buf.writeVarLong(e.rentPaid);
				buf.writeVarInt(EstateManager.progress(v, z, e));
				buf.writeVarLong(e.built ? 0L : Math.max(0L, e.buildEnd - System.currentTimeMillis()));
			} else {
				for (String tier : EstateManager.TIERS) {
					buf.writeVarInt(EstateManager.capacity(v, z, tier));
				}
			}
		}
		ServerPlayNetworking.send(player, OPEN, buf);
	}

	private static void handle(ServerPlayerEntity player, BlockPos pos, String zone, String tier) {
		if (player.squaredDistanceTo(pos.toCenterPos()) > 8.0D * 8.0D || !player.getWorld().getBlockState(pos).isOf(ModEstate.BOARD)) {
			return;
		}
		Village v = villageAt(player, pos);
		if (v == null) {
			return;
		}
		EstateManager.Result r = EstateManager.buy(player, v, zone, tier);
		open(player, pos, r.message(), r.ok());
	}
}
