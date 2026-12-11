package gabriel.dgm.items.manacore;

/**
 * Grade (condensation) of a mana core. It depends on the floor where the mob spawned, one grade per stratum of
 * ten floors: 1–10 Murky … 91–100 Primordial. A mob without a floor gives Murky.
 * <p>
 * {@code color} tints the grey model and the item name; {@code glow} (0–1) scales the glowmask, so deeper cores
 * shine more. Prismatic cycles its hue on the client.
 */
public enum ManaCoreGrade {
	MURKY("murky", 0x8A7F6E, 0.25F),
	DULL("dull", 0x8496A8, 0.35F),
	CLEAR("clear", 0x4F8EF0, 0.45F),
	PURE("pure", 0x38E0F2, 0.55F),
	BRIGHT("bright", 0x4FF0B4, 0.65F),
	RADIANT("radiant", 0xFFC93C, 0.75F),
	PRISMATIC("prismatic", 0xFF7FD0, 0.85F),
	ASTRAL("astral", 0x9C6BFF, 0.9F),
	ARCANE("arcane", 0xE646E0, 0.95F),
	PRIMORDIAL("primordial", 0xFFF4D6, 1.0F);

	/** Floors per grade. */
	public static final int FLOORS_PER_GRADE = 10;

	private final String id;
	private final int color;
	private final float glow;

	ManaCoreGrade(String id, int color, float glow) {
		this.id = id;
		this.color = color;
		this.glow = glow;
	}

	/** Grade of the cores dropped on {@code floor}; 0 (no floor) or less is Murky, past the last stratum is Primordial. */
	public static ManaCoreGrade forFloor(int floor) {
		if (floor <= 0) {
			return MURKY;
		}
		int index = (floor - 1) / FLOORS_PER_GRADE;
		ManaCoreGrade[] grades = values();
		return grades[Math.min(index, grades.length - 1)];
	}

	public String id() {
		return id;
	}

	/** RGB colour of the grade (no alpha). */
	public int color() {
		return color;
	}

	/** Glow strength, 0–1. */
	public float glow() {
		return glow;
	}

	/** First floor of this grade's stratum. */
	public int firstFloor() {
		return ordinal() * FLOORS_PER_GRADE + 1;
	}

	/** Last floor of this grade's stratum. */
	public int lastFloor() {
		return (ordinal() + 1) * FLOORS_PER_GRADE;
	}

	/** Translation key of the grade name, e.g. {@code mana_core_grade.dungeonmanager.murky}. */
	public String translationKey() {
		return "mana_core_grade.dungeonmanager." + id;
	}
}
