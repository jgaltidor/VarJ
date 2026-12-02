# VarJ Roadmap: ExtendJ Modernization → JDT Core → IDE Plugins

Status: **Phase 5 done (2026-11-30, branch `devcontainer`): devcontainer with JDK 21, JDK 8, and JDK 7's `rt.jar`; `tools/fetch-jdk7-rt.sh` with a GitHub release mirror; VarJ can analyze against JDK 9+ libraries. Next is Repo 1 Phase 6 (tests and experiment harness).**

## Overview

Three repositories, each with its own purpose:

| # | Repo | Purpose | Java frontend | Output |
|---|---|---|---|---|
| 1 | **VarJ** (this repo) | Keep the OOPSLA 2014 research artifact buildable and maintained | ExtendJ (successor to JastAddJ), on JastAdd | CLI; paper-reproduction scripts |
| 2 | **`wildj`** (new) | Reimplement VarJ's analysis and rewriting so it handles modern Java | Eclipse JDT Core | Library + CLI |
| 3 | **`wildj-ide`** (new) | IDE refactoring built on repo 2 | JDT (from the IDE) | Eclipse plugin first, then VS Code |

IntelliJ is out of scope for now. The core's design should still allow it later (see Repo 2, "Design constraints").

### Why this split

- **ExtendJ stops at Java 11.** Master has modules `java4` through `java11`; Java 9–11 support was added in 2023. The latest tag is 11.0.0 (2023-08-15). It's still maintained (commits through 2026-11), but the work is fixing bugs, not adding Java 12+. The current Java release is **Java 27** (2026-09-15), so ExtendJ can't parse switch expressions, text blocks, records, sealed types, pattern matching, unnamed variables, or the Java 25 features.
- **Repo 1** keeps the paper's design (JastAdd aspects, circular attributes) and stays a faithful, reproducible artifact.
- **Repo 2** follows each new Java release because JDT does, so it can be the practical tool.
- **Repo 1 can act as a test oracle for repo 2.** On Java ≤ 11 code, both implementations should infer the same variances and propose the same rewrites, or any difference should be explainable.

### Order and dependencies

```
Repo 1 Phase 0 (baseline) ──► Repo 1 port to ExtendJ ──► golden outputs ─┐
                                                                          ├─► Repo 2 cross-check tests
Repo 2 can start in parallel after Repo 1 Phase 0 ────────────────────────┘
Repo 3 starts once Repo 2 has a stable library API (at least signature-only analysis)
```

---

## Repo 1: VarJ on ExtendJ + Gradle + devcontainer

Phase 0 was done in PR #1 and Phase 1 on the `extendj-port` branch. Each later phase gets its own branch off `main` and its own PR.

**Status (2026-11-30): Repo 1 is done.** Phases 0–7 are complete: the target below is met. What's left are the unsafe-rewrite fixes (to-do list under "Experiment harness").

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
- If the old toolchain fights back, skip the golden files and use the ExtendJ build's outputs as the reference for `wildj`.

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
- **Rewrite `ui/*.scala` (about 1.4k lines) in Java and drop Scala** (decided over Scala 2.13 or 3). This removes a second toolchain, and the stats and reporting code can then be carried into `wildj` almost unchanged. Use a maintained JSON library (e.g., Jackson or Gson).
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

### Decisions (Repo 1)
- Scala: rewrite in Java (decided).
- Reproducibility: git tag + optional GitHub Release only; exact reproduction is not required (decided).
- Experiments: replace the per-library scripts with a results-comparison harness (decided; see below).

### Experiment harness

