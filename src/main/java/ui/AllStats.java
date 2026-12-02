package ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Stats of all analyzed libraries. */
public class AllStats
{
	public final List<LibStats> allLibStats;

	public AllStats(List<LibStats> allLibStats) {
		this.allLibStats = allLibStats;
	}

	/**
	 * The sum over all libraries, named "Total". As in the Scala version
	 * (reduceLeft), with a single library this is that library's own object,
	 * so its name becomes "Total" too.
	 */
	public LibStats totalLibStats() {
		LibStats total = allLibStats.get(0);
		for (int i = 1; i < allLibStats.size(); i++) {
			total = total.plus(allLibStats.get(i));
		}
		total.name = "Total";
		return total;
	}

	public JsonArray toJSON() {
		JsonArray a = new JsonArray();
		for (LibStats ls : allLibStats) a.add(ls.toJSON());
		return a;
	}

	public static AllStats fromJSON(JsonArray json) {
		List<LibStats> libs = new ArrayList<LibStats>();
		for (JsonElement e : json) libs.add(LibStats.fromJSON(e.getAsJsonObject()));
		return new AllStats(libs);
	}

	public static AllStats fromJSONString(String str) {
		return fromJSON(JsonParser.parseString(str).getAsJsonArray());
	}

	public static AllStats fromJSONFile(String filename) throws IOException {
		return fromJSONString(Utils.readFile(filename));
	}
}
