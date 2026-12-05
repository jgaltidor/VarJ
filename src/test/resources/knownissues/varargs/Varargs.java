package varargs;

import java.util.Iterator;
import java.util.List;

/** Varargs overloads (unsafe rewrite 7). Java tries fixed-arity methods
 *  first, so a varargs method never beats a fixed-arity one, and a
 *  fixed-arity one always beats a varargs one. */
class Varargs {
	// m(ints, ints) resolves to the varargs m: Iterator<Integer> isn't an
	// Iterator<Number>. Generalizing the fixed-arity m to
	// Iterator<? extends Number> would make it take the call over (and the
	// result, a String, doesn't fit in an Integer). It stays fixed.
	static String m(Iterator<Number> a, Iterator<Number> b) { a.next(); b.next(); return "fixed"; }
	static Integer m(Iterator<? extends Number>... cs) { return cs.length; }
	static void call(Iterator<Integer> ints) { Integer r = m(ints, ints); }

	// The fixed-arity n beats the varargs n wherever both apply, so the
	// varargs n's first parameter is generalized; the fixed-arity n stays
	// fixed (the varargs n doesn't beat it). The varargs parameter itself
	// never changes.
	static int n(Iterator<Number> a, Iterator<Number>... rest) { a.next(); return 0; }
	static int n(Iterator<Number> a, List<Number> b) { a.next(); b.get(0); return 1; }

	// Two varargs overloads: the one with a List element type is more specific,
	// so the Iterable one's first parameter is generalized.
	static int v(Iterator<Number> a, List<Number>... rest) { a.next(); return 0; }
	static int v(Iterator<Number> a, Iterable<Number>... rest) { a.next(); return 1; }
}
