package nestedinference;

import java.util.List;

/**
 * A generic method's call passed to another generic call
 * (docs/known-unsafe-rewrites.md, issue 14): Java 8 infers the inner call's
 * type arguments together with the outer call's, and javac gives up when the
 * inner call's return type has a wildcard to capture. Without the rule, the
 * returns of lists, pair, parens, diamond and box were generalized to
 * Src<? extends List<V>> and Box<? extends V>, and the calls marked "error"
 * no longer compiled as Java 8 ("cannot infer type-variable(s)").
 */
class NestedInference {
	static <V> Src<List<V>> lists() {
		return null;
	}

	static <V> List<V> take(Src<? extends List<V>> src) {
		return src.get();
	}

	// Java 8 only: Java 7 infers lists()'s V as Object.
	static <V> List<V> nested() {
		return take(lists());   // error
	}

	// Valid Java 5-7 too: rewritten, it still compiles as Java 7, but not as
	// Java 8, where Java 7 code is compiled today.
	static <V> Src<List<V>> pair() {
		return null;
	}

	static <V> void take2(Src<? extends List<V>> src, V v) {
	}

	static void java7() {
		take2(pair(), "s");   // error
	}

	// Parentheses don't change the call's context.
	static <V> Src<List<V>> parens() {
		return null;
	}

	static List<String> parenthesized() {
		return take((parens()));   // error
	}

	// A diamond infers its type arguments like a generic method.
	static <V> Src<List<V>> diamond() {
		return null;
	}

	static Holder<String> holder() {
		return new Holder<>(diamond());   // error
	}

	// The type variable itself as the type argument.
	static <V> Box<V> box() {
		return null;
	}

	static <V> V unbox(Box<? extends V> b) {
		return b.get();
	}

	static String unboxed() {
		return unbox(box());   // error
	}

	// Still generalized: with explicit type arguments the call isn't
	// inferred; ...
	static <V> Src<List<V>> explicit() {
		return null;
	}

	static <V> List<V> typeArguments() {
		return take(NestedInference.<V>explicit());
	}

	// ... a return type that doesn't mention the method's type parameters is
	// a proper type, so its call isn't a poly expression; ...
	static <X> Src<List<String>> fixed(X x) {
		return null;
	}

	static List<String> proper() {
		return take(fixed(1));
	}

	// ... and a method that doesn't infer its type arguments gives the inner
	// call a target type without inference variables.
	static <V> Src<List<V>> plain() {
		return null;
	}

	static List<String> takeStrings(Src<? extends List<String>> src) {
		return src.get();
	}

	static List<String> notGeneric() {
		return takeStrings(plain());
	}
}

interface Src<T> {
	T get();
}

interface Box<T> {
	T get();
}

class Holder<V> {
	List<V> list;

	Holder(Src<? extends List<V>> src) {
		list = src.get();
	}
}
