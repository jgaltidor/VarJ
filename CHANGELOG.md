# Changelog

All notable changes to VarJ are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and VarJ follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html) from 1.0.0 on. For VarJ, the public interface is the `varj` command line and its output formats: the rewritten sources, the modification log, and the `varj variance` and `InferStats` output. Changes to inferred variances or rewrites that fix analysis bugs are listed under **Fixed** and explained in `experiments/explained-differences.md`.

Versions before 1.0.0 are only in git: the `VarLang_0_1` to `VarLang_0_15` tags (2012 to 2014, before the tool was renamed VarJ), `VarJ-oopsla14-aec` (the version the OOPSLA 2014 artifact evaluation saw), and `VarJ-pre-modernization` (the 2014 code with a README, license and setup instructions, 2026-11-29).

## [Unreleased]

## [1.0.1] - 2026-12-11

### Fixed
- An enum constant's arguments, `ONE(x)`, flow to the parameters of the enum's constructor, as `new E(x)`'s do (varargs, and constants with a class body, included); they flowed nowhere, so a declaration passed there could be generalized past what the parameter accepts (unsafe rewrite 17) ([#45]).
- An argument of an instance creation with a class body, `new C(x) { ... }`, flows to the parameter of the constructor of `C` the anonymous class calls; it flowed to the anonymous class's generated constructor, which the analysis doesn't visit, so it could be generalized past what the parameter accepts (unsafe rewrite 18).

### Changed
- CI's `ci` job passes when every other job passed or was skipped, and `main`'s ruleset requires it before a merge. Changes to docs alone now skip CI's jobs, not the whole workflow, so the check still reports.
- The README points to wildj, VarJ's analysis reimplemented on Eclipse JDT for current Java, and wildj-ide, its Eclipse plugin.

## [1.0.0] - 2026-12-08

The modernized VarJ: the 2014 analysis on the ExtendJ compiler, with a Gradle build, a devcontainer, a `varj` command, tests and CI. The roadmap (`docs/roadmap.md`) has the plan and the decisions behind it; each change below links to its pull request.

### Changed

