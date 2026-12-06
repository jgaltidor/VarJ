package typevarparams;

import java.util.ArrayList;
import java.util.List;

/**
 * A parameter whose type is a type variable keeps its type (unsafe rewrite
 * 10, docs/known-unsafe-rewrites.md): an argument's whole type, with its new
 * wildcards, becomes the variable's type argument, inferred or given at the
 * call, so the wildcards land inside the types the variable appears in.
 * Box is read-only, so covariant: VarJ gives Box<String> declarations the
 * type Box<? extends String> where nothing else stops it.
 */
class Box<T> {
	private final T value;
	Box(T value) { this.value = value; }
	T get() { return value; }
}

interface Src<T> { T get(); }

interface Sink<T> { void put(T t); }

class TypeVarParams {
	// Broke: s became Box<? extends String>, so wrap(s) returned
	// Box<Box<CAP#1>>, which f's new return type Box<? extends Box<String>>
	// (only the outer type argument changes) doesn't accept.
	static <T> Box<T> wrap(T t) { return new Box<T>(t); }
	static Box<String> s = new Box<String>("s");
	static Box<Box<String>> f() { return wrap(s); }
	static void take(Box<Box<String>> b) { }
	static void g() { take(wrap(s)); }

	// Broke the same way through a diamond: Box's constructor parameter is T.
	static Box<String> inner = new Box<String>("inner");
	static Box<Box<String>> outer() {
		Box<Box<String>> r = new Box<>(inner);
		return r;
	}

	// Broke with the type arguments given at the call (Java 5 style): the
	// argument must fit Box<String> exactly.
	static Box<String> a = new Box<String>("a");
	static Box<Box<String>> explicitConstructor() { return new Box<Box<String>>(a); }
	static Box<String> b = new Box<String>("b");
	static Box<Box<String>> explicitMethod() { return TypeVarParams.<Box<String>>wrap(b); }

	// Broke with no result at all: List<T> makes T exactly Box<String>.
	static <T> void both(T x, List<T> xs) { }
	static Box<String> c = new Box<String>("c");
	static void callBoth() {
		List<Box<String>> l = new ArrayList<Box<String>>();
		both(c, l);
	}

	// Still generalized: T inside a type argument of the parameter. The
	// parameter's own rewrite takes the argument's wildcard.
	static <T> Box<T> rebox(Src<T> src) { return new Box<T>(src.get()); }
	static Box<String> reboxed(Src<String> src) { return rebox(src); }
	static <T> Box<T> copy(Src<? extends T> src) { return new Box<T>(src.get()); }
	static Box<String> copied(Src<String> src) { return copy(src); }
	static <T> Sink<T> sinkOf(Src<T> src) { return null; }
	static Sink<String> sunk(Src<String> src) { return sinkOf(src); }
}
