# JastAdd: lessons learned

What we learned about writing VarJ's analysis as JastAdd aspects woven into ExtendJ (JastAdd 2.3):
- **Performance:** why the full harness run once took over an hour, and the phased evaluation that brought it to 16 minutes (under a minute after the attribute audit).
- **Rules for new attributes**, and **attribute or method?**: when to declare an attribute and when to write a method, and how to cache values read inside a fixpoint.
- **What JastAdd made easy, and what it didn't**, and what carries over to `wildj`.
- **Attribute audit:** what was checked, what was found, and the lessons from it.

## Performance

During Phase 6, the experiment harness took over an hour on all libraries; Guava's method-body analysis alone ran for over 30 minutes. Two changes brought the full run to 16 minutes, and a third, in the attribute audit, to 37 seconds: about 100 times faster in all, with identical stats, rewrites and compile results. This section records what caused it, how it was found, and what changed.

### Results

| Run (all libraries, all modes) | Total | One Guava step | Results |
|---|---|---|---|
| Before | over 1 hour (stopped) | ~30 min (sig rewrite: 29 min; bodies `InferStats`: still running at 33 min) | — |
| Fix 1: overriding lookups precomputed | 40 min | 6–16 min | identical |
| Fix 2: phased evaluation | 16 min | ~3.5 min | stats, rewrites and compile results identical; some per-declaration "fixed" became "rewritable" (see below) |
| Fix 3: reachability by strongly connected component (attribute audit) | 37 s (818–1023 s before it) | ~3 s (bodies `InferStats`, including JVM startup) | identical, including every per-declaration result |

Totals are wall-clock times of `scripts/analyze-all-libraries.sh` (or its predecessor), not the harness's `runningTime`, which times only the statistics loop.

