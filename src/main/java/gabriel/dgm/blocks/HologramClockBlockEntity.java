package gabriel.dgm.blocks;

import java.util.Optional;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.model.CampDefinition;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Hologram clock: shows the state of the camp (or boss zone) whose area holds it. The server works out the state
 * once per second and only syncs it (vanilla block entity update) when it changes; it sends the milliseconds left
 * of the cooldown, not the real-world time, and the client counts down from the moment it received them.
 * Nothing is saved: the state is recomputed from the camp.
 */
public class HologramClockBlockEntity extends BlockEntity {
	/** What the clock shows. */
	public enum Display {
		NO_CAMP,
		ACTIVE,
		/** Cleared: counting down the cooldown. */
		WAITING,
		/** Cooldown over: waiting for nobody to be inside to reset. */
		READY,
		PAUSED;

		public static Display byOrdinal(int ordinal) {
			Display[] values = values();
			return ordinal >= 0 && ordinal < values.length ? values[ordinal] : NO_CAMP;
		}
	}

	private static final String STATUS_KEY = "ClockStatus";
	private static final String REMAINING_KEY = "ClockRemainingMs";

	// Server side: the state last synced (null = never synced, so the first tick always sends).
	private Display display;
	private long resetAt;

	// Client side: state received from the server.
	private Display clientDisplay = Display.NO_CAMP;
	private long clientRemainingMillis;
	private long clientReceivedAt;

	public HologramClockBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.HOLOGRAM_CLOCK_ENTITY, pos, state);
	}

	/** Once per second: recomputes the state and syncs it to the clients when it changed. */
	public static void serverTick(World world, BlockPos pos, BlockState state, HologramClockBlockEntity clock) {
		if ((world.getTime() + pos.asLong()) % 20L != 0L) {
			return;
		}
		Display newDisplay = Display.NO_CAMP;
		long newResetAt = 0L;
		Optional<DungeonManager.CampAt> found = DungeonManager.getInstance().findCampAt(world, pos);
		if (found.isPresent()) {
			CampDefinition camp = found.get().camp();
			newDisplay = switch (camp.computeStatus(System.currentTimeMillis())) {
				case ACTIVE -> Display.ACTIVE;
				case WAITING -> Display.WAITING;
				case READY -> Display.READY;
				case PAUSED -> Display.PAUSED;
			};
			newResetAt = newDisplay == Display.WAITING ? camp.getResetAt() : 0L;
		}
		if (newDisplay != clock.display || newResetAt != clock.resetAt) {
			clock.display = newDisplay;
			clock.resetAt = newResetAt;
			world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
		}
	}

	@Override
	public Packet<ClientPlayPacketListener> toUpdatePacket() {
		return BlockEntityUpdateS2CPacket.create(this);
	}

	/** Sent with the chunk and with every update: the state and the milliseconds left right now. */
	@Override
	public NbtCompound toInitialChunkDataNbt() {
		NbtCompound nbt = new NbtCompound();
		Display current = display == null ? Display.NO_CAMP : display;
		nbt.putInt(STATUS_KEY, current.ordinal());
		nbt.putLong(REMAINING_KEY, current == Display.WAITING
			? Math.max(0L, resetAt - System.currentTimeMillis()) : 0L);
		return nbt;
	}

	@Override
	public void readNbt(NbtCompound nbt) {
		super.readNbt(nbt);
		// Only the sync data carries these keys (the saved block entity has none).
		if (nbt.contains(STATUS_KEY)) {
			clientDisplay = Display.byOrdinal(nbt.getInt(STATUS_KEY));
			clientRemainingMillis = Math.max(0L, nbt.getLong(REMAINING_KEY));
			clientReceivedAt = System.currentTimeMillis();
		}
	}

	/** Client side: the state received from the server. */
	public Display getClientDisplay() {
		return clientDisplay;
	}

	/** Client side: milliseconds left of the cooldown, counting down since the state was received. */
	public long getClientRemainingMillis(long now) {
		return Math.max(0L, clientRemainingMillis - (now - clientReceivedAt));
	}
}
