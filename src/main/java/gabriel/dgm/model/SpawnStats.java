package gabriel.dgm.model;

/**
 * Optional per-spawn stat overrides for mobs of the {@code dungeonmanager} namespace.
 * A {@code null} field means "use the mob's base value". Gson skips {@code null} fields, so the
 * save file only contains what was actually changed.
 */
public class SpawnStats {
	public static final int MAX_NAME_LENGTH = 48;

	/** Numeric stats, in the order used by the network protocol and the GUI. */
	public enum Stat {
		MAX_HEALTH("max_health", 1.0D, 1_000_000.0D),
		ATTACK_DAMAGE("attack_damage", 0.0D, 100_000.0D),
		MOVEMENT_SPEED("movement_speed", 0.0D, 2.0D),
		FOLLOW_RANGE("follow_range", 1.0D, 128.0D),
		ARMOR("armor", 0.0D, 100.0D),
		ARMOR_TOUGHNESS("armor_toughness", 0.0D, 20.0D),
		KNOCKBACK_RESISTANCE("knockback_resistance", 0.0D, 1.0D),
		REGENERATION("regeneration", 0.0D, 10_000.0D),
		/** Percentage (0–100) of each hit dealt as mana damage (phase 24b); not an attribute, not floor-scaled. */
		MANA_DAMAGE("mana_damage", 0.0D, 100.0D);

		private final String key;
		private final double min;
		private final double max;

		Stat(String key, double min, double max) {
			this.key = key;
			this.min = min;
			this.max = max;
		}

		public String key() {
			return key;
		}

		public double min() {
			return min;
		}

		public double max() {
			return max;
		}

		public boolean isValid(double value) {
			return Double.isFinite(value) && value >= min && value <= max;
		}
	}

	private Double maxHealth;
	private Double attackDamage;
	private Double movementSpeed;
	private Double followRange;
	private Double armor;
	private Double armorToughness;
	private Double knockbackResistance;
	private Double regeneration;
	private Double manaDamage;
	private String customName;

	public Double get(Stat stat) {
		return switch (stat) {
			case MAX_HEALTH -> maxHealth;
			case ATTACK_DAMAGE -> attackDamage;
			case MOVEMENT_SPEED -> movementSpeed;
			case FOLLOW_RANGE -> followRange;
			case ARMOR -> armor;
			case ARMOR_TOUGHNESS -> armorToughness;
			case KNOCKBACK_RESISTANCE -> knockbackResistance;
			case REGENERATION -> regeneration;
			case MANA_DAMAGE -> manaDamage;
		};
	}

	public void set(Stat stat, Double value) {
		switch (stat) {
			case MAX_HEALTH -> maxHealth = value;
			case ATTACK_DAMAGE -> attackDamage = value;
			case MOVEMENT_SPEED -> movementSpeed = value;
			case FOLLOW_RANGE -> followRange = value;
			case ARMOR -> armor = value;
			case ARMOR_TOUGHNESS -> armorToughness = value;
			case KNOCKBACK_RESISTANCE -> knockbackResistance = value;
			case REGENERATION -> regeneration = value;
			case MANA_DAMAGE -> manaDamage = value;
		}
	}

	/** Custom display name, or {@code null} when the mob keeps its default name. */
	public String getCustomName() {
		return customName == null || customName.isBlank() ? null : customName;
	}

	public void setCustomName(String customName) {
		this.customName = customName == null || customName.isBlank() ? null : customName.trim();
	}

	/** Number of overridden values (numeric stats plus the name). */
	public int countOverrides() {
		int count = getCustomName() != null ? 1 : 0;
		for (Stat stat : Stat.values()) {
			if (get(stat) != null) {
				count++;
			}
		}
		return count;
	}

	public boolean isEmpty() {
		return countOverrides() == 0;
	}

	/** Human readable range ("0 - 100") without trailing zeros. */
	public static String formatNumber(double value) {
		return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}
}
