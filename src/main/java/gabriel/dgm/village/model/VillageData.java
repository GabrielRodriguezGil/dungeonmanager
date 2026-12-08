package gabriel.dgm.village.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Root of dungeon_manager_villages.json. */
public final class VillageData {
	public static final int CURRENT_VERSION = 1;

	public int version = CURRENT_VERSION;
	public List<Village> villages = new ArrayList<>();
	/** Prices in the smallest coin: item ids (34d) and the tavern menu ("tavern:<dish>"). Missing = default or no price. */
	public Map<String, Long> prices = new LinkedHashMap<>();
	/** Economy settings (34e), key → value; missing keys use the provisional defaults of VillageEconomy. */
	public Map<String, Double> economy = new LinkedHashMap<>();
	/** Market category of each item (34d); missing = guessed from the item type. */
	public Map<String, String> categories = new LinkedHashMap<>();
	/** Shop display contents waiting for an offline owner (uuid → item stacks as SNBT), phase 34c. */
	public Map<String, List<String>> mail = new LinkedHashMap<>();
	/** What an offline owner sold (uuid → summary), shown when they join. */
	public Map<String, SalesSummary> sales = new LinkedHashMap<>();

	public static final class SalesSummary {
		public Map<String, Integer> items = new LinkedHashMap<>();
		public long coins;
	}

	public Map<String, Double> economy() {
		return economy == null ? (economy = new LinkedHashMap<>()) : economy;
	}

	public Map<String, String> categories() {
		return categories == null ? (categories = new LinkedHashMap<>()) : categories;
	}

	public Map<String, List<String>> mail() {
		return mail == null ? (mail = new LinkedHashMap<>()) : mail;
	}

	public Map<String, SalesSummary> sales() {
		return sales == null ? (sales = new LinkedHashMap<>()) : sales;
	}

	public Map<String, Long> prices() {
		return prices == null ? (prices = new LinkedHashMap<>()) : prices;
	}

	public List<Village> villages() {
		return villages == null ? (villages = new ArrayList<>()) : villages;
	}
}