- **Ported from JastAddJ R9401 to [ExtendJ](https://extendj.org)** (its `java11` module, pinned as the `extendj/` git submodule), so VarJ reads Java up to 11 and runs on JDK 8 through 21. Replacements for removed JastAddJ APIs are in `src/main/jastadd/ExtendJCompat.jrag` ([#2], [#4]).
- **Gradle build** replaces Ant, with the standard source layout (`src/main/jastadd/`, `src/main/java/`, `src/test/`). Gradle runs on JDK 17 to 24 and compiles with a JDK 8 toolchain ([#3]).
- **The command-line tools are in Java**, not Scala. JCommander and Gson come from Maven; the vendored libraries (`src/3rd_party_libs/`) are gone ([#5]).
- **The analysis is evaluated in phases after compilation** (`PhasedEvaluation.jrag`). This fixes JastAdd 2.3's per-iteration caching inside circular attributes and made the analysis about 4 times faster ([#7]). The attribute audit then made it about 25 times faster again: all the paper's libraries run in under a minute, down from 16 minutes ([#12]).
- **Each declaration is counted once** in the statistics, so the numbers differ from the paper's; see `experiments/explained-differences.md` ([#7]).
- The README is rewritten for users ([#8]).
- The README says what VarJ refactors well: its rules and tests cover the features of Java 7 and older; it reads Java 8 to 11 but has no rules for lambdas, method references, Java 8's type inference or `var` ([#34]).
- **Method-body analysis: an enhanced `for`'s collection doesn't flow to its loop variable.** A parameter iterated by `for (E x : p)` is bounded only by the implicit `iterator()` call; it was also compared with the loop variable's type, which kept its type arguments as written, though the loop variable receives an element, not `p`. JPaul gets 8 more rewrites with `--bodies` (`experiments/explained-differences.md`, section 9) ([#33]).
- Gson 2.15.0 (from 2.11.0) and, for the tests, JUnit 5.14.5 (from 5.10.5) ([#17], [#18]).

### Added

- **`varj` command** (`build/install/varj/bin/varj`, from `./gradlew installDist`):
  - `varj rewrite PATH...`, the default, so `varj src/` works: writes rewritten copies to `varj-out/` with paths relative to each input. It refuses an output directory that isn't empty (unless `--force`) or that contains an input. It also has `--dry-run`, `-cp`, `--bootclasspath`, a summary with the `diff` command to run, and clear messages for option errors, compile errors and analysis failures ([#13], [#15]).
  - `varj variance TYPE... [PATH...]` prints each type parameter's inferred variance, for library types (`varj variance java.util.Iterator`) or types in the given sources ([#15]).
- `examples/` and `scripts/demo.sh`, a demonstration and smoke test of `varj` ([#13]).
- `examples/app/` and `scripts/demo-app.sh`: a small program with a `main` method, compiled and run before and after `varj` rewrites it (the output is the same), and client code that javac rejects against the original program and that compiles and runs against the rewritten one ([#21]).
- **Devcontainer** with JDK 21, JDK 8 and JDK 7's `rt.jar` ([#6], [#14]).
- **Claude Code in the devcontainer**: the `claude` CLI, its VS Code extension, Node.js and `gh`, with the Claude Code and `gh` logins kept in volumes across rebuilds ([#23]).
- **Tests from VS Code's Test Explorer in the devcontainer**: `java.test.config` gives the tests run outside Gradle the system properties they need ([#23]).
- `tools/fetch-jdk7-rt.sh`: downloads JDK 7's `rt.jar`, the class library the paper analyzed against, checksum-pinned, with a fallback to the `jdk7-rt-mirror` GitHub release ([#6]). VarJ can also analyze against JDK 9+ class libraries.
- **Tests** (`./gradlew test`): the legacy `test.sh` as JUnit tests (`EndToEndTest`), the fixed unsafe rewrites (`UnsafeRewriteRegressionTest`), each paper library against a reference run (`LibraryRegressionTest`), and the command line (`CommandLineTest`, `ShowVarianceTest`) ([#7], [#12], [#13], [#15]).
- **Experiment harness** (`scripts/experiments.py`): runs VarJ on the paper's libraries (`experiments/libraries.json`) and compares the results with the paper's tables, the legacy tool's output and a reference run. The rewrite-then-compile check compares javac's errors before and after rewriting ([#7]).
- `experiments/baseline-legacy/` (the 2014 tool's output, rebuilt by `docker/legacy/run-baseline.sh`) and `experiments/baseline-extendj/` (the reference run) ([#1], [#7]).
- **CI** (`.github/workflows/test.yml`) runs `./gradlew test` on pull requests and pushes to `main` ([#11]), then both demo scripts ([#21]). It runs only for changes the tests depend on, not for changes to docs alone ([#27]).
- `scripts/build.sh`: fetches the ExtendJ submodule if it's missing, checks the JDK and builds. Gradle also fetches a missing submodule (for IDE imports) and downloads a missing JDK 8 (Foojay). IntelliJ, Eclipse and VS Code import the project ([#13], [#14], [#23]).
- This changelog, `DEVELOPMENT.md`, `.editorconfig`, `.gitattributes`, `.dockerignore` and a Dependabot configuration ([#16]).

### Fixed

- **Rewrites that didn't compile** (`docs/known-unsafe-rewrites.md`). The rewritten sources of every paper library now compile with no new errors:
  - `? extends E[]` on an array that the method indexes directly (JPaul) ([#9]).
  - Declarations whose types determine a conditional expression's type (Guava `Predicates.equalTo`) ([#10]).
  - Ambiguous overloads: a parameter of an overloaded method or constructor is generalized only if every competing overload is more specific (Guava `Futures.compose`) ([#10]).
  - Calls that ExtendJ can't resolve, which had no influence edges ([#10]).
  - Overrides missed when the erasures differ (JScience `Interpolator.Linear`) ([#10]).
  - Private members of nested classes used from enclosing classes: VarJ looked for uses through other instances only in the member's own class, but Java lets the whole top-level class use them, so a variance could come out too general (Apache `TreeBidiMap.Node`) ([#29]).
  - Varargs overloads: the overload rule didn't see varargs methods as varargs (ExtendJ's `isVariableArity()` is true only for its synthetic copies), so a fixed-arity method could be generalized past a varargs overload and take over its calls (`docs/known-unsafe-rewrites.md`, issue 7) ([#31]).
  - Variables declared together (`List<T> a, b;`) share one written type but were rewritten one at a time, so a rewrite of one changed the others; now they're rewritten together or not at all (issue 8). With these two fixes, results change in Apache, Guava and JScience (`experiments/explained-differences.md`, section 8) ([#31]).
  - Parameters used in parentheses: method-body analysis missed `(p).m()`, `(p).f` and `for (x : (p))` as uses of `p`, so the parameter's type argument could become `?` (issue 9). The libraries' results don't change ([#32]).
  - Values passed to a parameter whose type is a type variable: a generic method's or constructor's argument (`wrap(s)` with `<T> Box<T> wrap(T t)`, `new Box<>(s)`, `new Box<Box<String>>(s)`) could be generalized, putting its new wildcard inside the call's result type, where the destination's rewrite doesn't reach. Such parameters now keep their types in static methods and constructors, as in instance methods (issue 10). Apache, Guava and JPaul lose 4, 3 and 1 rewrites (`experiments/explained-differences.md`, section 10) ([#35]).
  - Code using Java 8–11 features: VarJ doesn't model lambdas, method references or `var`, so it could generalize a declaration whose type a lambda's result, a method reference's method or their target type depends on, and javac rejected the rewrite. Now it keeps the declarations these features read: a lambda's target type, results and explicit parameters, a method reference's target type, method and qualifier, and a `var` local's initializer (issue 11). `var` locals and lambda parameters are no longer counted as declarations in the stats. The libraries' results don't change ([#36]).
  - Values stored into array elements: `a[i] = p` didn't bound a parameter's type arguments in method-body analysis, because the destination's type is an array, so `p` could get a wildcard the element type doesn't accept; and the store's destination was taken from the left of a qualified name (`this` in `this.a[i]`), so it had no influence edge in either analysis. Now the destination is the indexed array's declaration, `p` is bounded by its element type, and a value stored into an array with no declaration (a cast, a conditional) keeps its type (issue 12). Apache's method-body results change: `TreeBidiMap.Node#K` becomes invariant, 4 rewrites fewer and 2 new (`experiments/explained-differences.md`, section 11) ([#37]).
  - Functional interface methods: a lambda or method reference implements its target type's method without a declaration of its own, so VarJ could generalize that method's parameters, and the lambda or reference no longer fit (an explicitly typed lambda's parameters must equal them, an implicitly typed one's body sees them, a referenced method must accept them). Now they keep their types; returns can still change (issue 13). The libraries' results don't change ([#38]).
  - Generic calls passed to generic calls: Java 8 infers a generic method's call together with the generic call it's an argument of, and javac can't do that once the inner method's return type has a wildcard (`take(lists())`, also in Java 5–7 code compiled as Java 8, such as `take2(pair(), "s")`). Now such a method's return keeps its type (issue 14). No rewrite in the paper's libraries changes; 6 returns in Apache and 9 in Guava go from rewritable to fixed, and the unit tests lose the 2 rewrites of `Lists.idItr` (`experiments/explained-differences.md`, section 12) ([#39]).
  - Arguments in a variable arity invocation: every argument from position n-1 on flows to the varargs parameter, for methods and constructors; those after position n-1 flowed nowhere and could be generalized past what the parameter accepts (unsafe rewrite 15) ([#40]).
  - Files that don't parse: no declaration in a source file with syntax errors is generalized, nor any that reaches one. ExtendJ can't parse Java 8's type annotations in type arguments, and VarJ rewrote the tree its error recovery made, dropping the annotation (unsafe rewrite 16) ([#41]).
- The rewrite-then-compile check read sources as ISO-8859-1 instead of UTF-8 and stopped type-checking after syntax errors, which hid errors ([#10]).
- A Gradle deprecation warning from `build.gradle` (the `exceptionFormat` assignment) ([#19]).
- **Compiler warnings in VarJ's own code**: Gson's deprecated `new JsonParser().parse(String)` is replaced with `JsonParser.parseString(String)`, which it calls, so parsing is unchanged; unused imports and an unused field are removed; and javac's `-Xlint:all` fall-through and `serialVersionUID` warnings are fixed without changing behavior. The warnings left are in `extendj/` and the generated compiler ([#23]).

### Removed

- The Ant build, `test.sh`, the per-library shell scripts, the vendored JastAddJ, and Scala. They're at the `VarJ-pre-modernization` tag ([#3], [#4], [#5], [#8]).

[Unreleased]: https://github.com/jgaltidor/VarJ/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/jgaltidor/VarJ/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/jgaltidor/VarJ/compare/VarJ-pre-modernization...v1.0.0
[#1]: https://github.com/jgaltidor/VarJ/pull/1
[#2]: https://github.com/jgaltidor/VarJ/pull/2
[#3]: https://github.com/jgaltidor/VarJ/pull/3
[#4]: https://github.com/jgaltidor/VarJ/pull/4
[#5]: https://github.com/jgaltidor/VarJ/pull/5
[#6]: https://github.com/jgaltidor/VarJ/pull/6
[#7]: https://github.com/jgaltidor/VarJ/pull/7
[#8]: https://github.com/jgaltidor/VarJ/pull/8
[#9]: https://github.com/jgaltidor/VarJ/pull/9
[#10]: https://github.com/jgaltidor/VarJ/pull/10
[#11]: https://github.com/jgaltidor/VarJ/pull/11
[#12]: https://github.com/jgaltidor/VarJ/pull/12
[#13]: https://github.com/jgaltidor/VarJ/pull/13
[#14]: https://github.com/jgaltidor/VarJ/pull/14
[#15]: https://github.com/jgaltidor/VarJ/pull/15
[#16]: https://github.com/jgaltidor/VarJ/pull/16
[#17]: https://github.com/jgaltidor/VarJ/pull/17
[#18]: https://github.com/jgaltidor/VarJ/pull/18
[#19]: https://github.com/jgaltidor/VarJ/pull/19
[#21]: https://github.com/jgaltidor/VarJ/pull/21
[#23]: https://github.com/jgaltidor/VarJ/pull/23
[#27]: https://github.com/jgaltidor/VarJ/pull/27
[#29]: https://github.com/jgaltidor/VarJ/pull/29
[#31]: https://github.com/jgaltidor/VarJ/pull/31
[#32]: https://github.com/jgaltidor/VarJ/pull/32
[#33]: https://github.com/jgaltidor/VarJ/pull/33
[#34]: https://github.com/jgaltidor/VarJ/pull/34
[#35]: https://github.com/jgaltidor/VarJ/pull/35
[#36]: https://github.com/jgaltidor/VarJ/pull/36
[#37]: https://github.com/jgaltidor/VarJ/pull/37
[#38]: https://github.com/jgaltidor/VarJ/pull/38
[#39]: https://github.com/jgaltidor/VarJ/pull/39
[#40]: https://github.com/jgaltidor/VarJ/pull/40
[#41]: https://github.com/jgaltidor/VarJ/pull/41
[#45]: https://github.com/jgaltidor/VarJ/issues/45
