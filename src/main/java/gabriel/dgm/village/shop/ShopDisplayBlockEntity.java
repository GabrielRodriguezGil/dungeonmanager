package gabriel.dgm.village.shop;

import java.util.UUID;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;

/**
 * A shop display (phase 34c): its owner, up to 9 offers (an item with the amount sold each time, a price in the
 * smallest coin and how many sales are in stock) and the coins earned. It is not an {@code Inventory}: hoppers, Create
 * funnels and the like cannot take anything out.
 */
public class ShopDisplayBlockEntity extends BlockEntity {
	public static final int MAX_STOCK = 9999;

	public static final class Offer {
		public ItemStack item = ItemStack.EMPTY;
		public long price;
		public int stock;
		/** Units reserved by NPCs walking here (phase 34e); not saved. */
		public transient int reserved;

		public boolean isSet() {
			return !item.isEmpty();
		}

		public int available() {
			return Math.max(0, stock - reserved);
		}
	}

	private UUID owner;
	private String ownerName = "";
	private Offer[] offers;
	private long earnings;
	private UUID manager;
	private long managerUntil;

	public ShopDisplayBlockEntity(BlockPos pos, BlockState state) {
		super(ModShops.DISPLAY_ENTITY, pos, state);
		offers = new Offer[kind().offers];
		for (int i = 0; i < offers.length; i++) {
			offers[i] = new Offer();
		}
	}

	public ShopKind kind() {
		return getCachedState().getBlock() instanceof ShopDisplayBlock b ? b.kind() : ShopKind.SHELF;
	}

	public UUID owner() {
		return owner;
	}

	public String ownerName() {
		return ownerName;
	}

	public void setOwner(UUID owner, String name) {
		this.owner = owner;
		this.ownerName = name == null ? "" : name;
		changed();
	}

	public Offer[] offers() {
		return offers;
	}

	public Offer offer(int i) {
		return i >= 0 && i < offers.length ? offers[i] : null;
	}

	public long earnings() {
		return earnings;
	}

	public void addEarnings(long coins) {
		earnings = Math.max(0L, earnings + coins);
		changed();
	}

	public long takeEarnings() {
		long e = earnings;
		earnings = 0L;
		changed();
		return e;
	}

	/** One player at a time manages the display; the lock lasts while the screen is open (renewed) or 60 s. */
	public boolean lockFor(UUID player, long now) {
		if (manager != null && !manager.equals(player) && now < managerUntil) {
			return false;
		}
		manager = player;
		managerUntil = now + 20L * 60L;
		return true;
	}

	public void unlock(UUID player) {
		if (player.equals(manager)) {
			manager = null;
		}
	}

	public void changed() {
		markDirty();
		if (world != null && !world.isClient) {
			world.updateListeners(pos, getCachedState(), getCachedState(), 3);
		}
	}

	@Override
	protected void writeNbt(NbtCompound nbt) {
		super.writeNbt(nbt);
		if (owner != null) {
			nbt.putUuid("Owner", owner);
		}
		nbt.putString("OwnerName", ownerName);
		nbt.putLong("Earnings", earnings);
		NbtList list = new NbtList();
		for (Offer o : offers) {
			NbtCompound c = new NbtCompound();
			if (o.isSet()) {
				c.put("Item", o.item.writeNbt(new NbtCompound()));
			}
			c.putLong("Price", o.price);
			c.putInt("Stock", o.stock);
			list.add(c);
		}
		nbt.put("Offers", list);
	}

	@Override
	public void readNbt(NbtCompound nbt) {
		super.readNbt(nbt);
		owner = nbt.containsUuid("Owner") ? nbt.getUuid("Owner") : null;
		ownerName = nbt.getString("OwnerName");
		earnings = Math.max(0L, nbt.getLong("Earnings"));
		NbtList list = nbt.getList("Offers", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < offers.length; i++) {
			Offer o = new Offer();
			if (i < list.size()) {
				NbtCompound c = list.getCompound(i);
				o.item = c.contains("Item") ? ItemStack.fromNbt(c.getCompound("Item")) : ItemStack.EMPTY;
				o.price = Math.max(0L, c.getLong("Price"));
				o.stock = Math.max(0, Math.min(MAX_STOCK, c.getInt("Stock")));
			}
			offers[i] = o;
		}
	}

	@Override
	public Packet<ClientPlayPacketListener> toUpdatePacket() {
		return BlockEntityUpdateS2CPacket.create(this);
	}

	@Override
	public NbtCompound toInitialChunkDataNbt() {
		return createNbt();
	}
}
