package gabriel.dgm.village.model;

/** A villager NPC of a village. The entity is recreated from this record when it disappears. */
public final class Resident {
	public String id = "";
	public String design = "";
	public String group = "";
	public String name = "";
	/** Translation key suffix of the nickname ("npc.dungeonmanager.nick.&lt;key&gt;"), empty = none. */
	public String nick = "";
	/** Custom nickname typed by an op; replaces {@link #nick} when not empty. */
	public String customNick = "";
	public Pos bed;
	/** Id of the job spot this resident works at, empty = none. */
	public String job = "";
	public String entity = "";
	public Pos lastPos;
	/** Adventurers only: game day when they leave (-1 = residents). */
	public long leaveDay = -1L;
	/** Adventurers only: 0 novice, 1 veteran, 2 elite. */
	public int level;
}
