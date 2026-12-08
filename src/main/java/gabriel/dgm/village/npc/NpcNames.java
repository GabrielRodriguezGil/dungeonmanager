package gabriel.dgm.village.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.util.math.random.Random;

/**
 * Medieval Norse names with a touch of human fantasy (phase 34a). The name itself is not translated; the nickname is a
 * translation key ({@code npc.dungeonmanager.nick.<key>}), so each player reads it in his language.
 */
public final class NpcNames {
	public static final List<String> MALE = List.of(
		"Hallvard", "Eirik", "Torvald", "Aslak", "Brand", "Ketil", "Leofric", "Eadric", "Hakon", "Sigvald", "Osric",
		"Grim", "Arnulf", "Bjarni", "Halfdan", "Ingvar", "Ragnvald", "Sverre", "Thorgeir", "Ulfar", "Vidar", "Wulfstan",
		"Egil", "Folkvar", "Gunnar", "Harald", "Ivar", "Jostein", "Kolbein", "Orm", "Sigurd", "Trond", "Aelfric",
		"Beorn", "Cenric", "Dunstan", "Eomund", "Godric", "Hereward", "Oswin", "Saebert");
	public static final List<String> FEMALE = List.of(
		"Ragnhild", "Sigrun", "Ingrid", "Gunnhild", "Astrid", "Hild", "Wynfled", "Solveig", "Aud", "Edith", "Thora",
		"Alfhild", "Bergljot", "Dagny", "Eldrid", "Frida", "Gyda", "Helga", "Jorunn", "Kari", "Liv", "Ragna", "Signy",
		"Svanhild", "Tove", "Ulfhild", "Vigdis", "Aelfwyn", "Eadgyth", "Godgifu", "Leofrun", "Mildthryth", "Aethelflaed",
		"Brynja", "Eowyn", "Hrefna", "Osgyth");
	public static final List<String> NICK_COMMON = List.of(
		"mill", "redbeard", "old", "whiteford", "longbridge", "stonehill", "the_tall", "the_quiet", "greenvale",
		"oakshield", "fairhair", "of_the_river", "of_the_marsh", "the_younger", "the_elder", "highmoor");
	public static final List<String> NICK_MALE = List.of("smith_son", "the_strong", "barrelchest");
	public static final List<String> NICK_FEMALE = List.of("smith_daughter", "the_gentle", "goldbraid");
	public static final List<String> NICK_CLERGY = List.of("brother", "of_the_cloister");
	public static final List<String> NICK_SISTER = List.of("sister", "of_the_cloister");
	public static final List<String> NICK_ADVENTURER = List.of("wanderer", "the_bold", "far_traveller", "goblin_bane",
		"of_the_north", "swift_arrow");

	private NpcNames() {
	}

	/** A name (not used yet in the village if possible) and a nickname key. */
	public static String[] pick(boolean female, String group, Set<String> usedNames, Random random) {
		List<String> pool = new ArrayList<>(female ? FEMALE : MALE);
		List<String> free = pool.stream().filter(n -> !usedNames.contains(n)).toList();
		List<String> from = free.isEmpty() ? pool : free;
		String name = from.get(random.nextInt(from.size()));
		List<String> nicks = new ArrayList<>();
		switch (group) {
			case "monk" -> nicks.addAll(NICK_CLERGY);
			case "nun" -> nicks.addAll(NICK_SISTER);
			case "adventurer" -> nicks.addAll(NICK_ADVENTURER);
			default -> {
				nicks.addAll(NICK_COMMON);
				nicks.addAll(female ? NICK_FEMALE : NICK_MALE);
			}
		}
		return new String[] {name, nicks.get(random.nextInt(nicks.size()))};
	}
}
