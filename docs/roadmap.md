# VarJ Roadmap: ExtendJ Modernization

Status: **done (2026-12-01).** Phases 0–7 and the follow-up work under "Next steps" are complete, released as `v1.0.0`; `v1.0.1` (2026-12-11) fixes unsafe rewrites 17 and 18.

## Overview

VarJ is the research artifact for the OOPSLA 2014 paper. The modernization keeps it buildable and maintained: the paper's design (JastAdd aspects, circular attributes) on a maintained compiler, ExtendJ (the successor to JastAddJ), with a Gradle build, a devcontainer, tests and CI, as a faithful, reproducible artifact.

**ExtendJ stops at Java 11.** Master has modules `java4` through `java11`; Java 9–11 support was added in 2023. The latest tag is 11.0.0 (2023-08-15). It's still maintained (commits through 2026-11), but the work is fixing bugs, not adding Java 12+. The current Java release is **Java 27** (2026-09-15), so VarJ can't parse switch expressions, text blocks, records, sealed types, pattern matching, unnamed variables, or the Java 25 features.

---

## VarJ on ExtendJ + Gradle + devcontainer

Phase 0 was done in PR #1 and Phase 1 on the `extendj-port` branch. Each later phase gets its own branch off `main` and its own PR.

**Status (2026-11-30): the port is done.** Phases 0–7 are complete: the target below is met. What's left are the unsafe-rewrite fixes (to-do list under "Experiment harness").

### Starting state (before Phase 2)

- VarJ's aspects (`src/VarJFrontend/*.jrag|.jadd|.ast`) are woven into **vendored JastAddJ R9401** (Java1.4Frontend + Java1.5Frontend) using **JastAdd2 R20121122**, built with **Ant**.
- Scala 2.9.2 is used in `ui/`. It relies on `scala.collection.JavaConversions` and `scala.util.parsing.json`, both gone from modern Scala.
- JCommander is vendored as source.
- JastAddJ reads `sun.boot.class.path` (`src/JastAddJ_R9401/Java1.4Frontend/ClassPath.jrag:209`), which is `null` on JDK 9+, so it needs an explicit `-bootclasspath` pointing at an old `rt.jar`.
- Tests are in `test.sh`: shell commands that run each `ui.*` main and `javac` the rewritten output.

### Target

- VarJ aspects woven into a **pinned ExtendJ commit**, the `java11` module, built with **Gradle**. ExtendJ itself uses Gradle 8.14.5, the `org.jastadd` Gradle plugin 1.15.0, `org.jastadd:jastadd:2.3.5`, and a JDK 8 toolchain; VarJ should use the same versions.
- Gradle 8.14 can only *run* on JDK ≤ 24 (JDK 25 needs Gradle 9.1+). Run Gradle on JDK 21; the JDK 8 toolchain is used only for compiling.
- A Docker devcontainer that builds, tests, and runs the paper experiments.
- README and CLAUDE.md describe the new architecture.

### Phases

**Phase 0: Baseline (time-boxed).** **Done 2026-11-29:** see `experiments/baseline-legacy/README.md`, reproducible with `docker/legacy/run-baseline.sh`.
- `main` is tagged `VarJ-pre-modernization` (done 2026-11-29): the 2014 code plus README, LICENSE and setup instructions. The existing tag `VarJ-oopsla14-aec` marks the exact version the artifact evaluation saw. Optionally create a GitHub Release from either tag (Zenodo DOI only if citation matters). These tags are the only preservation needed. Exact reproduction of the paper's numbers is **not** a goal, since nobody is known to depend on it.
- Time-box an attempt to build the current code with the old toolchain in a throwaway container: old JDK (Zulu 7/8), Ant, Scala 2.9.2.
- Save the outputs of `test.sh` and `InferStats` JSON for one or two analyzed libraries (e.g., jpaul, Apache collections) as golden files.
- If the old toolchain fights back, skip the golden files and use the ExtendJ build's outputs as the reference.

