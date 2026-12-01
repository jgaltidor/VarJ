package primitive;

/** Overloads that never take the same arguments don't compete (as in Trove's
 *  THashMap(int) and THashMap(TObjectHashingStrategy<K>)), so the overload
 *  rule doesn't keep them fixed. A primitive parameter still competes with a
 *  reference type its box class is a subtype of (boxing). Src is covariant
 *  and Dst contravariant, so their parameters can take wildcards. */
interface Src<T> { T get(); }
interface Dst<T> { void put(T t); }

class Prims {
	// Never compete: generalized.
	Prims(int capacity) { }
	Prims(Dst<Number> d) { d.put(1); }
	Prims(int capacity, float load) { }
	Prims(int capacity, Dst<Number> d) { d.put(capacity); }

	static void m(int n) { }
	static void m(Src<Number> s) { s.get(); }

	// int and Comparable<Integer> compete (Integer is a Comparable): fixed.
	static void c(int n) { }
	static void c(Comparable<Integer> x) { x.compareTo(1); }

	static void calls(Dst<Number> d, Src<Number> s, Integer i) {
		new Prims(1); new Prims(d); new Prims(1, 2f); new Prims(1, d);
		m(1); m(s);
		c(1); c(i);
	}
}
