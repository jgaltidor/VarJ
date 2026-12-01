package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/** Helpers shared by the tests. build.gradle sets the system properties. */
final class TestSupport
{
	private TestSupport() { }

	static final Path ROOT = Paths.get(System.getProperty("varj.root", ".")).toAbsolutePath();
	static final Path RESOURCES = ROOT.resolve("src/test/resources");

	/** JDK 7's rt.jar: the class library the baseline and the paper used. */
	static String jdk7rt() {
		String rt = System.getProperty("varj.jdk7rt");
		assertTrue(rt != null && new File(rt).isFile(), "JDK 7 rt.jar not found: " + rt);
		return rt;
	}

	/** The JDK running the tests (for JDK 8, java.home is its jre/ directory). */
	static Path jdkHome() {
		Path home = Paths.get(System.getProperty("java.home"));
		return home.getFileName().toString().equals("jre") ? home.getParent() : home;
	}

	/**
	 * Runs ui.TOOL ARGS... in a new JVM from workDir, analyzing against JDK 7's
	 * class library, and asserts that it succeeds. Each tool gets its own JVM:
	 * the analysis settings are global, and the tools call System.exit.
	 */
	static void runTool(Path workDir, Path logDir, List<String> toolAndArgs)
			throws IOException, InterruptedException {
		String tool = toolAndArgs.get(0);
		List<String> cmd = new ArrayList<>();
		cmd.add(jdkHome().resolve("bin").resolve("java").toString());
		cmd.addAll(Arrays.asList("-ea", "-cp", System.getProperty("java.class.path"), "ui." + tool));
		if (!tool.equals("TexTable")) {
			cmd.addAll(Arrays.asList("-j", "-bootclasspath", "-j", jdk7rt()));
		}
		cmd.addAll(toolAndArgs.subList(1, toolAndArgs.size()));
		Path log = Files.createTempFile(logDir, tool, ".log");
		Process p = new ProcessBuilder(cmd).directory(workDir.toFile())
			.redirectErrorStream(true).redirectOutput(log.toFile()).start();
		assertEquals(0, p.waitFor(), "ui." + String.join(" ", toolAndArgs) + " failed:\n" + read(log));
	}

	/** The javac errors in the .java files under dir, as "path:line: message". */
	static List<String> javacErrors(Path dir, Path classesDir, List<String> options) throws IOException {
		JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
		DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
		try (StandardJavaFileManager fm = javac.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
			List<File> files;
			try (Stream<Path> s = Files.walk(dir)) {
				files = s.filter(f -> f.toString().endsWith(".java")).map(Path::toFile).collect(Collectors.toList());
			}
			// Keep type-checking after syntax errors (javac 8 and 9+ spellings; unknown -XD keys are ignored).
			List<String> opts = new ArrayList<>(Arrays.asList("-nowarn", "-XDshouldStopPolicyIfError=FLOW",
				"-XDshould-stop.ifError=FLOW", "-d", classesDir.toString()));
			opts.addAll(options);
			javac.getTask(null, fm, diagnostics, opts, null, fm.getJavaFileObjectsFromFiles(files)).call();
		}
		TreeSet<String> errors = new TreeSet<>();
		for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
			if (d.getKind() == Diagnostic.Kind.ERROR) {
				String file = d.getSource() == null ? "?" : dir.relativize(Paths.get(d.getSource().toUri())).toString();
				errors.add(file + ":" + d.getLineNumber() + ": " + d.getMessage(Locale.ROOT).split("\n")[0]);
			}
		}
		return new ArrayList<>(errors);
	}

	static List<String> sortedLines(Path f) throws IOException {
		List<String> lines = new ArrayList<>(Files.readAllLines(f, StandardCharsets.UTF_8));
		lines.removeIf(String::isEmpty);
		Collections.sort(lines);
		return lines;
	}

	static String read(Path f) throws IOException {
		return new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
	}
}
