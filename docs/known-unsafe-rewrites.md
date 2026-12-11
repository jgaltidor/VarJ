# Known unsafe rewrites

VarJ's rewrites are meant to make code more general while keeping it compiling. The experiment harness's rewrite-then-compile check (Phase 6) found four kinds of rewrites that break compilation (the fourth only after the check was fixed to type-check JScience, 2026-12-01); code review found two more (issues 5 and 6), a review of the overload rule's results on the libraries two more (issues 7 and 8, 2026-12-04), a review of the method-body rules one more (issue 9, 2026-12-05), work on generic calls one more (issue 10, 2026-12-06), code using Java 8 features one more (issue 11, 2026-12-06), running VarJ on a Java 8 library one more (issue 12, 2026-12-07), code from Guava 33.8.0 one more (issue 13, 2026-12-07), and more code from it one more (issue 14, 2026-12-07). Issues 1 to 6, 8, 9, 10 and 12 come from the 2014 analysis; issues 11 and 13 from Java 8–11 features that the 2014 analysis predates; issue 14 from Java 8's type inference, which also applies to Java 5–7 code compiled as Java 8 or later; issue 7 is in the 2026 overload rule (issue 3's fix), from an ExtendJ API that doesn't mean what its name says. Each one has a reduced example in `src/test/resources/knownissues/`, which `ui.UnsafeRewriteRegressionTest` checks. All of them are fixed, and the test checks that they stay fixed.

| Issue | Analysis | Found in | Status |
|---|---|---|---|
| 1. `? extends E[]` breaks indexing | method bodies | JPaul (`ConstraintSystem.java:407`) | **fixed** (branch `array-index-invariant`) |
| 2. Conditional expression's type | both | Guava (`Predicates.java:176`) | **fixed** (branch `unsafe-rewrite-fixes`) |
| 3. Ambiguous overload | signatures | Guava (`Futures.java:398`) | **fixed** (branch `unsafe-rewrite-fixes`) |
| 4. Missed override (erasures differ) | method bodies | JScience (`Interpolator.java:57`) | **fixed** (branch `unsafe-rewrite-fixes`) |
| 5. Overloads and overrides VarJ didn't look for (local and anonymous classes; intersection bounds; constructors) | both | code review (reduced examples; not seen in the libraries) | **fixed** (branch `unsafe-rewrite-fixes`) |
| 6. A nested class's private members used from enclosing classes | signatures | code review (reduced example; changes one variance in Apache, whose rewrites happened to compile) | **fixed** (branch `private-uses-enclosing`) |
| 7. The overload rule didn't see varargs methods as varargs | both | review of the overload rule's results (reduced example; in the libraries the affected rewrites happened to compile) | **fixed** (branch `unsafe-rewrite-fixes-2`) |
| 8. Variables declared together share their type | both | the same review (reduced example; JScience's 8 affected rewrites happened to compile) | **fixed** (branch `unsafe-rewrite-fixes-2`) |
| 9. A parameter used in parentheses, `(p).m()` | method bodies | review of the method-body rules (reduced example; not in the libraries) | **fixed** (branch `parenthesized-qualifier`) |
| 10. A value passed to a parameter whose type is a type variable | both | work on generic calls (reduced example; not in the libraries) | **fixed** (branch `type-variable-params`) |
| 11. Lambdas, method references and `var` locals | both | reduced examples (Java 8 to 11; not in the libraries, which are Java 5–7) | **guarded** (branch `java8-guards`) |
| 12. A value stored into an array element | method bodies (and signatures, for some forms) | Apache Commons Collections 4.6.0 (`TreeBidiMap.java:736`, `CompositeMap.java:206`; in the paper's libraries the affected rewrites happened to compile) | **fixed** (branch `array-element-store`) |
| 13. A functional interface's method, implemented by a lambda or a method reference | both | Guava 33.8.0 (`RemovalListeners.java:44`, `CollectSpliterators.java:445`; Java 8, not in the paper's libraries) | **guarded** (branch `functional-interface-methods`) |
| 14. A generic method's call passed to another generic call (Java 8's inference) | both | Guava 33.8.0 (`MultimapBuilder.java:333`; the paper's libraries have no such call whose return VarJ rewrote) | **fixed** (branch `nested-inference`) |
| 15. Arguments after the first element of a variable arity invocation | both | a reduced example with a varargs call (Java 5) | **fixed** (branch `varargs-arguments`) |
| 16. Files that don't parse (Java 8's type annotations in type arguments) | both | a reduced example with a type-use annotation (Java 8) | **fixed** (branch `parse-errors`) |
| 17. An enum constant's arguments | both | a review of wildj, which shares the rule (reduced example; Java 5) | **fixed** (branch `enum-constant-arguments`) |
| 18. Arguments of an instance creation with a class body, `new C(x) { ... }` | both | found while fixing 17 (reduced example) | **fixed** (branch `enum-constant-arguments`) |

**The principle behind the fixes (decided 2026-12-01).** VarJ's refactoring makes code more general *in a type-safe way*: a fix may give up rewrites, but it must not let VarJ make a rewrite that breaks compilation. Where a fix has to give up something, prefer giving up return-type generalizations: a method whose return type stays more specific is no less reusable, since its callers can still use the result anywhere they could before. Generalizing parameter types is what makes a method accept more arguments.

A second consideration: **rules that users can understand make the tool more practical.** When a simple sound rule and a more precise but complicated rule are both available, prefer the simple one, so users can predict why a declaration was or wasn't rewritten.

## The rewrite conditions these fixes add

On top of the variance and influence analyses, a declaration is rewritten only if these conditions hold:

1. **Directly indexed arrays (issue 1, implemented).** In method-body analysis, if the value of a parameter's member is indexed directly (`p.get(k)[i]`, `p.f[i]`) and its type is the parameter's array type argument, that type argument gets no wildcard.
2. **Conditional branches (issue 2, implemented).** A declaration whose type determines the type of a reference-typed branch of a conditional expression `c ? a : b` (the declarations in `nodesAffectingType()` of `a` or `b`) is not generalized. Typically this keeps the return type of a method called in a branch as it is.
3. **Overloads (issue 3, implemented).** A parameter of an overloaded method or constructor may be generalized only if every competing overload is strictly more specific than it. In each overload set, only the least specific method's (or constructor's) parameters can change. Competing overloads are looked for in the host type, its subtypes (including local and anonymous classes), and type variables with an intersection bound (issue 5). Overloads that can never take the same arguments don't compete (different numbers of parameters without varargs, or a position where one parameter is primitive and the other a reference type the primitive's box class isn't a subtype of). A fixed-arity method beats a varargs one, and a varargs method never beats a fixed-arity one (issue 7).
4. **Unresolved calls (implemented).** If ExtendJ can't resolve a method or constructor call, the declarations whose types determine the types of its arguments or its receiver are not generalized.
5. **Variables declared together (issue 8, implemented).** Variables declared in one declaration (`List<T> a, b;`, `for (Entry<K, V> e = h, end = t; ...)`) and fields declared together are generalized together or not at all.
6. **Parameters whose type is a type variable (issue 10, implemented).** A method's or constructor's parameter whose type is a type variable (`T t`) is not generalized; so neither is a declaration whose value is passed to it. VarJ already kept an instance method's such parameters (and returns) because of overriding; this extends the rule to static methods and constructors.
7. **Java 8–11 features (issue 11, implemented).** A declaration whose type a lambda, a method reference or a `var` local reads is not generalized (rules L, M and V in section 11).
8. **Array elements (issue 12, implemented).** A value stored into an array element, `a[i] = v`, flows to the indexed array's declaration (`a` in `a[i]`, `this.a[i]` and `x.a[i]`, the method's return in `m()[i]`), and method-body analysis bounds a parameter stored there by the array's element type. If the array has no declaration (a cast or a conditional expression), the declarations that determine `v`'s type are not generalized.
9. **Functional interface methods (issue 13, implemented).** The parameters of the method a lambda or method reference implements (its target type's abstract methods) are not generalized (rule F in section 13). Their returns still may be.
10. **Generic calls passed to generic calls (issue 14, implemented).** The return of a generic method is not generalized if a call to it is a poly expression (a call without type arguments to a method whose return type mentions its own type parameters, JLS 15.12) and an argument of a call that infers its type arguments: a generic method or constructor called without type arguments, or a diamond.

Sections 1 to 3 and "Unresolved calls" below define them precisely and explain why they're sound.

## 1. `? extends E[]` breaks indexing (fixed)

Example (`knownissues/arraycapture/`):

```java
interface Table<K, V> { V get(K key); void put(K key, V value); }

static Integer first(Table<String, Integer[]> table) {
    return table.get("a")[0];
}
```

`Table` is invariant in `V`, but the method body only calls `get`, so the method-body analysis rewrites the parameter to `Table<? super String, ? extends Integer[]>`. Then `table.get("a")` has the captured type `CAP#1 extends Integer[]`. That's a type variable with an array bound, not an array type, and Java only allows indexing (`e[i]`) on an expression of array type: `array required, but CAP#1 found`. javac 8 (Java 6 and Java 8 rules) and javac 21 all reject it.

It doesn't depend on the element type:

| Body after the rewrite | Compiles? |
|---|---|
| `t.get("a")[0]` with `? extends int[]` | no |
| `t.get("a")[0]` with `? extends Integer[]` | no |
| `t.get("a")[0]` with `? extends Number[]` | no |
| `Integer[] a = t.get("a"); return a[0];` | yes (assignment converts `CAP#1` to its bound) |
| `t.get("a").length` | yes (members are looked up through the bound) |

For `int[]` and `Integer[]` the wildcard is useless anyway: neither has a proper subtype. For `Number[]` it would be a real generalization (arrays are covariant, so `Integer[]` is a subtype), but the code still doesn't compile.

**Fix (decided 2026-11-30):** when a use-site variable's type argument is an array type and the method body indexes the value directly, treat that use as invariant.

Where: the method-body analysis in `src/main/jastadd/AnalyzeMethodBody.jrag`. `ASTNode.getMemberAccesses(UVar)` collects the uses of a parameter in a method body (`MethodInvkAccess` for `param.m(...)`, `FieldAccess` for `param.f`), and `MethodBodyAnalysis.varBounds(UVar)` turns them into bounds on the use-site variable. When such an access is immediately indexed (`param.m(...)[i]` or `param.f[i]`), and its declared type mentions the type parameter whose type argument is an array type, add an `INVARIANT` bound to that use-site variable. Uses that go through a local variable or read `.length` stay as they are.

**Implementation.** In `AnalyzeMethodBody.jrag`, `MethodAccess.getMemberAccesses` and `VarAccess.getMemberAccesses` add an `IndexedArrayAccess` (bound: `INVARIANT`) next to the `MethodInvkAccess`/`FieldAccess` when `Access.indexesArrayTypeArg(uvar, declaredType)` holds:
- the access is indexed directly (`Access.isIndexedDirectly()`). ExtendJ builds `p.m(...)[i]` as `Dot(m, [i])`, but `p.f[i]` as `Dot(Dot(p, f), [i])`, so both shapes are handled, as is `p.f[i].g()`;
- the member's declared type is a type variable (`V get(K)`, `V value`);
- the access's type is an array type, and it is the parameter's type argument at the use-site variable's index.

Comparing the substituted type covers members declared in a supertype. If two type arguments are the same array type (`Pair<Integer[], Integer[]>`), indexing either keeps both fixed: conservative, and still compiling.

**Effect.** In the reduced example, the three direct-indexing parameters (`int[]`, `Integer[]`, `Number[]`) and the two field cases keep `V` fixed; `viaLocal` and `length` still get `? extends Integer[]` (`ui.UnsafeRewriteRegressionTest.arrayIndexKeepsTypeArgumentFixed`). In JPaul (method bodies), one rewrite changes: `ConstraintSystem.debugPrintV2incCount(NonIterableMap<V, int[]>)` becomes `NonIterableMap<? super V, int[]>` instead of `NonIterableMap<? super V, ? extends int[]>`, and the rewritten sources now compile. The totals don't change (the declaration is still rewritten). The other libraries weren't rerun for this fix; JPaul was the only one with this error.

## 2. A conditional expression's type (fixed)

Example (`knownissues/conditional/`): `Pred<T>` is contravariant, and VarJ rewrites both `isNull()` and `equalTo()` to return `Pred<? super T>`. In `equalTo`, each branch of `cond ? Preds.<T>isNull() : new EqPred<T>(target)` fits the new return type on its own. But javac (Java 6 rules, which the paper's libraries were compiled under) types the whole conditional as the least upper bound of `Pred<CAP of ? super T>` and `EqPred<T>`, which is `Pred<? extends Object>`, and that doesn't fit. The influence analysis treats each branch as flowing to the return type separately; it doesn't model the type of the conditional expression.

Under Java 8+ rules the example compiles (a conditional in an assignment or return context is a poly expression, typed by its target), but the paper's libraries use Java 6 rules, and code compiled as Java 7 or older still needs the fix.

**Fix (decided 2026-12-01): the conservative option.** Don't generalize any declaration whose type determines the type of a branch of a conditional expression: the influence nodes in `Expr.nodesAffectingType()` of the second and third operands of every `ConditionalExpr` (looking through parentheses and nested conditionals) stay fixed. In the example, `isNull()`'s return type stays `Pred<T>`; `equalTo()` still returns `Pred<? super T>`, and the conditional's type, `Pred<T>`, fits it.

Why it's sound: the branches' types don't change, so the conditional's type doesn't change. Whatever the conditional's value flows to can only become more general, and the unchanged type still fits it.

What it costs: mostly return-type generalizations of methods called in a branch, which don't make a method more reusable (see the principle above). A parameter or variable used directly as a branch also stays fixed; the harness will show how often that happens.

**Implementation.** `ConditionalBranches.jrag`: `Program.conditionalBranchNodes()` collects, from every `ConditionalExpr` in the source, the source declarations in `nodesAffectingType()` of its second and third operands, skipping operands of primitive type (`e.getKey() == null` has type `boolean` whatever `e` is). It's computed once, after the influence graph in `Program.evaluateInPhases()`, and kept in a plain field, because the check runs inside the `isRewritable` fixpoint. `minimalRewriteCheck` (`RewriteWildcardsBase.jadd`), which every kind of declaration uses, rejects a declaration in that set. A nested or parenthesized branch is covered, conservatively: `nodesAffectingType()` of such an expression includes everything accessed in it.

**Effect.** The reduced example (`knownissues/conditional/`, extended with a parameter as a branch, a nested conditional, a field and a method that isn't used in a conditional) compiles in both modes; `ui.UnsafeRewriteRegressionTest.conditionalBranchesKeepTheirTypes` checks the exact rewrites. JPaul: no rewrite changes; four declarations whose rewritten type equals the original anyway become "fixed" instead of "rewritable" (`totalRewritablePDecls` −4 in each mode). A first version also skipped declarations used only in `boolean` branches, which lost a real rewrite in JPaul (`NoCompTreeMap.java:436`); skipping primitive branches fixed that.

## 3. Ambiguous overload (fixed)

Example (`knownissues/overload/`): `compose(Future<I>, ...)` calls `compose((LFut<I>) future, ...)`, where `LFut<V> extends Future<V>`. VarJ rewrites the second overload's parameter to `LFut<? extends I>`, but keeps the first's as `Future<I>` (an anonymous class captures it). Before, the second overload was more specific. After, neither is: `LFut<? extends I>` isn't a subtype of `Future<I>`, and `Future<I>` isn't a subtype of `LFut<? extends I>`. So the call is ambiguous. VarJ checks each rewrite on its own and doesn't consider overload resolution. Java 8+ rules don't help.

**Fix (decided 2026-12-01):**

> A parameter of an overloaded method may be generalized only if every competing overload is strictly more specific than that method (judged on the original signatures). Otherwise all of that method's parameters stay fixed.

- *Competing overload:* another method with the same name that a call could see together with this one (in the declaring type, its supertypes including library classes, and source subtypes that add overloads), and that could take the same number of arguments: the same number of parameters, or either has varargs.
- *Strictly more specific:* Java's rule (JLS 15.12.2.5), which ExtendJ implements as `MethodDecl.moreSpecificThan`, applied to the existing, unrewritten methods.
- So at most one method per overload set can change: the least specific one, which every competitor beats. Return types aren't affected (overload resolution doesn't use them).

**Why only the least specific overload: a motivating example.** It's tempting to also allow generalizing a more specific overload, as long as it stays more specific. But generalizing a method's parameters makes it accept more arguments, and if it's the more specific overload, it can take over calls that used to go to the other one:

```java
interface LFut<V> extends Future<V> { ... }

static String  m(Future<? extends Number> f) { return "general"; }   // less specific
static Integer m(LFut<Number> f)             { return 1; }           // more specific

static void call(LFut<Integer> f) { String s = m(f); }
```

Suppose `m(LFut<Number>)` is generalized to `m(LFut<? extends Number>)`. It's still more specific (`LFut<? extends Number>` is a subtype of `Future<? extends Number>`), and both overloads were "rewritten together". Checked with javac (Java 6 rules):

| | The call picks | Result |
|---|---|---|
| Before | `m(Future<? extends Number>)`: `LFut<Integer>` isn't an `LFut<Number>` | compiles |
| After, the call uses the result | `m(LFut<? extends Number>)`, which now applies and is more specific | **error:** `Integer cannot be converted to String` |
| After, the call ignores the result | `m(LFut<? extends Number>)` | **compiles, but runs the other method** (confirmed in the bytecode) |

The silent case is the worse one: a refactoring must not change which code runs. Generalizing only the least specific method can't do this: it can gain only calls that no other overload accepted. The example is a test input (`knownissues/overloadtakeover/`): VarJ keeps `m(LFut<Number>)` fixed, and the rewritten code compiles.

Why it's sound (no call that compiled resolves differently): let M be the least specific method, generalized to M*. A call that chose a competitor M′ still does: M′ is unchanged and applicable, and its parameter types fit M's parameters, so they fit M*'s more general ones, which keeps M′ more specific than M*. A call that chose M had no applicable competitor (one would have won), and competitors don't change, so it chooses M*. Two methods can't both be least specific. Arguments to overloaded calls are already covered by the influence edges: an argument's declaration is generalized only if the chosen parameter can take the new type, and a more general argument type fits fewer parameter types, not more. Like all of VarJ's guarantees, this assumes the analyzed code is the whole program (closed world).

Checked with javac (Java 6 rules) on the cases that defeat weaker rules; each compiles under this rule, with calls resolving to each overload:

| Case | Under the rule |
|---|---|
| Guava `compose` | `compose(LFut<I>)` is more specific: fixed |
| The overloads get different wildcard kinds (method-body analysis) | `m(ArrayList<I>)` fixed; `m(List<? super I>)` generalized |
| A type argument nested in the supertype (`Sub<A> extends Super<List<A>>`) | `m(Sub<I>)` fixed; `m(Super<? extends List<I>>)` generalized |
| The same type at another position (`Sink<I>` in both) | `m(LFut<I>, Sink<I>)` fixed; `m(Future<? extends I>, Sink<? super I>)` generalized |
| An overload would become newly applicable (`m(List<Number>)`, `m(Collection<Integer>)`) | neither is more specific: both fixed |

Rejected alternatives:
- *An influence edge from each parameter of the more specific overload to the same-position parameter of the less specific one* (rewrite the first only if the second is rewritten too). It fixes Guava's case, but it isn't sound: when both are rewritten, their wildcards are still chosen separately, which breaks the different-kinds and nested cases, and it can't prevent an overload from becoming newly applicable. Making the edge bidirectional fixes none of those and blocks safe rewrites of the less specific overload.
- *The edge plus a check that the rewritten parameter types keep their subtype relation* (so the more specific overload stays more specific). It allows more rewrites, but it still isn't sound: the motivating example above passes both the edge and the check, and breaks compilation or silently changes which method runs. Making it sound would need another condition, that generalizing the more specific overload doesn't make it accept any argument it didn't accept before. That defeats the purpose, since accepting more arguments is what makes a method more reusable. It's also costly in VarJ: the rewritten types exist only as text, and generic methods need Java's inference-based specificity rule, so it would mean building rewritten method declarations inside the compiler. Rejected in favor of the simpler rule (decided 2026-12-01).

What it costs: the more specific overloads' parameters are never generalized. Little real reusability is lost: a generalization of the more specific overload is either one that accepts no new arguments, which is safe but adds no reusability (like Guava's generic `<I> compose(LFut<I>)`, which already accepts every `LFut<X>`), or one that does accept new arguments, which can take over calls as in the example. Guava has many overloads; the harness will measure the lost rewrites. A simpler sound fallback, if `moreSpecificThan` is awkward to use: never generalize the parameters of a method that has a competing overload.

**Implementation.** `Overloads.jrag`: `MethodDecl.parametersMayGeneralize()` looks for competing overloads in the method's host type and in each source subtype (`Program.subtypesOf`, the cache `precomputeMethodHierarchy` also uses). In each such type it compares the method as seen from that type (itself, its substituted copy, or an override) with every other member method of the same name whose arity can compete. Methods in the same family (`inSameMethodFamily`: the method, its copies, its overrides and the methods it overrides, found with `overriddenMethods()`, which handles generics) aren't overloads. A competitor must beat the method (`beatsInOverloadResolution`): `moreSpecificThan` for two fixed-arity or two varargs methods; for a fixed-arity and a varargs method, the fixed-arity one wins. The result is computed once per source method in `Program.evaluateInPhases()` and kept in a plain field; `ParameterDeclaration.rewriteCheck` (`RewriteWildcardsBase.jadd`) uses it for method parameters.

**Effect.** The Guava example compiles in both modes: `compose(LFut<I>, ...)`'s parameter stays fixed, and its return type and the other declarations still change (`ui.UnsafeRewriteRegressionTest.overloadsKeepTheMoreSpecificFixed`). The design cases above are a test input too (`knownissues/overloadrule/`).

**A limitation of ExtendJ.** ExtendJ can't decide which of two *generic* overloads is more specific: for a call like `compose((LFut<I>) future, fn)`, which javac resolves to the `LFut` overload, it reports `several most specific methods` and treats the call as unresolved. `moreSpecificThan` uses the same logic, so for generic overload pairs neither method looks more specific, and both keep their parameters. That's sound, but it gives up the least specific overload's rewrites in those sets. The unresolved calls themselves need a condition of their own (next section).

**Overloads that never take the same arguments (refined 2026-12-01).** The first version counted every overload with the same number of parameters as a competitor. The run on all libraries showed that's too conservative for Trove: `THashMap(TObjectHashingStrategy<K>)` stayed fixed because of `THashMap(int)`, and `THashMap(int, TObjectHashingStrategy<K>)` because of `THashMap(int, float)` (20 rewrites per mode). Neither is more specific, but no call can apply to both: an argument can't be both an `int` and a `TObjectHashingStrategy`. So two overloads don't compete if, at some position before any varargs parameter, one parameter is primitive and the other is a reference type that the primitive's box class isn't a subtype of (`mayTakeSameArguments`, comparing erasures). `int` still competes with `Object`, `Number`, `Comparable` or `Integer`, because of boxing. It stays sound after the rewrite, because a wildcard doesn't change a type's erasure: an `Integer` can't be a `TObjectHashingStrategy<? super K>` either. Test: `ui.UnsafeRewriteRegressionTest.primitiveOverloadsDontCompete` (`knownissues/primitive/`).

**Constructors.** Overloaded constructors can have the same problem (`new Foo(x)` becoming ambiguous). They follow the same rule since 2026-12-01 (issue 5).

## Unresolved calls (condition added 2026-12-01)

Found while implementing issue 3. VarJ keeps an argument's declaration from being generalized beyond what the called method's parameter accepts through an influence edge from the argument to the parameter, so it needs to know which method is called. ExtendJ fails to resolve some calls that javac accepts: it reports an error and resolves the call to an unknown method, which has no parameters, so there's no edge, and the declarations passed to the call are unconstrained. In the design cases, `callSame(LFut<I> f, ...)` passes `f` to `same(f, s)`, which javac resolves to the `LFut` overload; ExtendJ reports `several most specific methods`, so `f` was generalized to `LFut<? extends I>` while that overload kept `LFut<I>`, and the call broke.

ExtendJ reports such errors on all five libraries, which javac compiles (apart from Apache's 3 known errors): 62 in total, 44 of them `several most specific methods` (Guava 35, JScience 22, Apache 4, JPaul 1). The hole predates this work; issue 3's rule made it visible, as the first rule that keeps a parameter fixed while the arguments passed to it could still change.

**Condition:** if a method or constructor call can't be resolved, the declarations whose types determine the types of its arguments or its receiver are not generalized (`nodesAffectingType()` of each argument and of the qualifier, skipping primitive-typed ones).

Why it's sound: nothing that flows into an unresolved call changes type, so the call type-checks as before.

**Implementation.** `UnresolvedCalls.jrag`, in the same style as `ConditionalBranches.jrag`: `Program.unresolvedCallNodes()` collects the declarations from every `MethodAccess` whose `decl()` is an `UnknownMethodDecl`, and every `ClassInstanceExpr` or `ConstructorAccess` whose constructor is unknown. It's computed once in `Program.evaluateInPhases()`, and `minimalRewriteCheck` rejects a declaration in the set. The design cases now compile in both modes (`ui.UnsafeRewriteRegressionTest.overloadRuleKeepsTheLeastSpecific`).

ExtendJ's resolution can't be fixed here (`extendj/` isn't modified).

## 4. A missed override when the erasures differ (fixed)

Found 2026-12-01, once the compile check type-checked JScience. Example (`knownissues/bridge/`):

```java
interface WithConcrete<P> { void m(P p, List<P> xs); }

class ConcreteImpl implements WithConcrete<String> {
    public void m(String p, List<String> xs) { xs.add(p); }
}
```

In method-body analysis, the interface method has no body, so nothing constrains its `List<P>`, and it's rewritten to `List<?>`. The implementation's parameter is rewritten to `List<? super String>`. They no longer match: `ConcreteImpl is not abstract and does not override abstract method m(String,List<?>)`.

VarJ is supposed to tie the parameters of overriding methods together, both in the variance constraints and in the influence graph (`hierarchyParams()` in `VirtualMethods.jrag`). But `MethodDecl.overridingMethodsIn` finds the overriding methods with ExtendJ's `overrides(m)`, which compares signatures, and a generic method's signature uses erased parameter types. So it misses an override whenever the implementation's parameter types erase differently from the interface method's: `Object` vs `String` (a concrete type argument, a common pattern), or `Object` vs `Comparable` (a bounded type variable, as in JScience's `Linear<F extends Field<F>>`). These are the cases where javac generates a bridge method. The other direction, `overriddenMethodsAttr`, looks methods up through the parameterized supertype and finds them.

| Interface method → implementation | Erasures | Result |
|---|---|---|
| `m(P, List<P>)` → `m(T extends Comparable<T>, List<T>)` | `Object` vs `Comparable` | **broken** |
| `m(P, List<P>)` → `m(String, List<String>)` | `Object` vs `String` | **broken** |
| `m(P, List<P>)` → `m(T, List<T>)` | `Object` vs `Object` | OK |

The 2014 code has the same lookup (`localMd.overrides(this)`), so this is presumably a 2014 bug (not confirmed by running the legacy tool).

**Fix (decided and done 2026-12-01):** find overriding methods from the subtype's side as well: a method in a subtype overrides M if M's source declaration is among the source declarations of that method's `overriddenMethods()`, which handles generics (`MethodDecl.overridesThroughSupertype`, used by `overridingMethodsIn` in `VirtualMethods.jrag`). Then the existing constraints and influence edges apply, so both methods' parameters get the same type. It corrects an existing rule rather than adding a new one.

**Effect.** In the reduced example, each interface method and its implementation get the same rewrite and everything compiles (`ui.UnsafeRewriteRegressionTest.overridesGetTheSameRewrite`).

## 5. Overloads and overrides VarJ didn't look for

Found 2026-12-01 in a code review of the fixes, and confirmed with a reduced example (`knownissues/scopes/`). None was seen in the five libraries. Rules 3 and 4 and the override constraints are only as good as the methods they're given: VarJ must see every overload and every override that a call or a subclass can see.

**Local and anonymous classes (fixed).** `Program.findSubtypes`, which both the override lookups and the overload rule use, scanned only top-level types and their member types. So an anonymous or local subclass was never considered:

```java
class A {
    void m(List<Number> xs) { xs.get(0); }
    void put(List<Number> xs) { xs.get(0); }
}
... new A() {
    void m(Collection<Integer> c) { ... }
    void g() { m(ints); }                        // ints: ArrayList<Integer>
    @Override void put(List<Number> xs) { xs.add(1); }
};
```

In method-body analysis, `A.m` became `List<? extends Number>`, which made `m(ints)` ambiguous, and `A.put` became `List<? extends Number>`, so the anonymous class's `put` no longer overrode it (a name clash; without `@Override`, it silently becomes an overload). The same holds for local classes. This is presumably a 2014 bug, since the 2014 lookup is the same. Fix: `CompilationUnit.declaredTypes()` lists every class and interface declared in a source unit, including local and anonymous classes, and `findSubtypes` scans those.

**Type variables with an intersection bound (fixed).** With `<X extends Host & Other>`, a call `x.m(a)` sees both `Host.m` and `Other.m`, but the overload rule looked only in `Host` and its subtypes. Generalizing both made `x.m(a)` resolve to `Host.m` instead of `Other.m`: it still compiles, but calls a different method. Fix: the overload rule also compares a method with the members of every source type variable that has more than one bound and whose members include the method (`Program.intersectionTypeVariables()`). In the example neither `m` is more specific, so both stay fixed.

**Constructors (fixed).** Overloaded constructors can become ambiguous the same way (`new Ctor(b)` with `Ctor(Src<Number>)` and `Ctor(Dst<Integer>)`, where `Src` is covariant and `Dst` contravariant, so both parameters take wildcards by definition-site variance alone). Constructor parameters get their wildcards that way, for example `NullComparator(Comparator<T>)` in Apache. Fix: the overload rule applies to constructors too (`ConstructorDecl.parametersMayGeneralize()`). Constructors aren't inherited, so a constructor's competitors are the other constructors of its class. In the example both stay fixed; with `Ctor2(Src<Number>)` and the strictly more specific `Ctor2(SubSrc<Number>)`, the first is still generalized (`ui.UnsafeRewriteRegressionTest.overloadsAndOverridesInEveryScope`).

## 6. A nested class's private members used from enclosing classes (fixed)

Found 2026-12-04 in a code review. Example (`knownissues/nestedprivate/`):

```java
public class Outer {
    static class Node<K> {
        private K key;
        private void set(K k) { key = k; }
        K get() { return key; }
    }

    void fill(Node<String> n) {
        n.set("x");                 // a private method, through another instance
    }
}
```

**The rule.** A private member used only through `this` can't be reached from outside the object, so it doesn't constrain its class's type parameters (the paper's treatment of private members; `--allprivate` turns it off). VarJ decides "used only through `this`" by looking for a qualified use (`x.f`, `x.m()`, where `x` isn't `this`) of the member (`isPrivateThis`, `quantifiesWithNonThis` in `AnalyzeSig.jrag`).

**The bug.** VarJ looked for such uses only in the member's own class body. But Java lets the whole top-level class around a member use it (JLS 6.6.1): enclosing classes at any depth, and their other nested classes. So `set` counted as used only through `this`, `Node`'s `K` came out covariant (`get` returns it), and signature analysis rewrote `fill(Node<String> n)` to `fill(Node<? extends String> n)`. Then `n.set("x")` fails: `String cannot be converted to CAP#1`. The example also has the case two levels out: `Outer.Middle.Writer` writes `Leaf`'s private field, where `Leaf` is `Outer.Middle.Leaf`.

Method-body analysis wasn't affected in the example: it gives `fill` the type `Node<? super String>` from how `n` is used, which compiles.

**Fix (done 2026-12-04):** look for uses in the top-level type around the member (`hostType().topLevelType()`), which covers every class that can access it. It corrects an existing rule rather than adding one. A member used only through `this` everywhere is still skipped: in the example, `Box`'s private `put` is called only as `this.item = k`, so `Box`'s `K` stays covariant and `read(Box<String> b)` still becomes `Box<? extends String>`.

**Effect.** In the reduced example, `Node`'s and `Leaf`'s `K` are invariant and the rewritten code compiles (`ui.UnsafeRewriteRegressionTest.privateMembersUsedAnywhereInTheTopLevelClass`, `ui.ShowVarianceTest.privateMembersUsedAnywhereInTheTopLevelClass`). In the paper's libraries one variance changes: Apache's `TreeBidiMap.Node#K`, whose private `setLeft`, `getLeft` and similar methods are called through other nodes from `TreeBidiMap` 113 times, goes from `+` to `o`. VarJ's 9 rewrites to `Node<? extends K, V>` in signature analysis are gone. They happened to compile, because `TreeBidiMap` never passes those nodes to a method that writes a `K` (`experiments/explained-differences.md`, section 7).

## 7. The overload rule didn't see varargs methods as varargs (fixed)

Found 2026-12-04 in a review of the overload rule's results on the libraries. Example (`knownissues/varargs/`):

```java
static String  m(Iterator<Number> a, Iterator<Number> b) { ... return "fixed"; }
static Integer m(Iterator<? extends Number>... cs)       { return cs.length; }
static void call(Iterator<Integer> ints) { Integer r = m(ints, ints); }
```

`m(ints, ints)` calls the varargs `m`: `Iterator<Integer>` isn't an `Iterator<Number>`. VarJ generalized the fixed-arity `m` to `m(Iterator<? extends Number>, Iterator<? extends Number>)`. Java tries fixed-arity methods before varargs ones (JLS 15.12.2), so the call moves to it: `String cannot be converted to Integer`. Had the call ignored the result, it would have compiled and silently run the other method.

**The bug.** The overload rule (issue 3) is right about this case on paper: between a fixed-arity and a varargs method, the fixed-arity one wins, so a varargs overload never beats a fixed-arity method and must keep it fixed. But it asked ExtendJ's `MethodDecl.isVariableArity()`, which in this ExtendJ is true only for the synthetic copy ExtendJ makes for variable arity invocation (`variableArityDecl()`), never for a method as declared. So every varargs method looked fixed-arity. Two consequences: the unsafe rewrite above (`moreSpecificThan` between methods with different numbers of parameters is false, and the arity check let them compete only through the fixed-arity view), and lost rewrites the other way: a varargs method's parameters stayed fixed even when a fixed-arity overload beats it.

**Fix (done 2026-12-04):** the rule uses `hasVarargsParameter()` (the last parameter is a varargs parameter), for methods and constructors. Two varargs methods are compared with the variable arity case of ExtendJ's `lessSpecificThan` (`varargsMoreSpecific` in `Overloads.jrag`), since ExtendJ's own takes that case only for its synthetic copies. No rule changes, only what the rule is told.

**Effect.** In the example the fixed-arity `m` stays fixed; the varargs `n(Iterator<Number> a, Iterator<Number>... rest)`, which the fixed-arity `n(Iterator<Number>, List<Number>)` beats, gets `Iterator<? extends Number> a` (`ui.UnsafeRewriteRegressionTest.varargsOverloads`). In the libraries, 17 parameters go from rewritable to fixed or the reverse (`experiments/explained-differences.md`, section 8); in method-body analysis one rewrite is lost in JScience and one gained in Apache. The lost one happened to compile.

## 8. Variables declared together share their type (fixed)

Found 2026-12-04 in the same review. Example (`knownissues/shareddecl/`):

```java
static Number f(Iterator<Number> src, Iterator<Number> other, List<Iterator<Number>> all) {
    Iterator<Number> a = src, b = other;
    all.add(a);
    return b.next();
}
```

`a` can't change: it's passed to `List<Iterator<Number>>.add`. `b` can, and so can `other`, whose value flows to `b`. VarJ rewrote `b`, but `a` and `b` share the written type `Iterator<Number>`, so the rewrite changed `a` too: `Iterator<? extends Number> a = src, b = other;`, and `all.add(a)` fails (`no suitable method found for add(Iterator<CAP#1>)`).

**The bug.** Each declarator is its own influence node, but its type is a copy of the declaration's (ExtendJ's `Declarator.getTypeAccess()`), so writing one declarator's new type rewrites the text all of them share. VarJ checked each declarator on its own.

**Fix (done 2026-12-04):** each declarator gets an influence edge to every other declarator of its declaration, in both directions (`SharedDeclarationTypes.jrag`), for local variables, `for` initializers and fields. Then they're in one strongly connected component: rewritable together or not at all, and with the same declared type they get the same new type. Simply skipping the shared text when one declarator can't change wouldn't be sound: a declaration whose value flows into the other declarator (here `other`, into `b`) would be rewritten on the assumption that `b` changes too.

**Effect.** In the example nothing in `f` changes, while `g`'s `c` and `d` (both of which can change) are rewritten together (`ui.UnsafeRewriteRegressionTest.declaredTogetherChangeTogether`). In the libraries, JScience loses 8 rewrites, all `for (FastMap.Entry<...> e = head(), end = tail(); ...)` loops where `e` flows to the class library; they happened to compile (`experiments/explained-differences.md`, section 8).

## 9. A parameter used in parentheses (fixed)

Found 2026-12-05 in a review of the method-body rules. Example (`knownissues/parens/`):

```java
static void fill(List<Number> xs, Number n) {
    (xs).add(n);
}
```

**The rule.** Method-body analysis bounds each type argument of a parameter's type by how the body uses the parameter (`AnalyzeMethodBody.jrag`): each member accessed through it (`p.m(...)`, `p.f`, `p.new D()`), an enhanced `for` over it (`iterator()`), and where its value flows. Here `add` writes an `E`, so `xs` can be `List<? super Number>` at most.

**The bug.** VarJ recognized a member access only when the parameter is the qualifier itself (`immediatelyQualifiedBy`: the qualifier is a `VarAccess` of the parameter), and an enhanced `for` only when the iterated expression is. In `(xs).add(n)` the qualifier is a `ParExpr`, so the call wasn't seen; nor did `xs` count as a value flowing anywhere. Nothing bounded the type argument, which became `?`: `fill(List<?> xs, Number n)`, and `(xs).add(n)` fails (`no suitable method found for add(Number)`). The same held for `(b).value` (read or written) and `for (Number x : (xs))`.

**Fix (done 2026-12-05):** the rules look through parentheses (ExtendJ's `unwrapParens()`): a parenthesized parameter used as a qualifier, or as an enhanced `for`'s expression, is a use like the parameter itself, and isn't counted again as a value flowing somewhere. It corrects an existing rule rather than adding one.

**Effect.** In the example each parameter gets the wildcard its uses allow (`List<? super Number>`, `Box<? extends Number>`, `Box<? super Number>`, `List<? extends Number>`), and the rewritten code compiles (`ui.UnsafeRewriteRegressionTest.parenthesizedQualifiers`). No library in the paper uses a parameter this way: their results don't change.

## 10. A value passed to a parameter whose type is a type variable (fixed)

Found 2026-12-06. Example (`knownissues/typevarparams/`), with a read-only, so covariant, `Box<T>` (`T get()`):

```java
static <T> Box<T> wrap(T t) { return new Box<T>(t); }
static Box<String> s = new Box<String>("s");
static Box<Box<String>> f() { return wrap(s); }
```

VarJ rewrote all three: `wrap`'s return to `Box<? extends T>`, `s` to `Box<? extends String>`, and `f`'s return to `Box<? extends Box<String>>`. Then `wrap(s)` infers `T = Box<CAP#1>`, where `CAP#1` is some subtype of `String`, and `Box<CAP#1>` isn't a `Box<String>`, so `f` fails (`incompatible types: Box<CAP#1> cannot be converted to Box<? extends Box<String>>`, under both Java 7 and Java 8). The same happened through a diamond (`new Box<>(inner)`), with type arguments given at the call (`new Box<Box<String>>(a)`, `TypeVarParams.<Box<String>>wrap(b)`), and with no result at all: `both(c, l)` with `<T> void both(T x, List<T> xs)` and `l` a `List<Box<String>>`.

**The bug.** The influence graph saw that `s` flows to `f`'s return (`wrap`'s return type depends on its parameter) and checked that `f`'s return can change. It can, but a rewrite generalizes only a declaration's top-level type arguments: `f`'s return becomes `Box<? extends Box<String>>`, while the value now has the type `Box<Box<CAP#1>>`, which only `Box<? extends Box<? extends String>>` would accept. When a parameter's type is a type variable, an argument's whole type, with its new wildcards, becomes that variable's type argument, so the wildcards land inside every type the variable appears in. The graph's edges say "this declaration's type must change too", not "must change in the position the value lands in". With explicit type arguments or another parameter (`List<T>`) fixing the variable, the argument must fit a type that doesn't change at all.

**Fix (done 2026-12-06):** a method's or constructor's parameter whose type is a type variable keeps its type (`ParameterDeclaration.rewriteCheck`, condition 6 above). VarJ already did this for instance methods, because of overriding. Now it's every method and constructor. A declaration whose value is passed to such a parameter reaches a node that fails the rewrite check, so it isn't rewritten either.

A parameter whose type only contains the variable inside a type argument (`Src<T> src`, `Src<? extends T> src`) is still generalized. There, the argument's new wildcard is taken by the parameter's own rewrite (`Src<? extends T>`), or, if the parameter can't change, the argument is kept by the influence edge as before. The example's `rebox`, `copy` and `sinkOf` check that these calls still compile after rewriting.

**Why not generalize the nested types instead.** The other way to fix the example is to rewrite `f`'s return to `Box<? extends Box<? extends String>>`. That type accepts the value, but it changes what code reading `f`'s value gets: `f().get()` would be a `Box<? extends String>`, no longer a `Box<String>`, so a use like `List<Box<String>>.add(f().get())` would fail. VarJ's rules rely on a top-level wildcard keeping every member's result a subtype of its old type; a nested one doesn't, so it would need influence edges from nested positions to wherever member results flow. That's a precision extension, not a fix.

**Effect.** In the example, `s`, `inner`, `a`, `b` and `c` keep their types, while the destinations (`f`, `take`, `outer`, ...) and the calls through `Src<T>` parameters still change (`ui.UnsafeRewriteRegressionTest.typeVariableParametersKeepTheirTypes`). The libraries' rewrites happened to compile before; the rule costs 4 rewrites in Apache, 3 in Guava and 1 in JPaul, in both modes, all locals whose `getKey()` or `getValue()` result is passed to such a parameter: `DSUtil.checkEq(E, E)`, `EqualPredicate.getInstance(T)`, and constructors called with type arguments (`new DefaultMapEntry<K, V>(e.getKey(), e.getValue())`). Those rewrites were safe: `e.getKey()` returns a capture of `K`, which still fits `K`. The rule gives them up to stay simple (`experiments/explained-differences.md`, section 10).

## 11. Lambdas, method references and `var` locals (guarded)

Found 2026-12-06 by running VarJ on Java 8 code. VarJ reads Java 8 to 11, but its rules model the features of Java 7 and older: the influence graph follows values through arguments, assignments, returns and enhanced `for` loops, and has no node for a lambda's result or a method reference. Examples (`knownissues/lambdas/`, `knownissues/methodrefs/`, with a read-only, so covariant, `Box<T>`):

```java
static Src<Box<String>> result(Box<String> x) {        // Src<R> { R get(); }
    Src<Box<String>> s = () -> x;
    return s;
}
static Box<String> boxed() { return new Box<String>("a"); }
static Src<Box<String>> supplier() { return MethodRefs::boxed; }
```

VarJ rewrote `x` to `Box<? extends String>`: its value flows to the lambda's result, which VarJ doesn't see, and the lambda no longer fits its function type, whose result is `Box<String>` (`bad return type in lambda expression`). Likewise `boxed`'s return (`bad return type in method reference`), a lambda with a block body, and a lambda passed to a class-library method (`l.replaceAll(e -> b)`, where `UnaryOperator<E>` takes `E` from `l`'s type). Java 8's javac rejects all four rewrites.

**Fix (done 2026-12-06):** rather than model these features, VarJ keeps the declarations they read (`NewerJavaFeatures.jrag`, condition 7 above). "The declarations that determine an expression's type" are `nodesAffectingType()`, as for conditional branches.

- **L. Lambdas.** For each lambda: (1) the declarations that determine its target type, from its context: its destination (`destinationNode()`: the variable it initializes or is assigned to, the method it returns from, the parameter it's passed to); as an argument, also the declarations that determine the types of the call's receiver and all its arguments, which decide the parameter's type; and if the method or constructor is generic, or the call is a diamond, the call's own context, by the same rules, since its inference can use the call's target type. (2) The declarations that determine the types of its results: its expression body, or each value its block body returns (not nested lambdas' or classes'). (3) Its explicitly typed parameters, whose types must match the target's.
- **M. Method references** (`expr::m`, `Type::m`, `C::new`): (1) their target type, as for a lambda; (2) the method or constructor referred to: its return and its parameters; (3) for `expr::m`, the declarations that determine `expr`'s type, which decide the method referred to.
- **V. `var` locals** (also in an enhanced `for`): the local, and the declarations that determine the type of its initializer (or of the `for`'s expression).

**Why it's sound.** A rewrite changes only the declared types of rewritten declarations. The rules of Java 7 keep a rewrite type-correct where values flow along influence edges, and where declarations are used through their members. These features read a declaration's type without an edge. A lambda's or method reference's function type comes from its target type, which its context determines (L1, M1); its body is then checked against it: its parameters must match (L3), its results must fit the function type's result (L2), and a referenced method's signature must fit it (M2, M3). Keeping every declaration that feeds these, none of the types the check compares changes. A `var` local's type is its initializer's: VarJ assumes each declaration it reaches takes its own new type, but a `var` local would take its initializer's new type, which may differ (capture). V keeps the initializer's declarations, so the local's type doesn't change. Keeping a declaration's type never breaks compilation.

**Needed and defensive.** Without the guards, four rewrites in the examples fail (`result`, `blockResult`, `replace`, `supplier`). The other guarded cases compile with or without them (a lambda's target by itself, a referenced method's parameter, a method reference's qualifier, `var` locals, `knownissues/varlocals/`): those guards are defensive, kept until a precise rule shows they can go.

**Not adopted: a rule for Java 8's inference of generic calls.** Keeping every inferred generic call's arguments, and its target for a poly expression, would give up many rewrites. The examples that seemed to need it fail under Java 7's javac too: they were issue 10. No example is known where a rewrite that Java 7's inference accepts fails under Java 8's; if one turns up, it gets its own rule. (One did: issue 14, which has its own, narrower rule.)

**Stats.** A `var` local's type isn't written, and a lambda parameter's must match its target, so neither is counted as a declaration (`isPDecl`).

**Effect.** In the examples, only declarations no feature reads still change: `result`'s return and `plain`'s parameter in `lambdas`, nothing in `methodrefs` or `varlocals` (`ui.UnsafeRewriteRegressionTest`: `lambdasKeepTheirTypes`, `methodReferencesKeepTheirTypes`, `varLocalsInitializersKeepTheirTypes`). The tests analyze these examples against JDK 8's class library, compile `lambdas` and `methodrefs` as Java 8, and `varlocals` as Java 11 with the JDK running Gradle. The features can't appear in Java 7 code, so the libraries' results don't change.

## 12. A value stored into an array element (fixed)

Found 2026-12-07 by running VarJ with `--bodies` on Apache Commons Collections 4.6.0, a Java 8 library: four of its rewrites don't compile, in `TreeBidiMap` (3) and `CompositeMap` (1). The bug is in the 2014 analysis: the code is Java 5. Reduced (`knownissues/arraystore/`):

```java
class ArrayStore<K, V> {
    Map<K, V>[] maps;

    Set<K> plain(Map<K, V> m) {   // --bodies: Map<K, ?> m
        maps[0] = m;              // error: Map<K,CAP#1> cannot be converted to Map<K,V>
        return m.keySet();
    }
}
```

**The rule.** Method-body analysis bounds each type argument of a parameter by how the body uses the parameter, including where its value flows: assigned to `d`, it's bounded by `d`'s type (`AssigningVar` in `AnalyzeMethodBody.jrag`). Here only `keySet()` should leave `V` free; the store into `maps` should keep it.

**The bugs.** Two, one in each analysis's inputs:
- *Method bodies:* the destination of `maps[0] = m` is `maps`, whose type `Map<K, V>[]` isn't a parameterized type, and `AssigningVar` bounded only by parameterized types. So nothing bounded `V`, which became `?`. The same held for a variable-arity argument (the parameter's type is an array).
- *Both analyses:* the destination of an array element was taken from the left of the whole qualified name, not from the array: `this` in `this.boxes[0] = b`, `other` in `other.boxes[0] = b`, nothing in `getBoxes()[0] = b` or a cast. With no influence edge from `b` to the array, signature analysis also rewrote a `Box<Number> b` (covariant `Box`) stored into an array that can't change: `Box<CAP#1> cannot be converted to Box<Number>`.

**Fix (done 2026-12-07):** the destination of an array element is the indexed array's declaration: `boxes` in `boxes[i]`, `this.boxes[i]`, `other.boxes[i]`, `(boxes)[i]` and `boxes[i][j]`, and the method's return in `getBoxes()[i]` (`ArrayElementStores.jrag`). `AssigningVar` bounds by the destination's element type, as it bounds by a parameterized type. When the array has no declaration (`((Box<Number>[]) o)[0] = b`, `(c ? a : b)[0] = v`, or a call ExtendJ can't resolve), the declarations that determine the stored value's type are not generalized (condition 8 above), as with unresolved calls. The fix corrects existing rules; the fallback is the only new one, for stores the influence graph can't follow.

**Effect.** In the example, the `Map` parameters keep their types with `--bodies`, the `Box` parameters stored into an array that can't change keep theirs in both analyses, and `local`'s `b` still changes along with the local array it's stored into (`ui.UnsafeRewriteRegressionTest.arrayElementStoresFitTheElementType`). In Commons Collections 4.6.0, `TreeBidiMap.Node`'s `setLeft`, `setParent` and `setRight` and `CompositeMap.addComposited` keep their types, and the two files' rewrites compile. In the paper's libraries only Apache's method-body results change: `TreeBidiMap.Node#K` goes from `+` to `o` (`Node`'s own setters store a `Node<K, V>` parameter into its arrays), which loses 4 rewrites that happened to compile, and 2 parameters passed to `ChainedClosure.getInstance` gain `? super T` (`experiments/explained-differences.md`, section 11).

## 13. A functional interface's method (guarded)

Found 2026-12-07 in code from Guava 33.8.0: `RemovalListeners.asynchronous` (an explicitly typed lambda) and `CollectSpliterators` (four constructor references, `FlatMapSpliteratorOfObject::new`). Reduced (`knownissues/functionalmethods/`, with a read-only, so covariant, `Box<T>`):

```java
interface Listener<K> { void on(Box<K> box); }   // rewritten: Box<? extends K> box

static <K> Listener<K> explicit() {
	return (Box<K> box) -> System.out.println(box.get());
	// error: incompatible parameter types in lambda expression
}
static <K> Listener<K> implicit(Sink<K> sink) {
	return box -> sink.put(box);   // error: Box<CAP#1> cannot be converted to Box<K>
}
```

A lambda or method reference implements its functional interface's method without a method declaration of its own, so nothing ties it to that method's parameters the way overriding ties a method to the one it overrides (`VirtualMethods.jrag`). Issue 11's guards keep a lambda's target type (L1), the declaration that holds or receives the lambda, not the interface method's own declarations; and a method reference's method (M2), not the method it implements. So `on`'s parameter was generalized, and nothing implementing it fit any more: an explicitly typed lambda's parameter types must equal the function type's (JLS 15.27.3); an implicitly typed lambda's parameters take the function type's, so its body sees the new types (`sink.put(box)` above); and a referenced method or constructor must accept the function type's parameters as arguments (JLS 15.13.1: `invalid method reference`; for `Holder::new`, javac 8 says `bad return type in lambda expression` and later versions `invalid constructor reference`). A class implementing the interface, by contrast, overrides the method, and its parameters change together with the interface's.

**Fix (done 2026-12-07):** another guard in `NewerJavaFeatures.jrag` (condition 9 above):

- **F. Functional interface methods.** For each lambda, method reference and constructor reference, the parameters of its target type's abstract methods, where they're declared in the sources. All of them: a function type can merge methods with the same signature from several interfaces (`interface Both<T> extends Left<T>, Right<T>`), each declared in its own interface.

**Why it's sound.** The function type a lambda or method reference is checked against is its target type's method, with the target's type arguments substituted. Its parameter types are what L1 and M1 didn't already keep: the target type's declaration is kept, but the interface's method is declared elsewhere. With F, both are kept, so the parameter types the check compares don't change. An overriding method in a class is tied to the interface method by the existing overriding rules, so it keeps its parameters too (`Printer` in the example).

**Returns still change.** A lambda's results only need to be assignable to the function type's result, and a referenced method's return compatible with it in an assignment context (JLS 15.27.3, 15.13.2). A rewrite makes the return type more general, a supertype of the old one, so every result that fit still fits. F gives up only the parameters, which a lambda or a referenced method reads. In the example `Maker.make`'s `Box<T>` still becomes `Box<? extends T>`, and its lambda still compiles. (Generalizing returns made one constructor reference in an early version of the example compile by accident: with a covariant `Holder`, `Holder::new` inferred `Holder<CAP#1>`, which fit `Factory.make`'s new `Holder<? extends T>` return. The example's `Holder` is invariant, so it fails without F in both analyses, as Guava's did.)

**Not covered:** a lambda whose target is an intersection type (`(Listener<K> & Serializable) box -> ...`): its target isn't an interface, and F skips it. ExtendJ doesn't read intersection casts (it reports `no field named Serializable is accessible`), so VarJ can't analyze such code anyway.

**Effect.** In the example, the parameters of `Listener.on` (and `Printer.on`), `Named.on`, `Factory.make`, `Left.on` and `Right.on` keep their types, and only `Maker.make`'s return changes (`ui.UnsafeRewriteRegressionTest.functionalInterfaceMethodsKeepTheirParameters`). Without F, both analyses rewrite the parameters of `Listener.on`, `Named.on`, `Factory.make` and `Printer.on`, and 4 lambdas and references fail to compile. `Left.on` and `Right.on` weren't rewritten even without F: `Both` inherits both, neither more specific than the other, so the overload rule (condition 3) keeps them. For them F is defensive. The features can't appear in Java 7 code, so the libraries' results don't change.

## 14. A generic method's call passed to another generic call (fixed)

Found 2026-12-07 in code from Guava 33.8.0: `MultimapBuilder.java:333`, `Multimaps.newListMultimap(createMap(), LinkedListSupplier.instance())`, where VarJ rewrote `instance()`'s return from `Supplier<List<V>>` to `Supplier<? extends List<V>>`. Reduced (`knownissues/nestedinference/`, with a read-only, so covariant, `Src<T>`):

```java
static <V> Src<List<V>> lists() { ... }                   // rewritten: Src<? extends List<V>>
static <V> List<V> take(Src<? extends List<V>> src) { ... }
static <V> List<V> nested() {
	return take(lists());   // error: cannot infer type-variable(s) V#1,CAP#1,V#2
}

static <V> Src<List<V>> pair() { ... }                    // rewritten: Src<? extends List<V>>
static <V> void take2(Src<? extends List<V>> src, V v) { }
static void java7() {
	take2(pair(), "s");     // error: cannot infer type-variable(s) V#1,CAP#1,V#2
}
```

**Java 8's inference.** Java 7 typed `lists()` by itself, as a standalone call: with nothing to infer `V` from, it became `Object`. Java 8 infers a poly expression's type arguments together with those of the call it's an argument of (JLS 18.5.2): `lists()`'s `V` is inferred from `take`'s parameter, and `take(lists())` compiles only as Java 8. With the rewritten return, inference must capture `? extends List<V>` while `V` is still an inference variable. javac then fixes the inner `V` to `Object` too early, as its message shows (`CAP#2 extends List<Object>`), and gives up when the outer call needs something else: `List<V>` for `take`, `String` for `take2`'s second argument. `take2(pair(), "s")` is valid Java 5–7 code, and its rewrite still compiles as Java 7 (javac 8's `-source 7`), but not as Java 8. javac can't compile at `-source 7` since JDK 20, so Java 7 code is usually compiled as Java 8 or later, and the rule applies to it too.

**Which calls fail.** javac fails when the outer call pushes the inner call's type argument away from what the inner call would infer by itself. The example also fails through parentheses (`take((parens()))`), with a diamond (`new Holder<>(diamond())`, whose type argument comes from the target `Holder<String>`), and with the type variable itself as the type argument (`unbox(box())` with `<V> Box<V> box()` and `<V> V unbox(Box<? extends V> b)`, to a `String`). Arguments of the inner call don't settle it: `List<Object> h() { return take(listsOf("a")); }`, with `<V> Src<? extends List<V>> listsOf(V v)`, fails too. Telling the safe calls from the failing ones would mean reproducing Java 8's inference.

**Fix (done 2026-12-07):** the return of a generic method called this way keeps its type (`NestedInference.jrag`, condition 10 above). The inner call is a poly expression in an invocation context (ExtendJ's `isPolyExpression()` and `invocationContext()`: a generic method called without type arguments, whose return type mentions its own type parameters), and the call it's an argument of, through parentheses, conditional branches and a qualified name, infers type arguments: a generic method or constructor called without type arguments, or a diamond.

**Why it's sound.** javac's failure needs a wildcard in the inner method's return type, put there by a rewrite, while the inner call's type arguments are inferred together with the outer call's. A call with explicit type arguments isn't inferred, a return type that doesn't mention the method's type parameters makes the call a standalone expression (JLS 15.12) with a proper type, and an outer call that infers nothing gives the inner call a target type without inference variables: in each case javac captures the wildcard of a type it already knows, as for any rewritten return. The rule keeps every other return as it is. It doesn't keep the outer call's parameter: a parameter that becomes `Src<? extends List<V>>` takes the unchanged `Src<List<V>>` as Guava's original code did. The inner call's arguments and the declarations they come from are left to the other rules, as for any call.

**Effect.** In the example, the returns of `lists`, `pair`, `parens`, `diamond` and `box` keep their types, and three returns still change: `explicit` (called with type arguments), `fixed` (`<X> Src<List<String>> fixed(X x)`, a standalone call) and `plain` (passed to a method that isn't generic) (`ui.UnsafeRewriteRegressionTest.nestedInferenceKeepsTheInnerReturn`). With `--bodies`, VarJ didn't rewrite `pair` even before the rule: its value flows to `take2`'s unused `src`, which method-body analysis would make `Src<?>`, a rewrite VarJ refuses because it drops `V`. The rule gives up rewrites that compiled: in VarJ's unit tests, `Lists.idItr`'s parameter and return (`idItr(idItr(...))`, whose inner `T` its argument fixes, and the outer call doesn't push it), the only legacy rewrites a fix has removed (`src/test/resources/baseline-differences.json`, "rewrites"). In the paper's libraries no rewrite changes, in either analysis; 6 returns in Apache and 9 in Guava go from rewritable to fixed with the same type (`experiments/explained-differences.md`, section 12).

## 15. Arguments after the first element of a variable arity invocation (fixed)

Found 2026-12-08 in a reduced example with a varargs call. Reduced (`knownissues/varargsarguments/`):

```java
static Object first(Source<Object>... xs) { return xs[0].get(); }
static Object callFirst(Source<Object> a, Source<Object> b) {
	return first(a, b);   // b was rewritten to Source<? extends Object>
}
```

javac rejects the rewritten call: "method first in class VarargsArguments cannot be applied to given types". `b` is an element of `first`'s array, whose element type `Source<Object>` doesn't accept a `Source<? extends Object>`.

**The bug.** An argument flows to the parameter it's passed to (the influence graph's edge from the argument's declaration to the parameter). In a variable arity invocation, `MethodAccess.getParameter(i)` mapped only position n-1 to the varargs parameter: it returned null for any position past the number of parameters, before looking at varargs. So in `first(a, b)` only `a` was connected; `b` flowed nowhere and was generalized by its own uses. Constructor calls (`new`, `super(...)`, `this(...)`) didn't handle varargs at all.

**Fix (done 2026-12-08):** in a variable arity invocation, every argument from position n-1 on flows to the varargs parameter, for methods and constructors (`argumentParameter` in `InfluenceAnalysis.jrag`). An array passed in the varargs position (`first(all)`) is the parameter itself, as before. Whether a method is varargs is asked with `hasVarargsParameter()` as well as ExtendJ's `isVariableArity()`, which is true only for ExtendJ's synthetic copy of a varargs method (issue 7).

**Why it's sound.** Each argument at position n-1 or later is assigned to an element of the varargs array, whose element type is the parameter's; the edge makes the argument's declaration change only together with the parameter, exactly as for position n-1. The varargs parameter itself is never generalized (issue 7), so those arguments keep their types.

**Effect.** In the example, `callFirst`'s `b` and `c`, `callLead`'s `b` and `c`, and the arguments of `new VarargsArguments(a, b)` and `super(a, b)` keep their types; `lead`'s fixed parameter `x` and the `a` passed to it are still generalized.

## 16. Files that don't parse (fixed)

Found 2026-12-08 in a reduced example with a Java 8 type-use annotation (`knownissues/parseerrors/`):

```java
@Target(ElementType.TYPE_USE) @interface Nullable {}
static Object nested(Iterator<Iterator<@Nullable String>> it) { ... }
// rewritten to Iterator<? extends Iterator<Nullable<String>>>
```

ExtendJ's `java11` parser doesn't accept a type annotation in a type argument (`Iterator<@Nullable String>`) or a qualified type (`java.util.@Nullable Iterator<String>`): it reports "unexpected token "@"". VarJ said so ("the compiler reported errors") but went on, and the parser's error recovery had invented and skipped tokens, so the tree VarJ rewrote wasn't the source. The rewrite dropped the annotation and named a type `Nullable<String>` that doesn't exist. Other declarations of the file were rewritten too, and any syntax error could have the same effect.

**Fix (done 2026-12-08):** no declaration in a compilation unit with syntax errors is generalized, nor any declaration that reaches one (`ParseErrors.jrag`, in `minimalRewriteCheck`). Files with only semantic errors (ExtendJ reports some on code javac accepts) are analyzed and rewritten as before.

**Why it's sound.** A file that parsed is analyzed from its own text; a file that didn't keeps every declaration, and since every node a declaration reaches must pass the check, nothing outside it changes in a way that depends on it.

**Effect.** In the example, nothing in `Annotated.java` changes (before: both of its methods), `Clean.passes`, whose parameter flows to `Annotated.plain`, keeps its type, and `Clean.alone` is still generalized. The paper's libraries all parse, so their results don't change. VarJ still can't analyze code with type annotations in type arguments; it now leaves those files alone.

## 17. An enum constant's arguments (fixed)

Found 2026-12-11 in a review of wildj, which reimplements the rule (issue #45). Reduced (`knownissues/enumconstants/`):

```java
class Holder { static Source<Number> PLAIN = null; }
enum Plain {
	ONE(Holder.PLAIN);   // PLAIN was rewritten to Source<? extends Number>
	Plain(Source<Number> s) { Registry.ALL.add(s); }   // a List<Source<Number>>
}
```

javac rejects the rewritten constant: "incompatible types: Source<CAP#1> cannot be converted to Source<Number>". `PLAIN` is passed to `Plain`'s constructor, whose parameter can't change.

**The bug.** An argument's destination (`destinationNode()`) is defined for method calls, `new`, `this(...)` and `super(...)`, but not for an enum constant, `ONE(x)`: ExtendJ keeps its arguments in the `EnumConstant` and calls the constructor through an `EnumInstanceExpr` whose arguments are copies, in a computed list the analysis doesn't visit. So an enum constant's arguments flowed nowhere, and a declaration passed only there was generalized by its own uses.

**Fix (done 2026-12-11):** an enum constant's argument flows to the parameter of the enum's constructor it's passed to (`EnumConstant.getArg(i).destinationNode()` in `InfluenceAnalysis.jrag`), with varargs as in issue 15. ExtendJ resolves the constant to its transformed constructor (with the constant's name and ordinal as two more parameters), or for a variable arity invocation to a copy of it, and for a constant with a class body (`ONE(x) { ... }`) to the body's constructor, which calls the enum's; the rule maps each back to the constructor in the source. If it can't (ExtendJ couldn't resolve the constructor), the argument's declarations are kept, as for an unresolved call (`UnresolvedCalls.jrag`).

**Why it's sound.** An enum constant's arguments are passed to the constructor as `new E(...)`'s would be (JLS 8.9.1), so the edge makes each argument's declaration change only together with the parameter, exactly as for a `new` expression; an argument whose parameter isn't known is never generalized.

**Effect.** In the example, `PLAIN`, `BODY` (a constant with a class body) and `FIRST` and `SECOND` (a variable arity invocation) keep their types; `FREE`, passed to a constructor whose parameter is generalized with it, still is. The paper's libraries have no enum constant whose argument VarJ generalized.

## 18. Arguments of an instance creation with a class body (fixed)

Found 2026-12-11 while fixing 17, whose constants with a class body raised the question for `new`. Reduced (`knownissues/anonymousarguments/`):

```java
class Plain {
	Plain(Source<Number> s) { Registry.ALL.add(s); }   // s can't change
	static Plain make() { return new Plain(Holder.PLAIN) { int size() { return 1; } }; }
}
```

VarJ rewrote `Holder.PLAIN` to `Source<? extends Number>`, and javac rejected the creation: "incompatible types: Source<CAP#1> cannot be converted to Source<Number>". Without the class body (`new Plain(Holder.PLAIN)`), `PLAIN` kept its type.

**The bug.** For `new C(x) { ... }`, ExtendJ's `decl()` is the anonymous class's constructor, which ExtendJ generates (JLS 15.9.5.1): its parameters are copies of those of the constructor of `C` it calls, and it passes them on to it, `super(p0, ...)`. The analysis doesn't visit that generated constructor, so the argument flowed to a parameter with no edges onward: nowhere.

**Fix (done 2026-12-11):** with a class body, an argument flows to the parameter of the constructor of `C` that the anonymous class's constructor calls, at the same position (`ClassInstanceExpr.getParameter` in `InfluenceAnalysis.jrag`). If ExtendJ didn't resolve that call, the argument's declarations are kept, as for an unresolved call (`UnresolvedCalls.jrag`). Rewrite 17's constants with a class body use the same lookup.

**Why it's sound.** The generated constructor only passes its parameters, in order, to the constructor it calls (JLS 15.9.5.1), so each argument reaches exactly that parameter, as it would through `new C(x)`; an argument whose parameter isn't known is never generalized.

**Effect.** In the example, `PLAIN`, `BOXED` and the variable arity invocation's `MANY_A` and `MANY_B` keep their types; `FREE`, passed to a constructor whose parameter is generalized with it, still is. The paper's libraries' rewrites don't change.

## Lessons learned (2026-12-01 design discussion)

- **An influence edge makes declarations change together, not compatibly.** Each declaration's wildcards are still chosen from its own variance, so two declarations rewritten "together" can still end up with incompatible types (different wildcard kinds; a type argument nested in the supertype).
- **Keeping the specificity order isn't enough for overloads.** A generalized parameter accepts more arguments, so a generalized more specific overload can take over calls from a less specific one: a compile error, or worse, a silent change in which method runs.
- **For the more specific overload, reusability and safety conflict.** The new arguments it would accept are exactly the calls it could take over. Only the least specific overload can be generalized safely.
- **Generalizing only the less specific side is always safe for a pair.** So two-way edges between overloads add nothing and block safe rewrites.
- **Direction is per method, not per parameter.** Where both overloads have the same parameter type (`Sink<I>` in both), which side may change depends on which method is more specific overall.
- **Overload resolution ignores return types,** and a more general argument type fits fewer parameter types, never more. So the overload rule only needs to constrain parameters, and the existing influence edges cover arguments.
- **Java 8+ fixes issue 2 but not issue 3:** a conditional in an assignment or return context is typed by its target, but overload resolution works as before.
- **Return types can be given up cheaply:** keeping a return type specific doesn't make a method less reusable, so conservative rules should give up return-type rewrites first.
- **Prefer simple, sound rules.** A rule users can understand makes the tool more practical than a more precise but complicated one.
- **Check what the compiler couldn't resolve.** Soundness arguments that rely on influence edges assume every call is resolved. ExtendJ silently treats some valid calls as unresolved, which removes their edges; the overload rule exposed it.
- **Make sure a check can fail.** The compile check "passed" JScience for months without type-checking it: an encoding mismatch turned its sources into syntax errors, and javac stops before type-checking after syntax errors. Checking the originals' error kinds exposed it, and fixing it found issue 4.
- **Test ideas with javac on small cases first.** Each claim above was checked by compiling a few lines (and the bytecode, for the silent case) before deciding.
- **A rule about access must use Java's scope of access (issue 6, 2026-12-04).** "Private" means "accessible in the whole top-level class", not "accessible in its own class body". A rule that searches a smaller scope than the language grants misses uses, and missed uses make variances too general, which is unsound. When a rule depends on who can see a member, take the scope from the JLS (6.6.1), not from the member's class.
- **The libraries don't exercise every rule.** Issue 6 changed a variance in Apache, but its 9 rewrites compiled, so the compile check couldn't find it. Writing the smallest program the rule gets wrong found it.

### A rewrite that compiles but calls a different method (2026-12-01, code review)

Found while fixing issue 5 (`knownissues/scopes/`):

```java
class Host      { void m(List<Number> xs) { xs.get(0); } }
interface Other { void m(Collection<Integer> c); }

static <X extends Host & Other> void f(X x, ArrayList<Integer> a) { x.m(a); }
```

Through `X`, the call `x.m(a)` sees both methods. Java picks one in two steps: find the applicable methods, then choose the most specific of them.

| | `Host.m` applicable? | `Other.m` applicable? | Most specific | Called |
|---|---|---|---|---|
| Before: `m(List<Number>)`, `m(Collection<Integer>)` | no (`ArrayList<Integer>` isn't a `List<Number>`) | yes | (only one applies) | `Other.m` |
| After (method-body mode, before the fix): `m(List<? extends Number>)`, `m(Collection<?>)` | yes | yes | `Host.m` (`List<? extends Number>` is a subtype of `Collection<?>`) | **`Host.m`** |

The rewritten code compiles, so the compile check can't catch it, but `f` now runs a different method. The overload rule missed it because `Host.m` and `Other.m` meet only through the type variable: the rule looked for competitors in `Host` and its subtypes, so each method seemed to have none. In the original signatures neither method is more specific, so with the fix both stay fixed.

Lessons:
- **Generalizing a parameter can redirect a call without any error.** It's the `steal` example again: the generalized method becomes applicable to calls it couldn't take before, and if it's also the most specific one there, it takes them. The compile check only catches the ambiguous cases.
- **Find every place where a call sees methods together.** The overload rule is only as sound as its set of competitors: the host type, its subtypes (including local and anonymous classes), and type variables with intersection bounds. Each scope it missed was a hole.
- **A refactoring preserves which method a call resolves to, even when the new target is more specific (decided 2026-12-01).** One can argue the more specific method is the better target, since it has more type information. But here `Host.m` and `Other.m` are unrelated methods that only happen to share a name, and nobody chose the redirect: it's a side effect of the rewrite. Whether a redirect is an improvement is the user's judgment, so VarJ never makes one.
- **A silent behavior change is worse than a compile error.** An error is visible right away; a changed call passes the compile check and any review of the diff, and shows up only when the program behaves differently.
