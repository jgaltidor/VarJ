# Legacy baseline (Roadmap: Repo 1, Phase 0)

Outputs of the **pre-modernization VarJ**: tag `VarJ-pre-modernization` (`d122cf7`), built with JastAddJ R9401, JastAdd2 R20121122, Ant 1.9.16, Scala 2.9.2, and Zulu JDK 7. Captured 2026-11-29 with:

```
docker/legacy/run-baseline.sh            # defaults: VarJ-pre-modernization → experiments/baseline-legacy
```

The script streams the tagged source into the container with `git archive`, so the working tree isn't touched. Zulu 7 images are amd64-only; on Apple silicon the run uses emulation.

These files are the reference that later phases (the ExtendJ port, and the experiment harness) diff against. Differences are expected. Explain them; they don't need to be eliminated.

## Contents

| Path | What |
|---|---|
| `test/` | Outputs of `src/VarJFrontend/test.sh` on `unittests/`: `sig.json`/`bod.json` (stats totals), `rewriteinfo{1..4}_{sig,bodies}.txt` (per-declaration rewrite logs), `rewrittenSources*/` (rewritten code; every set recompiled with `javac`), `table.tex` |
| `libs/{jpaul,apache}_{sig,bodies}.json` | `InferStats` totals with the same arguments as `scripts/analyze_{jpaul,apache}[_bodies].sh`, plus `--json` |
| `libs/*_rewriteinfo.txt` | Per-declaration rewrite logs from `RewriteAllSources -m` (rewritten library sources weren't recompiled) |
| `libs/*.tex`, `*.log` | LaTeX tables and console logs |
| `build.log`, `test.log`, `toolchain.txt`, `source-ref.txt` | Build and run metadata |

## Summary (classes + interfaces)

| Run | Co params | Contra params | Bi params | Inv params | Useless wildcards | Rewritable decls | Rewritten |
|---|---|---|---|---|---|---|---|
| unittests sig | 5 | 2 | 0 | 14 | 0 | 69 | 27 |
| unittests bodies | 6 | 2 | 2 | 11 | 1 | 69 | 38 |
| jpaul sig | 12 | 13 | 6 | 132 | 2 | 1096 | 137 |
| jpaul bodies | 12 | 14 | 6 | 131 | 2 | 1078 | 188 |
| apache sig | 45 | 26 | 12 | 353 | 394 | 2605 | 566 |
| apache bodies | 45 | 27 | 12 | 352 | 394 | 2529 | 616 |

## Comparing against this baseline

The legacy tool's **results are deterministic**, but parts of its output aren't. A second run (2026-11-29) produced identical variance counts, wildcard counts, rewrite counts, rewritten sources, and LaTeX tables. These differed:
- **`runningTime`** in the stats JSON. Ignore this field when comparing.
- **Line order** in some rewrite logs (`rewriteinfo*.txt`) and in console logs. This comes from iterating over hash sets. Compare these as sorted lines. Don't sort the committed files, though: a file's rewrite lines are followed by a `|-1|-1|-1|-1|` separator line, and sorting would break that grouping.

## Known quirks of the legacy run

- JastAddJ R9401 reports **2 semantic errors** while type-checking Apache collections (`functors/…`): "return value must be an instance of `Transformer<I, O>` which `Transformer<? super I, ? extends O>` is not". These come from R9401's limited wildcard handling, not from VarJ. The analysis prints them and continues. ExtendJ may not report them.
- Guava, JScience, Trove, and the JDK weren't captured. Only jpaul and Apache collections were, as planned.
- No per-type-parameter variance list exists yet. That output is added by the experiment harness (see `docs/roadmap.md`). Until then, the per-declaration rewrite logs are the most detailed reference.
