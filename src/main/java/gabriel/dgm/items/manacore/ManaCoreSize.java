package gabriel.dgm.items.manacore;

/**
 * Size of a mana core, by the rank of the mob that drops it: tiny (normal), small (elite or tank),
 * medium (miniboss or camp leader) and large (boss of a five-floor stretch).
 */
public enum ManaCoreSize {
	TINY("tiny"),
	SMALL("small"),
	MEDIUM("medium"),
	LARGE("large");

	private final String id;

	ManaCoreSize(String id) {
		this.id = id;
	}

	/** Lower-case id, used in the item ids ({@code mana_core_<size>_<grade>}) and in the model names. */
	public String id() {
		return id;
	}
}
