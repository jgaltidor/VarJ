package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Rewrites that VarJ used to make but that broke compilation, each reduced
 * from a library in the paper or found in code review
 * (src/test/resources/knownissues/, docs/known-unsafe-rewrites.md). All are
 * fixed: the rewritten examples must compile, and the other tests here check
 * that the rewrites stay as intended. If a new unsafe rewrite is found, add
 * its reduced example here with the javac errors it causes until it's fixed,
 * and explain it in docs/known-unsafe-rewrites.md and
 * experiments/explained-differences.md.
 *
 * Like the experiment harness, the sources are compiled as Java 6 against
 * JDK 7's class library.
 */
class UnsafeRewriteRegressionTest
{
	@TempDir
	Path out;

	/** expectedErrors: the javac errors expected in the rewritten sources, as
	 *  "path:line: phrase" separated by ";" (message wording varies between
	 *  JDKs), or empty. See docs/known-unsafe-rewrites.md. */
	@ParameterizedTest(name = "{0} {1}")
	@CsvSource(delimiter = '|', value = {
		// From jpaul's ConstraintSystem: "? extends E[]" broke indexing the value
		// directly. Fixed; arrayIndexKeepsTypeArgumentFixed checks the rewrites.
		"arraycapture | sig    | ",
		"arraycapture | bodies | ",
		// From Guava's Predicates.equalTo: the conditional expression's type.
		// Fixed; conditionalBranchesKeepTheirTypes checks the rewrites.
		"conditional  | sig    | ",
		"conditional  | bodies | ",
		// From Guava's Futures.compose: overload resolution became ambiguous.
		// Fixed; overloadsKeepTheMoreSpecificFixed checks the rewrites.
		"overload     | sig    | ",
		"overload     | bodies | ",
		// Overloads and overrides outside the host type's member subtypes, and
		// constructor overloads (code review, 2026-12-01). Fixed;
		// overloadsAndOverridesInEveryScope checks the rewrites.
		"scopes       | sig    | ",
		"scopes       | bodies | ",
		// Overloads that never take the same arguments don't compete
		// (primitiveOverloadsDontCompete checks the rewrites).
		"primitive    | sig    | ",
		"primitive    | bodies | ",
		// The overload rule's design cases (overloadRuleKeepsTheLeastSpecific
		// checks the rewrites).
		"overloadrule | sig    | ",
		"overloadrule | bodies | ",
		// From JScience's Interpolator.Linear: an override VarJ missed when the
		// erasures differ. Fixed; overridesGetTheSameRewrite checks the rewrites.
		"bridge       | sig    | ",
		"bridge       | bodies | ",
		// A nested class's private members used from enclosing and sibling
		// classes (code review, 2026-12-04). Fixed;
		// privateMembersUsedAnywhereInTheTopLevelClass checks the rewrites.
		"nestedprivate | sig    | ",
		"nestedprivate | bodies | ",
		// Varargs overloads: the overload rule didn't see varargs methods as
		// varargs (2026-12-04). Fixed; varargsOverloads checks the rewrites.
		"varargs      | sig    | ",
		"varargs      | bodies | ",
		// Variables declared together share their type (2026-12-04). Fixed;
		// declaredTogetherChangeTogether checks the rewrites.
		"shareddecl   | sig    | ",
		"shareddecl   | bodies | ",
		// A parameter used in parentheses as a qualifier, (p).m() (2026-12-05).
		// Fixed; parenthesizedQualifiers checks the rewrites.
		"parens       | sig    | ",
		"parens       | bodies | ",
		// Not an unsafe rewrite: an enhanced for's collection doesn't flow to its
		// loop variable (2026-12-05); enhancedForElements checks the rewrites.
		"enhancedfor  | sig    | ",
		"enhancedfor  | bodies | ",
		// A value passed to a parameter whose type is a type variable became a
		// nested type argument of the call's result (2026-12-06). Fixed;
		// typeVariableParametersKeepTheirTypes checks the rewrites.
		"typevarparams | sig    | ",
		"typevarparams | bodies | ",
		// Why only the least specific overload's parameters change: the
		// overload rule's motivating example (issue 3).
		"overloadtakeover | sig    | ",
		"overloadtakeover | bodies | ",
		// Java 8–11 features (2026-12-06; issue 11): lambdas, method references
		// and var locals, analyzed against JDK 8's class library. Fixed;
		// lambdasKeepTheirTypes and the next two tests check the rewrites.
		"lambdas      | sig    | ",
		"lambdas      | bodies | ",
		"methodrefs   | sig    | ",
		"methodrefs   | bodies | ",
		"varlocals    | sig    | ",
		"varlocals    | bodies | ",
		// A value stored into an array element, a[i] = v (2026-12-07; issue 12).
		// Fixed; arrayElementStoresFitTheElementType checks the rewrites.
		"arraystore   | sig    | ",
		"arraystore   | bodies | ",
		// A functional interface's method, implemented by a lambda or a method
		// reference (2026-12-07; issue 13). Fixed;
		// functionalInterfaceMethodsKeepTheirParameters checks the rewrites.
		"functionalmethods | sig    | ",
		"functionalmethods | bodies | ",
		// A generic method's call passed to another generic call, inferred
		// together under Java 8 (2026-12-07; issue 14). Fixed;
		// nestedInferenceKeepsTheInnerReturn checks the rewrites.
		"nestedinference | sig    | ",
		"nestedinference | bodies | ",
		// Arguments after position n-1 in a variable arity invocation
		// (2026-12-08; issue 15). Fixed; varargsArgumentsFlowToTheVarargsParameter
		// checks the rewrites.
		"varargsarguments | sig    | ",
		"varargsarguments | bodies | ",
		// A file ExtendJ can't parse: Java 8's type annotations in type
		// arguments (2026-12-08; issue 16). Fixed;
		// filesThatDontParseKeepTheirTypes checks the rewrites.
		"parseerrors  | sig    | ",
		"parseerrors  | bodies | ",
		// An enum constant's arguments (2026-12-11; issue 17). Fixed;
		// enumConstantArgumentsFlowToTheConstructor checks the rewrites.
		"enumconstants | sig    | ",
		"enumconstants | bodies | ",
		// Arguments of an instance creation with a class body (2026-12-11;
		// issue 18). Fixed; anonymousClassArgumentsFlowToTheCalledConstructor
		// checks the rewrites.
		"anonymousarguments | sig    | ",
		"anonymousarguments | bodies | ",
	})
	void rewriteThenCompile(String input, String mode, String expectedErrors) throws Exception {
		Path rewritten = rewrite(input, mode);
		List<String> errors = javacErrors(input, rewritten);
		String[] expected = expectedErrors == null ? new String[0] : expectedErrors.split(";");
		assertEquals(expected.length, errors.size(), "javac errors in the rewritten sources: " + errors);
		for (int i = 0; i < expected.length; i++) {
			String location = expected[i].trim().substring(0, expected[i].trim().indexOf(": ") + 2);
			String phrase = expected[i].trim().substring(location.length());
			assertTrue(errors.get(i).startsWith(location) && errors.get(i).contains(phrase),
				"expected an error at " + location + "containing \"" + phrase + "\"; got " + errors);
		}
	}

