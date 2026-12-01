package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * A real library as a regression check: runs the experiment harness's
 * `check` on JPaul (all modes, in seconds), which fails on any difference
 * from the committed reference run in experiments/baseline-extendj/: stats,
 * per-type-parameter and per-declaration results, rewrites, and the javac
 * errors the rewrite adds. The other libraries take minutes; run them with
 * scripts/experiments.py.
 */
class LibraryRegressionTest
{
	@TempDir
	Path out;

	@Test
	void jpaulMatchesReferenceRun() throws Exception {
		List<String> cmd = Arrays.asList("python3",
			TestSupport.ROOT.resolve("scripts/experiments.py").toString(), "check", "--lib", "JPaul",
			"--classpath", System.getProperty("java.class.path"));
		ProcessBuilder pb = new ProcessBuilder(cmd).directory(TestSupport.ROOT.toFile())
			.redirectErrorStream(true).redirectOutput(out.resolve("check.log").toFile());
		pb.environment().put("JAVA8_HOME", TestSupport.jdkHome().toString());
		pb.environment().put("JDK7_RT", TestSupport.jdk7rt());
		int exit = pb.start().waitFor();
		assertEquals(0, exit, "scripts/experiments.py check --lib JPaul:\n"
			+ TestSupport.read(out.resolve("check.log")));
	}
}
