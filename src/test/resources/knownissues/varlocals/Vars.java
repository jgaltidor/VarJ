package varlocals;

import java.util.List;

/**
 * var locals (docs/known-unsafe-rewrites.md, issue 11): a var local's type is
 * its initializer's, not a type VarJ chooses, so the declarations that
 * determine its initializer's type keep their types. A guard kept to be
 * safe: no rewrite here is known to break without it.
 */
class Vars {
	static Box<String> field = new Box<String>("a");

	// b's type is field's, whatever field's becomes; the analysis assumes each
	// declaration takes its own new type, so field keeps its type.
	static String read() {
		var b = field;
		return b.get();
	}

	// The same for an enhanced for over a var.
	static int loop(List<Box<String>> boxes) {
		int n = 0;
		for (var b : boxes) {
			n += b.get().length();
		}
		return n;
	}

	// A var local's own type isn't written, so there is nothing to rewrite.
	static String local(Box<String> p) {
		var q = p;
		return q.get();
	}
}

/** Read-only, so covariant: a Box<String> can become a Box<? extends String>. */
class Box<T> {
	private final T value;
	Box(T value) { this.value = value; }
	T get() { return value; }
}