	/**
	 * The array fix keeps V fixed only where the value is indexed directly
	 * (method result, field, field then a call on the element); a value read
	 * through a local variable, or only for .length, still gets "? extends".
	 */
	@Test
	void arrayIndexKeepsTypeArgumentFixed() throws Exception {
		rewrite("arraycapture", "bodies");
		assertEquals(Arrays.asList(
			"22: Table<? super String, int[]>",
			"26: Table<? super String, Integer[]>",
			"30: Table<? super String, Number[]>",
			"42: Table<? super String, ? extends Integer[]>",
			"47: Table<? super String, ? extends Integer[]>"), edits());
	}

	/**
	 * The conditional fix keeps the declarations whose types determine a
	 * conditional branch's type (isNull's return, choose's parameter p,
	 * alwaysFalse's return in a nested conditional, the field) and still
	 * generalizes the others, including the methods returning the conditional.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void conditionalBranchesKeepTheirTypes(String mode) throws Exception {
		rewrite("conditional", mode);
		assertEquals(Arrays.asList(
			"25: Pred<? super T>",
			"32: Pred<? super T>",
			"43: Pred<? super T>",
			"51: Pred<? super String>"), edits());
	}

	/**
	 * The overload fix keeps compose(LFut<I>, ...)'s parameter fixed (its
	 * return type and the other declarations still change).
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void overloadsKeepTheMoreSpecificFixed(String mode) throws Exception {
		rewrite("overload", mode);
		assertEquals(Arrays.asList(
			"20: Future<? extends T>",
			"23: Future<? extends O>",
			"32: LFut<? extends O>"), edits());
	}

	/**
	 * Only the least specific overload changes (steal(Future<Number>)); generic
	 * overload pairs, which ExtendJ can't compare, keep both fixed; methods of
	 * different arity don't compete. callSame's argument f stays fixed because
	 * ExtendJ can't resolve the call it's passed to (UnresolvedCalls.jrag).
	 */
	@Test
	void overloadRuleKeepsTheLeastSpecific() throws Exception {
		rewrite("overloadrule", "sig");
		assertEquals(Arrays.asList(
			"17: Future<? extends Number>",
			"19: Future<? extends Number>"), edits());
		rewrite("overloadrule", "bodies");
		assertEquals(Arrays.asList(
			"17: Future<? extends Number>",
			"19: Future<? extends Number>",
			"47: List<? extends Number>",
			"48: List<? extends Number>"), edits());
	}

