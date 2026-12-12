package gabriel.dgm.village.guild;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.manacore.ManaCoreGrade;

/**
 * Default guild prices (phase 35a), in the smallest coin. Calibrated so floors 1–5 pay about 500–650k an hour
 * (about 15–20 netherite coins in 3 hours of play). A price of 0 means the guild does not buy the item: the boss
 * material is only found by going down or by buying it from another player.
 */
public final class GuildCatalog {
	public record Entry(long base, int target) {
	}

	/** Item id → default base price and target stock, in display order. */
	public static final Map<String, Entry> DEFAULTS;
	/** Each mana core grade is worth this many times the previous one (a grade lasts two tiers of ×2.5). */
	public static final double GRADE_FACTOR = 6.25D;

	static {
		Map<String, Entry> m = new LinkedHashMap<>();
		// Body parts
		put(m, "goblin_ear", 600, 512);
		put(m, "great_goblin_fang", 2_500, 128);
		put(m, "wolf_fang", 2_500, 128);
		put(m, "chitine_silk", 2_500, 128);
		put(m, "skull_trophy", 20_000, 16);
		// Mob weapons and trophies
		put(m, "rusty_dagger", 5_000, 32);
		put(m, "broken_bow", 5_000, 32);
		put(m, "chipped_pickaxe", 5_000, 32);
		put(m, "goblin_crossbow", 8_000, 32);
		put(m, "eternal_ember", 8_000, 32);
		put(m, "goblin_spear", 8_000, 32);
		put(m, "goblin_club", 8_000, 32);
		put(m, "shaman_gem", 8_000, 32);
		put(m, "miner_lamp", 8_000, 32);
		put(m, "drill_bit", 8_000, 32);
		put(m, "berserker_axe", 40_000, 8);
		put(m, "devourer_staff", 150_000, 4);
		// Boss material: never bought, only traded between players.
		put(m, "corrupted_mana_heart", 0, 4);
		// Treasures
		put(m, "goblin_coin", 1_500, 256);
		put(m, "stolen_ring", 15_000, 32);
		put(m, "dented_chalice", 20_000, 32);
		put(m, "rough_gem", 40_000, 16);
		put(m, "golden_goblin_idol", 250_000, 4);
		// Mana
		put(m, "mana_shard", 1_500, 256);
		String[] sizes = {"tiny", "small", "medium", "large"};
		long[] base = {800, 4_000, 15_000, 60_000};
		int[] target = {512, 128, 32, 8};
		for (ManaCoreGrade grade : ManaCoreGrade.values()) {
			double f = Math.pow(GRADE_FACTOR, grade.ordinal());
			for (int i = 0; i < sizes.length; i++) {
				long price = (long) Math.min(Guild.MAX_PRICE, Math.round(base[i] * f));
				put(m, "mana_core_" + sizes[i] + "_" + grade.id(), price, target[i]);
			}
		}
		DEFAULTS = Collections.unmodifiableMap(m);
	}

	private static void put(Map<String, Entry> m, String path, long base, int target) {
		m.put(DungeonManager.MOD_ID + ":" + path, new Entry(base, target));
	}

	private GuildCatalog() {
	}
}
