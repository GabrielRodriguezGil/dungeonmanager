package gabriel.dgm.items.loot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

/**
 * Loot of the goblin stretch (fase 20b), pixel-art sprites. The rarity (name colour) goes by kind: body parts
 * common (white), mob weapons uncommon (yellow), chest treasures rare (aqua). Body parts (only the mob drops them), the
 * weapons and tools of the mobs (rarely dropped by the mob, also in the chests; material only, they do not hit
 * harder than a fist) and the treasures of the chests. Sold at the guild and, later, used in the forge.
 */
public final class LootItems {
	private static final List<LoreItem> ALL = new ArrayList<>();

	// Body parts
	public static final LoreItem GOBLIN_EAR = part("goblin_ear");
	public static final LoreItem GREAT_GOBLIN_FANG = part("great_goblin_fang");
	public static final LoreItem WOLF_FANG = part("wolf_fang");
	public static final LoreItem CHITINE_SILK = part("chitine_silk");
	public static final LoreItem SKULL_TROPHY = part("skull_trophy");

	// Weapons and tools of the mobs
	public static final LoreItem RUSTY_DAGGER = weapon("rusty_dagger");
	public static final LoreItem BROKEN_BOW = weapon("broken_bow");
	public static final LoreItem GOBLIN_CROSSBOW = weapon("goblin_crossbow");
	public static final LoreItem ETERNAL_EMBER = weapon("eternal_ember");
	public static final LoreItem GOBLIN_SPEAR = weapon("goblin_spear");
	public static final LoreItem CHIPPED_PICKAXE = weapon("chipped_pickaxe");
	public static final LoreItem SHAMAN_GEM = weapon("shaman_gem");
	public static final LoreItem GOBLIN_CLUB = weapon("goblin_club");
	public static final LoreItem MINER_LAMP = weapon("miner_lamp");
	public static final LoreItem DRILL_BIT = weapon("drill_bit");
	public static final LoreItem BERSERKER_AXE = weapon("berserker_axe");
	public static final LoreItem DEVOURER_STAFF = weapon("devourer_staff");

	// Boss materials (fase 30c): what the forge recipes of the stretch ask from its boss
	public static final LoreItem CORRUPTED_MANA_HEART = bossPart("corrupted_mana_heart");

	// Treasures of the chests
	public static final LoreItem GOBLIN_COIN = treasure("goblin_coin");
	public static final LoreItem STOLEN_RING = treasure("stolen_ring");
	public static final LoreItem DENTED_CHALICE = treasure("dented_chalice");
	public static final LoreItem ROUGH_GEM = treasure("rough_gem");
	public static final LoreItem GOLDEN_GOBLIN_IDOL = treasure("golden_goblin_idol");

	/** Body parts: common (white name), stacks of 64. */
	private static LoreItem part(String id) {
		return register(id, new FabricItemSettings().rarity(Rarity.COMMON));
	}

	/** Boss materials: epic (purple name), stacks of 64. */
	private static LoreItem bossPart(String id) {
		return register(id, new FabricItemSettings().rarity(Rarity.EPIC));
	}

	/** Weapons and tools of the mobs: uncommon (yellow name), stacks of 16. */
	private static LoreItem weapon(String id) {
		return register(id, new FabricItemSettings().rarity(Rarity.UNCOMMON).maxCount(16));
	}

	/** Treasures of the chests: rare (aqua name), stacks of 64. */
	private static LoreItem treasure(String id) {
		return register(id, new FabricItemSettings().rarity(Rarity.RARE));
	}

	private static LoreItem register(String id, FabricItemSettings settings) {
		LoreItem item = Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, id),
			new LoreItem(settings));
		ALL.add(item);
		return item;
	}

	/** Every loot item. */
	public static List<LoreItem> all() {
		return Collections.unmodifiableList(ALL);
	}

	/** Forces the class to load, which registers the items. */
	public static void register() {
	}

	private LootItems() {
	}
}