	/**
	 * Each interface method and its implementation get the same rewrite,
	 * including when their parameter types erase differently (bounded type
	 * variable, concrete type argument).
	 */
	@Test
	void overridesGetTheSameRewrite() throws Exception {
		rewrite("bridge", "bodies");
		assertEquals(Arrays.asList(
			"12: List<? super P>",
			"17: List<? super T>",
			"21: List<? super P>",
			"26: List<? super String>",
			"30: List<? super P>",
			"35: List<? super T>"), edits());
	}

	/**
	 * Methods overloaded or overridden in anonymous and local classes, or
	 * overloaded through an intersection-bounded type variable, stay fixed;
	 * so do constructors where neither is more specific. Only the less specific
	 * Ctor2 constructor (and the argument passed to it) changes.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void overloadsAndOverridesInEveryScope(String mode) throws Exception {
		rewrite("scopes", mode);
		assertEquals(Arrays.asList(
			"67: Src<? extends Number>",
			"69: Src<? extends Number>"), edits());
	}

	/**
	 * A primitive parameter doesn't compete with a reference type its box class
	 * isn't a subtype of (int vs Dst, Src), so those overloads are generalized;
	 * int vs Comparable<Integer> competes (boxing), so c stays fixed.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void primitiveOverloadsDontCompete(String mode) throws Exception {
		rewrite("primitive", mode);
		assertEquals(Arrays.asList(
			"14: Dst<? super Number>",
			"16: Dst<? super Number>",
			"19: Src<? extends Number>",
			"25: Dst<? super Number>",
			"25: Src<? extends Number>"), edits());
	}

	/**
	 * A varargs method never beats a fixed-arity one: the fixed-arity m stays
	 * fixed, or m(ints, ints) would move to it from the varargs m. A
	 * fixed-arity method beats a varargs one, so the varargs n's first
	 * parameter is generalized; between two varargs methods, the more specific
	 * one's competitor (v with Iterable) is.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void varargsOverloads(String mode) throws Exception {
		rewrite("varargs", mode);
		assertEquals(Arrays.asList(
			"22: Iterator<? extends Number>",
			"28: Iterator<? extends Number>"), edits());
	}

	/**
	 * a can't change (List.add), so b, declared with it, can't either, nor
	 * other, which flows to b; c and d both can, so they change together
	 * (one edit, listed once per variable). Fields p and q likewise stay
	 * fixed.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void declaredTogetherChangeTogether(String mode) throws Exception {
		rewrite("shareddecl", mode);
		java.util.List<String> expected = new ArrayList<>(Arrays.asList(
			"19: Iterator<? extends Number>",
			"19: Iterator<? extends Number>",
			"20: Iterator<? extends Number>",
			"20: Iterator<? extends Number>"));
		if (mode.equals("bodies")) {
			expected.add(0, "12: List<? super Iterator<Number>>"); // f's all: only add is called
		}
		assertEquals(expected, edits());
	}

	/**
	 * Node's and Leaf's private members are used through other instances from
	 * an enclosing class and from a sibling two levels out, so in signature
	 * analysis their K is invariant and fill and fillLeaf stay fixed; Box's
	 * private member is used only through "this", so Box's K is still
	 * covariant. Method-body analysis sees that fill and fillLeaf only write,
	 * so it gives them "? super String", which compiles.
	 */
	@Test
	void privateMembersUsedAnywhereInTheTopLevelClass() throws Exception {
		rewrite("nestedprivate", "sig");
		assertEquals(Arrays.asList(
			"43: Box<? extends String>"), edits());
		rewrite("nestedprivate", "bodies");
		assertEquals(Arrays.asList(
			"18: Node<? super String>",
			"30: Leaf<? super String>",
			"43: Box<? extends String>"), edits());
	}

