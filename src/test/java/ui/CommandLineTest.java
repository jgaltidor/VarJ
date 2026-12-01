package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * The varj launcher's command line (ui.Varj): its commands, and the rewriting
 * tool's (ui.RewriteAllSources) defaults, output layout and errors. Most tests
 * use the shorthand varj PATH... for varj rewrite PATH.... Each run uses a
 * copy of the unit-test sources in a temporary working directory, src/.
 */
class CommandLineTest
{
	@TempDir
	Path work;

	@BeforeEach
	void copySources() throws IOException {
		Path src = work.resolve("src");
		Files.createDirectories(src);
		try (Stream<Path> files = Files.list(TestSupport.RESOURCES.resolve("unittests"))) {
			for (Path f : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
				Files.copy(f, src.resolve(f.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}

	/** The exit status and output of `varj ARGS...` run in the working directory. */
	private static final class Result {
		final int exit;
		final String output;
		Result(int exit, String output) { this.exit = exit; this.output = output; }
	}

	/** Runs varj with --bootclasspath JDK 7's rt.jar after the first argument
	 *  if it's a command, else first. */
	private Result varj(String... args) throws IOException, InterruptedException {
		List<String> varjArgs = new ArrayList<>(Arrays.asList(args));
		boolean command = !varjArgs.isEmpty() && Arrays.asList("rewrite", "variance").contains(varjArgs.get(0));
		varjArgs.addAll(command ? 1 : 0, Arrays.asList("--bootclasspath", TestSupport.jdk7rt()));
		return varjExactly(varjArgs.toArray(new String[0]));
	}

	private Result varjExactly(String... args) throws IOException, InterruptedException {
		List<String> cmd = new ArrayList<>(Arrays.asList(
			TestSupport.jdkHome().resolve("bin").resolve("java").toString(), "-ea",
			"-cp", System.getProperty("java.class.path"), "ui.Varj"));
		cmd.addAll(Arrays.asList(args));
		Path log = Files.createTempFile("varj", ".log");
		Process p = new ProcessBuilder(cmd).directory(work.toFile())
			.redirectErrorStream(true).redirectOutput(log.toFile()).start();
		int exit = p.waitFor();
		return new Result(exit, TestSupport.read(log));
	}

	@Test
	void directoryGoesToVarjOutRelativeToTheInput() throws Exception {
		Result r = varj("src");
		assertEquals(0, r.exit, r.output);
		Path out = work.resolve("varj-out");
		try (Stream<Path> files = Files.list(work.resolve("src"))) {
			for (Path f : (Iterable<Path>) files::iterator) {
				assertTrue(Files.isRegularFile(out.resolve(f.getFileName())), "no copy of " + f.getFileName());
			}
		}
		assertTrue(Files.isRegularFile(out.resolve("varj-edits.txt")));
		String seller = TestSupport.read(out.resolve("Seller.java"));
		assertTrue(seller.contains("? extends"), seller);
		assertTrue(r.output.contains("To see the changes: diff -r -x varj-edits.txt src varj-out"), r.output);
		// The sources aren't modified.
		assertEquals(TestSupport.read(TestSupport.RESOURCES.resolve("unittests/Seller.java")),
			TestSupport.read(work.resolve("src/Seller.java")));
	}

	@Test
	void rewriteCommandIsTheDefault() throws Exception {
		Result r = varj("rewrite", "-d", "out", "src/PaperExample.java");
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("1 change in 1 of 1 files"), r.output);
	}

	@Test
	void helpListsTheCommands() throws Exception {
		Result r = varjExactly("--help");
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("  rewrite PATH...") && r.output.contains("  variance TYPE..."), r.output);
		r = varjExactly();
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("Usage: varj COMMAND"), r.output);
		r = varjExactly("variance", "--help");
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("Usage: varj variance [options]"), r.output);
	}

	@Test
	void optionsGoAfterTheCommand() throws Exception {
		Result r = varj("--bodies", "variance", "java.util.List");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("Put the command first"), r.output);
		r = varj("variance", "--bogus", "java.util.List");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("Run varj variance --help"), r.output);
	}

	@Test
	void fileGoesToItsName() throws Exception {
		Result r = varj("-d", "out", "src/PaperExample.java");
		assertEquals(0, r.exit, r.output);
		assertTrue(Files.isRegularFile(work.resolve("out/PaperExample.java")));
		assertTrue(r.output.contains("1 change in 1 of 1 files"), r.output);
	}

	@Test
	void refusesANonEmptyOutputDirectoryUnlessForced() throws Exception {
		Files.createDirectories(work.resolve("varj-out"));
		Files.write(work.resolve("varj-out/keep.txt"), Arrays.asList("x"));
		Result r = varj("src");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("isn't empty"), r.output);
		assertFalse(Files.exists(work.resolve("varj-out/Seller.java")));

		r = varj("--force", "src");
		assertEquals(0, r.exit, r.output);
		assertTrue(Files.isRegularFile(work.resolve("varj-out/Seller.java")));
		assertTrue(Files.isRegularFile(work.resolve("varj-out/keep.txt")));
	}

	@Test
	void dryRunWritesNothing() throws Exception {
		Result r = varj("--dry-run", "src");
		assertEquals(0, r.exit, r.output);
		assertTrue(r.output.contains("src/Seller.java:30: Seller<String> -> Seller<? extends String>"), r.output);
		assertTrue(r.output.contains("(dry run: no files written)"), r.output);
		assertFalse(Files.exists(work.resolve("varj-out")));
	}

	@Test
	void outputInsideTheInputIsntAnalyzed() throws Exception {
		Path src = work.resolve("src");
		Result r = varj("-d", "src/out", "src");
		assertEquals(0, r.exit, r.output);
		// A second run would fail on duplicate classes if src/out were analyzed.
		r = varj("--force", "-d", "src/out", "src");
		assertEquals(0, r.exit, r.output);
		assertFalse(r.output.contains("duplicate type"), r.output);
		assertFalse(Files.exists(src.resolve("out/out")));
	}

	@Test
	void neverWritesOverTheInputs() throws Exception {
		Result r = varj("--force", "-d", ".", "src");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("contains the input src"), r.output);
	}

	@Test
	void reportsUnknownOptionsAndMissingInputs() throws Exception {
		Result r = varj("--bogus", "src");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("Unknown option: --bogus"), r.output);
		r = varj("nosuch.java");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("No such file or directory: nosuch.java"), r.output);
	}

	@Test
	void sameOutputPathFromTwoInputsIsAnError() throws Exception {
		for (String pkg : Arrays.asList("p", "q")) {
			Files.createDirectories(work.resolve(pkg));
			Files.write(work.resolve(pkg + "/Util.java"), Arrays.asList(
				"package " + pkg + ";", "public class Util { }"));
		}
		Result r = varj("-d", "out", "p/Util.java", "q/Util.java");
		assertEquals(1, r.exit, r.output);
		assertTrue(r.output.contains("would both be written to"), r.output);
		assertFalse(Files.exists(work.resolve("out/Util.java")));
	}
}
