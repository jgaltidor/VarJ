# Phase 3: VarJ's aspects ported to ExtendJ

Date: 2026-11-30. Branch: `port-aspects`.

**Result:** `./gradlew compileJava` succeeds, and the analysis runs. On the inputs captured in `experiments/baseline-legacy/`, the rewrites match the legacy tool:

| Input | Mode | Rewrite log | Rewritten sources |
|---|---|---|---|
| unittests | sig, bodies | identical (33, 44 lines) | identical, and they compile |
| jpaul | sig, bodies | identical (201, 243 lines) | not compared (not in the baseline) |
| Apache collections | sig | 4 extra lines out of 571 | not compared |
| Apache collections | bodies | 2 extra, 1 missing out of 602 | not compared |

Rewrite logs are compared as sorted lines, because the legacy tool's order varies (see `experiments/baseline-legacy/README.md`).

**These matches need JDK 7's class library** (see "Class library" below).

## How to reproduce

*`tools/compare-baseline/` was removed in Phase 6: `./gradlew test` and `scripts/experiments.py` replace it.*

*Since Phase 4 the script runs the real command-line tools instead of the temporary `RewriteAll.java` described below, and compares more outputs; see `docs/phase4-java-cli.md`.*

```bash
JAVA_HOME=<JDK 21> tools/compare-baseline/compare.sh [unittests|jpaul|apache|all]
```

The script builds VarJ and runs `tools/compare-baseline/RewriteAll.java`, a temporary driver that does what `ui.RewriteAllSources` does (that CLI is Scala and gets rewritten in Java in Phase 4). Then it diffs the output against the baseline. It runs VarJ on JDK 8 with `-bootclasspath` set to JDK 7's `rt.jar`, which it copies out of the `varj-legacy-build` Docker image (or from `$JDK7_RT`). Outputs go to `build/compare-baseline/`. Phase 4 and Phase 6 replace the script.

## What changed

On top of the Phase 1 spike patches (applied in Phase 2):

1. **72 javac errors fixed.** A new aspect, `ExtendJCompat.jrag`, collects replacements for R9401 APIs that ExtendJ removed:
   - parameterized types' type arguments
   - `sourceMethodDecl()`/`sourceVariableDecl()`. ExtendJ's substituted members have no link back, so they're mapped through the enclosing member's original by index.
   - `Variable.asInfluenceNode()`
   
   Other fixes: iterator APIs, the driver (`VarFrontend` on `Frontend.run`), and a few missing equations.
2. **`ASTNode.toString()` no longer pretty-prints.** In ExtendJ it returns the class name (debug only). The rewrite text (`wildString`, `writeToWildcards`) now uses `prettyPrint()`. The compiler doesn't catch this, so the output would have been wrong.
3. **Circular attributes didn't converge.** JastAdd 2.3 detects a fixpoint with `Object.equals`, but `Value` only had an `equals(Value)` overload, and `meet`/`join`/`transform` return new objects. As a result, `VVar.eval()` looped forever. `Value` now has `equals(Object)`/`hashCode()`. This was risk 3 in the Phase 1 report.
4. **Fields are checked per declarator.** R9401 split `T a, b;` into one field per variable. ExtendJ keeps one `FieldDecl` with several declarators, so private-this and the type-structure checks now work per declarator. This fixes the broken spike patch (risk 1 in the Phase 1 report).
5. **New Java constructs.** These are equations for `Variable` kinds R9401 didn't have (enum constants as non-fields, multi-catch, and inferred lambda parameters) and for lambda parameters in the overriding hierarchy (risk 4). A Java 8 smoke test with typed and inferred lambdas, multi-catch, enums, and multi-declarator fields runs in both modes, and its rewritten code compiles.
6. `src/JastAddJ_R9401/` is deleted. It's still at the tags.

## Differences from the baseline, explained

### Class library (environment, not the port)

ExtendJ reads the JDK classes of the JVM it runs on unless `-bootclasspath` is given. On JDK 8, jpaul is missing 19 rewrites in sig mode and 9 in bodies mode, with no extra ones. Every missing rewrite is `Iterable<X>` → `Iterable<? extends X>`. JDK 8 added `forEach(Consumer<? super T>)` and `spliterator()` to `java.lang.Iterable`, which changes the variance VarJ infers for it. With JDK 7's `rt.jar`, which is what the baseline ran on, jpaul matches exactly.

**Consequence:** results depend on the class library, so the experiment harness (Phase 6) must record which library it used. Paper reproduction should use a JDK 7 (or 6) `rt.jar`. The devcontainer (Phase 5) needs a way to supply one.

### Apache collections (frontend type checking)

There are 4 differences in sig mode and 3 in bodies mode. All of them are at raw-type or unchecked-conversion sites, where ExtendJ's type checker behaves differently from R9401's:
- `ComparatorUtils.java:73,86`: `new Comparator[]{...}` (a raw array) passed to a generic method. ExtendJ reports unchecked conversions there.
- `collection/TransformedCollection.java:137`: next to a raw `Collection` conversion at line 130. The legacy rewrite `Collection<? extends I>` → `Collection<?>` is missing.
- `BeanMap.java:431`: `valueIterator()` returns an anonymous `Iterator<Object>`.

The two compilers also report different semantic errors. ExtendJ reports 4 errors on Apache (`SwitchTransformer` ×2, `SwitchClosure`, `TransformedBag`), where R9401 reported 2 in `functors/`. On jpaul, ExtendJ reports 1 (`DiGraph.java:698`), where R9401 reported none. jpaul still matches exactly.

Each of these differences still needs an item-by-item explanation. Phase 6's harness, with its per-type-parameter output, is the place to do that.

## Notes for later phases

- `VirtualMethods.jrag` defines `MethodDecl.getParameter(i).overridingParams()` as `hierarchyParams(i)`, not `overridingParams(i)`. That looks like a legacy bug, but it's kept so results match the baseline. Revisit it in `wildj`.
- JastAdd 2.3 caches non-circular attributes inside a circular evaluation only for the current iteration. Running time hasn't been measured (timing is deferred), but Apache takes about 2.5 minutes per mode.
