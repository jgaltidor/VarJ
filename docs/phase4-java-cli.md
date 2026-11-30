# Phase 4: command-line tools in Java

Date: 2026-11-30. Branch: `java-cli`.

**Result:**
- The Scala `ui/` code (8 files, about 1.4k lines) is rewritten in Java, and Scala is gone from the build.
- JCommander 1.82 and Gson 2.11.0 come from Maven. These are the newest versions that run on Java 8.
- `./gradlew installDist` builds all the tools.
- `src/3rd_party_libs/` (the Scala download script) is deleted.

## Running the tools

```bash
./gradlew installDist
build/install/varj/bin/varj -m mods.txt -d out src/          # ui.RewriteAllSources
java -cp 'build/install/varj/lib/*' ui.InferStats --texout t.tex --json s.json src:Name
```

All the legacy entry points are available: `FilesCLParser`, `LookupVar`, `AnalyzeType`, `InferStats`, `TexTable`, `RewriteClasses`, `RewriteAllSources`, `RewriteSelected`, and `PrintFBoundInfo`. Their options are unchanged. They run on JDK 8 and on JDK 21. Without `-j -bootclasspath -j <rt.jar>`, they analyze against the running JDK's class library, which changes some results (see `docs/phase3-port-results.md`).

## Comparison with `experiments/baseline-legacy/`

`tools/compare-baseline/compare.sh` now runs the real tools. It runs every step of the legacy `src/VarJFrontend/test.sh` and the library runs of `docker/legacy/run-baseline.sh`, all against JDK 7's `rt.jar`.

| Input | Output | Result |
|---|---|---|
| unittests | `FilesCLParser`, `LookupVar`, `AnalyzeType`, `InferStats` on 2 libraries | all run successfully (`test.sh` only checks that) |
| unittests | `InferStats` stats JSON, sig and bodies | **identical** (ignoring `runningTime`) |
| unittests | `TexTable` output (`table.tex`) | **identical**, byte for byte |
| unittests | rewrite pairs 1–4 (`RewriteClasses`, `RewriteAllSources`, `RewriteSelected` ×2), sig and bodies | rewrite logs and rewritten sources **identical**, and all 8 rewritten source sets compile |
| jpaul | `RewriteAllSources` logs | **identical** |
| Apache | `RewriteAllSources` logs | 4 / 3 lines differ, the same as in Phase 3 |
| jpaul, Apache | `InferStats` stats JSON | **variance counts identical; declaration and flows-to counts differ** (below) |

### Library stats: an open difference from Phase 3

Phase 3 compared only rewrite logs, so the library stats JSON is compared here for the first time. The Java tools reproduce the unittests stats exactly, so the CLI port isn't the cause. The differences come from the counting attributes in `Stats.jrag`, run on ExtendJ.

**What matches.** All variance counts are identical for jpaul and Apache: type parameters and generic types by variance, recursive variances, and mono types. Unnecessary wildcards are identical too.

**What differs.** These counts differ:
- parameterized declarations (`totalPDecls`), which is 2 fewer
- rewritable declarations
- flows-to set sizes, which are about 30% smaller
- for Apache, the rewritten and over-specified counts

| Stat (classes) | jpaul sig: legacy → ExtendJ | Apache sig: legacy → ExtendJ |
|---|---|---|
| `totalPDecls` | 1350 → 1348 | 3357 → 3355 |
| `totalRewritablePDecls` | 1085 → 1111 | 2567 → 2609 |
| `totalFlowsTo` | 21059 → 13739 | 402360 → 298080 |
| `totalRewritten` | 137 → 137 | 565 → 334 |
| `totalArgActuals` / `totalOverSpecified` | same | 1191/191 → 1005/155 |

**A clue.** For Apache, the legacy tool's own `totalRewritten` (566, classes plus interfaces) doesn't match its own rewrite log, which has 322 rewrites. ExtendJ reports 335, against 326 in its log. So the legacy number counts more than what was rewritten. One possible cause: the `num*InSig` attributes walk each type's subtree, and `ProgramQuery.getTypes` also lists nested types separately. That would count nested declarations twice, though it would do so in both versions. **This hasn't been explained yet.** These numbers feed the paper's Table 3 (rewritable and rewritten declarations, flows-to sizes), so they need an explanation before the experiment harness reports them (Phase 6).

## Other changes

- **Sharing between the rewriting tools.** `RewriteClasses`, `RewriteAllSources` and `RewriteSelected` share the `-m`/`-d` options and the apply-rewrites step in a new `RewriteCLParser`. Each Scala tool had its own copy.
- **Tables.** `TexTable` merges the Scala `Table1` … `Table12` into six tables, each with a one-mode and a two-mode form. The output is unchanged. The standalone `main`s of `Table3`–`Table6` and `VarStatsTester` are dropped: no script used them. `TexTable`'s `main` writes the same file as before.
- **Locale.** Percentages and decimals are formatted in `Locale.US`, so the output no longer depends on the machine's locale.
- **Quirk kept.** With a single library, the "Total" row is that library's own object, so the library is renamed "Total" in the JSON. The Scala `reduceLeft` did the same, and the baseline's JSON shows it. It's kept so outputs match.
- **`GenericTypeDecl` access.** `GenericTypeDecl` is package-private in ExtendJ (R9401's was public). The tools use the new `TypeDecl.typeParamDVars()` and `TypeDecl.printGenericInfo()` from `ExtendJCompat.jrag`.
- **Unused vendored copy.** `src/jcommander-master/` (vendored JCommander) is no longer used by the build. It's still in the repo.
