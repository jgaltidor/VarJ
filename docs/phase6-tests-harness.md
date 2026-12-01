# Phase 6: tests and the experiment harness

Branch `tests-harness`. This phase replaces the legacy `test.sh` with JUnit tests, the per-library scripts with an experiment harness, and the temporary `tools/compare-baseline/compare.sh` with both. Along the way, the new checks found and fixed a stats bug, made the analysis about 4 times faster, and found three kinds of rewrite that break compilation.

## How to check a change

| Check | Command | Time | What it compares |
|---|---|---|---|
| Fast | `./gradlew test` | ~1 min | unittests vs. the legacy baseline; the known unsafe rewrites; JPaul vs. the reference run |
| One library | `scripts/experiments.py run --lib <name>`, then `compare --current build/experiments/current --lib <name>` | seconds to ~4 min | that library vs. the reference run and the paper |
| All libraries, only when requested | `scripts/analyze-all-libraries.sh [--save]` | ~16 min | all libraries vs. the reference run and the paper |

Both need JDK 7's `rt.jar` (`JDK7_RT`, or `tools/fetch-jdk7-rt.sh` downloads it) and `python3`. The devcontainer has both.

## JUnit tests (`src/test/java/ui/`)

- **`EndToEndTest`** is the legacy `test.sh`. It runs each tool on `src/test/resources/unittests` in its own JVM, as `test.sh` did (the analysis settings are global, and the tools call `System.exit`), against JDK 7's `rt.jar`. It compares with `experiments/baseline-legacy/test/`:
  - smoke runs of `FilesCLParser`, `LookupVar`, `AnalyzeType`, and `InferStats` on two libraries
  - the `InferStats` stats JSON (sig and bodies), after applying the explained differences in `src/test/resources/baseline-differences.json`
  - `TexTable` on the baseline's JSON, which reproduces `table.tex` byte for byte
  - the four rewrite pairs of `test.sh`, in both modes: sorted rewrite logs and rewritten sources must be identical, and the rewritten sources must compile (`javax.tools.JavaCompiler`)
- **`KnownUnsafeRewritesTest`** checks the reduced examples of the known unsafe rewrites (`src/test/resources/knownissues/`, `docs/known-unsafe-rewrites.md`): exactly the expected javac errors after rewriting, or none.
- **`LibraryRegressionTest`** runs `scripts/experiments.py check --lib JPaul`, which fails on any difference from the reference run.
- **`TestSupport`** has the shared helpers. `build.gradle` sets the system properties `varj.root` and `varj.jdk7rt`, and its `fetchJdk7Rt` task downloads `rt.jar` unless `JDK7_RT` is set.

## Experiment harness

- **`scripts/experiments.py`**:
  - `run`: for each library in `experiments/libraries.json`, `InferStats` in both modes (totals JSON, per-item details, LaTeX), then `RewriteAllSources` and a rewrite-then-compile check: javac 8 with Java 6 source against JDK 7's `rt.jar`, on the original and the rewritten sources. It passes if there are no new errors.
  - `compare`: per library and mode, `metric: paper → baseline → current (Δ)`, the per-item diff, the rewrite-log diff, and the compile result.
  - `check`: `run`, then exit 1 on any difference from the reference run (ignoring `runningTime`).
  - `save-reference`: copy a run's results into the reference run, per library.
- **`scripts/analyze-all-libraries.sh [--save]`** runs all libraries, writes the comparison to `compare.md`, and with `--save` replaces the reference run.
- **`InferStats --details`** writes one sorted line per type parameter (`variance <type>#<param> <+|-|*|o>`) and per parameterized declaration (`decl <id> rewritable|fixed <old type> <new type>`). IDs use erased signatures, for example `pkg.C#m(java.util.List,@primitive.int)#param0`, so another implementation (`wildj`) can produce the same IDs.
- **`experiments/paper-oopsla2014.json`** has Figures 7 and 8 of the paper, typed from the PDF and checked against the paper's total rows.
- **`experiments/baseline-extendj/`** is the reference run (see its README). **`experiments/explained-differences.md`** explains every difference from the paper and from the legacy tool.

## Changes to VarJ

1. **Each declaration is counted once** (`Stats.jrag`). Declarations in member types were counted once more per level of nesting. `totalRewritten` now equals the number of edits for every library.
2. **Phased evaluation** (`PhasedEvaluation.jrag`, `VirtualMethods.jrag`). JastAdd 2.3 caches attributes evaluated inside a circular evaluation only per iteration, so the variance analysis was redone on every iteration of the influence-graph fixpoint. Guava's steps went from about 30 minutes to 3.5, and the full run from over an hour to 16 minutes. The phases also make each variance result final before the influence graph is built, which changed some declarations from "fixed" to "rewritable" (no type changes). See `docs/jastadd-performance.md`.

## Findings

- **Rewrites that break compilation**, all from the 2014 analysis: `? extends E[]` breaks indexing (JPaul, method-body analysis); a conditional expression's type (Guava); an ambiguous overload (Guava). See `docs/known-unsafe-rewrites.md`; they're to-do items in the roadmap.
- **Apache's rewrite differences** from the legacy tool (4 in sig mode, 3 in bodies) come from how R9401 and ExtendJ model raw types. Each one is explained in `experiments/explained-differences.md`, and all of them compile.
- **The paper's declaration counts** include the nested-type double counting.

## Removed

- `tools/compare-baseline/` (replaced by `./gradlew test` and the harness). The legacy per-library scripts in `src/VarJFrontend/scripts/` stay until Phase 7, which removes the legacy build.
