package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * The analyzed libraries as regression checks: runs the experiment harness's
 * `check` on each library (all modes), which fails on any difference from the
 * committed reference run in experiments/baseline-extendj/: stats,
 * per-type-parameter and per-declaration results, rewrites, and the javac
 * errors the rewrite adds. All five take under a minute in total.
 *
 * The paper's "Java" library (JDK 1.6.0_06 source) isn't included: its source
 * can't be redistributed (analyzed_libs/jdk1.6.0_06_src/ is gitignored), so
 * it has no reference run; run it with scripts/experiments.py.
 */
class LibraryRegressionTest
{
	@TempDir
	Path out;

	@ParameterizedTest
	@ValueSource(strings = {"JScience", "Apache", "Guava", "Trove", "JPaul"})
	void matchesReferenceRun(String lib) throws Exception {
		List<String> cmd = Arrays.asList("python3",
			TestSupport.ROOT.resolve("scripts/experiments.py").toString(), "check", "--lib", lib,
			"--classpath", System.getProperty("java.class.path"));
		ProcessBuilder pb = new ProcessBuilder(cmd).directory(TestSupport.ROOT.toFile())
			.redirectErrorStream(true).redirectOutput(out.resolve("check.log").toFile());
		pb.environment().put("JAVA8_HOME", TestSupport.jdkHome().toString());
		pb.environment().put("JDK7_RT", TestSupport.jdk7rt());
		int exit = pb.start().waitFor();
		assertEquals(0, exit, "scripts/experiments.py check --lib " + lib + ":\n"
			+ TestSupport.read(out.resolve("check.log")));
	}
}
