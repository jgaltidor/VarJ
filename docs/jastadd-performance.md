# JastAdd performance: lessons learned

During Phase 6, the experiment harness took over an hour on all libraries; Guava's method-body analysis alone ran for over 30 minutes. With two changes the full run takes 16 minutes, with identical stats, rewrites and compile results. This page records what caused it, how it was found, what changed, and the rules for writing new attributes.

## Results

| Run (all libraries, all modes) | Total | One Guava step | Results |
|---|---|---|---|
| Before | over 1 hour (stopped) | ~30 min (sig rewrite: 29 min; bodies `InferStats`: still running at 33 min) | — |
| Fix 1: overriding lookups precomputed | 40 min | 6–16 min | identical |
| Fix 2: phased evaluation | 16 min | ~3.5 min | stats, rewrites and compile results identical; some per-declaration "fixed" became "rewritable" (see below) |

JPaul (all modes) takes 7 seconds, which makes it usable as a fast regression check (`ui.LibraryRegressionTest`).

## The cause: caching inside circular evaluation

Three facts about JastAdd 2.3, the version ExtendJ uses:

1. **Only `lazy` and `circular` attributes are cached.** A plain `syn` or `inh` attribute is recomputed on every call. (`--cache=all` makes every attribute lazy, but because of point 2 it wouldn't have helped here.)
2. **Inside a circular evaluation, even a lazy attribute is cached only for the current iteration.** The generated code shows it (from `MethodDecl.java`):

   ```java
   if (overridingMethodsAttr_computed == ASTState.NON_CYCLE
       || overridingMethodsAttr_computed == state().cycle()) {
     return overridingMethodsAttr_value;
   }
   overridingMethodsAttr_value = ...;
   if (state().inCircle()) {
     overridingMethodsAttr_computed = state().cycle();      // this iteration only
   } else {
     overridingMethodsAttr_computed = ASTState.NON_CYCLE;   // kept for good
   }
   ```

   This is for correctness: a value computed mid-fixpoint may have read unfinished values of circular attributes.
3. **Every circular attribute reached during a fixpoint joins one cycle.** JastAdd doesn't split the evaluation into independent fixpoints. All of them are iterated together until nothing changes, and only then are the values final.

In VarJ, the rewrite check (`isRewritable`) and the influence graph (`reachableINodes`) are circular, and they were the first to need variance results. So the whole variance fixpoint (`VVar.eval`) ran inside their cycle, and with it everything the variance analysis calls: constraint generation (`VVar.bounds`, `getMemberAccesses`, which walks a method body), the overriding lookups (`findSubtypes`, which walks the whole program and isn't cached at all), and ExtendJ's own circular `subtype()`. All of that was redone on every iteration of the outer fixpoint, and Guava, with the most types and the deepest hierarchies, needs many iterations.

The 2012 JastAdd behind the legacy build kept lazy values computed inside a circle. That's unsound in general, but it's why the 2014 tool was fast.

## How it was found

- **Step timestamps** of the harness output showed which library and step was slow.
- **`jstat -gcutil <pid>`** showed only about 2 seconds of GC in total: the JVM wasn't short of memory, just busy.
- **`jstack <pid>`, sampled a few times,** showed the same chain every time. The first time it was `VVar.eval → UVar.bounds → hierarchyParams → hierarchyMethods → overridingMethods → findSubtypes`. After fix 1, it was deep recursion in `reachableINodes`.
- **The generated code** (`build/generated-src/`) confirmed the per-iteration caching (above). Reading what JastAdd generates is the quickest way to see what an attribute declaration actually does.

## The changes

### Fix 1: precompute the overriding lookups (`VirtualMethods.jrag`)

`MethodDecl.overridingMethods()` and `overriddenMethods()` depend only on the class hierarchy. They're now computed once for every source method, after compilation and outside any circle, and kept in plain fields. Methods outside the source fall back to the original attributes, renamed `overridingMethodsAttr`/`overriddenMethodsAttr`. Plain fields, not cached attributes, are used because `subtype()` is circular in ExtendJ.

### Fix 2: evaluate in phases (`PhasedEvaluation.jrag`)

`Program.evaluateInPhases()` runs after compilation (`AnalysisSettings.compile()`). Each phase is started outside any circle, so JastAdd caches its results permanently:

1. **Structure:** fix 1's lookups, and `VVar.bounds()` for every variance variable reachable from the source: the type parameters of generic types, the use-site variables of method parameters (method-body analysis only), and every variable their constraints mention (a worklist).
2. **Variance:** `VVar.eval()` for each of those variables. Each top-level call runs its own fixpoint to completion, so every variance result is final.
3. **Influence graph:** `succ()` for every influence node reachable from the source (a worklist), then `reachableINodes()` for each.

After that, the tools only read cached values. `isRewritable` is the one fixpoint left to compute on demand, and it's cheap because everything it reads is final.

## A correctness bug it also fixed

The influence graph depends on variance results. `succ()` comes from the collection attribute `assignedTo()`, whose contributions are filtered by `isUseful()`, which calls `mayPromoteWildcard()` and so `VVar.eval()`. JastAdd collects a collection attribute's contributions **once** and never again. Before the phases, that collection ran inside a circle, so it could see unfinished variance values: the graph got extra edges, and some declarations looked blocked from rewriting when they weren't.

With phases, every variance result is final before the graph is built. Across the libraries, 2 to 55 declarations per library and mode changed from "fixed" to "rewritable", never the other way. None of them changes type, because their types can't take a wildcard anyway (for example, `Node<E>` with an invariant `Node`). So the stats and rewrites are unchanged. The 2014 author hit the same problem: a comment on `InfluenceNode.mayPromoteWildcard` says `lazy` was removed because "JastAdd was caching the incorrect value (the initial circular attribute value for VVar.eval())".

## Rules for new attributes

- **Know which attributes run inside a fixpoint.** Anything reachable from a circular attribute (`VVar.eval`, `isRewritable`, `reachableINodes`, `varBoundClosure`, `typedefClosure`, and ExtendJ's own, such as `subtype`) is recomputed on every iteration unless it was already computed outside the circle.
- **Separate structural attributes from fixpoint-dependent ones.** If a value depends only on the program (types, hierarchy, method bodies), compute it in phase 1, or make sure something does before any circle starts. If it depends on variance results, compute it after phase 2.
- **Collection attributes are collected once.** A `coll` whose contributions (or `when` conditions) read fixpoint results must first be evaluated after those results are final.
- **Don't fix speed by making attributes `lazy` or `circular`.** Inside a circle neither keeps values across iterations. Change *when* attributes are evaluated instead.
- **Read the generated code** when unsure what an attribute declaration does.

## Checking that an optimization doesn't change results

1. `./gradlew test`: the unit tests compare with the legacy baseline, and the known-issue and JPaul regression tests run in seconds.
2. `scripts/experiments.py run`, then compare every library's outputs with the previous run: stats (ignoring `runningTime`), per-item details, rewrite logs, and compile results. Any difference must be explained.
3. Profile with `jstack` sampling before and after, to confirm the hot path is gone rather than moved.
