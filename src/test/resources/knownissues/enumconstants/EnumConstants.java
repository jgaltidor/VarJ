package enumconstants;

import java.util.ArrayList;
import java.util.List;

/** A source of values: covariant. */
interface Source<T> {
	T get();
}

class Registry {
	static final List<Source<Number>> ALL = new ArrayList<Source<Number>>();
}

/**
 * Enum constants' arguments (unsafe rewrite 17). A(x) passes x to the enum's
 * constructor, as new E(x) would; VarJ used to connect it to nothing, and
 * generalized it past what the constructor's parameter accepts.
 *
 * Holder's fields are passed to constructors whose parameter goes into a
 * List<Source<Number>>: they keep their types (before the fix, each was
 * generalized and its enum constant no longer compiled), except FREE.
 */
class Holder {
	static Source<Number> PLAIN = null;
	static Source<Number> BODY = null;
	static Source<Number> FIRST = null;
	static Source<Number> SECOND = null;

	// Passed to Free's constructor, whose parameter can change too: both are
	// generalized.
	static Source<Number> FREE = null;
}

enum Plain {
	ONE(Holder.PLAIN);

	Plain(Source<Number> s) { Registry.ALL.add(s); }
}

/** A constant with a class body calls the constructor through it. */
enum WithBody {
	TWO(Holder.BODY) {
		@Override
		int size() { return 1; }
	};

	WithBody(Source<Number> s) { Registry.ALL.add(s); }

	int size() { return 0; }
}

/** A variable arity invocation: both arguments are elements of the array. */
enum Many {
	THREE(0, Holder.FIRST, Holder.SECOND);

	Many(int n, Source<Number>... s) { Registry.ALL.add(s[0]); }
}

enum Free {
	FOUR(Holder.FREE);

	Free(Source<Number> s) { s.get(); }
}
