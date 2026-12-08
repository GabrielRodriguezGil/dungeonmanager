package gabriel.dgm.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.PlayerMaterials;
import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.TavernTable;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.NpcTask;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

/**
 * The tavern (phase 34b2). In the afternoon neighbours sit at the tables and order from the menu (only for show); the
 * waiter takes the order, the tavernkeeper prepares it at the bar or the kitchen and the waiter brings it. Players
 * right-click the waiter or the tavernkeeper inside the tavern to see the menu: they pay with coins that disappear and
 * eat or drink on the spot. Nothing of this is saved: a restart empties the tavern (and refunds open player orders
 * only while the server runs; a crash loses at most one meal).
 */
public final class VillageTavern {
	private static final int ORDER_TIMEOUT = 20 * 120;
	private static final int PREPARE_TICKS = 100;

	enum State { WANT, TAKING, TAKEN, PREPARING, READY, DELIVERING }

	static final class Order {
		String resident = "";
		UUID player;
		BlockPos seat;
		TavernMenu.Dish dish;
		long paid;
		State state = State.WANT;
		int age;
	}

	static final class Tavern {
		final Map<BlockPos, String> seats = new HashMap<>();
		final List<Order> orders = new ArrayList<>();
		boolean waiterBusy;
		boolean keeperBusy;
	}

	private static final Map<String, Tavern> TAVERNS = new HashMap<>();

	private VillageTavern() {
	}

	private static Tavern tavern(Village v, Zone z) {
		return TAVERNS.computeIfAbsent(v.name + "/" + z.id, k -> new Tavern());
	}

	// ------------------------------------------------------------------ who works where

	static Optional<String> jobType(Village v, Resident r) {
		return v.spot(r.job).filter(s -> s.kind.equals(Spot.JOB)).map(s -> s.type);
	}

	/** The tavern a worker belongs to: the one that holds its job spot, else the first one. */
	static Optional<Zone> workplace(Village v, Resident r) {
		Optional<Spot> spot = v.spot(r.job).filter(s -> s.kind.equals(Spot.JOB));
		if (spot.isEmpty()) {
			return Optional.empty();
		}
		Optional<Zone> at = v.zoneAt(spot.get().pos.toBlockPos(), Zone.TAVERN);
		return at.isPresent() ? at : v.firstZone(Zone.TAVERN);
	}

	private static Resident worker(Village v, Zone z, String type) {
		for (Resident r : v.residents()) {
			if (jobType(v, r).filter(type::equals).isPresent() && workplace(v, r).filter(w -> w.id.equals(z.id)).isPresent()) {
				return r;
			}
		}
		return null;
	}

	private static boolean onDuty(VillagerNpcEntity npc) {
		return npc != null && npc.getTask() != null && npc.getTask().kind() == NpcTask.Kind.TAVERN && !npc.isSleeping();
	}

	private static VillagerNpcEntity dutyEntity(ServerWorld world, Resident r) {
		if (r == null) {
			return null;
		}
		VillagerNpcEntity npc = VillageManager.get().entityOf(world, r);
		return onDuty(npc) ? npc : null;
	}

	// ------------------------------------------------------------------ tasks for the routine

	static NpcTask afternoonTask(Village village, Resident resident, VillagerNpcEntity npc) {
		Optional<String> job = jobType(village, resident);
		if (job.isPresent() && (job.get().equals("tavernkeeper") || job.get().equals("waiter"))) {
			return workTask(village, resident, npc, job.get());
		}
		if (VillageRoutine.isClergy(resident) || npc.getRandom().nextFloat() > 0.4F) {
			return null;
		}
		for (Zone z : village.zones()) {
			if (!z.type.equals(Zone.TAVERN) || z.tables().isEmpty()) {
				continue;
			}
			Tavern t = tavern(village, z);
			List<BlockPos[]> free = new ArrayList<>();
			for (TavernTable table : z.tables()) {
				for (Pos seat : table.seats) {
					BlockPos p = seat.toBlockPos();
					if (!t.seats.containsKey(p)) {
						free.add(new BlockPos[] {p, table.pos.toBlockPos()});
					}
				}
			}
			if (free.isEmpty()) {
				continue;
			}
			BlockPos[] pick = free.get(npc.getRandom().nextInt(free.size()));
			BlockPos seat = pick[0];
			t.seats.put(seat, resident.id);
			Runnable release = () -> release(village, z, resident, seat);
			return new NpcTask(NpcTask.Kind.TAVERN, seat).tolerance(1.5D).snap().anim(VillagerNpcEntity.ANIM_SIT).lookAt(pick[1])
				.act(1600 + npc.getRandom().nextInt(1600)).reachTimeout(20 * 60)
				.onDone(n -> {
					release.run();
					n.setBubble(ItemStack.EMPTY);
				}).onCancel(n -> {
					release.run();
					n.setBubble(ItemStack.EMPTY);
				});
		}
		return null;
	}

