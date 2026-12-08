package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;


/**
 * The legacy src/VarJFrontend/test.sh (at the VarJ-pre-modernization tag) as JUnit tests: runs each command-line
 * tool on src/test/resources/unittests and compares the outputs with the
 * legacy baseline (experiments/baseline-legacy/test/), after applying the
 * explained differences in baseline-differences.json. Rewritten sources must
 * also compile.
 *
 * Each tool runs in its own JVM, as in test.sh, against JDK 7's class library
 * like the baseline (see TestSupport.runTool).
 */
class EndToEndTest
{
	static final Path resources = TestSupport.RESOURCES;
	static final Path baseline = TestSupport.ROOT.resolve("experiments/baseline-legacy/test");

	@TempDir
	static Path out;

	// ------------------------------------------------------------ smoke runs

	/** test.sh only checks that these succeed. */
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void smoke(String name, List<String> args) throws Exception {
		run(args);
	}

	static Stream<Arguments> smoke() {
		Path t = out;
		return Stream.of(
			Arguments.of("FilesCLParser one file", Arrays.asList("FilesCLParser", "unittests/Lists.java")),
			Arguments.of("FilesCLParser", Arrays.asList("FilesCLParser", "unittests")),
			Arguments.of("FilesCLParser --bodies", Arrays.asList("FilesCLParser", "--bodies", "unittests")),
			Arguments.of("LookupVar", Arrays.asList("LookupVar", "--generic", "test.WList", "unittests/Lists.java")),
			Arguments.of("LookupVar -v 3", Arrays.asList("LookupVar", "--generic", "test.WList", "-v", "3", "unittests/Lists.java")),
			Arguments.of("AnalyzeType Animal", Arrays.asList("AnalyzeType", "--type", "test.Animal", "unittests")),
			Arguments.of("AnalyzeType IList", Arrays.asList("AnalyzeType", "--type", "test.IList", "unittests")),
			Arguments.of("InferStats two libraries", Arrays.asList("InferStats", "--texout",
				t.resolve("two.tex").toString(), "unittests/Lists.java:lists", "unittests/PLDITest.java:pldi")));
	}

	// ------------------------------------------------------------ stats

	@ParameterizedTest(name = "{0}")
	@MethodSource("modes")
	void stats(String mode) throws Exception {
		Path json = out.resolve("stats-" + mode + ".json");
		List<String> args = new ArrayList<>(Arrays.asList("InferStats", "--texout",
			out.resolve("stats-" + mode + ".tex").toString(), "--json", json.toString()));
		if (mode.equals("bodies")) args.add("--bodies");
		args.add("unittests:unitests");
		run(args);

		JsonObject expected = libStats(baseline.resolve(mode.equals("sig") ? "sig.json" : "bod.json"));
		JsonObject overrides = parse(resources.resolve("baseline-differences.json"))
			.getAsJsonObject().getAsJsonObject("stats").getAsJsonObject(mode);
		for (String cat : Arrays.asList("clsStats", "intStats")) {
			if (overrides.has(cat)) {
				for (Map.Entry<String, JsonElement> e : overrides.getAsJsonObject(cat).entrySet()) {
					expected.getAsJsonObject(cat).add(e.getKey(), e.getValue());
				}
			}
		}
		assertEquals(sorted(expected), sorted(libStats(json)));
	}

	/** TexTable on the baseline's JSON reproduces the baseline's table.tex exactly. */
	@Test
	void texTable() throws Exception {
		Path tex = out.resolve("table.tex");
		run(Arrays.asList("TexTable", tex.toString(),
			baseline.resolve("sig.json").toString(), baseline.resolve("bod.json").toString()));
		assertEquals(read(baseline.resolve("table.tex")), read(tex));
	}

	// ------------------------------------------------------------ rewrites

	/** The four rewrite pairs of test.sh, each with and without --bodies. */
	@ParameterizedTest(name = "pair {0} {1}")
	@MethodSource
	void rewrite(int pair, String mode) throws Exception {
		String name = pair + "_" + mode;
		Path log = out.resolve("rewriteinfo" + name + ".txt");
		Path dir = out.resolve("rewrittenSources" + name);
		List<String> args = new ArrayList<>();
		switch (pair) {
			case 1: args.addAll(Arrays.asList("RewriteClasses", "-t", "test.Seller", "-t", "test.RList")); break;
			case 2: args.add("RewriteAllSources"); break;
			case 3: args.addAll(Arrays.asList("RewriteSelected", "--declsfile", "unittests/includesExcludes.json")); break;
			case 4: args.addAll(Arrays.asList("RewriteSelected", "--declsfile", "unittests/paperexample.json")); break;
		}
		if (mode.equals("bodies")) args.add("--bodies");
		args.addAll(Arrays.asList("-m", log.toString(), "-d", dir.toString()));
		args.add(pair == 4 ? "unittests/PaperExample.java" : "unittests");
		run(args);

		// The legacy tool's log order varies between runs: compare sorted lines.
		List<String> expectedLog = new ArrayList<>(sortedLines(baseline.resolve("rewriteinfo" + name + ".txt")));
		// The legacy tool wrote unittests/X.java; paths are now relative to the input.
		Map<String, String> expectedSources =
			javaSources(baseline.resolve("rewrittenSources" + name).resolve("unittests"));
		removeExplainedRewrites(name, expectedLog, expectedSources);
		assertEquals(expectedLog, sortedLines(log), "rewrite log");
		assertEquals(expectedSources, javaSources(dir), "rewritten sources");
		assertCompiles(dir);
	}

