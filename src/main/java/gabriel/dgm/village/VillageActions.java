package gabriel.dgm.village;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;

import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import gabriel.dgm.village.npc.NpcDesigns;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;

/**
 * Actions of the NPC screen. Everything comes from the client, so every field is checked here: op level 2, the
 * village and the ids exist, names and numbers in range, areas inside the village.
 */
public final class VillageActions {
	private VillageActions() {
	}

	static String str(JsonObject a, String key, int max) {
		JsonElement e = a.get(key);
		if (e == null || !e.isJsonPrimitive()) {
			return "";
		}
		String s = e.getAsString();
		return s.length() > max ? s.substring(0, max) : s;
	}

	static int num(JsonObject a, String key, int min, int max, int def) {
		try {
			JsonElement e = a.get(key);
			if (e == null) {
				return def;
			}
			return Math.max(min, Math.min(max, e.getAsInt()));
		} catch (RuntimeException ex) {
			return def;
		}
	}

	static double dbl(JsonObject a, String key, double min, double max, double def) {
		try {
			JsonElement e = a.get(key);
			if (e == null) {
				return def;
			}
			double d = e.getAsDouble();
			return Double.isFinite(d) ? Math.max(min, Math.min(max, d)) : def;
		} catch (RuntimeException ex) {
			return def;
		}
	}

	private static Text t(String key, Object... args) {
		return Text.translatable("village.dungeonmanager.msg." + key, args);
	}