	private static void release(Village v, Zone z, Resident r, BlockPos seat) {
		Tavern t = tavern(v, z);
		if (r.id.equals(t.seats.get(seat))) {
			t.seats.remove(seat);
		}
		t.orders.removeIf(o -> r.id.equals(o.resident));
	}

	/** On duty: the tavernkeeper behind the bar (or at the kitchen), the waiter by the bar. */
	static NpcTask workTask(Village village, Resident resident, VillagerNpcEntity npc, String job) {
		Optional<Zone> zone = workplace(village, resident);
		if (zone.isEmpty()) {
			return null;
		}
		Zone z = zone.get();
		Pos at = z.bar != null ? z.bar : z.kitchen;
		if (at == null) {
			Optional<Spot> spot = village.spot(resident.job);
			if (spot.isEmpty()) {
				return null;
			}
			at = spot.get().pos;
		}
		BlockPos p = at.toBlockPos();
		return new NpcTask(NpcTask.Kind.TAVERN, p).tolerance(job.equals("waiter") ? 3.0D : 2.0D).lookAt(p)
			.act(400 + npc.getRandom().nextInt(200)).reachTimeout(20 * 60);
	}

	// ------------------------------------------------------------------ the service

	/** Every 10 ticks from {@link VillageEvents#tick} for active villages. */
	static void tick(Village village, ServerWorld world) {
		for (Zone z : village.zones()) {
			if (z.type.equals(Zone.TAVERN)) {
				tickTavern(village, z, world);
			}
		}
	}

	private static void tickTavern(Village v, Zone z, ServerWorld world) {
		Tavern t = tavern(v, z);
		// Customers that left their seat.
		t.seats.entrySet().removeIf(e -> {
			Optional<Resident> r = v.resident(e.getValue());
			if (r.isEmpty()) {
				return true;
			}
			VillagerNpcEntity npc = VillageManager.get().entityOf(world, r.get());
			return npc == null || npc.getTask() == null || npc.getTask().kind() != NpcTask.Kind.TAVERN
				|| !e.getKey().equals(npc.getTask().target());
		});
		// New orders from seated neighbours.
		for (Map.Entry<BlockPos, String> e : t.seats.entrySet()) {
			if (t.orders.stream().anyMatch(o -> e.getValue().equals(o.resident))) {
				continue;
			}
			Resident r = v.resident(e.getValue()).orElse(null);
			VillagerNpcEntity npc = r == null ? null : VillageManager.get().entityOf(world, r);
			if (npc == null || npc.getTask() == null || !npc.getTask().isActing() || world.random.nextInt(30) != 0
					|| !npc.getHeld().isEmpty()) {
				continue;
			}
			Order o = new Order();
			o.resident = r.id;
			o.seat = e.getKey();
			o.dish = TavernMenu.MENU.get(world.random.nextInt(TavernMenu.MENU.size()));
			t.orders.add(o);
			npc.setBubble(o.dish.stack());
		}
		// Timeouts.
		for (Iterator<Order> it = t.orders.iterator(); it.hasNext();) {
			Order o = it.next();
			o.age += 10;
			if (o.age > ORDER_TIMEOUT && o.state != State.DELIVERING) {
				it.remove();
				expire(v, world, o);
			}
		}
		Resident keeperR = worker(v, z, "tavernkeeper");
		Resident waiterR = worker(v, z, "waiter");
		VillagerNpcEntity keeper = dutyEntity(world, keeperR);
		VillagerNpcEntity waiter = dutyEntity(world, waiterR);
		if (keeper == null) {
			t.keeperBusy = false;
		}
		if (waiter == null) {
			t.waiterBusy = false;
		}
		// Tavernkeeper prepares what was ordered.
		if (keeper != null && !t.keeperBusy) {
			Order next = first(t, State.TAKEN);
			if (next == null && waiter == null) {
				// Nobody to take orders: the tavernkeeper hears them from the bar.
				next = first(t, State.WANT);
			}
			if (next != null) {
				prepare(v, z, t, keeper, next);
			}
		}
		// Waiter: bring what is ready, else take a new order.
		VillagerNpcEntity carrier = waiter != null ? waiter : keeper;
		boolean carrierBusy = waiter != null ? t.waiterBusy : t.keeperBusy;
		if (carrier != null && !carrierBusy) {
			Order ready = first(t, State.READY);
			if (ready != null) {
				deliver(v, z, t, carrier, waiter != null, ready, world);
			} else if (waiter != null) {
				Order want = first(t, State.WANT);
				if (want != null) {
					take(t, waiter, want, world);
				}
			}
		}
	}

