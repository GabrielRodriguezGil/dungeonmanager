package gabriel.dgm.village.model;

import java.util.ArrayList;
import java.util.List;

/** A house of one social class: its door (where it is clicked with the wand) and its beds. */
public final class House {
	public String id = "";
	/** LOW, MIDDLE or HIGH. */
	public String tier = "LOW";
	public Pos door;
	public List<Pos> beds = new ArrayList<>();
	/** Investor who paid for it (phase 35c, uuid); empty = a house of the village. */
	public String owner = "";
}
