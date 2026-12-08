package gabriel.dgm.village.npc;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.Village;
import net.minecraft.text.Text;
import net.minecraft.util.math.random.Random;

/**
 * What NPCs say on right-click (phase 34b). The texts live in the lang files ({@code npc.dungeonmanager.say.<cat>.<n>});
 * how many there are per category comes from {@code assets/dungeonmanager/npc/phrases.json}, written by
 * tools/village_lang.py, so the server never needs the lang files.
 */
public final class NpcPhrases {
	public static final List<String> DEITIES = List.of("luminar", "sundara", "atlas", "vacuo", "vitios");

	private static final class Data {
		Map<String, Integer> phrases = new LinkedHashMap<>();
		String mass = "";
	}

	private static Data data;

	private NpcPhrases() {
	}

	private static synchronized Data data() {
		if (data == null) {
			data = new Data();
			try (InputStream in = NpcPhrases.class.getResourceAsStream("/assets/dungeonmanager/npc/phrases.json")) {
				if (in != null) {
					Data read = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Data.class);
					if (read != null && read.phrases != null) {
						data = read;
					}
				}
			} catch (Exception e) {
				DungeonManager.LOGGER.warn("Could not read the NPC phrase counts.", e);
			}
		}
		return data;
	}

	public static int count(String category) {
		return data().phrases.getOrDefault(category, 0);
	}

	/** The mass script: one letter per line (C celebrant, A all, S silence, K commandment, V touching the altar). */
	public static String massScript() {
		return data().mass == null ? "" : data().mass;
	}

	public static Text random(String category, Random random) {
		int n = count(category);
		if (n <= 0) {
			return null;
		}
		return Text.translatable("npc.dungeonmanager.say." + category + "." + random.nextInt(n));
	}

	public static String deityOf(Resident resident) {
		NpcDesigns.Design d = NpcDesigns.get(resident.design);
		return d == null || d.deity == null ? "" : d.deity;
	}

	/** Picks a phrase for this resident right now. */
	public static Text pick(Village village, Resident resident, VillagerNpcEntity npc) {
		Random r = npc.getRandom();
		if (npc.isSleeping()) {
			return random("night", r);
		}
		List<String> options = new ArrayList<>();
		boolean clergy = resident.group.equals("monk") || resident.group.equals("nun");
		if (clergy) {
			String deity = deityOf(resident);
			float f = r.nextFloat();
			if (f < 0.1F) {
				return random("farewell", r);
			}
			if (f < 0.6F && DEITIES.contains(deity)) {
				return random("deity." + deity, r);
			}
			return random("clergy", r);
		}
		if (resident.group.equals("adventurer")) {
			options.add("adventurer");
		} else {
			options.add(resident.group);
			options.add(resident.group);
		}
		if (npc.getWorld().isRaining()) {
			options.add("rain");
		}
		if (r.nextFloat() < 0.2F) {
			options.add("folk");
		}
		village.spot(resident.job).filter(s -> s.kind.equals(Spot.JOB)).ifPresent(s -> {
			options.add("job." + s.type);
			options.add("job." + s.type);
		});
		options.removeIf(c -> count(c) <= 0);
		if (options.isEmpty()) {
			return random("folk", r);
		}
		return random(options.get(r.nextInt(options.size())), r);
	}
}
