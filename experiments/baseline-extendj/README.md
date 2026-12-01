# Reference run (VarJ on ExtendJ)

The results of `scripts/experiments.py run` on every library in `experiments/libraries.json` except Java (its source can't be redistributed). Each library's `run-info.json` records the commit it was run from, the class library (JDK 7's `rt.jar`) and the JDK; libraries can be updated separately. This is the default baseline of `scripts/experiments.py compare` and `check`, and `ui.LibraryRegressionTest` checks every library in it against it.

For each library, in `<Library>/`:
- `sig.json`, `bodies.json`: totals (`InferStats --json`); `runningTime` is ignored when comparing
- `sig.details.txt`, `bodies.details.txt`: one line per type parameter and per parameterized declaration (`InferStats --details`)
- `rewrite-sig/`, `rewrite-bodies/`: `rewriteinfo.txt` (the edits `RewriteAllSources` made) and `compile.json` (javac errors in the original and rewritten sources, and the new ones)

The run's console logs and LaTeX tables aren't kept.

Differences from the paper and from the legacy tool are explained in `experiments/explained-differences.md`.

## Updating it

When a change alters results on purpose, explain the differences in `experiments/explained-differences.md`, then update the affected libraries:
- **One library**, e.g. after a fix that changes JPaul (`ui.LibraryRegressionTest` checks every library against it): `scripts/experiments.py run --lib JPaul --out build/experiments/jpaul`, then `scripts/experiments.py save-reference --run build/experiments/jpaul`.
- **All libraries** (under a minute): `scripts/analyze-all-libraries.sh --save`.
