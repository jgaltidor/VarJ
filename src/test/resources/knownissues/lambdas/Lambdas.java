package lambdas;

import java.util.List;

/**
 * Lambdas (docs/known-unsafe-rewrites.md, issue 11): the declarations that
 * determine a lambda's target type or the type of its results keep their
 * types. The influence graph has no node for a lambda's result, so without
 * the rule, x, y and b were generalized and the lambdas no longer fit their
 * function types ("bad return type in lambda expression").
 */
class Lambdas {
	// x flows to the lambda's result: as Box<? extends String>, the lambda
	// would no longer return a Box<String>.
	static Src<Box<String>> result(Box<String> x) {
		Src<Box<String>> s = () -> x;
		return s;
	}

	// The same with a block body.
	static Src<Box<String>> blockResult(Box<String> y) {
		return () -> {
			return y;
		};
	}

	// A lambda given to a library method: replaceAll's UnaryOperator<E> takes
	// E from l's type, and the lambda returns b.
	static List<Box<String>> replace(Box<String> b, List<Box<String>> l) {
		l.replaceAll(e -> b);
		return l;
	}

	// A lambda's target: the variable it's assigned to keeps its type.
	static int target() {
		Fn<Box<String>, Integer> size = c -> c.get().length();
		return size.apply(new Box<String>("a"));
	}

	// Away from lambdas, rewrites go on as before.
	static String plain(Box<String> p) {
		return p.get();
	}

	// An explicitly typed lambda parameter must match the function type
	// exactly: it keeps its type, and so does the target.
	static int explicit() {
		Fn<Box<String>, Integer> f = (Box<String> c) -> c.get().length();
		return f.apply(new Box<String>("a"));
	}
}

/** Read-only, so covariant: a Box<String> can become a Box<? extends String>. */
class Box<T> {
	private final T value;
	Box(T value) { this.value = value; }
	T get() { return value; }
}

/** A supplier: covariant in R. */
interface Src<R> { R get(); }

/** A function: contravariant in A, covariant in B. */
interface Fn<A, B> { B apply(A a); }
