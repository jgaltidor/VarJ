# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

VarJ: the research artifact for the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice*. It infers definition-site variance of Java generic type parameters and rewrites Java sources to add (or generalize) use-site wildcards (`? extends`/`? super`). The 2014 artifact-evaluation guide is in `docs/oopsla14-artifact/` and describes the versions at the tags, not `main`.

VarJ code is in the standard Gradle layout:
- `src/main/jastadd/`: the aspects
- `src/main/java/`: `backend/` (text replacement) and `ui/` (the command-line tools)
- `src/test/java/ui/`: JUnit tests; `src/test/resources/`: their inputs (`unittests/`, `knownissues/`)

`extendj/` is the ExtendJ Java compiler, a git submodule pinned to one commit; VarJ's aspects are woven into it. JCommander and Gson come from Maven. Don't modify `extendj/`. Replacements for JastAddJ R9401 APIs that ExtendJ removed go in `src/main/jastadd/ExtendJCompat.jrag`. The legacy Ant build was removed in Phase 7; it's only at the tags. `analyzed_libs/` holds the third-party libraries analyzed in the paper (inputs, not code to edit).

## Setup

- `build.gradle` fetches the ExtendJ submodule while configuring if `extendj/` is missing (it can't be a task: the jastadd block needs ExtendJ's modules at configuration time), so a clone without submodules builds and imports into an IDE directly.
- `scripts/build.sh` fetches ExtendJ (`git submodule update --init`) if `extendj/` is missing, checks the JDK running Gradle, and runs `./gradlew installDist`. It never changes an existing `extendj/` checkout (it warns if it isn't at the pinned commit).
- Gradle runs on JDK 21 (17 to 24 work; Gradle 8.14 can't run on JDK 25+) and compiles with a JDK 8 toolchain, which Gradle finds itself (e.g., through SDKMAN) or else downloads (the Foojay plugin in `settings.gradle`; on Apple silicon an Intel build, which needs Rosetta).
- IntelliJ and Eclipse import the Gradle project (README, "In an IDE"). `build.gradle` adds ExtendJ's Java sources and the generated `build/generated-src/` directories to the main source set, because the JastAdd plugin adds them only to `compileJava`, which IDEs don't see.
- Or use the devcontainer (`.devcontainer/`). It has JDK 21, JDK 8, and JDK 7's `rt.jar`, with `JDK7_RT` pointing to it.
- Results depend on the analyzed class library. For the paper's results, analyze against JDK 7's `rt.jar`: `tools/fetch-jdk7-rt.sh` downloads it (checksum-pinned, with a fallback to the `jdk7-rt-mirror` GitHub release). To analyze against a JDK 9+ library, run on that JDK without `-bootclasspath`, or pass its `jimage extract`ed modules (see `docs/phase5-devcontainer.md`).
- JDK 1.6.0_06 source is not redistributable; to reproduce the "Java" analysis, place it in `analyzed_libs/jdk1.6.0_06_src/` (gitignored).

## Commands

Gradle, from the repo root:
- `./gradlew generateAst`: weave the aspects into ExtendJ `java11`. Generated Java goes to `build/generated-src/`.
- `./gradlew compileJava`: compile.
- `./gradlew installDist`: puts the `varj` launcher (`ui.Varj`) in `build/install/varj/bin/varj`, and the jars in `build/install/varj/lib/`. `varj` has JCommander commands: `rewrite` (`ui.RewriteAllSources`; the default, so `varj PATH...` is `varj rewrite PATH...`) and `variance` (`ui.ShowVariance`: `varj variance TYPE... [PATH...]` prints each type parameter's inferred variance, for library types or types in the given sources). To add a command, register it in `ui.Varj` and give the tool a `run()` method. Run the other tools with `java -cp 'build/install/varj/lib/*' ui.<Tool> ...` (`FilesCLParser`, `LookupVar`, `AnalyzeType`, `InferStats`, `TexTable`, `RewriteClasses`, `RewriteSelected`, `PrintFBoundInfo`). They run on JDK 8 through 21.
- `scripts/demo.sh`: a usage demonstration and smoke test of `varj` on the inputs in `examples/` (a directory and a single file; `--dry-run`, `--bodies`, then the diffs; then `varj variance`), writing to `build/demo/`; fails if an expected wildcard or variance is missing. `scripts/demo-app.sh`: compiles and runs the program in `examples/app/src/` before and after `varj --bodies` rewrites it (same output required), and shows that `examples/app/client/` (not given to varj) fails to compile against the original and compiles and runs against the rewrite; writes to `build/demo-app/`, needs `javac`/`java` on the PATH. If you change the examples, update the expected results in the scripts and `examples/README.md`.
- `./gradlew test`: all the checks, about a minute and a half. `EndToEndTest` is the legacy `test.sh` (each tool on `src/test/resources/unittests`, compared with `experiments/baseline-legacy/test/` plus the explained differences in `src/test/resources/baseline-differences.json`); `UnsafeRewriteRegressionTest` checks the reduced examples in `src/test/resources/knownissues/`; `LibraryRegressionTest` runs the harness's `check` on each library with a reference run (JScience, Apache, Guava, Trove, JPaul; not Java). Needs JDK 7's `rt.jar` (`JDK7_RT`, or a Gradle task downloads it) and `python3`. CI (`.github/workflows/test.yml`) runs it, then `scripts/demo.sh` and `scripts/demo-app.sh`, on pull requests and pushes to `main` that change something the tests build or read (the list in the workflow's `changes` job; docs and Markdown files alone skip its jobs). Its `ci` job passes when every other job passed or was skipped: it's the check `main`'s ruleset requires before a merge.
- `scripts/experiments.py run|compare|check|save-reference`: the experiment harness, on the libraries in `experiments/libraries.json`. `run --lib <name>` runs one library; `compare` prints paper → baseline → current per metric, plus per-item diffs; `check` fails on any difference from the reference run in `experiments/baseline-extendj/`; `save-reference` copies a run into it. Differences from the paper and the legacy tool are explained in `experiments/explained-differences.md`. When a change alters results on purpose, explain them there and update the affected libraries' reference results (see `experiments/baseline-extendj/README.md`).
- `scripts/analyze-all-libraries.sh [--save]`: all libraries, then the comparison with the paper (under a minute). `./gradlew test` already checks every library against the reference run; use this script for the comparison with the paper and to save references (`--save`).
- The baselines used JDK 7's `rt.jar`: pass it with `--bootclasspath <rt.jar>` when running the tools by hand (the tests and harness do).

`tools/tex-tables/` renders the LaTeX tables that `InferStats --texout` and `TexTable` write. The legacy Ant build and its scripts are only at the `VarJ-pre-modernization` tag; `docker/legacy/run-baseline.sh` builds and runs them there.

Common CLI flags (`ui/BaseCLParser.java`): `--bodies` (analyze method bodies, not just signatures), `-v 1..3`, `--allprivate`, `-cp <path>` and `--bootclasspath <path>`, `-j <arg>` (pass an argument through to the ExtendJ compiler). Inputs are files/dirs; `InferStats` takes `path:Label` pairs. The rewriting tools (`ui/RewriteCLParser.java`; `varj rewrite` is `RewriteAllSources`) write copies to `-d` (default `varj-out`, paths relative to each input) and take `--force`, `--dry-run` and `-m` (default `<outdir>/varj-edits.txt`); `ui.CommandLineTest` tests them and the commands, and `ui.ShowVarianceTest` tests `varj variance`.

## Architecture

VarJ is a set of **JastAdd aspects** (`.jrag`/`.jadd`/`.ast`) woven into a Java compiler's AST at build time: ExtendJ's `java11` frontend now (package `org.extendj.ast`), and JastAddJ R9401's Java 1.4+1.5 frontend in the legacy build at the tags (package `AST`). Three ExtendJ/JastAdd 2.3 pitfalls: `ASTNode.toString()` is debug-only (use `prettyPrint()` for source text); circular attributes compare values with `Object.equals`; and inside a circular evaluation even `lazy` attributes are cached only per iteration, so the analysis is evaluated in phases after compilation (`PhasedEvaluation.jrag`; see `docs/jastadd-lessons.md` before adding attributes). Never edit the generated Java; change the aspect sources instead. The build's warnings are expected (`DEVELOPMENT.md`, "Expected warnings in the build output"), including JastAdd's false "no contributions for this collection attribute" for `InfluenceNode.assignedTo()`. Attributes are declared with `syn`/`inh`/`eq`, and the solver relies on JastAdd **circular attributes** for fixpoint computation.

Pipeline:
1. **Variance expressions** — `VExpr.ast`/`VExpr.jrag` define a small expression language (`Transform`, `Join`, `Meet`, `Value`) over the variance lattice `backend.Val` (`+`, `-`, `*` bivariant, `o` invariant). `VExprJ.ast` adds variables: `DVar` (definition-site variance of a type parameter) and `UVar` (use-site annotation on a method parameter's type argument, a candidate for wildcard relaxation).
2. **Constraint generation** — an `AnalysisStrategy` (`AnalysisBase.jrag`) produces `varBounds` for each variable. `AnalyzeSig.jrag` (`OnlySigAnalysis`) looks only at type signatures; `AnalyzeMethodBody.jrag` also inspects method bodies (`--bodies`). `VirtualMethods.jrag` handles overriding constraints; `FBound.jrag` handles F-bounded type parameters.
3. **Solving** — `ConstraintSystem.jrag`: `VVar.eval()` is a circular attribute starting at bivariant and meeting all bounds to a fixpoint. `Program.evaluateInPhases()` (`PhasedEvaluation.jrag`) runs after compilation: constraints, then every `VVar.eval()`, then the influence graph, each outside any circle.
4. **Influence analysis** — `InfluenceAnalysis.jrag` builds a type-influence graph so that generalizing one declaration's type propagates to dependent declarations (needed for rewritten code to type-check).
5. **Rewriting** — `RewriteWildcardsBase.jadd` (`RewriteStrategy`) and `RewritesSelected.jadd` produce new type text; `backend/txtreplace/` applies the edits textually to copies of source files in the output dir (`-d`), with a modification log (`-m`).
6. **Stats/reporting** — `Stats.jrag`, `ui/InferStats.java`, `ui/VarStats.java` (with `LibStats`/`AllStats`), `ui/TexTable.java` produce JSON and LaTeX tables for the paper (render them with `tools/tex-tables/`).

`VarFrontendMain.jrag` defines `AnalysisSettings` (global, accessed via `ASTNode.settings()`, including the chosen `analysisStrategy`) and `VarFrontend`, which extends the compiler's `Frontend` to parse inputs. `ui/` holds the CLI entry points, all built on `BaseCLParser`; the three rewriting tools share `RewriteCLParser`. `ShowVariance` evaluates a library type that nothing in the sources refers to with `Program.evaluateVariances` (`PhasedEvaluation.jrag`), the same phases 1 and 2 as `evaluateInPhases`. `GenericTypeDecl` is package-private in ExtendJ, so `ui/` code uses `TypeDecl.typeParamDVars()` and `TypeDecl.printGenericInfo()` (in `ExtendJCompat.jrag`).

## Modernization

`docs/roadmap.md` records the modernization (the port to ExtendJ, with Gradle, a devcontainer, tests and CI): its phases, status and the decisions behind them. Read it before changing something it covers, and keep its status current. Each change gets its own branch off `main` and its own PR.

`DEVELOPMENT.md` is the developer guide (build, layout, tests, conventions, releasing). Add notable changes (options, output, results, fixes) to the `[Unreleased]` section of `CHANGELOG.md` in the same PR. Releases are SemVer tags (`v1.0.0` is the first); `.editorconfig` matches the code's whitespace (tabs in `src/main/` and `src/test/java/`), and `.dockerignore` allows only the files `.devcontainer/Dockerfile` copies.

- Tags: `VarJ-oopsla14-aec` is the 2014 artifact-evaluation version; `VarJ-pre-modernization` is the last commit before modernization.
- `docker/legacy/run-baseline.sh` rebuilds the legacy VarJ from a git ref (default `VarJ-pre-modernization`) in a JDK 7 container (amd64, emulated on Apple silicon) and runs its `test.sh` plus the jpaul/Apache analyses.
- `experiments/baseline-legacy/` holds those outputs. They are the reference that ported versions are diffed against; differences must be explained, not necessarily eliminated.
