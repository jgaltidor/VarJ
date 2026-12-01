# Phase 4: command-line tools in Java

Date: 2026-11-30. Branch: `java-cli`.

**Result:**
- The Scala `ui/` code (8 files, about 1.4k lines) is rewritten in Java, and Scala is gone from the build.
- JCommander 1.82 and Gson 2.11.0 come from Maven. These are the newest versions that run on Java 8.
- `./gradlew installDist` builds all the tools.
- `src/3rd_party_libs/` (the Scala download script) and `src/jcommander-master/` (vendored JCommander) are deleted.

## Running the tools

```bash
./gradlew installDist
build/install/varj/bin/varj -m mods.txt -d out src/          # ui.RewriteAllSources
java -cp 'build/install/varj/lib/*' ui.InferStats --texout t.tex --json s.json src:Name
```

All the legacy entry points are available: `FilesCLParser`, `LookupVar`, `AnalyzeType`, `InferStats`, `TexTable`, `RewriteClasses`, `RewriteAllSources`, `RewriteSelected`, and `PrintFBoundInfo`. Their options are unchanged. They run on JDK 8 and on JDK 21. Without `-j -bootclasspath -j <rt.jar>`, they analyze against the running JDK's class library, which changes some results (see `docs/phase3-port-results.md`).

## Comparison with `experiments/baseline-legacy/`

*`tools/compare-baseline/` was removed in Phase 6: `./gradlew test` and `scripts/experiments.py` replace it.*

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

**A clue.** For Apache, the legacy tool's own `totalRewritten` (566, classes plus interfaces) doesn't match its own rewrite log, which has 322 rewrites. ExtendJ reports 335, against 326 in its log.

**Cause found: nested types are counted twice.** The `num*InSig` attributes in `Stats.jrag` add up a type's whole subtree, nested types included. `ProgramQuery.getTypes` also lists every nested type separately, and `InferStats` counts each listed type. So declarations inside nested types are counted twice, once more per level of nesting. Unittests shows this directly: `Seller.java:14` (`Seller<P> owner`, inside the nested class `Inventory`) is the only rewrite inside a nested type, and the stat is 27 against 26 edits. This affects every `num*InSig` stat: parameterized, rewritable, rewritten, and variant declarations, flows-to sizes, and wildcard and over-specified counts. It doesn't affect the variance counts, which `ComputeStats` takes once per listed type.

Rewrite-log edit counts vs `totalRewritten` (classes plus interfaces):

| Run | Legacy: edits / stat | ExtendJ: edits / stat |
|---|---|---|
| unittests sig | 26 / 27 | 26 / 27 |
| unittests bodies | 37 / 38 | 37 / 38 |
| jpaul sig | 116 / 137 | 116 / 137 |
| jpaul bodies | 158 / 188 | 158 / 188 |
| Apache sig | 322 / 566 | 326 / 335 |
| Apache bodies | 353 / 616 | 354 / 382 |

For unittests and jpaul, both tools inflate the count by the same amount. For Apache, the legacy tool inflates it much more. A likely reason is that R9401 and ExtendJ disagree on which nested types exist or are reached: `getNestedTypeDecls()`, anonymous and local classes, and which children a traversal visits. That hasn't been verified yet.

Two other things could make edits differ from declarations, and neither is a bug:
- **No visible change.** `writeWildcardReplaceInfo` skips the edit when the new type text equals the old one, or when the node has no source position (`RewriteWildcardsBase.jadd`).
- **Shared type text.** A declaration like `List<T> a, b;` is two declarations but only one text edit. Unittests and jpaul have none of these.

**Decision needed (Phase 6):** the paper's Table 3 counts may include this double counting. Count each declaration once (fix `InferStats`/`Stats.jrag` so nested types aren't counted twice) and report the legacy-compatible count separately if it's needed to compare with the paper.

## Other changes

- **Sharing between the rewriting tools.** `RewriteClasses`, `RewriteAllSources` and `RewriteSelected` share the `-m`/`-d` options and the apply-rewrites step in a new `RewriteCLParser`. Each Scala tool had its own copy.
- **Tables.** `TexTable` merges the Scala `Table1` … `Table12` into six tables, each with a one-mode and a two-mode form. The output is unchanged. The standalone `main`s of `Table3`–`Table6` and `VarStatsTester` are dropped: no script used them. `TexTable`'s `main` writes the same file as before.
- **Locale.** Percentages and decimals are formatted in `Locale.US`, so the output no longer depends on the machine's locale.
- **Quirk kept.** With a single library, the "Total" row is that library's own object, so the library is renamed "Total" in the JSON. The Scala `reduceLeft` did the same, and the baseline's JSON shows it. It's kept so outputs match.
- **`GenericTypeDecl` access.** `GenericTypeDecl` is package-private in ExtendJ (R9401's was public). The tools use the new `TypeDecl.typeParamDVars()` and `TypeDecl.printGenericInfo()` from `ExtendJCompat.jrag`.
- **Vendored JCommander deleted.** `src/jcommander-master/` is deleted, since JCommander now comes from Maven. It's still available at the tags.
