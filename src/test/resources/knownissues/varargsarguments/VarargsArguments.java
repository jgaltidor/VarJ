package varargsarguments;

/** A source of values: covariant. */
interface Source<T> {
	T get();
}

/**
 * Arguments in a variable arity invocation (unsafe rewrite 15). Every argument
 * from position n-1 on is an element of the varargs array, so it flows to the
 * varargs parameter; VarJ used to connect only the argument at position n-1,
 * and generalized the later ones past what the parameter accepts.
 */
class VarargsArguments {
	static Object first(Source<Object>... xs) { return xs[0].get(); }

	// b and c are elements of first's array: Source<? extends Object> isn't a
	// Source<Object>, so they keep their types, as a does.
	static Object callFirst(Source<Object> a, Source<Object> b, Source<Object> c) { return first(a, b, c); }

	// x is a fixed parameter: it is generalized, and so is a, which flows to it.
	// b and c flow to xs and keep their types.
	static Object lead(Source<Object> x, Source<Object>... xs) { return x.get(); }
	static Object callLead(Source<Object> a, Source<Object> b, Source<Object> c) { return lead(a, b, c); }

	// Constructors: new and super() calls.
	VarargsArguments(Source<Object>... xs) { xs[0].get(); }
	static VarargsArguments make(Source<Object> a, Source<Object> b) { return new VarargsArguments(a, b); }
	static class Sub extends VarargsArguments {
		Sub(Source<Object> a, Source<Object> b) { super(a, b); }
	}

	// Passed as an array, the argument is the varargs parameter itself.
	static Object callWithArray(Source<Object>[] all) { return first(all); }
}