	public static void handle(ServerPlayerEntity player, String action, JsonObject a) {
		if (!player.hasPermissionLevel(2)) {
			player.sendMessage(Text.translatable("village.dungeonmanager.wand.ops_only"), false);
			return;
		}
		if (VillageExtraActions.handle(player, action, a)) {
			return;
		}
		VillageManager vm = VillageManager.get();
		Text result;
		boolean ok = true;
		if (action.equals("refresh")) {
			VillageNetworking.sendState(player, true, null);
			return;
		}
		if (action.equals("wand_mode")) {
			VillageWand.State s = VillageWand.state(player);
			try {
				s.mode = VillageWand.Mode.valueOf(str(a, "mode", 32));
			} catch (IllegalArgumentException e) {
				// keep the mode
			}
			String job = str(a, "job", 32);
			if (VillageWand.JOB_TYPES.contains(job)) {
				s.jobType = job;
			}
			String poi = str(a, "poi", 32);
			if (VillageWand.POI_TYPES.contains(poi)) {
				s.poiType = poi;
			}
			player.sendMessage(VillageWand.modeText(s), true);
			VillageNetworking.sendState(player, true, VillageWand.modeText(s));
			return;
		}
		if (action.equals("create_village")) {
			result = createVillage(player, str(a, "name", 64));
			ok = result == null;
			VillageNetworking.sendState(player, ok, ok ? t("village_created") : result);
			return;
		}
		Optional<Village> found = vm.village(str(a, "village", 64));
		if (found.isEmpty()) {
			VillageNetworking.sendState(player, false, t("no_village"));
			return;
		}
		Village v = found.get();
		switch (action) {
			case "delete_village" -> {
				vm.removeVillage(v);
				result = t("village_deleted", v.name);
			}
			case "create_zone" -> {
				result = createZone(player, v, str(a, "type", 16), str(a, "id", 64), str(a, "owner", 32));
				ok = result == null;
				if (ok) {
					result = t("zone_created");
				}
			}
			case "delete_zone" -> {
				Optional<Zone> z = v.zone(str(a, "zone", 64));
				if (z.isPresent()) {
					for (Pos bed : z.get().beds()) {
						v.residents().forEach(r -> {
							if (bed.equals(r.bed)) {
								r.bed = null;
							}
						});
					}
					v.zones().remove(z.get());
					result = t("deleted");
				} else {
					ok = false;
					result = t("not_found");
				}
			}
			case "zone_owner" -> {
				Optional<Zone> z = v.zone(str(a, "zone", 64));
				Optional<GameProfile> owner = profile(player, str(a, "owner", 32));
				if (z.isEmpty() || owner.isEmpty()) {
					ok = false;
					result = t(z.isEmpty() ? "not_found" : "unknown_player");
				} else {
					z.get().owner = owner.get().getId().toString();
					z.get().ownerName = owner.get().getName();
					result = t("saved");
				}
			}
			case "delete_house" -> {
				Optional<House> h = v.house(str(a, "house", 32));
				if (h.isPresent()) {
					for (Pos bed : h.get().beds) {
						v.residents().forEach(r -> {
							if (bed.equals(r.bed)) {
								r.bed = null;
							}
						});
					}
					v.houses().remove(h.get());
					result = t("deleted");
				} else {
					ok = false;
					result = t("not_found");
				}
			}
			case "select_house" -> {
				Optional<House> h = v.house(str(a, "house", 32));
				if (h.isPresent()) {
					VillageWand.State s = VillageWand.state(player);
					s.village = v.name;
					s.house = h.get().id;
					s.mode = VillageWand.Mode.BED;
					result = t("house_selected");
				} else {
					ok = false;
					result = t("not_found");
				}
			}
			case "delete_spot" -> {
				Optional<Spot> s = v.spot(str(a, "spot", 32));
				ok = s.isPresent();
				s.ifPresent(spot -> {
					v.spots().remove(spot);
					v.residents().forEach(r -> {
						if (r.job.equals(spot.id)) {
							r.job = "";
						}
					});
				});
				result = t(ok ? "deleted" : "not_found");
			}
			case "generate" -> {
				Map<String, Integer> wanted = new LinkedHashMap<>();
				for (String g : List.of("monk", "nun", "peasant", "middle", "upper")) {
					wanted.put(g, num(a, g, 0, VillageLimits.MAX_GENERATE, 0));
				}
				List<Text> report = vm.generate(v, wanted);
				MutableText all = Text.empty();
				for (int i = 0; i < report.size(); i++) {
					if (i > 0) {
						all.append(" ");
					}
					all.append(report.get(i));
				}
				result = all;
			}
			case "reassign_beds" -> result = t("beds_reassigned", vm.reassignBeds(v));
			case "rename_resident" -> {
				Optional<Resident> r = v.resident(str(a, "resident", 32));
				String name = VillageLimits.cleanName(str(a, "name", 64));
				if (r.isEmpty() || name == null) {
					ok = false;
					result = t(r.isEmpty() ? "not_found" : "bad_name");
				} else {
					r.get().name = name;
					String nick = VillageLimits.cleanName(str(a, "nick", 64));
					r.get().customNick = nick == null ? "" : nick;
					vm.entityOf(v, r.get()).ifPresent(npc -> npc.setCustomName(VillageManager.displayName(r.get())));
					result = t("saved");
				}
			}
			case "remove_resident" -> {
				Optional<Resident> r = v.resident(str(a, "resident", 32));
				ok = r.isPresent();
				r.ifPresent(res -> {
					vm.removeEntity(v, res);
					v.residents().remove(res);
				});
				result = t(ok ? "deleted" : "not_found");
			}
			case "tp_to_resident" -> {
				Optional<VillagerNpcEntity> npc = v.resident(str(a, "resident", 32)).flatMap(r -> vm.entityOf(v, r));
				ok = npc.isPresent() && npc.get().getWorld() == player.getWorld();
				if (ok) {
					player.teleport(npc.get().getX(), npc.get().getY(), npc.get().getZ());
					result = t("teleported");
				} else {
					result = t("not_loaded");
				}
			}
			case "bring_resident" -> {
				Optional<VillagerNpcEntity> npc = v.resident(str(a, "resident", 32)).flatMap(r -> vm.entityOf(v, r));
				ok = npc.isPresent() && npc.get().getWorld() == player.getWorld() && v.contains(player.getBlockPos());
				if (ok) {
					npc.get().setTask(null);
					npc.get().refreshPositionAndAngles(player.getX(), player.getY(), player.getZ(), player.getYaw(), 0.0F);
					result = t("teleported");
				} else {
					result = t("not_loaded");
				}
			}
			case "set_priest" -> {
				String name = str(a, "name", 32).trim();
				if (name.isEmpty()) {
					v.priest = "";
					result = t("saved");
				} else {
					Optional<GameProfile> p = profile(player, name);
					ok = p.isPresent();
					if (ok) {
						v.priest = p.get().getName();
					}
					result = t(ok ? "saved" : "unknown_player");
				}
			}
			default -> {
				ok = false;
				result = Text.literal("Unknown action.");
			}
		}
		vm.markDirty();
		VillageNetworking.sendState(player, ok, result);
	}

	static Optional<GameProfile> profile(ServerPlayerEntity player, String name) {
		if (name == null || name.isBlank() || player.getServer() == null) {
			return Optional.empty();
		}
		ServerPlayerEntity online = player.getServer().getPlayerManager().getPlayer(name);
		if (online != null) {
			return Optional.of(online.getGameProfile());
		}
		return player.getServer().getUserCache() == null ? Optional.empty() : player.getServer().getUserCache().findByName(name);
	}

