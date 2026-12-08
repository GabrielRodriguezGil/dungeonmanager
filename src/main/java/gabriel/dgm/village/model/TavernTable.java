package gabriel.dgm.village.model;

import java.util.ArrayList;
import java.util.List;

/** A table of a tavern and the blocks where its customers sit. */
public final class TavernTable {
	public Pos pos;
	public List<Pos> seats = new ArrayList<>();
}