Purpose: compare **variance inference results**, not runtime, across:
- the paper (OOPSLA 2014 tables)
- a saved baseline run
- the current build
- later, VarJ (ExtendJ) vs. `wildj` (JDT)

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
- **Normalize before comparing.** Ignore `runningTime`, and compare rewrite logs and other per-item lists as sorted lines. The legacy tool's results are deterministic, but its output order follows hash-set iteration and changes between runs (see `experiments/baseline-legacy/README.md`). New tools (the ExtendJ port, `wildj`) should emit their per-item outputs in sorted order.
- **Rewrite then compile** is kept only as a pass/fail check.
- **When to run what (decided 2026-11-30; updated 2026-12-01).** `./gradlew test` on every change, and in CI on every PR. Since the attribute audit made the full run take under a minute, it checks every library with a reference run (JScience, Apache, Guava, Trove, JPaul) against it, about a minute and a half in all; before, it checked only JPaul, and all libraries ran only on request (16 minutes). When results change on purpose, explain them and update the affected libraries' reference results in the same PR, or CI fails.
- **No timing for now.** Runtime performance comparisons are deferred. The harness can add timing later (median of a few runs against a baseline on the same machine), so keep the run-output format extensible.
- The JDK 1.6 row can only be compared when the user supplies the source.
- Design the config and output formats to be tool-independent, and share `analyzed_libs/` with `wildj` (git submodule or download) so `wildj` can use the same harness.

### Unsafe rewrites (analysis bugs): all fixed

