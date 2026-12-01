package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.Parameters;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import backend.Val;
import org.extendj.ast.ASTNode;
import org.extendj.ast.DVar;
import org.extendj.ast.Program;
import org.extendj.ast.SimpleSet;
import org.extendj.ast.TypeDecl;
import org.extendj.ast.VVar;

/**
 * Prints the inferred definition-site variance of each type parameter of the
 * given types (`varj variance`; see ui.Varj), e.g.
 *
 * <pre>
 * $ varj variance java.util.Iterator
 * java.util.Iterator&lt;E&gt;
 *   E: + (covariant)
 * </pre>
 *
 * The arguments are type names and, optionally, Java sources: an argument that
 * names an existing file or directory, or ends in .java, is a source, and any
 * other is a fully qualified type name (nested types with dots, e.g.
 * java.util.Map.Entry). A type is looked up in the sources, then in the class
 * library and -cp.
 */
@Parameters(commandDescription = "Print the inferred variance (+, -, o or *) of each "
	+ "type parameter of the given types")
public class ShowVariance extends BaseCLParser
{
	@Parameter(description = "TYPE... [PATH...]: fully qualified type names (e.g. "
		+ "java.util.Iterator), then the Java sources that define them, if any")
	protected List<String> args = new ArrayList<>();

	private final List<String> typeNames = new ArrayList<>();
	private final List<String> sourcePaths = new ArrayList<>();

	@Override
	protected boolean optionsAreOK() {
		for (String arg : args) {
			if (arg.startsWith("-")) {
				System.err.println("Unknown option: " + arg);
				return false;
			} else if (new File(arg).exists()) {
				sourcePaths.add(arg);
			} else if (arg.endsWith(".java") || arg.contains(File.separator)) {
				System.err.println("No such file or directory: " + arg);
				return false;
			} else {
				typeNames.add(arg);
			}
		}
		if (typeNames.isEmpty()) {
			System.err.println("No type names are given, e.g. varj variance java.util.Iterator");
			return false;
		}
		return true;
	}

	/** The type with this fully qualified name, or null. Nested types are
	 *  separated by dots too: tries the longest package name first. */
	static TypeDecl lookup(Program program, String name) {
		List<String> parts = Arrays.asList(name.split("\\."));
		for (int i = parts.size() - 1; i >= 0; i--) {
			TypeDecl type = program.lookupType(String.join(".", parts.subList(0, i)), parts.get(i));
			if (type.isUnknown()) {
				continue;
			}
			for (int j = i + 1; j < parts.size() && type != null; j++) {
				SimpleSet<TypeDecl> members = type.memberTypes(parts.get(j));
				type = members.isSingleton() ? members.singletonValue() : null;
			}
			if (type != null) {
				return type;
			}
		}
		return null;
	}

	static String describe(Val v) {
		switch (v) {
			case COVARIANT: return "covariant";
			case CONTRAVARIANT: return "contravariant";
			case BIVARIANT: return "bivariant";
			default: return "invariant";
		}
	}

	/** Prints each type's variances; returns false if a type wasn't found. */
	private boolean printVariances(Program program) {
		boolean allFound = true;
		for (String name : typeNames) {
			TypeDecl type = lookup(program, name);
			if (type == null) {
				List<String> places = new ArrayList<>();
				if (!sourcePaths.isEmpty()) places.add("the sources given");
				if (!classpath.isEmpty()) places.add("-cp");
				String last = "the class library";
				System.err.println("No type named " + name + " (looked in "
					+ (places.isEmpty() ? last : String.join(", ", places) + " and " + last) + ")"
					+ (name.contains(".") ? "" : ". Give its fully qualified name, e.g. java.util.Iterator."));
				allFound = false;
				continue;
			}
			List<DVar> dvars = type.typeParamDVars();
			if (dvars.isEmpty()) {
				System.out.println(type.fullName() + " has no type parameters");
				continue;
			}
			program.evaluateVariances(new LinkedHashSet<VVar>(dvars));
			List<String> params = new ArrayList<>();
			for (DVar d : dvars) {
				params.add(d.getTypeVariable().name());
			}
			System.out.println(type.fullName() + "<" + String.join(", ", params) + ">");
			for (DVar d : dvars) {
				Val v = d.eval().getVal();
				System.out.println("  " + d.getTypeVariable().name() + ": " + v + " (" + describe(v) + ")");
			}
		}
		return allFound;
	}

	/** Prints the variances, after the arguments were parsed and checked;
	 *  exits with status 1 if a type wasn't found. */
	public void run() throws IOException {
		// ExtendJ needs at least one source file: without sources, an empty one.
		List<String> inputs = sourcePaths;
		if (inputs.isEmpty()) {
			Path empty = Files.createTempFile("varj-no-sources", ".java");
			empty.toFile().deleteOnExit();
			inputs = Arrays.asList(empty.toString());
		}
		List<String> compiled = inputs;
		boolean[] allFound = {true};
		runExplainingFailures(() -> {
			Program program = buildAnalysisSettings(compiled).compile().getProgram();
			if (ASTNode.settings().hadCompileErrors()) {
				System.err.println("Warning: the compiler reported errors (above), so some variances may be "
					+ "inferred from incomplete code. If types are missing, pass your dependencies with -cp.");
			}
			allFound[0] = printVariances(program);
		});
		if (!allFound[0]) {
			System.exit(1);
		}
	}

	public static void main(String[] argv) throws IOException {
		ShowVariance cli = new ShowVariance();
		JCommander jc = new JCommander(cli);
		jc.setProgramName("varj variance");
		cli.setJCommander(jc).parseArgs(argv);
		cli.run();
	}
}
