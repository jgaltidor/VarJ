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

	// Kinds: m(ArrayList<I>) more specific: fixed; m(List<I>) may change.
	static <I> void kinds(List<I> xs, I x) { xs.add(x); }
	static <I> void kinds(ArrayList<I> xs, I x) { xs.get(0); }
	static <I> void callKinds(ArrayList<I> xs, List<I> ys, I x) { kinds(xs, x); kinds(ys, x); }

	// Nested: m(Sub<I>) more specific: fixed; m(Super<List<I>>) may change.
	static <I> void nested(Super<List<I>> s) { s.get(); }
	static <I> void nested(Sub<I> s) { s.get(); }
	static <I> void callNested(Sub<I> s, Super<List<I>> t) { nested(s); nested(t); }

	// Same type at another position: the LFut overload is more specific: all its params fixed.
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

	// Varargs competitor: the fixed-arity method must stay fixed; the varargs one may change.
	static void va(List<Number> xs) { xs.get(0); }
	static void va(List<Number>... xss) { xss[0].get(0); }
}
