package anonymousarguments;

import java.util.ArrayList;
import java.util.List;

/**
 * Unsafe rewrite 18: an argument of new C(x) { ... }, an instance creation
 * with a class body, flows to the parameter of C's constructor. VarJ took
 * the anonymous class's generated constructor for the destination, so the
 * argument flowed nowhere: PLAIN, MANY_A, MANY_B and BOXED were generalized,
 * and the calls below no longer compiled. FREE, passed to a parameter that
 * can change with it, is still generalized.
 */
interface Source<T> {
	T get();
}

class Registry {
	static List<Source<Number>> ALL = new ArrayList<Source<Number>>();
}

class Holder {
	static Source<Number> PLAIN = null;
	static Source<Number> MANY_A = null;
	static Source<Number> MANY_B = null;
	static Source<Number> BOXED = null;

	// Passed to Free's constructor, whose parameter is generalized with it:
	// both change.
	static Source<Number> FREE = null;
}

class Plain {
	Plain(Source<Number> s) { Registry.ALL.add(s); }
	int size() { return 0; }
	static Plain make() { return new Plain(Holder.PLAIN) { int size() { return 1; } }; }
}

class Many {
	Many(int n, Source<Number>... s) { for (Source<Number> x : s) Registry.ALL.add(x); }
	int size() { return 0; }
	static Many make() { return new Many(0, Holder.MANY_A, Holder.MANY_B) { int size() { return 2; } }; }
}

class Box<T> {
	Box(Source<T> s) { }
	static List<Source<Number>> SEEN = new ArrayList<Source<Number>>();
}

class Boxed extends Box<Number> {
	Boxed(Source<Number> s) { super(s); Box.SEEN.add(s); }
	static Boxed make() { return new Boxed(Holder.BOXED) { }; }
}

class Free {
	Free(Source<Number> s) { s.get(); }
	int size() { return 0; }
	static Free make() { return new Free(Holder.FREE) { int size() { return 3; } }; }
}
