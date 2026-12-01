package overloadrule;
import java.util.*;
import java.util.concurrent.Future;

interface LFut<V> extends Future<V> { void addListener(Runnable r); }
interface Sink<T> { void put(T t); }
interface Super<T> { T get(); }
interface Sub<A> extends Super<List<A>> {}

/** The overload rule (docs/known-unsafe-rewrites.md, issue 3) on the cases
 *  from its design discussion: in each overload set, only the least specific
 *  method's parameters may change. ExtendJ can't compare generic overloads
 *  (it reports "several most specific methods"), so kinds, nested and same
 *  keep both overloads fixed. */
class Cases {
	// Steal: the motivating example. m(LFut<Number>) is more specific: must stay fixed.
	static String  steal(Future<Number> f) throws Exception { f.get(); return "general"; }
	static Integer steal(LFut<Number> f) throws Exception { f.get(); return 1; }
	static void callSteal(LFut<Number> f, Future<Number> g) throws Exception { String s = steal(g); Integer i = steal(f); }

	// Kinds: m(ArrayList<I>) is more specific, so by the rule only m(List<I>) may
	// change. But ExtendJ can't compare generic overloads (it reports "several
	// most specific methods"), so both stay fixed. The same holds for nested
	// and same.
	static <I> void kinds(List<I> xs, I x) { xs.add(x); }
	static <I> void kinds(ArrayList<I> xs, I x) { xs.get(0); }
	static <I> void callKinds(ArrayList<I> xs, List<I> ys, I x) { kinds(xs, x); kinds(ys, x); }

	// Nested: m(Sub<I>) is more specific; both stay fixed (see kinds).
	static <I> void nested(Super<List<I>> s) { s.get(); }
	static <I> void nested(Sub<I> s) { s.get(); }
	static <I> void callNested(Sub<I> s, Super<List<I>> t) { nested(s); nested(t); }

	// Same type at another position: the LFut overload is more specific; both
	// stay fixed (see kinds). ExtendJ can't resolve same(f, s) either, so callSame's
	// f stays fixed too (UnresolvedCalls.jrag).
	static <I> void same(Future<I> f, Sink<I> s) throws Exception { s.put(f.get()); }
	static <I> void same(LFut<I> f, Sink<I> s) throws Exception { s.put(f.get()); }
	static <I> void callSame(LFut<I> f, Future<I> g, Sink<I> s) throws Exception { same(f, s); same(g, s); }

	// Neither is more specific: both fixed.
	static void unrelated(List<Number> xs) { xs.get(0); }
	static void unrelated(Collection<Integer> xs) { xs.iterator(); }
	static void callUnrelated(List<Number> a, Collection<Integer> b) { unrelated(a); unrelated(b); }

	// Not overloaded (different arity): free to change.
	static void arity(List<Number> xs) { xs.get(0); }
	static void arity(List<Number> xs, int i) { xs.get(i); }

	// Varargs competitor: the fixed-arity method stays fixed (Java prefers it,
	// so it counts as more specific). VarJ never rewrites a varargs parameter
	// (VariableArityParameterDeclaration.rewriteCheck), so neither changes.
	static void va(List<Number> xs) { xs.get(0); }
	static void va(List<Number>... xss) { xss[0].get(0); }
}
