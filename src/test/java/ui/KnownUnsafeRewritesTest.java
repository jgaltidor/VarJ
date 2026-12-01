package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Rewrites that VarJ makes but that break compilation, each reduced from a
 * library in the paper (src/test/resources/knownissues/). These pin the
 * current behavior: a rewrite-then-compile failure of the large libraries
 * that isn't one of these is new. If a change to VarJ fixes one, its
 * expected error here becomes empty; update this test and
 * experiments/explained-differences.md.
 *
 * Like the experiment harness, the sources are compiled as Java 6 against
 * JDK 7's class library.
 */
class KnownUnsafeRewritesTest
{
	@TempDir
	Path out;

	/** expectedErrors: the javac errors expected in the rewritten sources, as
	 *  "path:line: phrase" separated by ";" (message wording varies between
	 *  JDKs), or empty. See docs/known-unsafe-rewrites.md. */
	@ParameterizedTest(name = "{0} {1}")
	@CsvSource(delimiter = '|', value = {
		// From jpaul's ConstraintSystem: "? extends E[]" breaks indexing the value directly.
		"arraycapture | sig    | ",
		"arraycapture | bodies | arraycapture/ArrayCapture.java:16: array required;"
			+ " arraycapture/ArrayCapture.java:20: array required;"
			+ " arraycapture/ArrayCapture.java:24: array required",
		// From Guava's Predicates.equalTo: the conditional expression's type.
		"conditional  | sig    | conditional/Preds.java:25: incompatible types",
		"conditional  | bodies | conditional/Preds.java:25: incompatible types",
		// From Guava's Futures.compose: overload resolution becomes ambiguous.
		"overload     | sig    | overload/Futs.java:25: reference to compose is ambiguous",
		"overload     | bodies | ",
	})
	void rewriteThenCompile(String input, String mode, String expectedErrors) throws Exception {
		Path inputs = TestSupport.RESOURCES.resolve("knownissues");
		List<String> javacOptions = Arrays.asList("-source", "1.6", "-target", "1.6",
			"-bootclasspath", TestSupport.jdk7rt());
		assertEquals(Collections.emptyList(), TestSupport.javacErrors(inputs.resolve(input),
			Files.createTempDirectory(out, "classes"), javacOptions), "the original doesn't compile");

		Path rewritten = out.resolve("rewritten");
		List<String> args = Arrays.asList("RewriteAllSources", "-m", out.resolve("log.txt").toString(),
			"-d", rewritten.toString(), input);
		if (mode.equals("bodies")) {
			args = new java.util.ArrayList<>(args);
			args.add(1, "--bodies");
		}
		TestSupport.runTool(inputs, out, args);

		List<String> errors = TestSupport.javacErrors(rewritten, Files.createTempDirectory(out, "classes"),
			javacOptions);
		String[] expected = expectedErrors == null ? new String[0] : expectedErrors.split(";");
		assertEquals(expected.length, errors.size(), "javac errors in the rewritten sources: " + errors);
		for (int i = 0; i < expected.length; i++) {
			String location = expected[i].trim().substring(0, expected[i].trim().indexOf(": ") + 2);
			String phrase = expected[i].trim().substring(location.length());
			assertTrue(errors.get(i).startsWith(location) && errors.get(i).contains(phrase),
				"expected an error at " + location + "containing \"" + phrase + "\"; got " + errors);
		}
	}
}
