# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

VarJ: the research artifact for the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice*. It infers definition-site variance of Java generic type parameters and rewrites Java sources to add (or generalize) use-site wildcards (`? extends`/`? super`). The 2014 artifact-evaluation guide is in `docs/oopsla14-artifact/` and describes the versions at the tags, not `main`.

VarJ code is in the standard Gradle layout:
- `src/main/jastadd/`: the aspects
- `src/main/java/`: `backend/` (text replacement) and `ui/` (the command-line tools)
- `src/test/resources/unittests/`: test inputs

`extendj/` is the ExtendJ Java compiler, a git submodule pinned to one commit; VarJ's aspects are woven into it. JCommander and Gson come from Maven. Don't modify `extendj/`. Replacements for JastAddJ R9401 APIs that ExtendJ removed go in `src/main/jastadd/ExtendJCompat.jrag`. `src/VarJFrontend/` holds only the legacy Ant build and scripts (see its README). `analyzed_libs/` holds the third-party libraries analyzed in the paper (inputs, not code to edit).

## Setup

- `git submodule update --init` (fetches ExtendJ).
- Gradle runs on JDK 21 (Gradle 8.14 can't run on JDK 25+) and compiles with a JDK 8 toolchain, which Gradle finds itself (e.g., through SDKMAN).
- Or use the devcontainer (`.devcontainer/`). It has JDK 21, JDK 8, and JDK 7's `rt.jar`, with `JDK7_RT` pointing to it.
- Results depend on the analyzed class library. For the paper's results, analyze against JDK 7's `rt.jar`: `tools/fetch-jdk7-rt.sh` downloads it (checksum-pinned, with a fallback to the `jdk7-rt-mirror` GitHub release). To analyze against a JDK 9+ library, run on that JDK without `-bootclasspath`, or pass its `jimage extract`ed modules (see `docs/phase5-devcontainer.md`).
- JDK 1.6.0_06 source is not redistributable; to reproduce the "Java" analysis, place it in `analyzed_libs/jdk1.6.0_06_src/` (gitignored).

Legacy build only (use the `VarJ-pre-modernization` tag):
- Run `src/3rd_party_libs/fetch-deps.sh` to download Scala 2.9.2 jars (into `src/3rd_party_libs/scala-2.9.3/lib/` — the dir name is historical).
- For Guava analysis, set `JAVA5_CLASSES` to a Java 5/6 `rt.jar`/`classes.jar`.
- The toolchain is old (Ant, Java 6-era source, Scala 2.9.2); modern JDKs may need compatibility flags.

## Commands

Gradle, from the repo root:
- `./gradlew generateAst`: weave the aspects into ExtendJ `java11`. Generated Java goes to `build/generated-src/`.
- `./gradlew compileJava`: compile.
- `./gradlew installDist`: puts a launcher for `ui.RewriteAllSources` in `build/install/varj/bin/varj`, and the jars in `build/install/varj/lib/`. Run the other tools with `java -cp 'build/install/varj/lib/*' ui.<Tool> ...` (`FilesCLParser`, `LookupVar`, `AnalyzeType`, `InferStats`, `TexTable`, `RewriteClasses`, `RewriteSelected`, `PrintFBoundInfo`). They run on JDK 8 through 21.
- `./gradlew test`: the fast checks, about a minute. `EndToEndTest` is the legacy `test.sh` (each tool on `src/test/resources/unittests`, compared with `experiments/baseline-legacy/test/` plus the explained differences in `src/test/resources/baseline-differences.json`); `KnownUnsafeRewritesTest` checks the reduced examples in `src/test/resources/knownissues/`; `LibraryRegressionTest` runs the harness's `check` on JPaul. Needs JDK 7's `rt.jar` (`JDK7_RT`, or a Gradle task downloads it) and `python3`.
- `scripts/experiments.py run|compare|check|save-reference`: the experiment harness, on the libraries in `experiments/libraries.json`. `run --lib <name>` runs one library; `compare` prints paper → baseline → current per metric, plus per-item diffs; `check` fails on any difference from the reference run in `experiments/baseline-extendj/`; `save-reference` copies a run into it. Differences from the paper and the legacy tool are explained in `experiments/explained-differences.md`. When a change alters results on purpose, explain them there and update the affected libraries' reference results (see `experiments/baseline-extendj/README.md`).
- `scripts/analyze-all-libraries.sh [--save]`: all libraries, then the comparison (about 16 minutes). **Run it only when the user asks**; everyday checks are `./gradlew test`, plus `run --lib` for the libraries a change affects.
- The baselines used JDK 7's `rt.jar`: pass it with `-j -bootclasspath -j <rt.jar>` when running the tools by hand (the tests and harness do).

Legacy Ant build: these commands **only work at the `VarJ-pre-modernization` tag**, where everything lived in `src/VarJFrontend/`. Run them from that directory, since the scripts use relative paths. On `main` they are kept only as reference for porting.

- `ant` — generate scanner/parser/AST (JFlex, Beaver, JastAdd) into `AST/`, `scanner/`, `parser/`, `beaver/`, then compile Java + Scala in place.
- `ant jar` — build `VarJ.jar` (main class `ui.RewriteAllSources`). Most scripts expect `VarJ.jar`.
- `ant clean` / `ant cleanGen` — remove class files / generated sources.
- `./varj.sh <args>` — run `ui.RewriteAllSources` with the right classpath.
- `./test.sh` — the end-to-end test suite: runs each `ui.*` entry point against `unittests/`, then `javac`s the rewritten sources to check they still compile. No JUnit; to run a single case, copy the relevant `java $JAVA_OPTS ui.X ...` line from `test.sh`.
- `./clean_generated.sh` — remove test outputs (`rewriteinfo*.txt`, `rewrittenSources*`, `*.json`).
- `scripts/analyze_<lib>.sh`, `scripts/analyze_<lib>_bodies.sh`, `scripts/rewrite_compile_<lib>.sh` — reproduce paper experiments per library (`apache`, `guava`, `java`, `jpaul`, `jscience`, `trove`, or `all`). They `source scripts/setenv.sh` for paths and classpaths. Invoke as `./scripts/...` from `src/VarJFrontend/`.

Common CLI flags (`ui/BaseCLParser.java`): `--bodies` (analyze method bodies, not just signatures), `-v 1..3`, `--allprivate`, `-j <arg>` (pass an argument through to JastAddJ, e.g. `-j -classpath -j $LIBCP`). Inputs are files/dirs; `InferStats` takes `path:Label` pairs.

## Architecture

VarJ is a set of **JastAdd aspects** (`.jrag`/`.jadd`/`.ast`) woven into a Java compiler's AST at build time: ExtendJ's `java11` frontend now (package `org.extendj.ast`), and JastAddJ R9401's Java 1.4+1.5 frontend in the legacy build at the tags (package `AST`). Three ExtendJ/JastAdd 2.3 pitfalls: `ASTNode.toString()` is debug-only (use `prettyPrint()` for source text); circular attributes compare values with `Object.equals`; and inside a circular evaluation even `lazy` attributes are cached only per iteration, so the analysis is evaluated in phases after compilation (`PhasedEvaluation.jrag`; see `docs/jastadd-performance.md` before adding attributes). Never edit the generated Java; change the aspect sources instead. Attributes are declared with `syn`/`inh`/`eq`, and the solver relies on JastAdd **circular attributes** for fixpoint computation.

Pipeline:
1. **Variance expressions** — `VExpr.ast`/`VExpr.jrag` define a small expression language (`Transform`, `Join`, `Meet`, `Value`) over the variance lattice `backend.Val` (`+`, `-`, `*` bivariant, `o` invariant). `VExprJ.ast` adds variables: `DVar` (definition-site variance of a type parameter) and `UVar` (use-site annotation on a method parameter's type argument, a candidate for wildcard relaxation).
2. **Constraint generation** — an `AnalysisStrategy` (`AnalysisBase.jrag`) produces `varBounds` for each variable. `AnalyzeSig.jrag` (`OnlySigAnalysis`) looks only at type signatures; `AnalyzeMethodBody.jrag` also inspects method bodies (`--bodies`). `VirtualMethods.jrag` handles overriding constraints; `FBound.jrag` handles F-bounded type parameters.
3. **Solving** — `ConstraintSystem.jrag`: `VVar.eval()` is a circular attribute starting at bivariant and meeting all bounds to a fixpoint. `Program.evaluateInPhases()` (`PhasedEvaluation.jrag`) runs after compilation: constraints, then every `VVar.eval()`, then the influence graph, each outside any circle.
4. **Influence analysis** — `InfluenceAnalysis.jrag` builds a type-influence graph so that generalizing one declaration's type propagates to dependent declarations (needed for rewritten code to type-check).
5. **Rewriting** — `RewriteWildcardsBase.jadd` (`RewriteStrategy`) and `RewritesSelected.jadd` produce new type text; `backend/txtreplace/` applies the edits textually to copies of source files in the output dir (`-d`), with a modification log (`-m`).
6. **Stats/reporting** — `Stats.jrag`, `ui/InferStats.java`, `ui/VarStats.java` (with `LibStats`/`AllStats`), `ui/TexTable.java` produce JSON and LaTeX tables (`testtex/`) for the paper.

`VarFrontendMain.jrag` defines `AnalysisSettings` (global, accessed via `ASTNode.settings()`, including the chosen `analysisStrategy`) and `VarFrontend`, which extends the compiler's `Frontend` to parse inputs. `ui/` holds the CLI entry points, all built on `BaseCLParser`; the three rewriting tools share `RewriteCLParser`. `GenericTypeDecl` is package-private in ExtendJ, so `ui/` code uses `TypeDecl.typeParamDVars()` and `TypeDecl.printGenericInfo()` (in `ExtendJCompat.jrag`).

## Modernization in progress

`docs/roadmap.md` is the plan and the source of truth for decisions and status:
- port this repo to ExtendJ, with Gradle and a devcontainer
- reimplement on Eclipse JDT as a new repo, `wildj`
- build IDE plugins in a new repo, `wildj-ide`

Read it before starting modernization work, and update its status when a phase finishes. Each phase gets its own branch off `main` and its own PR.

- Tags: `VarJ-oopsla14-aec` is the 2014 artifact-evaluation version; `VarJ-pre-modernization` is the last commit before modernization.
- `docker/legacy/run-baseline.sh` rebuilds the legacy VarJ from a git ref in a JDK 7 container (amd64, emulated on Apple silicon) and runs `test.sh` plus the jpaul/Apache analyses.
- `experiments/baseline-legacy/` holds those outputs. They are the reference that ported versions are diffed against; differences must be explained, not necessarily eliminated.
