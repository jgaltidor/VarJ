package bridge;

import java.util.List;

/** Reduced from JScience's Interpolator.Linear (method-body analysis): VarJ
 *  doesn't see that an implementation overrides a generic interface method
 *  when their parameter types erase differently (where javac generates a
 *  bridge method). The interface method's parameter is then generalized on
 *  its own, and the implementation no longer overrides it ("is not abstract
 *  and does not override abstract method"). See docs/known-unsafe-rewrites.md. */
interface WithBound<P> {
	void m(P p, List<P> xs);
}

// erasures differ (Object vs Comparable): missed
class BoundedImpl<T extends Comparable<T>> implements WithBound<T> {
	public void m(T p, List<T> xs) { xs.add(p); }
}

interface WithConcrete<P> {
	void m(P p, List<P> xs);
}

// erasures differ (Object vs String): missed
class ConcreteImpl implements WithConcrete<String> {
	public void m(String p, List<String> xs) { xs.add(p); }
}

interface WithUnbounded<P> {
	void m(P p, List<P> xs);
}

// erasures match (Object): found, so both are rewritten the same way
class UnboundedImpl<T> implements WithUnbounded<T> {
	public void m(T p, List<T> xs) { xs.add(p); }
}
