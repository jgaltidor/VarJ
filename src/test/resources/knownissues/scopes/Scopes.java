package scopes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Overloads and overrides that VarJ must find outside the host type's
 *  member subtypes: in anonymous and local classes, through a type variable
 *  with an intersection bound, and among constructors. Each A* method's
 *  parameter could take a wildcard on its own. */
class A {
	// overloaded in an anonymous subclass
	void m(List<Number> xs) { xs.get(0); }
	// overridden in an anonymous subclass
	void put(List<Number> xs) { xs.get(0); }
	// overridden in a local class
	void take(List<Number> xs) { xs.get(0); }

	static void anon(final ArrayList<Integer> ints) {
		new A() {
			void m(Collection<Integer> c) { c.iterator(); }
			void g() { m(ints); }
			@Override void put(List<Number> xs) { xs.add(1); }
		};
	}

	static void local() {
		class L extends A {
			@Override void take(List<Number> xs) { xs.add(1); }
		}
		new L();
	}
}

class Host {
	void m(List<Number> xs) { xs.get(0); }
}

interface Other {
	void m(Collection<Integer> c);
}

class Bounds {
	static <X extends Host & Other> void f(X x, ArrayList<Integer> a) { x.m(a); }
}

// Src is covariant and Dst is contravariant, so Ctor(Src<Number>)'s parameter
// can take a wildcard by definition-site variance alone.
interface Src<T> { T get(); }
interface Dst<T> { void put(T t); }
class Both<T> implements Src<T>, Dst<T> {
	public T get() { return null; }
	public void put(T t) { }
}

class Ctor {
	Ctor(Src<Number> s) { s.get(); }
	Ctor(Dst<Integer> d) { d.put(1); }
	static Ctor make(Both<Integer> b) { return new Ctor(b); }
}

// Ctor2(SubSrc<Number>) is strictly more specific, so Ctor2(Src<Number>)
// may still change.
interface SubSrc<T> extends Src<T> { }

class Ctor2 {
	Ctor2(Src<Number> s) { s.get(); }
	Ctor2(SubSrc<Number> s) { s.get(); }
	static void make(SubSrc<Number> a, Src<Number> b) { new Ctor2(a); new Ctor2(b); }
}