	/**
	 * Method-body analysis sees the uses of a parameter in parentheses, (p).m(),
	 * (p).f and for (x : (p)), as it sees p.m(), p.f and for (x : p): each
	 * parameter gets the wildcard its uses allow, not "?".
	 */
	@Test
	void parenthesizedQualifiers() throws Exception {
		rewrite("parens", "bodies");
		assertEquals(Arrays.asList(
			"10: List<? super Number>",
			"15: Box<? extends Number>",
			"20: Box<? super Number>",
			"25: List<? extends Number>"), edits());
	}

	/**
	 * An enhanced for's loop variable receives an element of the collection, so
	 * iterating over a parameter bounds it only by the iterator() call, also in
	 * parentheses; a parameter also assigned to a list it adds to keeps its type.
	 * Signature analysis changes nothing.
	 */
	@Test
	void enhancedForElements() throws Exception {
		rewrite("enhancedfor", "bodies");
		assertEquals(Arrays.asList(
			"11: List<? extends Box<Number>>",
			"20: List<? extends Box<Number>>"), edits());
	}

	/**
	 * Arguments passed to a parameter whose type is a type variable keep their
	 * types: s, inner, a, b and c (lines 29, 35, 43, 45, 50) aren't rewritten,
	 * though Box is covariant. The destinations still change at their top level,
	 * and parameters with T inside a type argument (rebox, copy, sinkOf) still
	 * change, as do their arguments. With --bodies, take's parameter becomes
	 * Box<?> (take doesn't use it).
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void typeVariableParametersKeepTheirTypes(String mode) throws Exception {
		rewrite("typevarparams", mode);
		List<String> expected = new ArrayList<>(Arrays.asList(
			"28: Box<? extends T>",
			"30: Box<? extends Box<String>>",
			"31: Box<? extends Box<String>>",
			"36: Box<? extends Box<String>>",
			"37: Box<? extends Box<String>>",
			"44: Box<? extends Box<String>>",
			"46: Box<? extends Box<String>>",
			"58: Box<? extends T>",
			"59: Box<? extends String>",
			"60: Box<? extends T>",
			"61: Src<? extends String>",
			"61: Box<? extends String>",
			"62: Sink<? super T>",
			"62: Src<? extends T>",
			"63: Src<? extends String>",
			"63: Sink<? super String>"));
		if (mode.equals("bodies")) {
			expected.set(2, "31: Box<?>");
			expected.remove("62: Src<? extends T>"); // sinkOf doesn't use src
			expected.remove("63: Src<? extends String>");
		}
		assertEquals(expected, edits());
	}

	/**
	 * The declarations that determine a lambda's target type or the types of
	 * its results keep their types: result's x, blockResult's y and its return,
	 * replace's b and l, and target's size. result's return and plain's
	 * parameter, which no lambda reads, still change.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void lambdasKeepTheirTypes(String mode) throws Exception {
		rewrite("lambdas", mode);
		assertEquals(Arrays.asList(
			"15: Src<? extends Box<String>>",
			"41: Box<? extends String>"), edits());
	}

	/**
	 * A method reference's method (boxed's return, size's parameter), target
	 * type (supplier's, sizer's and getter's returns) and qualifier (getter's
	 * q) keep their types: nothing changes.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void methodReferencesKeepTheirTypes(String mode) throws Exception {
		rewrite("methodrefs", mode);
		assertEquals(Collections.emptyList(), edits());
	}

	/**
	 * What determines a var local's type keeps its type: field (read's b),
	 * boxes (loop's b), p (local's q). A var local's type isn't written, so
	 * nothing changes.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void varLocalsInitializersKeepTheirTypes(String mode) throws Exception {
		rewrite("varlocals", mode);
		assertEquals(Collections.emptyList(), edits());
	}

	/**
	 * A value stored into an array element keeps a type the element type
	 * accepts: with --bodies the Map parameters keep their V, and in both
	 * analyses the Box parameters stored into fixed, into an array cast from
	 * Object, or into a conditional's array keep their types. Only local's b
	 * changes, along with the local array it's stored into.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void arrayElementStoresFitTheElementType(String mode) throws Exception {
		rewrite("arraystore", mode);
		assertEquals(Arrays.asList(
			"34: Box<? extends Number>",
			"34: Box<? extends Number>[]"), edits());
	}

	/**
	 * The parameters of the methods lambdas and method references implement
	 * keep their types: Listener.on (and Printer.on, which overrides it),
	 * Named.on, Factory.make, Left.on and Right.on. Maker.make's return still
	 * changes.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void functionalInterfaceMethodsKeepTheirParameters(String mode) throws Exception {
		rewrite("functionalmethods", mode);
		assertEquals(Arrays.asList("85: Box<? extends T>"), edits());
	}

	/**
	 * The returns of generic methods called as arguments of calls that infer
	 * their type arguments keep their types: lists, pair, parens, diamond and
	 * box. A call with type arguments (explicit), a return type that doesn't
	 * mention the method's type parameters (fixed) and a call passed to a
	 * method that isn't generic (plain) still change.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void nestedInferenceKeepsTheInnerReturn(String mode) throws Exception {
		rewrite("nestedinference", mode);
		assertEquals(Arrays.asList(
			"74: Src<? extends List<V>>",
			"84: Src<? extends List<String>>",
			"94: Src<? extends List<V>>"), edits());
	}

	/**
	 * Every argument from position n-1 on in a variable arity invocation
	 * flows to the varargs parameter, so callFirst's b and c, callLead's b and
	 * c, and the arguments of new and super() keep their types. lead's fixed
	 * parameter x, and the a passed to it, are still generalized.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void varargsArgumentsFlowToTheVarargsParameter(String mode) throws Exception {
		rewrite("varargsarguments", mode);
		assertEquals(Arrays.asList(
			"23: Source<? extends Object>",
			"24: Source<? extends Object>"), edits());
	}

	/**
	 * No declaration in a file with syntax errors is generalized
	 * (Annotated.java, whose type annotations ExtendJ can't parse), nor one
	 * that flows to it (Clean.passes); Clean.alone still is.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void filesThatDontParseKeepTheirTypes(String mode) throws Exception {
		rewrite("parseerrors", mode);
		assertEquals(Arrays.asList("8: Iterator<? extends String>"), edits());
	}

	/**
	 * An enum constant's arguments flow to the enum's constructor: PLAIN,
	 * BODY, FIRST and SECOND keep their types; FREE and Free's parameter,
	 * which can change together, are generalized.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void enumConstantArgumentsFlowToTheConstructor(String mode) throws Exception {
		rewrite("enumconstants", mode);
		assertEquals(Arrays.asList(
			"32: Source<? extends Number>",
			"63: Source<? extends Number>"), edits());
	}

	/**
	 * An argument of new C(x) { ... } flows to the constructor of C the
	 * anonymous class calls: PLAIN, MANY_A, MANY_B and BOXED keep their
	 * types; FREE and Free's parameter, and Box's parameter, are generalized.
	 */
	@ParameterizedTest(name = "{0}")
	@CsvSource({"sig", "bodies"})
	void anonymousClassArgumentsFlowToTheCalledConstructor(String mode) throws Exception {
		rewrite("anonymousarguments", mode);
		assertEquals(Arrays.asList(
			"30: Source<? extends Number>",
			"46: Source<? extends T>",
			"56: Source<? extends Number>"), edits());
	}

