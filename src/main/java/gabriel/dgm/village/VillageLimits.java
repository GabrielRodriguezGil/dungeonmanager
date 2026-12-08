package gabriel.dgm.village;

import java.util.regex.Pattern;

/** Limits of the village data, checked on the server for everything the client sends. */
public final class VillageLimits {
	public static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,32}");
	public static final int MAX_VILLAGES = 32;
	public static final int MAX_SIZE = 512;
	public static final int MAX_HOUSES = 128;
	public static final int MAX_BEDS_PER_HOUSE = 16;
	public static final int MAX_ZONES = 32;
	public static final int MAX_BEDS_PER_ZONE = 32;
	public static final int MAX_TABLES = 16;
	public static final int MAX_SEATS = 12;
	public static final int MAX_SPOTS = 64;
	public static final int MAX_RESIDENTS = 128;
	public static final int MAX_GENERATE = 30;
	public static final int MAX_NAME = 32;

	private VillageLimits() {
	}

	/** A name typed by an op: trimmed, no formatting codes, at most {@link #MAX_NAME} characters; null if empty. */
	public static String cleanName(String raw) {
		if (raw == null) {
			return null;
		}
		String s = raw.replace("§", "").replaceAll("\\p{Cntrl}", "").trim();
		if (s.isEmpty()) {
			return null;
		}
		return s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s;
	}
}
