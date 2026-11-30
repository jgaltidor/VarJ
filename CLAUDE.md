# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

VarJ: the research artifact for the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice*. It infers definition-site variance of Java generic type parameters and rewrites Java sources to add (or generalize) use-site wildcards (`? extends`/`? super`). Full usage instructions are in `artifact_overview.pdf`.

All VarJ code lives in `src/VarJFrontend/`. `src/JastAddJ_R9401/` (the JastAddJ Java compiler, extended by VarJ) and `src/jcommander-master/` (CLI parsing) are vendored third-party code — avoid modifying them. `analyzed_libs/` holds the third-party libraries analyzed in the paper (inputs, not code to edit).

## Setup

- Run `src/3rd_party_libs/fetch-deps.sh` to download Scala 2.9.2 jars (into `src/3rd_party_libs/scala-2.9.3/lib/` — the dir name is historical).
- JDK 1.6.0_06 source is not redistributable; to reproduce the "Java" analysis, place it in `analyzed_libs/jdk1.6.0_06_src/`.
- For Guava analysis, set `JAVA5_CLASSES` to a Java 5/6 `rt.jar`/`classes.jar`.
- The toolchain is old (Ant, Java 6-era source, Scala 2.9.2); modern JDKs may need compatibility flags.

## Commands

All commands run from `src/VarJFrontend/` (scripts use relative paths).

- `ant` — generate scanner/parser/AST (JFlex, Beaver, JastAdd) into `AST/`, `scanner/`, `parser/`, `beaver/`, then compile Java + Scala in place.
- `ant jar` — build `VarJ.jar` (main class `ui.RewriteAllSources`). Most scripts expect `VarJ.jar`.
- `ant clean` / `ant cleanGen` — remove class files / generated sources.
- `./varj.sh <args>` — run `ui.RewriteAllSources` with the right classpath.
- `./test.sh` — the end-to-end test suite: runs each `ui.*` entry point against `unittests/`, then `javac`s the rewritten sources to check they still compile. No JUnit; to run a single case, copy the relevant `java $JAVA_OPTS ui.X ...` line from `test.sh`.
- `./clean_generated.sh` — remove test outputs (`rewriteinfo*.txt`, `rewrittenSources*`, `*.json`).
- `scripts/analyze_<lib>.sh`, `scripts/analyze_<lib>_bodies.sh`, `scripts/rewrite_compile_<lib>.sh` — reproduce paper experiments per library (`apache`, `guava`, `java`, `jpaul`, `jscience`, `trove`, or `all`). They `source scripts/setenv.sh` for paths and classpaths. Invoke as `./scripts/...` from `src/VarJFrontend/`.

Common CLI flags (`ui/BaseCLParser.java`): `--bodies` (analyze method bodies, not just signatures), `-v 1..3`, `--allprivate`, `-j <arg>` (pass an argument through to JastAddJ, e.g. `-j -classpath -j $LIBCP`). Inputs are files/dirs; `InferStats` takes `path:Label` pairs.

## Architecture

VarJ is a set of **JastAdd aspects** (`.jrag`/`.jadd`/`.ast`) woven into the JastAddJ Java 1.4+1.5 frontend AST at build time. Generated Java (in `AST/`) must never be edited — change the aspect sources instead. Attributes are declared with `syn`/`inh`/`eq`, and the solver relies on JastAdd **circular attributes** for fixpoint computation.

Pipeline:
1. **Variance expressions** — `VExpr.ast`/`VExpr.jrag` define a small expression language (`Transform`, `Join`, `Meet`, `Value`) over the variance lattice `backend.Val` (`+`, `-`, `*` bivariant, `o` invariant). `VExprJ.ast` adds variables: `DVar` (definition-site variance of a type parameter) and `UVar` (use-site annotation on a method parameter's type argument, a candidate for wildcard relaxation).
2. **Constraint generation** — an `AnalysisStrategy` (`AnalysisBase.jrag`) produces `varBounds` for each variable. `AnalyzeSig.jrag` (`OnlySigAnalysis`) looks only at type signatures; `AnalyzeMethodBody.jrag` also inspects method bodies (`--bodies`). `VirtualMethods.jrag` handles overriding constraints; `FBound.jrag` handles F-bounded type parameters.
3. **Solving** — `ConstraintSystem.jrag`: `VVar.eval()` is a circular attribute starting at bivariant and meeting all bounds to a fixpoint.
4. **Influence analysis** — `InfluenceAnalysis.jrag` builds a type-influence graph so that generalizing one declaration's type propagates to dependent declarations (needed for rewritten code to type-check).
5. **Rewriting** — `RewriteWildcardsBase.jadd` (`RewriteStrategy`) and `RewritesSelected.jadd` produce new type text; `backend/txtreplace/` applies the edits textually to copies of source files in the output dir (`-d`), with a modification log (`-m`).
6. **Stats/reporting** — `Stats.jrag`, `ui/InferStats.scala`, `ui/VarStats.scala`, `ui/TexTable.scala` produce JSON and LaTeX tables (`testtex/`) for the paper.

`VarFrontendMain.jrag` defines `AnalysisSettings` (global, accessed via `ASTNode.settings()`, including the chosen `analysisStrategy`) and `VarFrontend`, which extends JastAddJ's `Frontend` to parse inputs. `ui/` holds the CLI entry points (Java and Scala), all built on `BaseCLParser`.

## Modernization in progress

`docs/roadmap.md` is the plan and the source of truth for decisions and status:
- port this repo to ExtendJ, with Gradle and a devcontainer
- reimplement on Eclipse JDT as a new repo, `wildj`
- build IDE plugins in a new repo, `wildj-ide`

Read it before starting modernization work, and update its status when a phase finishes. The commands above describe the legacy Ant build, which stays until the ExtendJ port replaces it.

- Tags: `VarJ-oopsla14-aec` is the 2014 artifact-evaluation version; `VarJ-pre-modernization` is the last commit before modernization.
- `docker/legacy/run-baseline.sh` rebuilds the legacy VarJ from a git ref in a JDK 7 container (amd64, emulated on Apple silicon) and runs `test.sh` plus the jpaul/Apache analyses.
- `experiments/baseline-legacy/` holds those outputs. They are the reference that ported versions are diffed against; differences must be explained, not necessarily eliminated.