	/** The rewrites in the -m file, as "line: new type", by line. */
	private List<String> edits() throws Exception {
		List<String> edits = new ArrayList<>();
		for (String line : TestSupport.sortedLines(out.resolve("log.txt"))) {
			String[] f = line.split("\\|");
			if (!f[1].equals("-1")) {
				edits.add(f[1] + ": " + f[6]);
			}
		}
		Collections.sort(edits, (a, b) -> Integer.parseInt(a.split(":")[0]) - Integer.parseInt(b.split(":")[0]));
		return edits;
	}

	private static final List<String> JAVAC_OPTIONS = Arrays.asList("-source", "1.6", "-target", "1.6",
		"-bootclasspath", TestSupport.jdk7rt());

	/** The inputs that use Java 8 features, analyzed against JDK 8's class library. */
	private static final List<String> JAVA8_INPUTS = Arrays.asList("lambdas", "methodrefs", "varlocals",
		"functionalmethods", "nestedinference", "parseerrors");

	/**
	 * javac's errors in an input's sources: as Java 6 against JDK 7's class
	 * library, except typevarparams (its diamond: Java 7), lambdas,
	 * methodrefs, functionalmethods, nestedinference and parseerrors (Java 8, with the
	 * tests' JDK 8), and varlocals (Java 11, with
	 * the JDK running Gradle).
	 */
	private List<String> javacErrors(String input, Path dir) throws Exception {
		Path classes = Files.createTempDirectory(out, "classes");
		if (input.equals("varlocals")) {
			return TestSupport.newJavacErrors(dir, classes);
		}
		List<String> options = JAVAC_OPTIONS;
		if (input.equals("typevarparams")) {
			options = Arrays.asList("-source", "1.7", "-target", "1.7", "-bootclasspath", TestSupport.jdk7rt());
		} else if (JAVA8_INPUTS.contains(input)) {
			options = Arrays.asList("-source", "1.8", "-target", "1.8");
		}
		return TestSupport.javacErrors(dir, classes, options);
	}

	/** Checks that the input compiles, rewrites it, and returns the -d directory. */
	private Path rewrite(String input, String mode) throws Exception {
		Path inputs = TestSupport.RESOURCES.resolve("knownissues");
		assertEquals(Collections.emptyList(), javacErrors(input, inputs.resolve(input)),
			"the original doesn't compile");

		Path rewritten = Files.createTempDirectory(out, "rewritten");
		List<String> args = Arrays.asList("RewriteAllSources", "-m", out.resolve("log.txt").toString(),
			"-d", rewritten.toString(), input);
		if (mode.equals("bodies")) {
			args = new java.util.ArrayList<>(args);
			args.add(1, "--bodies");
		}
		TestSupport.runTool(inputs, out, args,
			JAVA8_INPUTS.contains(input) ? TestSupport.jdk8rt() : TestSupport.jdk7rt());
		return rewritten;
	}
}
