package shareddecl;

import java.util.Iterator;
import java.util.List;

/** Variables declared together share one written type (unsafe rewrite 8):
 *  they're rewritten together or not at all. */
class Shared {
	// a is passed to List<Iterator<Number>>.add, which can't change, so a
	// stays fixed; b shares a's type, so it does too, and so does other,
	// whose value flows to b.
	static Number f(Iterator<Number> src, Iterator<Number> other, List<Iterator<Number>> all) {
		Iterator<Number> a = src, b = other;
		all.add(a);
		return b.next();
	}

	// Both can change: both get the wildcard, and so do the parameters.
	static Number g(Iterator<Number> x, Iterator<Number> y) {
		Iterator<Number> c = x, d = y;
		return c.next().intValue() + d.next().intValue();
	}

	// Fields too.
	Iterator<Number> p, q;
	List<Iterator<Number>> list;
	void h() { list.add(p); q.next(); }
}