**Phase 1: Spike to measure the port.** **Done 2026-11-30: go.** See `docs/phase1-extendj-spike.md`.
- ExtendJ's `analysis-template` and `extension-base` are on Bitbucket (`bitbucket.org/extendj/…`), not GitHub. They add ExtendJ as a git submodule and include its `jastadd_modules`. VarJ now does the same: submodule `extendj/` pinned at `18cb131`.
- Spike build: `spike/extendj-weave/` (removed in Phase 2; see PR #2). Weaving needed about 90 changed lines (`spike-patches.diff`). Then 72 javac errors in 9 categories, mostly mechanical: removed `ParTypeDecl.getArgument`, removed `sourceVariableDecl`/`sourceMethodDecl`, the declarator refactoring, and frontend API changes. No refine conflicts.
- The main risks are semantic, not compile errors: the declarator split (`FieldDecl` vs. `FieldDeclarator`), ExtendJ's own `Access.isWildcard()` meaning something different, and lambda parameters lacking equations. Phase 6's baseline diff is what catches these.

**Phase 2: Gradle build on ExtendJ.** **Done 2026-11-30** (branch `gradle-build`).
- Root `build.gradle` follows ExtendJ's `analysis-template` pattern (submodule + `configureModuleBuild()`) with ExtendJ's current versions. [jsonadd's `build.gradle`](https://github.com/jgaltidor/jsonadd/blob/main/build.gradle) runs JastAdd by hand; that isn't needed here because the plugin's module build handles ExtendJ's modules.
- Standard layout via `git mv` (pure renames): aspects in `src/main/jastadd/`, `backend/` and `ui/*.java` in `src/main/java/`, Scala in `src/main/scala/`, `unittests/` in `src/test/resources/`. `ui/` is excluded from the build until Phase 4.
- Generated code goes under `build/`.
- **Moved here from Phase 3:** the spike patches are applied and `spike/` is deleted, because the real build reproduces the spike exactly (weaving passes; javac reports the same 72 errors).
- The legacy Ant build and scripts stayed in `src/VarJFrontend/` as reference until Phase 7 removed them; they no longer worked on `main`. Build the legacy version from the `VarJ-pre-modernization` tag.
- Still to do: delete `src/JastAddJ_R9401/` once the Gradle build compiles (Phase 3).

**Phase 3: Port the aspects.** **Done 2026-11-30** (branch `port-aspects`). See `docs/phase3-port-results.md`.
- The 72 javac errors are fixed (replacements for removed R9401 APIs are in `ExtendJCompat.jrag`), and `VarFrontend` runs on ExtendJ's `Frontend.run`.
- Three bugs the compiler didn't catch were fixed:
  - `ASTNode.toString()` no longer pretty-prints, so the rewrite text uses `prettyPrint()`.
  - `Value` lacked `equals(Object)`, so `VVar.eval()` never converged under JastAdd 2.3.
  - Field checks are now per declarator; this fixes the broken spike patch for `isPrivateThis`.
- Lambda parameters, multi-catch, and enum constants have equations, and a Java 8 smoke test passes.
- `src/JastAddJ_R9401/` is deleted.
- Rewrites match `experiments/baseline-legacy/`: identical on unittests and jpaul, 4/3 lines different on Apache (sig/bodies), at raw-type sites where ExtendJ's type checker differs. **This requires analyzing against JDK 7's `rt.jar`.** On JDK 8's library, `Iterable` gets a different variance (it gained `forEach`/`spliterator`).
- `tools/compare-baseline/compare.sh` reran the comparison until Phase 6 replaced it with `./gradlew test` and `scripts/experiments.py`.

**Phase 4: Dependencies.** **Done 2026-11-30** (branch `java-cli`). See `docs/phase4-java-cli.md`. Scala is replaced by Java; JCommander 1.82 and Gson 2.11.0 come from Maven; `src/3rd_party_libs/` is deleted; `./gradlew installDist` builds the tools. On unittests, every output matches the baseline. The library stats show differences in declaration and flows-to counts that come from `Stats.jrag` on ExtendJ, not from the CLI; they're open for Phase 6.
- **Rewrite `ui/*.scala` (about 1.4k lines) in Java and drop Scala** (decided over Scala 2.13 or 3). This removes a second toolchain. Use a maintained JSON library (e.g., Jackson or Gson).
- Get JCommander from Maven.
- Delete `src/3rd_party_libs/`.

**Phase 5: Devcontainer.** **Done 2026-11-30** (branch `devcontainer`). See `docs/phase5-devcontainer.md`.
- JDK 7's `rt.jar`: `tools/fetch-jdk7-rt.sh` (Zulu 7u352, byte-identical to the baseline's jar, checksum-pinned; it falls back to the `jdk7-rt-mirror` release). The image sets `JDK7_RT`.
- JDK 1.6.0_06 source: a documented manual step (`analyzed_libs/jdk1.6.0_06_src/`, gitignored).
- JDK 9+ libraries work: run on that JDK, or pass its `jimage extract`ed modules as `-bootclasspath`. Java 8's default methods make `Consumer`/`Comparator` (and therefore `Spliterator`/`Iterable`) invariant under the paper's definition, which explains Phase 3's class-library difference.

Original plan:
- `.devcontainer/Dockerfile` based on `mcr.microsoft.com/devcontainers/java`, with JDK 8 (ExtendJ's toolchain) plus a newer JDK if useful, and `python3` (the scripts use `realpath.py` and `pathlist_recursive.py`).
- **The class library changes results** (Phase 3: JDK 8's `Iterable` gets a different variance than JDK 7's). Without `-bootclasspath`, ExtendJ reads the running JVM's classes. To reproduce the paper, ship or document a JDK 7 (or 6) `rt.jar` and pass it with `-bootclasspath`. Also check whether ExtendJ can read a JDK 9+ class library (`jrt:`) for analyzing newer code.
- Decide how to handle the non-redistributable JDK 1.6.0_06 source used for the "Java" analysis: a bind mount or a documented manual step.
- `devcontainer.json`: Java and Gradle extensions, `postCreateCommand: ./gradlew build`, and a Gradle cache volume.

**Phase 6: Tests.** **Done 2026-11-30** (branch `tests-harness`). See `docs/phase6-tests-harness.md`. `./gradlew test` (about a minute) runs `test.sh` as JUnit tests, the known unsafe rewrites, and JPaul against the reference run; `scripts/experiments.py` is the harness (all libraries in about 16 minutes). Each declaration is now counted once. Phased evaluation made the analysis about 4 times faster (`docs/jastadd-lessons.md`). The rewrite-then-compile check found three kinds of unsafe rewrite (to-do items below). Every difference from the paper and the legacy tool is explained in `experiments/explained-differences.md`.
- Port `test.sh` to JUnit 5: run each entry point, compile the rewritten sources with `javax.tools.JavaCompiler`, and diff against the Phase 0 golden files.
- Every difference must be explained, since ExtendJ's type checking differs from R9401's.
- Replace the ~40 per-library scripts in `scripts/` with an **experiment harness** (see "Experiment harness" below).

**Phase 7: Docs and cleanup.** **Done 2026-11-30** (branch `docs-cleanup`). `src/VarJFrontend/` (the Ant build, `test.sh`, the per-library scripts) is deleted; its LaTeX wrapper for the tables moved to `tools/tex-tables/`. The README is rewritten for users: devcontainer and Docker quick start, using the tools, limits (Java ≤ 11, the class library, unsafe rewrites), reproducing the paper, layout, and how it works. `-m` now creates its file's directory. CLAUDE.md is updated.
- Remove the Ant files and the old shell scripts.
- README: architecture, devcontainer quick start, Gradle commands, how to reproduce the paper, and the Java ≤ 11 limit.
- Update CLAUDE.md.

### Decisions
- Scala: rewrite in Java (decided).
- Reproducibility: git tag + optional GitHub Release only; exact reproduction is not required (decided).
- Experiments: replace the per-library scripts with a results-comparison harness (decided; see below).

### Experiment harness

Purpose: compare **variance inference results**, not runtime, across:
- the paper (OOPSLA 2014 tables)
- a saved baseline run
- the current build

Pieces:
- **Config file**: for each library, its name, source path, classpath, and modes (signatures only, with method bodies, rewrite then compile).
- **Driver script**: `scripts/experiments.py run [--lib <name>...] [--mode sig bodies rewrite]` (done in Phase 6, in Python rather than shell).
- **Two outputs per run**:
  1. *Totals*: the existing `InferStats` JSON (`ui/VarStats.java`). It has variance counts per type parameter and per generic type, plus wildcard and rewrite metrics, split into classes and interfaces. `runningTime` is ignored in comparisons.
  2. *Per type parameter* (new): one line per type parameter with its inferred variance (e.g., `java.util.Iterator#E  +`), and one per rewritable declaration with the wildcard it received. IDs must be identical across implementations: fully qualified type name + type parameter name, and for method parameters, the method signature with erased parameter types + parameter index.
- **Paper numbers**: typed once into `experiments/paper-oopsla2014.json`, in the same format as the totals.
- **Compare tool**:
  - per library, a table of `metric: paper → baseline → current (Δ)`
  - a diff of the per-type-parameter list, which turns a changed total into the specific type parameters that changed
  - known, explained differences go in a checked-in notes file
- **Normalize before comparing.** Ignore `runningTime`, and compare rewrite logs and other per-item lists as sorted lines. The legacy tool's results are deterministic, but its output order follows hash-set iteration and changes between runs (see `experiments/baseline-legacy/README.md`). The ExtendJ port emits its per-item outputs in sorted order.
- **Rewrite then compile** is kept only as a pass/fail check.
- **When to run what (decided 2026-11-30; updated 2026-12-01).** `./gradlew test` on every change, and in CI on every PR. Since the attribute audit made the full run take under a minute, it checks every library with a reference run (JScience, Apache, Guava, Trove, JPaul) against it, about a minute and a half in all; before, it checked only JPaul, and all libraries ran only on request (16 minutes). When results change on purpose, explain them and update the affected libraries' reference results in the same PR, or CI fails.
- **No timing for now.** Runtime performance comparisons are deferred. The harness can add timing later (median of a few runs against a baseline on the same machine), so keep the run-output format extensible.
- The JDK 1.6 row can only be compared when the user supplies the source.
- Design the config and output formats to be tool-independent.

### Unsafe rewrites (analysis bugs): all fixed

The rewrite-then-compile check (Phase 6) found rewrites from the 2014 analysis that break compilation; reviews found more (issues 5 to 9). Details, examples and the fixes are in `docs/known-unsafe-rewrites.md`; `ui.UnsafeRewriteRegressionTest` checks each one. All are fixed: the array fix merged via PR #9, the others via PR #10 (2032a8b, 2026-12-01). Every library's rewritten sources now compile with no new errors.
- [x] **`? extends E[]` breaks indexing** (method-body analysis; JPaul). **Done 2026-11-30** (branch `array-index-invariant`; `IndexedArrayAccess` in `AnalyzeMethodBody.jrag`). Decided fix: when a use-site variable's type argument is an array type and the method body indexes the value directly, treat that use as invariant. It goes in `AnalyzeMethodBody.jrag` (the bounds from `getMemberAccesses`).
- [x] **Conditional expression's type** (both analyses; Guava `Predicates.equalTo`). **Done 2026-12-01** (branch `unsafe-rewrite-fixes`; `ConditionalBranches.jrag`). The conservative option: declarations whose type determines the type of a conditional expression's branch (`nodesAffectingType()` of its second and third operands) stay fixed. Mostly this keeps return types specific, which doesn't reduce reusability.
- [x] **Ambiguous overload** (signature analysis; Guava `Futures.compose`). **Done 2026-12-01** (branch `unsafe-rewrite-fixes`; `Overloads.jrag`; constructors, local and anonymous classes, and intersection bounds added after a code review). The rule: a parameter of an overloaded method or constructor may be generalized only if every competing overload is strictly more specific than that method (original signatures; ExtendJ's `moreSpecificThan`). Sound under the closed-world assumption.
- [x] **Unresolved calls** (found 2026-12-01 while implementing the overload rule): ExtendJ can't resolve some valid calls (62 errors in the five libraries, mostly `several most specific methods` between generic overloads), so those calls have no influence edges. **Done 2026-12-01** (branch `unsafe-rewrite-fixes`; `UnresolvedCalls.jrag`): declarations whose types determine an unresolved call's arguments or receiver aren't generalized.
- [x] **Missed override when the erasures differ** (method-body analysis; JScience `Interpolator.Linear`; found 2026-12-01 once the compile check type-checked JScience). **Done 2026-12-01** (branch `unsafe-rewrite-fixes`): overriding methods are also found from the subtype's side (`overriddenMethods()`), since `overrides(m)` compares erased signatures.
- [x] **Varargs overloads** (both analyses; found 2026-12-04 in a review of the overload rule's results). **Done 2026-12-04** (branch `unsafe-rewrite-fixes-2`; `Overloads.jrag`): the rule used ExtendJ's `isVariableArity()`, true only for ExtendJ's synthetic copies for variable arity calls, so varargs methods looked fixed-arity. It now uses `hasVarargsParameter()`.
- [x] **Variables declared together** (both analyses; the same review). **Done 2026-12-04** (branch `unsafe-rewrite-fixes-2`; `SharedDeclarationTypes.jrag`): declarators of one declaration share their written type, so they get influence edges to each other and are rewritten together or not at all.

Principle (2026-12-01): VarJ's refactoring makes code more general in a type-safe way. Fixes may give up rewrites but must not allow ones that break compilation; prefer giving up return-type generalizations, which don't make methods more reusable; and prefer rules that users can understand, which make the tool more practical. For issue 3, the `moreSpecificThan` rule was chosen over influence edges between overloads plus a subtype check, which allows more rewrites but can make a generalized overload take over calls (motivating example and lessons learned in the doc). Rationale, soundness arguments and rejected alternatives are in `docs/known-unsafe-rewrites.md`.

Each fix changes results, so it gets its own branch and PR after Phase 6, with the change explained and the affected libraries' reference results (`experiments/baseline-extendj/`) updated.

The compile check itself had a blind spot until 2026-12-01: it read the sources as ISO-8859-1 (they're UTF-8), which turned JScience's Greek identifiers into syntax errors, and javac doesn't type-check after syntax errors. It now reads UTF-8 and keeps type-checking after errors (`experiments/explained-differences.md`, section 4).

---

## Next steps
1. CI (2026-12-01, branch `ci-workflow`): `.github/workflows/test.yml` runs `./gradlew test` on pull requests and pushes to `main`. Once it has proven reliable, consider requiring it before merging (a branch protection setting). The run of all libraries stays manual.
2. Attribute audit (2026-12-01, branch `attribute-audit`): done. Findings and lessons in `docs/jastadd-lessons.md`, "Attribute audit". Fixed: `reachableINodes()` (about 95% of the run time) is computed once per strongly connected component, `isRewritable` isn't circular, the pure memo methods are lazy attributes evaluated in phases, and minor tidying. Results are identical on all libraries; the run of all libraries went from about 16 minutes to 37 seconds. All libraries now run in `./gradlew test`, and so in CI (decided 2026-12-01).
3. Command-line usability (2026-12-01, branch `cli-usability`): `varj src/` works with no options. Copies go to `varj-out/` with paths relative to each input; the tool refuses a non-empty or input-containing output directory (`--force` to write into a non-empty one); adds `-cp`, `--bootclasspath`, `--dry-run`, a summary with the `diff` command, and clear messages for option errors, compile errors and analysis failures. Tested by `ui.CommandLineTest`.
4. Build script and setup (2026-12-01, branch `build-script`, PR #14): `scripts/build.sh` fetches the ExtendJ submodule if it's missing, checks the JDK and builds; `build.gradle` also fetches a missing submodule while configuring (for IDE imports); the Foojay plugin downloads a JDK 8 if none is installed. The devcontainer now makes JDK 21 SDKMAN's default (VS Code's shells load SDKMAN, which had put Gradle on JDK 8) and creates `~/.gradle` owned by `vscode`. Tested in VS Code: the container builds, and `scripts/demo.sh` passes.
5. `varj` commands and `varj variance` (2026-12-01, branch `variance-cli`): the launcher is `ui.Varj`, with JCommander commands `rewrite` (the default, so `varj src/` still works) and `variance`, which prints each type parameter's inferred variance for library types (`varj variance java.util.Iterator`) or types in given sources. Tested by `ui.CommandLineTest`, `ui.ShowVarianceTest` and `scripts/demo.sh`.
6. Repository files and v1.0.0 (2026-12-01, branch `repo-meta-files`): `CHANGELOG.md` (Keep a Changelog, SemVer; 1.0.0 is the modernized VarJ), `DEVELOPMENT.md`, `.editorconfig`, `.gitattributes`, `.dockerignore` (the devcontainer's build context went from the whole checkout to one file) and `.github/dependabot.yml`, modeled on sudoku-solver-modern. Tag `v1.0.0` after merging.
