# Known unsafe rewrites

VarJ's rewrites are meant to make code more general while keeping it compiling. The experiment harness's rewrite-then-compile check (Phase 6) found three kinds of rewrites that break compilation. All three come from the 2014 analysis, not from the ExtendJ port. Each one has a reduced example in `src/test/resources/knownissues/`, which `ui.KnownUnsafeRewritesTest` keeps reproduced: when a fix lands, update that test's expectations and this file.

| Issue | Analysis | Found in | Status |
|---|---|---|---|
| 1. `? extends E[]` breaks indexing | method bodies | JPaul (`ConstraintSystem.java:407`) | to do; fix decided (below) |
| 2. Conditional expression's type | both | Guava (`Predicates.java:176`) | open; no fix decided |
| 3. Ambiguous overload | signatures | Guava (`Futures.java:398`) | open; no fix decided |

## 1. `? extends E[]` breaks indexing (fix decided)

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

Expected effect: the `arraycapture` bodies case and JPaul's bodies rewrite compile again, with no rewrites lost elsewhere. The other `? extends E[]` rewrites remain. Check with `./gradlew test` and the harness (JPaul bodies, then all libraries).

## 2. A conditional expression's type

Example (`knownissues/conditional/`): `Pred<T>` is contravariant, and VarJ rewrites both `isNull()` and `equalTo()` to return `Pred<? super T>`. In `equalTo`, each branch of `cond ? Preds.<T>isNull() : new EqPred<T>(target)` fits the new return type on its own. But javac (Java 6 rules, which the paper's libraries were compiled under) types the whole conditional as the least upper bound of `Pred<CAP of ? super T>` and `EqPred<T>`, which is `Pred<? extends Object>`, and that doesn't fit. The influence analysis treats each branch as flowing to the return type separately; it doesn't model the type of the conditional expression.

## 3. Ambiguous overload

Example (`knownissues/overload/`): `compose(Future<I>, ...)` calls `compose((LFut<I>) future, ...)`, where `LFut<V> extends Future<V>`. VarJ rewrites the second overload's parameter to `LFut<? extends I>`, but keeps the first's as `Future<I>` (an anonymous class captures it). Before, the second overload was more specific. After, neither is: `LFut<? extends I>` isn't a subtype of `Future<I>`, and `Future<I>` isn't a subtype of `LFut<? extends I>`. So the call is ambiguous. VarJ checks each rewrite on its own and doesn't consider overload resolution.

## For `wildj`

The JDT reimplementation should avoid all three. JDT's type bindings make issues 2 and 3 checkable, for example by re-resolving the affected expressions or calls after a candidate rewrite.
