package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** varj variance (ui.ShowVariance, run through the launcher's ui.Varj):
 *  library and source types, nested types, and its errors. Analyzes against
 *  JDK 7's class library. */
class ShowVarianceTest
{
	private static final class Result {
		final int exit;
		final String output;
		Result(int exit, String output) { this.exit = exit; this.output = output; }
	}

	private static Result varjVariance(String... args) throws IOException, InterruptedException {
		List<String> cmd = new ArrayList<>(Arrays.asList(
			TestSupport.jdkHome().resolve("bin").resolve("java").toString(), "-ea",
			"-cp", System.getProperty("java.class.path"), "ui.Varj", "variance",
			"--bootclasspath", TestSupport.jdk7rt()));
		cmd.addAll(Arrays.asList(args));
		Path log = Files.createTempFile("varj-variance", ".log");
		Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log.toFile()).start();
		int exit = p.waitFor();
		return new Result(exit, TestSupport.read(log));
	}

	@Test
	void libraryTypesWithoutSources() throws Exception {
		Result r = varjVariance("java.util.Iterator", "java.util.Map.Entry", "java.lang.Comparable",
			"java.util.List", "java.lang.String");
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("java.util.Iterator<E>\n  E: + (covariant)\n"), r.output);
		assertTrue(r.output.contains("java.util.Map.Entry<K, V>\n  K: + (covariant)\n  V: o (invariant)\n"), r.output);
		assertTrue(r.output.contains("java.lang.Comparable<T>\n  T: - (contravariant)\n"), r.output);
		assertTrue(r.output.contains("java.util.List<E>\n  E: o (invariant)\n"), r.output);
		assertTrue(r.output.contains("java.lang.String has no type parameters"), r.output);
	}

	@Test
	void typesInTheSources() throws Exception {
		Path unittests = TestSupport.RESOURCES.resolve("unittests");
		Result r = varjVariance("test.Seller", unittests.toString());
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("test.Seller<P>\n  P: "), r.output);
		// Code that doesn't compile: explained, not only a stack trace.
		r = varjVariance("test.Seller", unittests.resolve("Seller.java").toString());
		assertEquals(2, r.exit, r.output);
		assertTrue(r.output.contains("VarJ failed:") && r.output.contains("pass them with -cp"), r.output);
	}

	/**
	 * A nested class's private members used through other instances anywhere
	 * in the top-level class constrain its type parameters (Node: from the
	 * enclosing class; Leaf: from a sibling of its enclosing class). Used only
	 * through "this", they don't (Box). See docs/known-unsafe-rewrites.md, issue 6.
	 */
	@Test
	void privateMembersUsedAnywhereInTheTopLevelClass() throws Exception {
		Result r = varjVariance("nestedprivate.Outer.Node", "nestedprivate.Outer.Middle.Leaf",
			"nestedprivate.Outer.Box", TestSupport.RESOURCES.resolve("knownissues/nestedprivate").toString());
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("nestedprivate.Outer.Node<K>\n  K: o (invariant)\n"), r.output);
		assertTrue(r.output.contains("nestedprivate.Outer.Middle.Leaf<K>\n  K: o (invariant)\n"), r.output);
		assertTrue(r.output.contains("nestedprivate.Outer.Box<K>\n  K: + (covariant)\n"), r.output);
	}

	@Test
	void reportsUnknownTypesAndOptions() throws Exception {
		Result r = varjVariance("java.util.Nope");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("No type named java.util.Nope (looked in the class library)"), r.output);
		r = varjVariance("Iterator");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("Give its fully qualified name"), r.output);
		r = varjVariance("--bogus", "java.util.List");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("Unknown option: --bogus"), r.output);
		r = varjVariance("nosuch.java");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("No such file or directory: nosuch.java"), r.output);
	}
}
