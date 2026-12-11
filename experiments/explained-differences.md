# Explained differences

How the current results (`experiments/baseline-extendj/`, the reference run) differ from the paper (`paper-oopsla2014.json`, Figures 7 and 8) and from the legacy tool's outputs (`baseline-legacy/`). Each difference is explained here, though not necessarily eliminated. To see them:

```
scripts/experiments.py compare --current experiments/baseline-extendj --baseline experiments/baseline-legacy
```

The correctness criterion is that rewritten code still compiles: more wildcards are fine if javac reports no new errors. Since 2026-12-01 it's also that a rewrite must not change which method a call resolves to (`docs/known-unsafe-rewrites.md`).

## Summary

| Compared | What matches | What differs | Why |
|---|---|---|---|
| Unittests vs. legacy | everything but 6 stats per mode | declaration counts, by 1 | [counting](#1-each-declaration-is-counted-once) |
| JPaul vs. legacy | variance counts; rewrite logs (identical, sig and bodies) | declaration counts | [counting](#1-each-declaration-is-counted-once) |
| Apache vs. legacy | variance counts | declaration counts; 4 (sig) and 3 (bodies) rewrites | [counting](#1-each-declaration-is-counted-once); [raw types](#2-raw-types-apache-rewrites) |
| All libraries vs. paper | — | declaration counts; fewer rewrites | [counting](#1-each-declaration-is-counted-once), [safety rules](#6-rewrites-given-up-by-the-safety-rules), plus the above |
| Rewrite then compile | every library, both modes: pass (0 new errors) | — | [unsafe rewrites](#4-rewrites-that-dont-compile) (all fixed) |
| All libraries vs. before the varargs and declared-together fixes | JPaul, Trove | 17 parameters (Apache, Guava, JScience) and 9 JScience locals change status; JScience loses 8 rewrites (sig) and 9 (bodies), Apache gains 1 (bodies) | [varargs, declared together](#8-varargs-overloads-and-variables-declared-together) |
| JPaul bodies vs. before the enhanced `for` change | everything else (other libraries, signature analysis) | 9 parameters get `Collection<? extends ...>` (8 more rewrites), 1 becomes fixed | [enhanced `for`](#9-an-enhanced-fors-collection-doesnt-flow-to-its-loop-variable) |
| All libraries vs. before the type-variable parameter rule | JScience, Trove; every variance | 8 locals become fixed: Apache 4, Guava 3, JPaul 1 fewer rewrites, both modes | [type-variable parameters](#10-parameters-whose-type-is-a-type-variable) |
| Apache bodies vs. before the array element fix | every other library; signature analysis | `TreeBidiMap.Node#K` (`+` to `o`), 73 declarations change status, 4 fewer and 2 new rewrites | [array elements](#11-values-stored-into-array-elements) |
| Apache sig vs. before 2026-12-04 | everything but one variance and its rewrites | `TreeBidiMap.Node#K` (`+` to `o`), 9 fewer rewrites | [private members](#7-a-nested-classs-private-members-used-from-enclosing-classes) |
| Rewrites vs. legacy and before 2026-12-01 | — | 0 to 35 fewer rewrites per library and mode (none in JScience signatures, 2 in Trove); 3 more in Guava (method bodies) | [safety rules](#6-rewrites-given-up-by-the-safety-rules) |
| Apache vs. before the anonymous-class argument fix | every rewrite, variance and per-item line; every other library | `totalFlowsTo`: 67 fewer (`cls`), 1 fewer (`int`), both modes | [arguments of anonymous classes](#14-arguments-of-instance-creations-with-a-class-body) |

The legacy baseline exists only for unittests, JPaul and Apache, since those are the libraries `docker/legacy/run-baseline.sh` ran. For the paper's Apache and JPaul rows, the paper's numbers equal the legacy baseline's (except `averageFlowsToSize`, which differs in the second decimal).

## 1. Each declaration is counted once

**Decided 2026-11-30.** The legacy `Stats.jrag` attributes `num*InSig` summed a type's whole subtree, nested types included, while `InferStats` also counted each nested type separately. A declaration inside a member type was therefore counted once more for each level of nesting. Now `Stats.jrag` skips member types that are counted on their own (`countedInEnclosingType`).

Effects:
- Every count of declarations is lower: parameterized (`totalPDecls`), rewritable, rewritten, and variant declarations; flows-to sizes; and wildcard, over-specified and argument counts. Libraries with many inner classes change most (Guava's `totalPDecls`: 5863 in the paper, 3903 now).
- `totalRewritten` now equals the number of edits in the rewrite log, for every library and mode. The legacy tool's didn't, for example Apache sig: 566 counted vs. 322 edits.
- Variance counts (type parameters and generic types by variance) are unaffected: they were always taken once per type.
- Unittests: in `Seller.Inventory`, `Seller<P> owner` was counted twice. The 6 stats that change by 1 are in `src/test/resources/baseline-differences.json`, which `EndToEndTest` applies.

The legacy tool has no per-declaration output, so for the libraries the count differences can't all be traced to specific declarations. Phase 4 found that the port's counts already differed from the legacy tool's before this fix (`docs/phase4-java-cli.md`), for example the Apache flows-to sizes and rewritable counts. The likely reasons are the raw-type difference (section 2) and R9401 and ExtendJ reaching different nested types. What can be compared item by item does match: the variance counts, and the rewrite logs except for the sites in section 2.

## 2. Raw types (Apache rewrites)

R9401 and ExtendJ model raw types differently:

| | R9401 (legacy) | ExtendJ |
|---|---|---|
| `isParameterizedType()` of a raw type | true (`RawClassDecl : ParClassDecl`, no override) | false (`eq RawClassDecl.isParameterizedType() = false`) |
| type arguments of a raw type | erased ones, an NTA list (`getNumArgument() > 0`) | none (`numTypeArgs() == 0`) |

The influence analysis drops edges to declarations that aren't "useful" (`InfluenceNode.isUseful`), meaning declarations whose type could never get a wildcard. Whether a raw-typed declaration counts as useful depends on the two rows above, so some edges exist in one tool and not the other. All of the resulting rewrites compile.

Apache's rewrite log has 4 extra edits in sig mode, and 2 extra plus 1 missing in bodies mode:

| Site | Rewrite | Mode | Cause (checked with a probe on the ExtendJ build) |
|---|---|---|---|
| `ComparatorUtils.java:86` | `Comparator<T>[] comparators` → `Comparator<? super T>[]` | both, extra | The body calls `chain.addComparator(comparators[i])` on a **raw** `ComparatorChain`. The argument's destination is the raw type's substituted parameter, whose type access is the erased `Comparator`. In ExtendJ it isn't useful (`mayPromoteWildcard()` is false with no type arguments), so the contribution's `when` condition drops the edge to `ComparatorChain.addComparator`'s parameter, which is fixed. `comparators` becomes rewritable. |
| `ComparatorUtils.java:73` (×2) | `Comparator<T> comparator1, comparator2` → `Comparator<? super T>` | sig, extra | Both flow into `new Comparator[]{comparator1, comparator2}`, which is passed as `comparators` above. In sig mode they were fixed only because `comparators` was. In bodies mode both tools leave them unchanged (the details mark them fixed), so there's no difference there. |
| `BeanMap.java:431` | `Iterator<Object> valueIterator()` → `Iterator<? extends Object>` | both, extra | Its only use is `Iterator iter = valueIterator()` (line 394), a **raw** local. In ExtendJ that local isn't useful (`numTypeArgs() == 0`), so the edge is dropped and the return type is rewritable. |
| `collection/TransformedCollection.java:137` | `Collection<? extends I> coll` → `Collection<?>` | bodies, missing | `addAllTyped(coll)` calls `addAll(Collection coll)`, whose parameter is **raw**. In ExtendJ a raw parameter is useful (`ParameterDeclaration.isUseful` returns true for a non-parameterized generic type), so the edge exists. Through `addAll`'s overriding hierarchy it reaches library parameters (`java.util.Collection.addAll`) that can't be rewritten, so `coll` stays fixed. In R9401 the raw type was "parameterized", so usefulness depended on promoting its erased arguments, and the edge was evidently dropped. |

Making ExtendJ's raw types behave like R9401's would remove these differences, but nothing requires it: the rewrites compile either way. If it's ever needed, the change would go in `InfluenceAnalysis.jrag` (`isUseful`/`mayPromoteWildcard` for raw types).

## 3. Phased evaluation: "fixed" became "rewritable"

Not a difference from the paper or the legacy outputs: it changed only the per-declaration details, which are new. The legacy tool, and the port before Phase 6, built the influence graph from unfinished variance values: JastAdd gathered the `assignedTo` collection inside a circular evaluation, only once. `PhasedEvaluation.jrag` makes every variance result final first. In the details output, 2 to 55 declarations per library and mode changed from "fixed" to "rewritable", and none the other way. None changes type, because their types can't get a wildcard anyway, so the stats and rewrite logs are unchanged. See `docs/jastadd-lessons.md`.

## 4. Rewrites that don't compile

The rewrite-then-compile check (javac 8, Java 6 source, JDK 7's `rt.jar`, UTF-8) passes when the rewritten sources have no javac errors the originals don't. Apache's originals have 3 errors even before rewriting, which is why the check compares error sets.

**A blind spot, fixed 2026-12-01.** Until then the check read the sources as ISO-8859-1, but every non-ASCII source file in `analyzed_libs/` is UTF-8. That garbled JScience's Greek identifiers (`α`, `π`) into 273 syntax errors in 6 files, and by default javac stops before type-checking once there's a syntax error. So JScience's rewritten sources were never type-checked, and its "pass" (273 errors before and after) was vacuous. The check now reads UTF-8, and passes `-XDshouldStopPolicyIfError=FLOW` so that javac keeps type-checking even when there are errors. JScience's originals now compile cleanly, and the check found a fourth unsafe rewrite in its method-body rewrite (below). Apache's and Guava's results didn't change. JScience's reference `compile.json` files were updated.

| Library | Mode | New errors | Cause |
|---|---|---|---|
| JPaul | bodies | `jpaul/Constraints/ConstraintSystem.java:407: array required, but CAP#1 found` | `? extends int[]` (unsafe rewrite 1). **Fixed** (branch `array-index-invariant`): the parameter is now rewritten to `NonIterableMap<? super V, int[]>`, and JPaul's rewritten sources compile. JPaul's reference results were updated; the totals didn't change. |
| Guava | sig, bodies | `com/google/common/base/Predicates.java:176: incompatible types` | conditional expression's type (unsafe rewrite 2). **Fixed** (branch `unsafe-rewrite-fixes`). |
| Guava | sig, bodies | `com/google/common/util/concurrent/Futures.java:398: reference to compose is ambiguous` | ambiguous overload (unsafe rewrite 3). **Fixed** (branch `unsafe-rewrite-fixes`). |
| JScience | bodies | `org/jscience/mathematics/function/Interpolator.java:57: Linear is not abstract and does not override abstract method interpolate(F,SortedMap<?,?>) in Interpolator` | an override VarJ misses when the erasures differ (unsafe rewrite 4). **Fixed** (branch `unsafe-rewrite-fixes`). |

All four come from the 2014 analysis. The legacy baseline didn't include Guava, and didn't compile JPaul's or JScience's rewritten sources, so the legacy tool presumably made the same rewrites (the overriding lookup behind issue 4 is unchanged from 2014). `docs/known-unsafe-rewrites.md` explains them, with reduced examples that `ui.UnsafeRewriteRegressionTest` checks. All four are fixed: since 2026-12-01 every library's rewritten sources compile with no new errors, in both modes. The fixes give up some rewrites ([section 6](#6-rewrites-given-up-by-the-safety-rules)).

## 5. Setup differences from the paper

- **Class library.** Everything is analyzed against JDK 7's `rt.jar` (`classLibrary: "jdk7"` in `libraries.json`), as the legacy baseline was. JDK 8+'s library changes the results: its default methods make `Iterable`, `Consumer` and `Comparator` invariant (`docs/phase5-devcontainer.md`).
- **Guava's classpath.** The legacy scripts also put a Java 5 `classes.jar` (`JAVA5_CLASSES`) on Guava's classpath. With JDK 7's `rt.jar` as the boot class path it isn't needed, and it isn't used.
- **The Java row** (JDK 1.6.0_06 source) can't be redistributed. It runs only if you place the source in `analyzed_libs/jdk1.6.0_06_src/`, so the reference run has no Java row.

## 6. Rewrites given up by the safety rules

The fixes for the unsafe rewrites (2026-12-01, branch `unsafe-rewrite-fixes`; `docs/known-unsafe-rewrites.md`) add rewrite conditions. Each keeps some declarations from being generalized, so VarJ makes fewer rewrites than the legacy tool and the port before these fixes. The reference results were updated from a run at `e971e9f`, in which every library's rewritten sources compile with no new errors, in both modes.

`totalRewritten`, the number of rewritten declarations, in the stats' `cls` category (and `int` after the slash where it changed):

| Library | Mode | Before | After | Rewrite log |
|---|---|---|---|---|
| JScience | sig | 206 / 43 | unchanged | identical |
| JScience | bodies | 220 / 44 | 209 / 43 | 12 edits fewer |
| Apache | sig | 325 | 300 | 25 fewer |
| Apache | bodies | 338 | 303 | 35 fewer |
| Guava | sig | 286 | 254 | 32 fewer |
| Guava | bodies | 312 | 284 | 31 fewer, 3 more |
| Trove | sig | 95 | 93 | 2 fewer |
| Trove | bodies | 107 | 105 | 2 fewer |
| JPaul | sig | 116 | 112 | 4 fewer |
| JPaul | bodies | 157 | 148 | 9 fewer |

The rewritable-declaration counts (`totalRewritablePDecls`, `totalRewritableVDecls`) drop more, by 16 to 362 per library and mode, but most of those declarations can't take a wildcard anyway (their type is the same with or without the rewrite), so they don't change the rewrite logs. The per-declaration details show them going from "rewritable" to "fixed".

Which rule gave up which rewrite wasn't measured per rule (each run on all libraries took about 16 minutes then). Examples from the rewrite logs:
- **Overloads** (the overload rule, rule 3): methods such as JPaul's `DSUtil.mapColl(Iterable, Map, Collection)` and `mapColl(Iterable, Function, Collection)`, and Apache's `ClosureUtils.chainedClosure(Closure[])` and `chainedClosure(Collection)`, where neither overload is more specific; constructors such as Apache's `DefaultKeyValue(KeyValue<K, V>)` and `DefaultKeyValue(Map.Entry<K, V>)`, `LazyMap(Map, Factory)` and `LazyMap(Map, Transformer)`, and Trove's `THashMap(TObjectHashingStrategy<K>)` and `THashMap(Map<K, V>)` (two interfaces one class could implement). Overloads that can never take the same arguments, such as `THashMap(int)` and `THashMap(TObjectHashingStrategy<K>)`, don't compete; counting them as competitors first cost Trove 20 rewrites per mode, before the rule was refined.
- **Conditional branches** (rule 2): declarations whose type determines a branch of `c ? a : b`, typically the return types of methods called there, as in Guava's `Predicates.equalTo`.
- **Unresolved calls** (rule 4): declarations passed to calls ExtendJ can't resolve, mostly between generic overloads (Guava, JScience).
- **Overrides that were missed** (issues 4 and 5): in JScience (method bodies), `Interpolator`'s `P` and `V` became invariant, now that `Linear`'s body constrains them, so `DiscreteFunction.getInterpolator()` loses its wildcards. In the other direction, Guava gains 3 rewrites (method bodies): `ComparisonChain.compare(T, T, Comparator<T>)` and its overrides in `InactiveComparisonChain` and the anonymous `ACTIVE` class now get `Comparator<? super T>`, since VarJ now links the anonymous override (it was `Comparator<T>` before).

The paper's numbers (Figures 7 and 8) come from the 2014 tool, which made the unsafe rewrites, so the current totals are further below them than before.

## 7. A nested class's private members used from enclosing classes

The fix for unsafe rewrite 6 (2026-12-04, branch `private-uses-enclosing`; `docs/known-unsafe-rewrites.md`) looks for uses of a private member through other instances in the whole top-level class, not only in the member's own class. Only Apache's results change. The reference run was updated with JAVA8_HOME set to JDK 8, as before, and Apache's rewritten sources still compile with no new errors in both modes.

- **Signature analysis:** `TreeBidiMap.Node#K` goes from `+` to `o`. `TreeBidiMap` calls `Node`'s private methods (`setLeft(Node<K, V>, int)`, `getLeft(int)` and others) through other nodes 113 times, and those uses now count. `totalRewritten` (`cls`) drops from 300 to 291: the 9 rewrites to `Node<? extends K, V>` in `TreeBidiMap.java` are gone. `totalRewritablePDecls` rises from 2,060 to 2,119, and `totalRewritableVDecls` falls from 693 to 674. In the per-item details, 59 declarations in `TreeBidiMap.java` go from "fixed" to "rewritable" with the same type before and after (so the rewrite log doesn't change for them), and the 9 above keep `Node<K, V>`. `totalCoVar` and `totalCoVarParams` drop by 1, `totalInVarParams` rises by 1, and `totalOverSpecified` drops from 141 to 117.
- **Method-body analysis:** the per-item variances, the declarations and the rewrite log are unchanged. Only `totalRecVar` (17 to 20) and `totalRecVarParams` (31 to 35) change, in both modes. They count type parameters whose bounds lead back to themselves (`VVar.isRecursivelyBounded`). `Node`'s private methods now contribute bounds, and their signatures mention `Node<K, V>`, so `Node`'s parameters and those whose bounds reach them become recursively bounded.

## 8. Varargs overloads and variables declared together

The fixes for unsafe rewrites 7 and 8 (2026-12-04, branch `unsafe-rewrite-fixes-2`; `docs/known-unsafe-rewrites.md`). The reference run was updated with JAVA8_HOME set to JDK 8, as before; every library's rewritten sources still compile with no new errors in both modes. JPaul's and Trove's results don't change (only `runningTime`).

**Varargs overloads (issue 7).** The overload rule now sees varargs methods as varargs. Both modes:
- Fixed-arity methods with a varargs overload that doesn't beat them become fixed: Apache's `CompositeCollection.addComposited(Collection, Collection)` and `CompositeSet.addComposited(Collection, Collection)` (against `addComposited(Collection...)`), Guava's `Predicates.and(Predicate, Predicate)` and `or(Predicate, Predicate)` (against `and(Predicate...)`, `or(Predicate...)`), the three `Immutable*Multimap.Builder.putAll(Multimap)` (against `putAll(K, V...)`), `ImmutableSortedSet.withExplicitOrder(List)` and `Ordering.explicit(List)` (against the `(E, E...)` overloads), and JScience's `Function.evaluate(X[], List, int)` and `SparseMatrix.valueOf(Matrix, Field, FastComparator)`. Most of these types were already as general as they can be (`Predicate<? super T>`, `Collection<? extends E>`), so only `Function.evaluate`'s `List<Variable<X>>` loses a rewrite (JScience, method-body analysis; in signature analysis its type didn't change).
- A varargs method that a fixed-arity overload beats becomes rewritable: Apache's `CollectionUtils.addAll(Collection<E>, T...)`'s first parameter (against `addAll(Collection, Iterator)` and `addAll(Collection, Enumeration)`). In method-body analysis it becomes `Collection<? super E>` (Apache bodies: `totalRewritten` 303 to 304).

**Variables declared together (issue 8).** Declarators of one declaration now have influence edges to each other. In JScience, 8 `for` loops declare `FastMap.Entry<...> e = head(), end = tail()`, where `e` flows to the class library (`FastMap` methods) and `end` doesn't: `end` goes from rewritable to fixed, and the 8 rewrites of the shared type (`FastMap.Entry<? extends Term, R>`, `FastMap.Entry<? extends Index, F>`) are gone, in both modes. The new edges raise JScience's `totalFlowsTo` (36,769 to 36,955 in signature analysis) and `totalRewritableFlowsTo`.

Totals: Apache sig `totalRewritablePDecls` 2,119 to 2,116; Guava sig 2,654 to 2,645 (bodies 2,573 to 2,568); JScience sig 842 to 831 and `totalRewritten` 206 to 198 (bodies 830 to 819, 209 to 200).

## 9. An enhanced `for`'s collection doesn't flow to its loop variable

A precision change in method-body analysis (2026-12-05, branch `enhanced-for-element`). A parameter `p` iterated by an enhanced `for`, `for (Constraint<V, Info> c : cs)`, was bounded twice: by the implicit `iterator()` call, and as a value assigned to the loop variable (`AssigningVar`, because the loop variable is the `for` expression's `destinationNode()`). The second bound compared the loop variable's type with `p`'s (`Constraint` with `Collection`): different generic types, so it kept `p`'s type arguments as written. But the loop variable receives an element, not `p`: an element of `Collection<? extends E>` is an `E`. Now only the `iterator()` call bounds `p` (`Access.isEnhancedForExpr`, also through parentheses). The influence edge from `p` to the loop variable stays, so the loop variable still has to change with `p` when `p`'s element type changes. `src/test/resources/knownissues/enhancedfor/` is a reduced example (`UnsafeRewriteRegressionTest.enhancedForElements`).

Only JPaul's method-body results change; the other libraries and signature analysis are unchanged. The reference run was updated with JAVA8_HOME set to JDK 8, as before, and JPaul's rewritten sources still compile with no errors.
- 9 parameters iterated by an enhanced `for` now take `? extends`: eight `Collection<Constraint<V, Info>>` parameters in `ConstraintSystem` (`buildSolverStructs`, `dependencies`, `eliminateEmpty`, `fillInSD`, `findAllVars`, `unifyMutuallySmaller`, `unifySingleLt`, `updateConstraints`) become `Collection<? extends Constraint<V, Info>>`, and `ArcBasedDiGraph.edgeColl2Relation`'s `Collection<Pair<Vertex, Vertex>>` could become `Collection<? extends Pair<Vertex, Vertex>>`.
- That last parameter becomes fixed instead: now that it can take a wildcard, its influence edge to the loop variable `arc` holds, and `arc`'s value flows to `Relation.add`, whose parameter type is a type variable, so it can't change. Its type was the same before and after, so no rewrite is lost.
- Totals (bodies): `totalRewritten` (`cls`) 148 to 156, `totalRewritablePDecls` 861 to 860, `totalFlowsTo` 12,562 to 12,612, `totalRewritableFlowsTo` 402 to 406.

## 10. Parameters whose type is a type variable

The fix for unsafe rewrite 10 (2026-12-06, branch `type-variable-params`; `docs/known-unsafe-rewrites.md`): a parameter whose type is a type variable now keeps its type in static methods and constructors too, not only in instance methods, so a declaration whose value is passed to one isn't rewritten. The reference run was updated with JAVA8_HOME set to JDK 8, as before; every library's rewritten sources still compile with no new errors in both modes. JScience's and Trove's results don't change (only `runningTime`), and no variance changes.

Eight locals go from rewritable to fixed, the same in both modes. Each is a `Map.Entry` (or an iterator over them) whose `getKey()` or `getValue()` result is passed to such a parameter:
- Apache: `TransformerUtils.switchMapTransformer`'s `it` and `entry` (`EqualPredicate.getInstance(entry.getKey())`, a static `<T> Predicate<T> getInstance(T)`), and `AbstractReferenceMap.ReferenceEntrySet.toArray`'s `iterator` and `e` (`new DefaultMapEntry<K, V>(e.getKey(), e.getValue())`).
- Guava: `RegularImmutableMap`'s constructor's `entry` (`new LinkedEntry<K, V>(key, entry.getValue(), existing)`), and `StandardTable.Column.removePredicate`'s `iterator` and `entry` (`new ImmutableEntry<R, V>(entry.getKey(), value)`).
- JPaul: `AbstractMapEntry.equals`'s `e2` (`DSUtil.checkEq(this.getKey(), e2.getKey())`, a static `<E> boolean checkEq(E, E)`).

These rewrites compiled: the value passed is a capture of `K` (or `V`), which fits the parameter. The rule gives them up because it doesn't look at the argument's type, to stay simple.

Totals (both modes): Apache `totalRewritablePDecls` and `totalRewritten` (`cls`) down 4 (sig 2,116 to 2,112 and 291 to 287; bodies 2,001 to 1,997 and 304 to 300); Guava down 3 (sig 2,645 to 2,642 and 254 to 251; bodies 2,568 to 2,565 and 284 to 281); JPaul down 1 (sig 873 to 872 and 112 to 111; bodies 860 to 859 and 156 to 155).

## 11. Values stored into array elements

The fix for unsafe rewrite 12 (2026-12-07, branch `array-element-store`; `docs/known-unsafe-rewrites.md`): a value stored into an array element, `a[i] = v`, flows to the indexed array's declaration, and method-body analysis bounds a parameter stored there by the array's element type. Only Apache's method-body results change: the other libraries and signature analysis are unchanged (only `runningTime`). The reference run was updated with JAVA8_HOME set to JDK 8, as before, and Apache's rewritten sources still compile with no new errors in both modes.

- **`TreeBidiMap.Node#K` goes from `+` to `o`**, as it already had in signature analysis (section 7). `Node`'s `setLeft`, `setParent` and `setRight` store their `Node<K, V>` parameter into `Node`'s arrays (`leftNode[index] = node`). That store didn't bound the parameter's type arguments, so they were bivariant, and with them `Node`'s variance in method-body analysis. Now they're bounded by `Node<K, V>`. The 4 rewrites to `Node<? extends K, V>` in `TreeBidiMap.java` (`isLeftChild`'s and `isRightChild`'s parameters, `nextGreater`'s and `nextSmaller`'s `child`) are gone. They compiled. 67 declarations go from "fixed" to "rewritable" with the same type before and after: 61 in `TreeBidiMap.java`, among them the arrays `rootNode`, `leftNode`, `parentNode` and `rightNode`, and the 6 parameters below.
- **Two new rewrites.** `ChainedClosure.getInstance(Closure<? super T>, Closure<? super T>)` stores its parameters into an array (`new Closure[]{closure1, closure2}`), and `PredicateUtils.eitherPredicate` and `neitherPredicate` do the same with theirs. Their use-site variables are now bounded by the array's element type, `? super T`, which they already have, so they can't change: their status goes from "fixed" to "rewritable" with the same type. They no longer hold back what's passed to them, so `ClosureUtils.chainedClosure(Closure<T>, Closure<T>)`'s parameters become `Closure<? super T>`.

Totals (Apache, method-body analysis, `cls`): `totalRewritten` 300 to 298, `totalRewritablePDecls` 1,997 to 2,066, `totalVDecls` 1,078 to 994, `totalRewritableVDecls` 666 to 658, `totalRewrittenVDecls` 285 to 281, `totalCoVar` and `totalCoVarParams` 37 to 36, `totalInVarParams` 327 to 328, `totalOverSpecified` 142 to 118, `totalFlowsTo` 237,656 to 189,858, `totalRewritableFlowsTo` 913 to 916.

## 12. Generic calls passed to generic calls

The fix for unsafe rewrite 14 (2026-12-07, branch `nested-inference`; `docs/known-unsafe-rewrites.md`): the return of a generic method keeps its type when a call to it is a poly expression and an argument of a call that infers its type arguments, because Java 8 infers the two calls together and javac can't capture a wildcard in the inner return type while doing so. The reference run was updated with JAVA8_HOME set to JDK 8, as before. No rewrite changes in any library, in either analysis, and no variance changes; JScience's, Trove's and JPaul's results don't change (only `runningTime`).

Fifteen returns go from "rewritable" to "fixed" with the same type, the same in both modes. None was rewritten: its type has no type argument VarJ could generalize. Each is called as an argument of a generic call:
- Apache (6): `ListUtils.intersection` and `union`, and `TreeBidiMap`'s `getGrandParent`, `getLeftChild`, `getParent` and `getRightChild` (in `TreeBidiMap`, for example, `getParent(getParent(node, index), index)`).
- Guava (9): `EnumBiMap.inferKeyType` and `inferValueType`, `ImmutableList.copyOf(Object[])`, `Lists.asList(Object, Object[])`, `Lists.newArrayList(Object[])` and `newArrayList(Iterable)`, `Lists.transform`, and `Sets.intersection` and `union`.

Totals (both modes, `cls`): Apache `totalRewritablePDecls` down 6 (sig 2,112 to 2,106; bodies 2,066 to 2,060); Guava down 9 (sig 2,642 to 2,633; bodies 2,565 to 2,556).

In VarJ's unit tests (`EndToEndTest`, against the legacy baseline), the rule removes the 2 rewrites of `Lists.idItr`'s parameter and return, in both modes (`src/test/resources/baseline-differences.json`). `idItr(idItr(...))` calls it as an argument of a generic call, and its parameter flows to its return. The rewrite compiled: the inner call's `T` comes from its argument, and the outer call doesn't need another one. The rule gives it up to stay simple, since telling such calls from the failing ones would mean reproducing Java 8's inference.

## 13. Arguments of variable arity invocations

The fix for unsafe rewrite 15 (2026-12-08, branch `varargs-arguments`; `docs/known-unsafe-rewrites.md`): in a variable arity invocation, every argument from position n-1 on flows to the varargs parameter, for methods and constructors; before, only the argument at position n-1 did. The reference run was updated with JAVA8_HOME set to JDK 8, as before. No rewrite, variance or per-item declaration changes in any library, in either analysis; Apache's, JScience's and Trove's results don't change (only `runningTime`).

The only change is one more influence edge, from a declaration passed after position n-1 of a varargs call to the varargs parameter, which wasn't rewritable anyway: `totalFlowsTo` (`cls`) Guava method-body analysis 709,240 to 709,241, JPaul signatures 11,978 to 11,979 and method bodies 12,612 to 12,613. The averages the comparison table shows round the same.

## 14. Arguments of instance creations with a class body

The fixes for unsafe rewrites 17 and 18 (2026-12-11, branch `enum-constant-arguments`; `docs/known-unsafe-rewrites.md`): an enum constant's arguments flow to the enum's constructor, and an argument of `new C(x) { ... }` flows to the parameter of the constructor of `C` the anonymous class calls, not to the anonymous class's generated constructor. No rewrite, variance or per-item declaration changes in any library, in either analysis; only Apache's statistics change. JScience's, Guava's, Trove's and JPaul's results don't change.

Apache had one edge into a generated parameter, from `Set.iterator()`'s return to the parameter of the anonymous class's constructor in `ListOrderedMap.ValuesView` (`new AbstractIteratorDecorator(...iterator()) { ... }`). That parameter was a dead end that 68 signature declarations (67 in classes, 1 in an interface) reached. The argument now flows to `AbstractIteratorDecorator`'s constructor parameter, which they already reached, so each reaches one node fewer: `totalFlowsTo` (`cls`) 183,559 to 183,492 (signatures) and 189,858 to 189,791 (method bodies); `int` 3,205 to 3,204 and 3,206 to 3,205.