	private static Text createVillage(ServerPlayerEntity player, String rawName) {
		VillageManager vm = VillageManager.get();
		if (!VillageLimits.ID.matcher(rawName).matches()) {
			return t("bad_id");
		}
		if (vm.village(rawName).isPresent()) {
			return t("exists");
		}
		if (vm.villages().size() >= VillageLimits.MAX_VILLAGES) {
			return t("limit");
		}
		VillageWand.State s = VillageWand.state(player);
		String dim = player.getWorld().getRegistryKey().getValue().toString();
		if (s.cornerA == null || s.cornerB == null || !dim.equals(s.dimension)) {
			return t("need_corners");
		}
		int minX = Math.min(s.cornerA.x, s.cornerB.x), maxX = Math.max(s.cornerA.x, s.cornerB.x);
		int minZ = Math.min(s.cornerA.z, s.cornerB.z), maxZ = Math.max(s.cornerA.z, s.cornerB.z);
		int minY = Math.min(s.cornerA.y, s.cornerB.y), maxY = Math.max(s.cornerA.y, s.cornerB.y);
		if (maxX - minX + 1 > VillageLimits.MAX_SIZE || maxZ - minZ + 1 > VillageLimits.MAX_SIZE) {
			return t("too_big", VillageLimits.MAX_SIZE);
		}
		if (maxY - minY < 8) {
			// Flat corners: room for cellars and bell towers.
			minY -= 8;
			maxY += 24;
		}
		BlockBox box = new BlockBox(minX, minY, minZ, maxX, maxY, maxZ);
		for (Village other : vm.villages()) {
			BlockBox ob = vm.boxOf(other.name);
			if (other.dimension.equals(dim) && ob != null && ob.intersects(box)) {
				return t("overlap", other.name);
			}
		}
		Village v = new Village();
		v.name = rawName;
		v.dimension = dim;
		v.min = new Pos(minX, minY, minZ);
		v.max = new Pos(maxX, maxY, maxZ);
		vm.addVillage(v);
		s.cornerA = null;
		s.cornerB = null;
		return null;
	}

	private static Text createZone(ServerPlayerEntity player, Village v, String type, String id, String ownerName) {
		type = type.toUpperCase(Locale.ROOT);
		if (!List.of(Zone.CHURCH, Zone.CONVENT, Zone.TAVERN, Zone.SHOP, Zone.PLOT).contains(type)) {
			return t("bad_type");
		}
		if (!VillageLimits.ID.matcher(id).matches()) {
			return t("bad_id");
		}
		if (v.zone(id).isPresent()) {
			return t("exists");
		}
		if (v.zones().size() >= VillageLimits.MAX_ZONES) {
			return t("limit");
		}
		VillageWand.State s = VillageWand.state(player);
		if (s.cornerA == null || s.cornerB == null || !v.dimension.equals(s.dimension)) {
			return t("need_corners");
		}
		Pos min = new Pos(Math.min(s.cornerA.x, s.cornerB.x), Math.min(s.cornerA.y, s.cornerB.y), Math.min(s.cornerA.z, s.cornerB.z));
		Pos max = new Pos(Math.max(s.cornerA.x, s.cornerB.x), Math.max(s.cornerA.y, s.cornerB.y), Math.max(s.cornerA.z, s.cornerB.z));
		if (max.y - min.y < 3) {
			max.y = min.y + 5;
		}
		if (!v.contains(min.toBlockPos()) || !v.contains(max.toBlockPos())) {
			return t("zone_outside");
		}
		Zone z = new Zone();
		z.id = id;
		z.type = type;
		z.min = min;
		z.max = max;
		if (type.equals(Zone.SHOP)) {
			Optional<GameProfile> owner = profile(player, ownerName);
			if (owner.isEmpty()) {
				return t("unknown_player");
			}
			z.owner = owner.get().getId().toString();
			z.ownerName = owner.get().getName();
		}
		v.zones().add(z);
		s.cornerA = null;
		s.cornerB = null;
		return null;
	}

	/** Pool counters for the Pool tab: group → [total, used]. */
	public static Map<String, int[]> poolCounts() {
		Map<String, int[]> counts = new LinkedHashMap<>();
		var used = VillageManager.get().usedDesigns();
		for (String g : NpcDesigns.GROUPS) {
			List<NpcDesigns.Design> all = NpcDesigns.group(g);
			counts.put(g, new int[] {all.size(), (int) all.stream().filter(d -> used.contains(d.id)).count()});
		}
		return counts;
	}
}