The rewrite-then-compile check (Phase 6) found rewrites from the 2014 analysis that break compilation. Details, examples and the fixes are in `docs/known-unsafe-rewrites.md`; `ui.UnsafeRewriteRegressionTest` checks each one. All are fixed: the array fix merged via PR #9, the others via PR #10 (2032a8b, 2026-12-01). Every library's rewritten sources now compile with no new errors.
- [x] **`? extends E[]` breaks indexing** (method-body analysis; JPaul). **Done 2026-11-30** (branch `array-index-invariant`; `IndexedArrayAccess` in `AnalyzeMethodBody.jrag`). Decided fix: when a use-site variable's type argument is an array type and the method body indexes the value directly, treat that use as invariant. It goes in `AnalyzeMethodBody.jrag` (the bounds from `getMemberAccesses`).
- [x] **Conditional expression's type** (both analyses; Guava `Predicates.equalTo`). **Done 2026-12-01** (branch `unsafe-rewrite-fixes`; `ConditionalBranches.jrag`). The conservative option: declarations whose type determines the type of a conditional expression's branch (`nodesAffectingType()` of its second and third operands) stay fixed. Mostly this keeps return types specific, which doesn't reduce reusability.
- [x] **Ambiguous overload** (signature analysis; Guava `Futures.compose`). **Done 2026-12-01** (branch `unsafe-rewrite-fixes`; `Overloads.jrag`; constructors, local and anonymous classes, and intersection bounds added after a code review). The rule: a parameter of an overloaded method or constructor may be generalized only if every competing overload is strictly more specific than that method (original signatures; ExtendJ's `moreSpecificThan`). Sound under the closed-world assumption.
- [x] **Unresolved calls** (found 2026-12-01 while implementing the overload rule): ExtendJ can't resolve some valid calls (62 errors in the five libraries, mostly `several most specific methods` between generic overloads), so those calls have no influence edges. **Done 2026-12-01** (branch `unsafe-rewrite-fixes`; `UnresolvedCalls.jrag`): declarations whose types determine an unresolved call's arguments or receiver aren't generalized.
- [x] **Missed override when the erasures differ** (method-body analysis; JScience `Interpolator.Linear`; found 2026-12-01 once the compile check type-checked JScience). **Done 2026-12-01** (branch `unsafe-rewrite-fixes`): overriding methods are also found from the subtype's side (`overriddenMethods()`), since `overrides(m)` compares erased signatures.

Principle (2026-12-01): VarJ's refactoring makes code more general in a type-safe way. Fixes may give up rewrites but must not allow ones that break compilation; prefer giving up return-type generalizations, which don't make methods more reusable; and prefer rules that users can understand, which make the tool more practical. For issue 3, the `moreSpecificThan` rule was chosen over influence edges between overloads plus a subtype check, which allows more rewrites but can make a generalized overload take over calls (motivating example and lessons learned in the doc). Rationale, soundness arguments and rejected alternatives are in `docs/known-unsafe-rewrites.md`.

Each fix changes results, so it gets its own branch and PR after Phase 6, with the change explained and the affected libraries' reference results (`experiments/baseline-extendj/`) updated. `wildj` should avoid all four.

The compile check itself had a blind spot until 2026-12-01: it read the sources as ISO-8859-1 (they're UTF-8), which turned JScience's Greek identifiers into syntax errors, and javac doesn't type-check after syntax errors. It now reads UTF-8 and keeps type-checking after errors (`experiments/explained-differences.md`, section 4).

---

## Repo 2: JDT-based core (library + CLI)

### Name

**`wildj`** (decided). The IDE repo is **`wildj-ide`**. Checked 2026-11-29: `jgaltidor/wildj` and `jgaltidor/wildj-ide` are free; nobody has a repo named `wildj-ide`; the two existing `WildJ` repos are unrelated (an empty repo and a CSS project); no `wildj` artifacts are on Maven Central. Publish under the group ID `io.github.jgaltidor`. Eclipse Marketplace, VS Code Marketplace, and Open VSX have not been checked yet.

### Scope

- A library API plus a CLI that does what VarJ's `ui.*` commands do: infer definition-site variance, report stats, and rewrite sources (signature-only and `--bodies` modes, rewriting all or selected declarations).
- No IDE code.

### Design constraints (so repo 3 and a later IntelliJ port are possible)

- **Pluggable inputs.** The API takes either (a) source paths + classpath (for the CLI, which parses with JDT's `ASTParser` in standalone mode), or (b) JDT `CompilationUnit`s that already have bindings (for an IDE, which shouldn't parse twice).
- **Edits as data.** The output is a list of text edits (file, offset, length, replacement) plus an explanation of what was generalized and why. The IDE converts these into Eclipse refactoring changes or LSP `WorkspaceEdit`s. This replaces `backend/txtreplace/`.
- **The solver doesn't depend on JDT.** The variance lattice, the variance expressions (`VExpr`, `DVar`, `UVar`), and the fixpoint solver get their own module with no JDT imports. It is a **plain Java worklist solver** (decided; no JastAdd in `wildj`):
  - every variable starts at bivariant (`*`)
  - each constraint says a variable must be at most (⊑) a variance expression, and the operators only ever move values in one direction
  - constraints whose inputs changed are re-evaluated until nothing changes
  - the lattice has 3 levels, so each variable changes at most twice and the loop always terminates
  - optionally process strongly connected components so mutually recursive generic types are solved together
- **Only constraint generation talks to JDT**, behind a narrow interface, so a javac or IntelliJ PSI frontend could be added later.
- **OSGi-friendly packaging.** Eclipse and jdt.ls load code as OSGi bundles. Produce bundle manifests (e.g., with the bnd Gradle plugin) and declare JDT as an imported dependency rather than shading it. Inside an IDE, the core must use the IDE's JDT, not a second copy.
- **Whole-program analysis.** Influence analysis spreads changes across files, so the API works on a set of compilation units with an optional "focus" (a method, class, or package), not a single file.

### Phases (outline)
1. Spike: implement one signature rule on JDT bindings against `unittests/Lists.java`, to validate JDT's type API for wildcards and capture.
2. Port the solver and the variance-expression model.
3. Signature-only constraint generation, plus rewriting.
4. Method-body analysis (`--bodies`).
5. Influence analysis, so the rewritten code still compiles.
6. CLI with the same options as VarJ; stats and JSON output.
7. Cross-check against repo 1 using the shared experiment harness (diff the totals and the per-type-parameter lists) on Java ≤ 11 inputs; add tests with Java 17/21/25 features (generic records, sealed hierarchies, patterns).

### Decisions (Repo 2)
- Name: `wildj` (decided).
- Solver: plain Java worklist solver (decided).
- Approach, not final (2026-12-01): **settle analysis rules in VarJ first, then port them.** Prototype each new rule in VarJ, where it's quick to express with JastAdd attributes and to test on the libraries; record it as a specification (the rule, why it's sound, examples, tests), as `docs/known-unsafe-rewrites.md` does; and port it to `wildj` as a pure function over JDT bindings, with caching and evaluation phases kept separate from the rules. Why: see `docs/jastadd-lessons.md`, "What JastAdd made easy, and what it didn't".
- Open (2026-12-01): **newer Java needs new rules, so `wildj` is more than a port.** VarJ's rules were designed for Java 5–7 code. They port fairly directly, but newer features need rules VarJ doesn't have, in two groups:
  - **Java 8–11: VarJ parses these, but has no rules for them.** So the approach above applies: prototype in VarJ, then port.
    - Lambdas and method references: giving a parameter a wildcard changes the function type of a lambda passed to it, so its body may no longer type-check, and it can change which method a method reference resolves to. Lambda parameters already lack equations in the port (Phase 1).
    - Generic method inference (Java 8 poly expressions): generalizing a parameter or return type can change what a generic call nested in an argument infers.
    - `var` (Java 10): a local declared with `var` takes its type from its initializer, so influence analysis has to follow it when that type changes.
    - Default methods change definition-site variance (JDK 8's `Iterable` differs from JDK 7's; Phase 5).
  - **Java 12+: ExtendJ can't parse these** (`java11` is its newest frontend at the pinned commit). VarJ can't be the prototype, so these rules are designed and tested in `wildj` directly, still with a written specification (the rule, why it's sound, examples, tests).
    - Records: a component is a field, an accessor's return type and a parameter of the canonical constructor, so generalizing it has to change all three together.
    - Record patterns and generic type patterns (Java 21): deconstruction infers type arguments, and patterns can match against values whose types have wildcards.
    - Sealed hierarchies: check whether generalizing a type changes which cases a switch must cover to be exhaustive.
  - Phase 7's cross-check against VarJ covers only Java ≤ 11 inputs. For the newer features the check is to compile the rewritten code and compare javac's errors with the original's.
- Idea, not decided (2026-12-01): **report rewrites that would redirect calls.** The overload rule keeps a rewrite from changing which method a call resolves to (see `docs/known-unsafe-rewrites.md`, issues 3 and 5). Sometimes the method a call would be redirected to is arguably the better choice, since the more specific one has more type information. But that's the user's judgment, so `wildj` could report it instead of rewriting: "generalizing `Host.m` would redirect `x.m(a)` in `Bounds.f` from `Other.m` to `Host.m`." The refactoring stays behavior-preserving, and the user still sees the opportunity. JDT's bindings make it practical: re-resolve the affected calls with the candidate signature and compare the targets.
- Build: **Gradle**, the same as repo 1, ExtendJ, and jsonadd. Use the bnd Gradle plugin to generate the OSGi manifest and publish to Maven Central. Repo 3's Tycho build pulls the jar from a Maven repository through its target platform, so the IDE plugin doesn't require Maven for `wildj`.

---

## Repo 3: IDE plugins

### Eclipse plugin (first)
- Contributes a refactoring ("Generalize types with wildcards") through Eclipse's refactoring framework (LTK). It takes the selection or a project as the scope and shows a multi-file preview.
- Gets bindings from the workspace JDT model and passes them to repo 2's API (input mode (b)), then turns the returned edits into LTK `Change`s.
- Built with Maven **Tycho**, the standard for Eclipse plugins, plus an update site for distribution.

### VS Code: same repo or a separate one?

VS Code's Java support runs the **Eclipse JDT Language Server (jdt.ls)**, which accepts extension **OSGi bundles**. So a VS Code version has two parts:
1. a jdt.ls extension bundle (Java, OSGi, depends on JDT, which is the same platform as the Eclipse plugin), and
2. a small VS Code extension (TypeScript) that ships that bundle and adds a command or code action, with preview through `WorkspaceEdit`.

**Recommendation: the same repo**, as a multi-module project:

```
wildj-ide/
  bundles/core-jdt-adapter/   # shared: JDT workspace model → repo-2 API, edits → workspace changes
  bundles/eclipse-ui/         # Eclipse menus, refactoring wizard
  bundles/jdtls-extension/    # jdt.ls command handler
  vscode/                     # TypeScript extension that packages jdtls-extension
  releng/                     # Tycho build, update site, target platform
```

Reasons:
- The adapter code from the JDT model to the core is shared by Eclipse and jdt.ls.
- Both bundles are built by the same Tycho build against the same JDT version.
- Releases stay coordinated.

The cost is two toolchains in one repo (Maven/Tycho and npm). Split `vscode/` into its own repo only if it ends up with a different release schedule or different maintainers.

### IntelliJ (deferred)
IntelliJ uses its own Java model (PSI), not JDT. Later options: run repo 2's CLI or core out of process (including over LSP), or write a PSI-based constraint-generation frontend for repo 2. The JDT-free solver module keeps that second option open.

### Open decisions (Repo 3)
1. Name: `wildj-ide` (decided). Build: Maven + Tycho.
2. Minimum Eclipse version and JDT target platform.
3. Distribution: Eclipse Marketplace and update site; VS Code Marketplace and Open VSX.

---

## Next steps
1. CI (2026-12-01, branch `ci-workflow`): `.github/workflows/test.yml` runs `./gradlew test` on pull requests and pushes to `main`. Once it has proven reliable, consider requiring it before merging (a branch protection setting). The run of all libraries stays manual.
2. Attribute audit (2026-12-01, branch `attribute-audit`): done. Findings and lessons in `docs/jastadd-lessons.md`, "Attribute audit". Fixed: `reachableINodes()` (about 95% of the run time) is computed once per strongly connected component, `isRewritable` isn't circular, the pure memo methods are lazy attributes evaluated in phases, and minor tidying. Results are identical on all libraries; the run of all libraries went from about 16 minutes to 37 seconds. All libraries now run in `./gradlew test`, and so in CI (decided 2026-12-01).
3. Command-line usability (2026-12-01, branch `cli-usability`): `varj src/` works with no options. Copies go to `varj-out/` with paths relative to each input; the tool refuses a non-empty or input-containing output directory (`--force` to write into a non-empty one); adds `-cp`, `--bootclasspath`, `--dry-run`, a summary with the `diff` command, and clear messages for option errors, compile errors and analysis failures. Tested by `ui.CommandLineTest`.
4. Build script and setup (2026-12-01, branch `build-script`, PR #14): `scripts/build.sh` fetches the ExtendJ submodule if it's missing, checks the JDK and builds; `build.gradle` also fetches a missing submodule while configuring (for IDE imports); the Foojay plugin downloads a JDK 8 if none is installed. The devcontainer now makes JDK 21 SDKMAN's default (VS Code's shells load SDKMAN, which had put Gradle on JDK 8) and creates `~/.gradle` owned by `vscode`. Tested in VS Code: the container builds, and `scripts/demo.sh` passes.
5. `varj` commands and `varj variance` (2026-12-01, branch `variance-cli`): the launcher is `ui.Varj`, with JCommander commands `rewrite` (the default, so `varj src/` still works) and `variance`, which prints each type parameter's inferred variance for library types (`varj variance java.util.Iterator`) or types in given sources. Tested by `ui.CommandLineTest`, `ui.ShowVarianceTest` and `scripts/demo.sh`.
6. Repository files and v1.0.0 (2026-12-01, branch `repo-meta-files`): `CHANGELOG.md` (Keep a Changelog, SemVer; 1.0.0 is the modernized VarJ), `DEVELOPMENT.md`, `.editorconfig`, `.gitattributes`, `.dockerignore` (the devcontainer's build context went from the whole checkout to one file) and `.github/dependabot.yml`, modeled on sudoku-solver-modern. Tag `v1.0.0` after merging.
7. Repo 2 (`wildj`), Phase 1: the JDT spike.
