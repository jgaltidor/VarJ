package ui;

import com.google.gson.JsonObject;

/** Stats of one analyzed library, split into classes and interfaces. */
public class LibStats
{
	public final VarStats clsStats;
	public final VarStats intStats;

	public String name = "Library";

	/** time to analyze library in milliseconds */
	public long runningTime = 0;

	public LibStats() { this(new VarStats(), new VarStats()); }

	public LibStats(VarStats clsStats, VarStats intStats) {
		this.clsStats = clsStats;
		this.intStats = intStats;
	}

	public VarStats totalStats() { return clsStats.plus(intStats); }

	public void addFrom(LibStats other) {
		clsStats.addFrom(other.clsStats);
		intStats.addFrom(other.intStats);
		runningTime += other.runningTime;
	}

	public LibStats plus(LibStats other) {
		LibStats ls = new LibStats();
		ls.addFrom(this);
		ls.addFrom(other);
		return ls;
	}

	public JsonObject toJSON() {
		JsonObject o = new JsonObject();
		o.addProperty("Library", name);
		o.add("clsStats", clsStats.toJSON());
		o.add("intStats", intStats.toJSON());
		o.addProperty("runningTime", runningTime);
		return o;
	}

	public static LibStats fromJSON(JsonObject json) {
		LibStats ls = new LibStats(
			VarStats.fromJSON(json.getAsJsonObject("clsStats")),
			VarStats.fromJSON(json.getAsJsonObject("intStats")));
		if (json.has("Library")) ls.name = json.get("Library").getAsString();
		if (json.has("runningTime")) ls.runningTime = json.get("runningTime").getAsLong();
		return ls;
	}
}
