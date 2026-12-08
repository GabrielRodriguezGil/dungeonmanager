package gabriel.dgm.village;

import java.util.List;
import java.util.Optional;

import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.NpcPhrases;
import gabriel.dgm.village.npc.NpcTask;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * The day of a village NPC (phase 34b): hands out the next {@link NpcTask} by the time of day.
 * <ul>
 * <li>Night (dusk to dawn): sleep in its bed.</li>
 * <li>Dusk and rain: go home.</li>
 * <li>Morning: its job; monks and nuns pray in the church.</li>
 * <li>Midday: points of interest and chatting with other NPCs.</li>
 * <li>Afternoon: the tavern (34b2), a walk, chatting.</li>
 * </ul>
 * Village events (the mass, a priest's call) come first; {@link VillageEvents} interrupts tasks when the period of the
 * day changes so nobody keeps working at night.
 */
public final class VillageRoutine {
	public enum Period { MORNING, MIDDAY, AFTERNOON, DUSK, NIGHT }

	private VillageRoutine() {
	}

	public static Period period(long timeOfDay) {
		long t = Math.floorMod(timeOfDay, 24000L);
		if (t >= 12600L && t < 23400L) {
			return Period.NIGHT;
		}
		if (t >= 23400L || t < 5000L) {
			return Period.MORNING;
		}
		if (t < 8000L) {
			return Period.MIDDAY;
		}
		if (t < 11500L) {
			return Period.AFTERNOON;
		}
		return Period.DUSK;
	}

	public static boolean isClergy(Resident r) {
		return r.group.equals("monk") || r.group.equals("nun");
	}

	public static NpcTask next(Village village, Resident resident, VillagerNpcEntity npc) {
		NpcTask back = backInside(village, resident, npc);
		if (back != null) {
			return back;
		}
		NpcTask leave = VillageAdventurers.leaveTask(village, resident, npc);
		if (leave != null) {
			return leave;
		}
		NpcTask event = VillageEvents.taskFor(village, resident, npc);
		if (event != null) {
			return event;
		}
		long time = npc.getWorld().getTimeOfDay();
		Period period = period(time);
		if (period == Period.NIGHT) {
			return sleep(village, resident, npc, time);
		}
		if (period == Period.DUSK || npc.getWorld().isRaining()) {
			return home(village, resident, npc);
		}
		float f = npc.getRandom().nextFloat();
		boolean clergy = isClergy(resident);
		if ((period == Period.MORNING || period == Period.AFTERNOON) && npc.getRandom().nextFloat() < 0.3F) {
			NpcTask shop = VillageEconomy.shopTask(village, resident, npc);
			if (shop != null) {
				return shop;
			}
		}
		switch (period) {
			case MORNING -> {
				if (clergy && f < 0.6F) {
					NpcTask pray = pray(village, npc);
					if (pray != null) {
						return pray;
					}
				}
				if (!clergy && f < 0.8F) {
					NpcTask work = work(village, resident, npc);
					if (work != null) {
						return work;
					}
				}
			}
			case MIDDAY -> {
				if (f < 0.3F) {
					NpcTask talk = talk(village, resident, npc);
					if (talk != null) {
						return talk;
					}
				} else if (f < 0.7F) {
					NpcTask poi = visitPoint(village, npc);
					if (poi != null) {
						return poi;
					}
				}
			}
			case AFTERNOON -> {
				NpcTask tavern = VillageTavern.afternoonTask(village, resident, npc);
				if (tavern != null) {
					return tavern;
				}
				if (clergy && f < 0.4F) {
					NpcTask pray = pray(village, npc);
					if (pray != null) {
						return pray;
					}
				}
				if (!clergy && f < 0.3F) {
					NpcTask work = work(village, resident, npc);
					if (work != null) {
						return work;
					}
				}
				if (f < 0.55F) {
					NpcTask talk = talk(village, resident, npc);
					if (talk != null) {
						return talk;
					}
				}
			}
			default -> {
			}
		}
		if (npc.getRandom().nextFloat() < 0.35F) {
			NpcTask poi = visitPoint(village, npc);
			if (poi != null) {
				return poi;
			}
		}
		return wander(village, npc);
	}

	// ------------------------------------------------------------------ tasks

	/** Outside the box: walk back; too far or stuck outside: appear at home. */
	static NpcTask backInside(Village village, Resident resident, VillagerNpcEntity npc) {
		BlockBox box = VillageManager.get().boxOf(village.name);
		if (box == null || box.contains(npc.getBlockPos()) || npc.isAllowedOutside()) {
			return null;
		}
		BlockPos home = VillageManager.get().homeOf(village, resident);
		double outside = distanceOutside(box, npc.getBlockPos());
		if (outside > 16.0D) {
			teleportHome(npc, home);
			return null;
		}
		return new NpcTask(NpcTask.Kind.HOME, home).tolerance(2.0D).act(20).reachTimeout(20 * 20)
			.onCancel(n -> teleportHome(n, home));
	}

	public static void teleportHome(VillagerNpcEntity npc, BlockPos home) {
		npc.getNavigation().stop();
		npc.refreshPositionAndAngles(home.getX() + 0.5D, home.getY() + 0.6D, home.getZ() + 0.5D, npc.getYaw(), 0.0F);
	}

	private static double distanceOutside(BlockBox box, BlockPos p) {
		int dx = Math.max(0, Math.max(box.getMinX() - p.getX(), p.getX() - box.getMaxX()));
		int dz = Math.max(0, Math.max(box.getMinZ() - p.getZ(), p.getZ() - box.getMaxZ()));
		int dy = Math.max(0, Math.max(box.getMinY() - p.getY(), p.getY() - box.getMaxY()));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	static NpcTask sleep(Village village, Resident resident, VillagerNpcEntity npc, long time) {
		long t = Math.floorMod(time, 24000L);
		int untilDawn = (int) Math.max(200L, (23400L - t + 24000L) % 24000L);
		if (resident.bed == null) {
			BlockPos home = VillageManager.get().homeOf(village, resident);
			return new NpcTask(NpcTask.Kind.HOME, home).tolerance(3.0D).act(Math.min(untilDawn, 2400)).reachTimeout(20 * 60);
		}
		BlockPos bed = resident.bed.toBlockPos();
		// A bed that cannot be reached: sleep anyway (appears in bed), so nobody wanders all night.
		return new NpcTask(NpcTask.Kind.SLEEP, bed).tolerance(2.0D).snap().anim(VillagerNpcEntity.ANIM_SLEEP)
			.act(untilDawn).reachTimeout(20 * 90).onCancel(n -> {
				if (!n.isSleeping() && period(n.getWorld().getTimeOfDay()) == Period.NIGHT && !VillageEvents.eventRunning(village)) {
					teleportHome(n, bed);
				}
			});
	}

	static NpcTask home(Village village, Resident resident, VillagerNpcEntity npc) {
		BlockPos home = VillageManager.get().homeOf(village, resident);
		return new NpcTask(NpcTask.Kind.HOME, home).tolerance(2.5D).act(400 + npc.getRandom().nextInt(400)).reachTimeout(20 * 90);
	}

	static NpcTask work(Village village, Resident resident, VillagerNpcEntity npc) {
		Optional<Spot> spot = village.spot(resident.job).filter(s -> s.kind.equals(Spot.JOB));
		if (spot.isEmpty()) {
			return null;
		}
		String type = spot.get().type;
		if (type.equals("tavernkeeper") || type.equals("waiter")) {
			NpcTask tavern = VillageTavern.workTask(village, resident, npc, type);
			if (tavern != null) {
				return tavern;
			}
		}
		int anim = VillagerNpcEntity.ANIM_NONE;
		ItemStack held = ItemStack.EMPTY;
		switch (type) {
			case "farmer" -> {
				anim = VillagerNpcEntity.ANIM_WORK;
				held = new ItemStack(Items.IRON_HOE);
			}
			case "sweeper" -> {
				anim = VillagerNpcEntity.ANIM_WORK;
				held = new ItemStack(Items.BRUSH);
			}
			case "fisher" -> held = new ItemStack(Items.FISHING_ROD);
			case "guard" -> held = new ItemStack(Items.IRON_SWORD);
			default -> {
			}
		}
		return new NpcTask(NpcTask.Kind.WORK, spot.get().pos.toBlockPos()).tolerance(1.8D).anim(anim).held(held)
			.act(1200 + npc.getRandom().nextInt(1200)).reachTimeout(20 * 60);
	}

	static NpcTask pray(Village village, VillagerNpcEntity npc) {
		Optional<Zone> church = village.firstZone(Zone.CHURCH);
		if (church.isEmpty()) {
			return null;
		}
		Zone z = church.get();
		BlockPos altar = z.altar != null ? z.altar.toBlockPos() : zoneCenter(z);
		BlockPos spot = altar.add(npc.getRandom().nextInt(7) - 3, 0, npc.getRandom().nextInt(7) - 3);
		if (!z.contains(spot)) {
			spot = altar;
		}
		return new NpcTask(NpcTask.Kind.PRAY, spot).tolerance(2.5D).anim(VillagerNpcEntity.ANIM_PRAY).lookAt(altar)
			.act(900 + npc.getRandom().nextInt(900)).reachTimeout(20 * 60);
	}

	static BlockPos zoneCenter(Zone z) {
		return new BlockPos((z.min.x + z.max.x) / 2, z.min.y + 1, (z.min.z + z.max.z) / 2);
	}

	/** Chats with another NPC of the village that is idling nearby. */
	static NpcTask talk(Village village, Resident resident, VillagerNpcEntity npc) {
		List<VillagerNpcEntity> near = npc.getWorld().getEntitiesByClass(VillagerNpcEntity.class, npc.getBoundingBox().expand(12.0D),
			o -> o != npc && village.name.equals(o.getVillageName()) && !o.isSleeping() && idle(o));
		if (near.isEmpty()) {
			return null;
		}
		VillagerNpcEntity partner = near.get(npc.getRandom().nextInt(near.size()));
		int ticks = 160 + npc.getRandom().nextInt(240);
		partner.setTask(new NpcTask(NpcTask.Kind.TALK, null).anim(VillagerNpcEntity.ANIM_TALK).lookAt(npc).act(ticks + 60));
		return new NpcTask(NpcTask.Kind.TALK, partner.getBlockPos()).tolerance(2.2D).anim(VillagerNpcEntity.ANIM_TALK)
			.lookAt(partner).act(ticks).reachTimeout(20 * 15).onCancel(n -> {
				if (partner.getTask() != null && partner.getTask().kind() == NpcTask.Kind.TALK) {
					partner.interrupt();
				}
			});
	}

	private static boolean idle(VillagerNpcEntity npc) {
		NpcTask t = npc.getTask();
		return t == null || ((t.kind() == NpcTask.Kind.WANDER || t.kind() == NpcTask.Kind.VISIT) && t.isActing());
	}

	static NpcTask visitPoint(Village village, VillagerNpcEntity npc) {
		List<Spot> points = village.spots().stream()
			.filter(s -> s.kind.equals(Spot.POI) && s.pos.toBlockPos().isWithinDistance(npc.getBlockPos(), 40.0D)).toList();
		if (points.isEmpty()) {
			return null;
		}
		Spot spot = points.get(npc.getRandom().nextInt(points.size()));
		return new NpcTask(NpcTask.Kind.VISIT, spot.pos.toBlockPos()).tolerance(3.0D).act(200 + npc.getRandom().nextInt(400));
	}

	static NpcTask wander(Village village, VillagerNpcEntity npc) {
		BlockBox box = VillageManager.get().boxOf(village.name);
		for (int i = 0; i < 8; i++) {
			Vec3d target = NoPenaltyTargeting.find(npc, 16, 5);
			if (target != null && (box == null || box.contains(BlockPos.ofFloored(target)))) {
				return new NpcTask(NpcTask.Kind.WANDER, BlockPos.ofFloored(target)).tolerance(1.5D)
					.act(100 + npc.getRandom().nextInt(300)).reachTimeout(20 * 25);
			}
		}
		return new NpcTask(NpcTask.Kind.WANDER, null).act(100);
	}

	// ------------------------------------------------------------------ interaction

	public static void onClicked(Village village, Resident resident, VillagerNpcEntity npc, ServerPlayerEntity player) {
		if (VillageTavern.onClicked(village, resident, npc, player)) {
			return;
		}
		if (!npc.isSleeping()) {
			npc.playTemporary(VillagerNpcEntity.ANIM_WAVE, 32);
		}
		Text phrase = NpcPhrases.pick(village, resident, npc);
		if (phrase != null) {
			player.sendMessage(Text.translatable("village.dungeonmanager.say",
				VillageManager.displayName(resident).copy().formatted(Formatting.GOLD), phrase));
		}
	}

	/** Fills free job spots with residents that fit: lay residents without a job, peasants first. */
	public static void assignJobs(Village village) {
		for (Resident r : village.residents()) {
			if (!r.job.isEmpty() && village.spot(r.job).filter(s -> s.kind.equals(Spot.JOB)).isEmpty()) {
				r.job = "";
			}
		}
		for (Spot spot : village.spots()) {
			if (!spot.kind.equals(Spot.JOB) || village.residents().stream().anyMatch(r -> r.job.equals(spot.id))) {
				continue;
			}
			List<String> order = spot.type.equals("tavernkeeper") ? List.of("middle", "peasant", "upper") : List.of("peasant", "middle", "upper");
			for (String group : order) {
				Optional<Resident> free = village.residents().stream().filter(r -> r.group.equals(group) && r.job.isEmpty()).findFirst();
				if (free.isPresent()) {
					free.get().job = spot.id;
					break;
				}
			}
		}
	}
}