	private static Order first(Tavern t, State s) {
		for (Order o : t.orders) {
			if (o.state == s) {
				return o;
			}
		}
		return null;
	}

	private static BlockPos targetOf(Order o, ServerWorld world) {
		if (o.player != null) {
			ServerPlayerEntity p = world.getServer().getPlayerManager().getPlayer(o.player);
			return p == null ? null : p.getBlockPos();
		}
		return o.seat;
	}

	private static void take(Tavern t, VillagerNpcEntity waiter, Order o, ServerWorld world) {
		BlockPos at = targetOf(o, world);
		if (at == null) {
			return;
		}
		t.waiterBusy = true;
		o.state = State.TAKING;
		waiter.setTask(new NpcTask(NpcTask.Kind.TAVERN, at).tolerance(2.2D).anim(VillagerNpcEntity.ANIM_TALK).lookAt(at).act(40)
			.reachTimeout(20 * 30).onDone(n -> {
				t.waiterBusy = false;
				if (o.state == State.TAKING) {
					o.state = State.TAKEN;
				}
			}).onCancel(n -> {
				t.waiterBusy = false;
				if (o.state == State.TAKING) {
					o.state = State.WANT;
				}
			}));
	}

	private static void prepare(Village v, Zone z, Tavern t, VillagerNpcEntity keeper, Order o) {
		Pos at = !o.dish.drink() && z.kitchen != null ? z.kitchen : z.bar != null ? z.bar : z.kitchen;
		if (at == null) {
			o.state = State.READY;
			return;
		}
		BlockPos p = at.toBlockPos();
		t.keeperBusy = true;
		o.state = State.PREPARING;
		int anim = o.dish.drink() ? VillagerNpcEntity.ANIM_WORK : VillagerNpcEntity.ANIM_COOK;
		keeper.setTask(new NpcTask(NpcTask.Kind.TAVERN, p).tolerance(2.0D).anim(anim).lookAt(p).held(o.dish.stack()).act(PREPARE_TICKS)
			.reachTimeout(20 * 20).onDone(n -> {
				t.keeperBusy = false;
				if (o.state == State.PREPARING) {
					o.state = State.READY;
				}
			}).onCancel(n -> {
				t.keeperBusy = false;
				if (o.state == State.PREPARING) {
					o.state = State.TAKEN;
				}
			}));
	}

	private static void deliver(Village v, Zone z, Tavern t, VillagerNpcEntity carrier, boolean isWaiter, Order o, ServerWorld world) {
		BlockPos at = targetOf(o, world);
		if (at == null) {
			t.orders.remove(o);
			expire(v, world, o);
			return;
		}
		if (isWaiter) {
			t.waiterBusy = true;
		} else {
			t.keeperBusy = true;
		}
		o.state = State.DELIVERING;
		Runnable free = () -> {
			if (isWaiter) {
				t.waiterBusy = false;
			} else {
				t.keeperBusy = false;
			}
		};
		NpcTask task = new NpcTask(NpcTask.Kind.TAVERN, at).tolerance(2.2D).anim(VillagerNpcEntity.ANIM_NONE).lookAt(at).act(20)
			.reachTimeout(20 * 40).onArrive(n -> n.setHeld(ItemStack.EMPTY)).onDone(n -> {
				free.run();
				t.orders.remove(o);
				serve(v, world, o, n);
			}).onCancel(n -> {
				free.run();
				if (o.state == State.DELIVERING) {
					o.state = State.READY;
				}
			});
		carrier.setTask(task);
		carrier.setHeld(o.dish.stack());
		carrier.setAnim(VillagerNpcEntity.ANIM_CARRY);
	}