**Fixes 1 and 2 changed *when* attributes are evaluated; fix 3 changed the algorithm.** The transitive closure of the influence graph (`reachableINodes()`) was a circular attribute that united its successors' closures. That's the natural way to write a fixpoint in JastAdd, and it was correct, but on a graph with cycles every iteration re-united large sets (the closures average about 185 nodes in Guava), and it took about 95% of the run time after fix 2. A standard graph algorithm (Tarjan's strongly connected components, `Reachability.jrag`) computes each component's closure once, from the closures already computed for the components it reaches. Lesson: a circular attribute isn't always an efficient way to solve a graph problem, and the cost isn't always caching; profile first (a JFR recording found this in one run; see "Attribute audit").

JPaul (all modes) takes 7 seconds, which made it usable as a fast regression check (`ui.LibraryRegressionTest`). Since fix 3, that test checks all five libraries with a reference run.

### The cause: caching inside circular evaluation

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

In VarJ, the rewrite check (`isRewritable`) and the influence graph (`reachableINodes`) were circular (neither is now; see "Attribute audit"), and they were the first to need variance results. So the whole variance fixpoint (`VVar.eval`) ran inside their cycle, and with it everything the variance analysis calls: constraint generation (`VVar.bounds`, `getMemberAccesses`, which walks a method body), the overriding lookups (`findSubtypes`, which walks the whole program and isn't cached at all), and ExtendJ's own circular `subtype()`. All of that was redone on every iteration of the outer fixpoint, and Guava, with the most types and the deepest hierarchies, needs many iterations.

The 2012 JastAdd behind the legacy build kept lazy values computed inside a circle. That's unsound in general, but it's why the 2014 tool was fast.

### How it was found

- **Step timestamps** of the harness output showed which library and step was slow.
- **`jstat -gcutil <pid>`** showed only about 2 seconds of GC in total: the JVM wasn't short of memory, just busy.
- **`jstack <pid>`, sampled a few times,** showed the same chain every time. The first time it was `VVar.eval → UVar.bounds → hierarchyParams → hierarchyMethods → overridingMethods → findSubtypes`. After fix 1, it was deep recursion in `reachableINodes`.
- **The generated code** (`build/generated-src/`) confirmed the per-iteration caching (above). Reading what JastAdd generates is the quickest way to see what an attribute declaration actually does.

### The changes

#### Fix 1: precompute the overriding lookups (`VirtualMethods.jrag`)

`MethodDecl.overridingMethods()` and `overriddenMethods()` depend only on the class hierarchy. They're now computed once for every source method, after compilation and outside any circle, and kept in plain fields. Methods outside the source fall back to the original attributes, renamed `overridingMethodsAttr`/`overriddenMethodsAttr`. Plain fields, not cached attributes, are used because `subtype()` is circular in ExtendJ.

#### Fix 2: evaluate in phases (`PhasedEvaluation.jrag`)

`Program.evaluateInPhases()` runs after compilation (`AnalysisSettings.compile()`). Each phase is started outside any circle, so JastAdd caches its results permanently:

1. **Structure:** fix 1's lookups, and `VVar.bounds()` for every variance variable reachable from the source: the type parameters of generic types, the use-site variables of method parameters (method-body analysis only), and every variable their constraints mention (a worklist).
2. **Variance:** `VVar.eval()` for each of those variables. Each top-level call runs its own fixpoint to completion, so every variance result is final.
3. **Influence graph:** `succ()` for every influence node reachable from the source (a worklist), then their transitive closures (`reachableINodes()`, computed for all of them at once in `Reachability.jrag`).

After that, the tools only read cached values. (When phases were introduced, `isRewritable` was a fixpoint left to compute on demand; since the audit it isn't circular.)

### A correctness bug it also fixed

The influence graph depends on variance results. `succ()` comes from the collection attribute `assignedTo()`, whose contributions are filtered by `isUseful()`, which calls `mayPromoteWildcard()` and so `VVar.eval()`. JastAdd collects a collection attribute's contributions **once** and never again. Before the phases, that collection ran inside a circle, so it could see unfinished variance values: the graph got extra edges, and some declarations looked blocked from rewriting when they weren't.

With phases, every variance result is final before the graph is built. Across the libraries, 2 to 55 declarations per library and mode changed from "fixed" to "rewritable", never the other way. None of them changes type, because their types can't take a wildcard anyway (for example, `Node<E>` with an invariant `Node`). So the stats and rewrites are unchanged. The 2014 author hit the same problem: a comment on `InfluenceNode.mayPromoteWildcard` says `lazy` was removed because "JastAdd was caching the incorrect value (the initial circular attribute value for VVar.eval())".

## Rules for new attributes

- **Know which attributes run inside a fixpoint.** Anything reachable from a circular attribute (`VVar.eval`, `varBoundClosure`, `typedefClosure`, and ExtendJ's own, such as `subtype`) is recomputed on every iteration unless it was already computed outside the circle.
- **Separate structural attributes from fixpoint-dependent ones.** If a value depends only on the program (types, hierarchy, method bodies), compute it in phase 1, or make sure something does before any circle starts. If it depends on variance results, compute it after phase 2.
- **Collection attributes are collected once.** A `coll` whose contributions (or `when` conditions) read fixpoint results must first be evaluated after those results are final.
- **Don't fix speed by making attributes `lazy` or `circular`.** Inside a circle neither keeps values across iterations. Change *when* attributes are evaluated instead.
- **Read the generated code** when unsure what an attribute declaration does.
- **A collection on an interface gets a false warning.** JastAdd 2.3 copies a `coll` declared on an interface into each implementing class and warns "no contributions for this collection attribute" for each copy, although the contributions (aimed at the interface's attribute) are collected. `InfluenceNode.assignedTo()` (`InfluenceAnalysis.jrag`) prints it four times on every build. JastAdd has no option to turn the check off; declaring the collection on each class instead would need a contribution statement per class.

## Attribute or method?

Aspects can add either JastAdd attributes (`syn`, `inh`, `coll`, `circular`, optionally `lazy`), whose evaluation and caching JastAdd controls, or ordinary Java methods and fields (intertype declarations), which run in full every time they're called. Choose by what the computation is and where it will be evaluated.

**Use an attribute when:**
- **it's a pure function of the AST**: no side effects, the same answer every time for the same tree. JastAdd may evaluate attributes in any order and any number of times, so even a non-`lazy` `syn` must not write output or change state. Example: `Expr.nodesAffectingType()`.
- **it needs context from an ancestor**: an inherited attribute (`inh`, with `eq Parent.getChild().attr() = ...`). A method can't easily ask "what does my parent define for me?". Examples: `Expr.destinationNode()` (an argument asks its call for its parameter), ExtendJ's `program()` and `unknownConstructor()`.
- **it needs a fixpoint**: a circular attribute, which JastAdd iterates from its start value. Examples: `VVar.eval()`, `InfluenceNode.isRewritable()`. A method would recurse forever or need hand-written iteration.
- **it gathers contributions from across the tree**: a collection attribute (`coll` with `contributes`). Example: `InfluenceNode.assignedTo()`, the influence graph's edges.
- **it's expensive and read many times, outside any circle**: make it `lazy`. Example: `MethodDecl.sourceMethodDecl()`.

A non-`lazy` `syn` is recomputed on every call, so it's essentially a method with per-subclass equations; it's still bound by the no-side-effects rule.

**Use a method when:**
- **it has side effects that matter**: writing output files, or changing the tree. `prettyPrint()` writes to a stream, `rewriteTypesInSig()` writes edits to the `-m` file, and `Program.findSubtypes` calls `loadAllSourceFiles()`, which can add compilation units (it was a `syn` until 2026-12-01). Caching or reordering them would be wrong.
- **it depends on state that changes during a run.**

Two exceptions are fine in attributes, because nothing the analysis computes depends on them:
- **Log messages.** Several attributes (`varBounds`, `getMemberAccesses`, ...) log at `-v` levels. How often a message appears depends on caching, but no result does.
- **Reading final, read-only global settings.** `VVar.bounds()` and `isRewritable()` read `settings()` (the analysis and rewrite strategies). `AnalysisSettings`'s fields are `final` and set once per run, so cached values stay valid.
- **it must run every time it's called**: for example, a traversal that fills a collection passed in (`collectConditionalBranchNodes(Set nodes)`).

**Read inside a fixpoint? A `lazy` attribute, evaluated in a phase.** A value that's a pure function of the tree, expensive, and read inside a circular evaluation (e.g., from `VVar.eval`) is cached only for the current iteration if it's first evaluated inside the circle, and recomputed on the next. So evaluate it in `Program.evaluateInPhases()`, outside any circle, for every node the fixpoint can ask about; from then on the fixpoint reads the cached value. With `--safeLazy`, JastAdd never keeps a value computed inside a circle (possibly from unfinished values of circular attributes, such as ExtendJ's `subtype()`) beyond its iteration, so this is also correct for values first asked for later, inside a circle. Examples:
- `MethodDecl.overridingMethods()` / `overriddenMethods()` (phase 1)
- `Program.conditionalBranchNodes()`, `Program.unresolvedCallNodes()`, `parametersMayGeneralize()` (after phase 3)

Use a method with a memo field, guarded by `!state().inCircle()` (so it behaves like a lazy attribute), only when an attribute isn't allowed: `Program.subtypesOf(TypeDecl)` (`findSubtypes` can add compilation units to the tree), and `reachableINodes()` (`Reachability.jrag`, computed for all nodes at once).

(Until the audit, this rule said to use memo methods for every such value, because a lazy attribute "gets no lasting benefit" inside a circle. That was wrong: the benefit comes from evaluating in a phase, which works the same for a lazy attribute, as its generated code shows.)

**Also weigh:**
- **Parameterized attributes** (`rewriteCheck(RewriteStrategy)`) are cached per argument value in a map, so the argument needs proper `equals`/`hashCode`, and many distinct arguments use memory.
- **Circular attributes** need values that move monotonically on a finite lattice, and the fixpoint is detected with `Object.equals`.
- **Equations are generated into each subclass.** Code in a `syn` body declared on an interface such as `InfluenceNode` is compiled in every implementing class, so a cast like `(MethodDecl) this` fails to compile in `ParameterDeclaration`'s copy; cast through `Object` or use an equation on the specific class.
- **Debugging** generated attribute code is harder than stepping through a method; a minor reason to keep imperative traversals as methods.

Rule of thumb: an attribute if it's declarative and depends only on the tree (and final settings), especially for inherited context, fixpoints or contributions from across the tree; a method if it changes anything other than the log or depends on anything else; and in VarJ, if the value is read inside a circle, an attribute evaluated in a phase (a memo method only where an attribute isn't allowed).

## What JastAdd made easy, and what it didn't (2026-12-01)

Written after the unsafe-rewrite fixes (`docs/known-unsafe-rewrites.md`), which added several analysis rules in a day.

**What it made easy.** Each fix was small because the facts it needed were already available as attributes, each a single declaration on the right node type: `decl()` (which method a call resolves to), `destinationNode()` (an inherited attribute: an argument asks its call which parameter it flows to, with no visitor carrying a context or a symbol table), `nodesAffectingType()`, and ExtendJ's `overriddenMethods()`, `memberMethods(name)`, `moreSpecificThan()`, `boxed()` and `erasure()`, already correct for generics. So each rule reads close to how it was stated. The unresolved-call condition, for example, is "for each call whose `decl()` is unknown, collect `nodesAffectingType()` of its arguments and receiver". Traversal order, scopes and caching don't appear in it.

**What it didn't hide.** Caching and evaluation order leaked back in. Values read inside fixpoints had to be evaluated in phases, because JastAdd 2.3 caches values computed inside a circular evaluation only per iteration (see "Performance" and "Attribute or method?"). At first we wrote most of the new logic as methods with memo fields guarded by `state().inCircle()`; the audit found that lazy attributes evaluated in the same phases do the same, and converted them. The rules themselves stayed pure functions of the tree, which kept them readable, but deciding *when* they're evaluated was our job. And the discipline that attributes are side-effect free is kept by hand: `Program.findSubtypes` was a `syn` attribute that could add compilation units to the tree, until a review caught it.

**What carries over to `wildj`.** `wildj` uses a plain Java solver, not JastAdd (`docs/roadmap.md`, "Decisions (Repo 2)"). What made the rules readable here is the separation, not the tool: write each rule as a pure function over the program's facts (JDT bindings there), keep caching and evaluation phases explicit and outside the rules, and settle new rules first in VarJ, where they're quick to express and to test on the libraries, recording each as a specification (rule, soundness argument, examples, tests) as `docs/known-unsafe-rewrites.md` does.

## Attribute audit (2026-12-01)

An audit of the attributes in `src/main/jastadd/` (about 180 declarations: 6 circular, 2 nonterminal, 44 parameterized, 11 inherited, 1 collection), against the JastAdd reference manual and the generated code.

**The JastAdd options in effect** (ExtendJ's plugin defaults; `./gradlew generateAst --info` shows them): `--safeLazy` (the manual's recommendation: values cached during a cycle are kept only for that iteration, which is the behavior "Performance" describes), `--visitCheck=false`, `--cacheCycle=false`, `--rewrite=cnta`.

**Checked and fine:**
- *Circular attributes* (`VVar.eval`, `varBoundClosure`, `reachableINodes`, both `typedefClosure`s, `isRewritable`): each moves monotonically on a finite lattice from its start value, as the manual requires. JastAdd's fixpoint test is `AttributeValue.equals`, which uses `equals`: `Value` has value equality, and the sets compare by contents. `ParClassDecl`, which inherits equations from both `ClassDecl` and `ParTypeDecl`, gets the `ParTypeDecl` equation of `typedefClosure`, as intended.
- *Parameterized attributes* are cached in a map keyed by their arguments. The arguments are AST nodes (identity, which is right for nodes), `int`s, the run's single strategy object, or `DVar`/`UVar` (value equality by name).
- *Nonterminal attributes*: `getDVar(TypeVariable)` and `getUVar(int)` are `syn nta`, so they're cached per argument and return the same node on every call.
- *Inherited attributes without a default equation* (`sourceFieldDeclarator`, `hierarchyParams`, `overridingParams`): if no ancestor defines one, the generated lookup walks past the root and throws a `NullPointerException`, with no error at build time (the manual doesn't say what happens). Their equations cover every place ExtendJ's grammar can put a `FieldDeclarator` (`FieldDecl`, its substituted copy) or a `ParameterDeclaration` (`MethodDecl`, `ConstructorDecl`, `BasicCatch`, `DeclaredLambdaParameters`), so this can't happen today. A new grammar position would need an equation.
- *Side effects*: only log messages (fine) and, until it was fixed, `findSubtypes`.

**Findings:**
1. **`reachableINodes()` is ~95% of the run time.** A JFR profile of Guava's method-body analysis (`InferStats`): nearly all samples are `HashMap` iteration and insertion inside `reachableINodes_compute`. The circular attribute unions its successors' closures, and on a graph with cycles it re-unions large sets on every iteration (`totalFlowsTo` is 709,240, about 185 per declaration). Everything else, including ExtendJ's compilation and the variance fixpoint, is about 5%; no non-lazy attribute shows up. The closures are needed (the flows-to statistics count their sizes), but they can be computed once per strongly connected component of the influence graph, in reverse topological order, sharing one set per component.
2. **`isRewritable` is `circular` without depending on itself.** Its body reads `rewriteCheck` and `reachableINodes()`, and nothing they call reads `isRewritable`. Being circular puts the rewrite check inside a cycle, which is why `conditionalBranchNodes`, `unresolvedCallNodes` and `parametersMayGeneralize` had to be memo methods filled in a phase rather than `lazy` attributes. Alternatively, it could be defined over `succ()` (rewritable if its own check passes and every successor is rewritable, a greatest fixpoint from `true`), which is equivalent and needs no closure.
3. **Minor:** `DVar` and `UVar` compute `equals` and `hashCode` by formatting a string each time; a parameter in a substituted copy gets its own `UVar` node, whose fixpoint is computed separately from the source parameter's; `lazy` on the circular `VVar.eval` and `varBoundClosure` is redundant (circular attributes are always cached). None shows up in the profile.

**Fixed** (each its own commit; `./gradlew test` and `experiments.py check` on Guava, JScience, Apache and Trove show no differences):
1. `reachableINodes()` is computed once per strongly connected component (`Reachability.jrag`, Tarjan's algorithm). The run of all libraries (`scripts/analyze-all-libraries.sh`, both modes, with rewriting and compiling) went from 818–1023 seconds to 37, with identical results.
2. `isRewritable` is a `lazy` attribute, not a circular one.
3. The memo methods that were pure became `lazy` attributes, still evaluated in phases (see "Attribute or method?").
4. The minor items: `DVar`/`UVar` compute their name key once (`key()`, lazy); a parameter of a substituted copy uses its source parameter's `UVar` (`uvar(i)`); and `VVar.eval` and `varBoundClosure` drop the redundant `lazy`.
5. `InfluenceNode.mayPromoteWildcard()` is `lazy` again. The 2014 code had removed `lazy` because the 2012 JastAdd cached a value computed from `VVar.eval()`'s start value; with `--safeLazy` and phases that can't happen.

**Lessons:**
- **JastAdd's cycle check can't be turned on for VarJ.** With `--visitCheck=true`, the generated code throws "Circular definition of attribute" when an attribute that isn't declared `circular` is re-entered. ExtendJ itself re-enters `Expr.type()`, `MethodAccess.applicableCandidates()` and `applicableByStrictInvocation()` (Java 8 poly expressions) during compilation, so every tool fails before VarJ's analysis starts, which is presumably why ExtendJ turns the check off. So an undeclared cycle among VarJ's attributes wouldn't be reported; it would recurse until a `StackOverflowError`, or silently use an intermediate value. Check new attributes for cycles by reading their dependencies.
- **Changing JastAdd options doesn't regenerate the code.** After a temporary `extraJastAddOptions` change in `build.gradle` was reverted, Gradle didn't rerun the JastAdd task, and a later run (the profile) failed with errors from code still generated with the experimental option. After changing JastAdd options, run `./gradlew generateAst --rerun-tasks`, and check the generated code (e.g., `grep "Circular definition" build/generated-src/...`).
- **Know what a timing field measures.** The harness's `runningTime` is in milliseconds and covers only the statistics loop in `ComputeStats`, after the analysis has run. Reading it as the analysis time in seconds overstated the first speedup reported here (corrected before merging). Time the whole run instead (`time scripts/analyze-all-libraries.sh`).
- **Measure before optimizing.** The audit's list of non-lazy attributes that "look expensive" turned out not to matter; one sampling profile showed that a single circular attribute dominates.

## Checking that an optimization doesn't change results

1. `./gradlew test`: the unit tests compare with the legacy baseline, and and the known-issue and library regression tests check every library against the reference run.
2. `scripts/experiments.py run`, then compare every library's outputs with the previous run: stats (ignoring `runningTime`), per-item details, rewrite logs, and compile results. Any difference must be explained.
3. Profile with `jstack` sampling before and after, to confirm the hot path is gone rather than moved.