	/**
	 * Applies the explained differences in baseline-differences.json's
	 * "rewrites" for one pair and mode: each listed edit (a rewrite log line)
	 * is removed from the expected log, and undone in the expected rewritten
	 * sources, by replacing the first occurrence of its new type with its old
	 * type on its line.
	 */
	static void removeExplainedRewrites(String name, List<String> log, Map<String, String> sources)
			throws IOException {
		JsonObject rewrites = parse(resources.resolve("baseline-differences.json"))
			.getAsJsonObject().getAsJsonObject("rewrites");
		if (rewrites == null || !rewrites.has(name)) {
			return;
		}
		for (JsonElement e : rewrites.getAsJsonObject(name).getAsJsonArray("removed")) {
			String edit = e.getAsString();
			assertTrue(log.remove(edit), "not in the baseline's rewrite log: " + edit);
			String[] f = edit.split("\\|");
			String file = f[0].substring("unittests/".length());
			String[] lines = sources.get(file).split("\n", -1);
			int i = Integer.parseInt(f[1]) - 1;
			assertTrue(lines[i].contains(f[6]), "not on line " + f[1] + " of " + file + ": " + f[6]);
			lines[i] = lines[i].replaceFirst(java.util.regex.Pattern.quote(f[6]),
				java.util.regex.Matcher.quoteReplacement(f[5]));
			sources.put(file, String.join("\n", lines));
		}
	}

	static Stream<Arguments> rewrite() {
		List<Arguments> cases = new ArrayList<>();
		for (int pair = 1; pair <= 4; pair++)
			for (String mode : Arrays.asList("sig", "bodies"))
				cases.add(Arguments.of(pair, mode));
		return cases.stream();
	}

	static Stream<String> modes() {
		return Stream.of("sig", "bodies");
	}

	// ------------------------------------------------------------ helpers

	/** Runs ui.TOOL ARGS... in a new JVM from src/test/resources. */
	static void run(List<String> toolAndArgs) throws IOException, InterruptedException {
		TestSupport.runTool(resources, out, toolAndArgs);
	}

	static void assertCompiles(Path dir) throws IOException {
		List<String> errors = TestSupport.javacErrors(dir, Files.createTempDirectory(out, "classes"),
			Collections.<String>emptyList());
		assertTrue(errors.isEmpty(), "rewritten sources don't compile: " + errors);
	}

	/** Relative path -> contents of each .java file under dir. */
	static Map<String, String> javaSources(Path dir) throws IOException {
		Map<String, String> m = new TreeMap<>();
		try (Stream<Path> s = Files.walk(dir)) {
			for (Path f : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".java"))::iterator) {
				m.put(dir.relativize(f).toString(), read(f));
			}
		}
		return m;
	}

	static List<String> sortedLines(Path f) throws IOException {
		return TestSupport.sortedLines(f);
	}

	static String read(Path f) throws IOException {
		return TestSupport.read(f);
	}

	static JsonElement parse(Path f) throws IOException {
		return JsonParser.parseString(read(f));
	}

	/** The single library's stats, without runningTime (it varies). */
	static JsonObject libStats(Path json) throws IOException {
		JsonArray libs = parse(json).getAsJsonArray();
		assertEquals(1, libs.size());
		JsonObject lib = libs.get(0).getAsJsonObject();
		lib.remove("runningTime");
		return lib;
	}

	/** A comparable form: categories and keys sorted. */
	static String sorted(JsonObject lib) {
		StringBuilder sb = new StringBuilder("Library=" + lib.get("Library").getAsString() + "\n");
		for (String cat : Arrays.asList("clsStats", "intStats")) {
			Map<String, String> m = new TreeMap<>();
			for (Map.Entry<String, JsonElement> e : lib.getAsJsonObject(cat).entrySet()) {
				m.put(e.getKey(), e.getValue().getAsString());
			}
			sb.append(cat).append('=').append(m).append('\n');
		}
		return sb.toString();
	}
}
