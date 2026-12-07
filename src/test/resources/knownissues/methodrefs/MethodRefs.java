package methodrefs;

/**
 * Method references (docs/known-unsafe-rewrites.md, issue 11): a method
 * reference's target type, the method it refers to, and its qualifier keep
 * their types. Without the rule, boxed's return was generalized and
 * MethodRefs::boxed no longer fit Src<Box<String>> ("bad return type in
 * method reference").
 */
class MethodRefs {
	// The method reference compares boxed's return type with Src<Box<String>>'s
	// get(): as Box<? extends String>, it would no longer match.
	static Box<String> boxed() {
		return new Box<String>("a");
	}

	static Src<Box<String>> supplier() {
		return MethodRefs::boxed;
	}

	// A referenced method's parameters keep their types too.
	static int size(Box<String> b) {
		return b.get().length();
	}

	static Fn<Box<String>, Integer> sizer() {
		return MethodRefs::size;
	}

	// The qualifier's type determines the method referred to.
	static Src<String> getter(Box<String> q) {
		return q::get;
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