	private static void serve(Village v, ServerWorld world, Order o, VillagerNpcEntity server) {
		if (o.player != null) {
			ServerPlayerEntity p = world.getServer().getPlayerManager().getPlayer(o.player);
			if (p != null && p.getWorld() == world && p.squaredDistanceTo(server) < 8.0D * 8.0D) {
				TavernMenu.consume(p, o.dish);
				p.sendMessage(Text.translatable("village.dungeonmanager.tavern.served",
					Text.translatable("village.dungeonmanager.dish." + o.dish.id())).formatted(Formatting.GREEN), true);
			} else {
				refund(world, o);
			}
			return;
		}
		v.resident(o.resident).map(r -> VillageManager.get().entityOf(world, r)).ifPresent(npc -> {
			npc.setBubble(ItemStack.EMPTY);
			npc.setHeld(o.dish.stack());
			npc.playTemporary(VillagerNpcEntity.ANIM_DRINK, 160);
		});
	}

	private static void expire(Village v, ServerWorld world, Order o) {
		if (o.player != null) {
			refund(world, o);
		} else {
			v.resident(o.resident).map(r -> VillageManager.get().entityOf(world, r)).ifPresent(npc -> npc.setBubble(ItemStack.EMPTY));
		}
	}

	private static void refund(ServerWorld world, Order o) {
		ServerPlayerEntity p = world.getServer().getPlayerManager().getPlayer(o.player);
		if (p != null && o.paid > 0L) {
			AnvilCosts.change(o.paid).forEach(p.getInventory()::offerOrDrop);
			p.sendMessage(Text.translatable("village.dungeonmanager.tavern.refund").formatted(Formatting.YELLOW), true);
		}
	}

	// ------------------------------------------------------------------ players

	/** A worker on duty clicked by a player inside the tavern: opens the menu. */
	static boolean onClicked(Village village, Resident resident, VillagerNpcEntity npc, ServerPlayerEntity player) {
		Optional<String> job = jobType(village, resident);
		if (job.isEmpty() || !(job.get().equals("tavernkeeper") || job.get().equals("waiter")) || !onDuty(npc)) {
			return false;
		}
		Optional<Zone> z = workplace(village, resident);
		if (z.isEmpty() || !inside(z.get(), player.getBlockPos())) {
			return false;
		}
		npc.playTemporary(VillagerNpcEntity.ANIM_WAVE, 20);
		TavernNetworking.sendMenu(player, npc, village, z.get());
		return true;
	}

	private static boolean inside(Zone z, BlockPos p) {
		return p.getX() >= z.min.x - 2 && p.getX() <= z.max.x + 2 && p.getY() >= z.min.y - 2 && p.getY() <= z.max.y + 2
			&& p.getZ() >= z.min.z - 2 && p.getZ() <= z.max.z + 2;
	}

	/** Order from the menu screen; everything is checked again here. */
	static void order(ServerPlayerEntity player, int entityId, int dishIndex) {
		if (!(player.getWorld().getEntityById(entityId) instanceof VillagerNpcEntity npc) || player.squaredDistanceTo(npc) > 10.0D * 10.0D) {
			return;
		}
		TavernMenu.Dish dish = TavernMenu.get(dishIndex);
		Village village = VillageManager.get().village(npc.getVillageName()).orElse(null);
		Resident resident = village == null ? null : village.resident(npc.getResidentId()).orElse(null);
		if (dish == null || resident == null || !onDuty(npc)) {
			player.sendMessage(Text.translatable("village.dungeonmanager.tavern.closed").formatted(Formatting.RED), true);
			return;
		}
		Optional<Zone> z = workplace(village, resident);
		if (z.isEmpty() || !inside(z.get(), player.getBlockPos())) {
			return;
		}
		Tavern t = tavern(village, z.get());
		if (t.orders.stream().filter(o -> player.getUuid().equals(o.player)).count() >= 3) {
			player.sendMessage(Text.translatable("village.dungeonmanager.tavern.wait").formatted(Formatting.YELLOW), true);
			return;
		}
		long price = TavernMenu.price(dish);
		long overpaid = PlayerMaterials.payCoins(player.getInventory(), price);
		if (overpaid < 0L) {
			player.sendMessage(Text.translatable("village.dungeonmanager.tavern.no_money").formatted(Formatting.RED), true);
			return;
		}
		if (overpaid > 0L) {
			AnvilCosts.change(overpaid).forEach(player.getInventory()::offerOrDrop);
		}
		Order o = new Order();
		o.player = player.getUuid();
		o.dish = dish;
		o.paid = price;
		o.state = State.TAKEN;
		t.orders.add(o);
		player.sendMessage(Text.translatable("village.dungeonmanager.tavern.ordered",
			Text.translatable("village.dungeonmanager.dish." + dish.id())).formatted(Formatting.GOLD), true);
	}

	public static void forget(String village) {
		TAVERNS.keySet().removeIf(k -> k.startsWith(village + "/"));
	}
}
