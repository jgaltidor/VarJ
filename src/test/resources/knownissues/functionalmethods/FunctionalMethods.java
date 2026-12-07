package functionalmethods;

/**
 * A functional interface's method (docs/known-unsafe-rewrites.md, issue 13):
 * a lambda or method reference implements it without a declaration of its
 * own, so nothing tied the method's parameters to it. Without the rule, the
 * parameters of Listener.on, Named.on, Factory.make, Left.on and Right.on
 * were generalized to Box<? extends ...>, and the lambdas and references no
 * longer fit their function types.
 */
class FunctionalMethods {
	// An explicitly typed lambda's parameter types must equal the function
	// type's ("incompatible parameter types in lambda expression").
	static <K> Listener<K> explicit() {
		return (Box<K> box) -> System.out.println(box.get());
	}

	// An implicitly typed lambda's parameter takes the function type's
	// parameter type, so the body would pass a Box<? extends K> to put.
	static <K> Listener<K> implicit(Sink<K> sink) {
		return box -> sink.put(box);
	}

	// A method reference's method must accept the function type's
	// parameters ("invalid method reference").
	static void print(Box<String> b) {
		System.out.println(b.get());
	}

	static Named printer() {
		return FunctionalMethods::print;
	}

	// The same for a constructor ("invalid constructor reference").
	static <T> Factory<T> factory() {
		return Holder::new;
	}

	// A function type merged from two interfaces' methods: both keep their
	// parameters.
	static <T> Both<T> both(Sink<T> sink) {
		return box -> sink.put(box);
	}

	// Results only need to be assignable to the function type's result, so
	// a functional method's return still changes: Maker.make's.
	static <T> Maker<T> maker(T t) {
		return () -> new Box<T>(t);
	}
}

/** Read-only, so covariant: a Box<String> can become a Box<? extends String>. */
class Box<T> {
	private final T value;
	Box(T value) { this.value = value; }
	T get() { return value; }
}

/** Invariant: it reads and writes its box. */
class Holder<T> {
	private Box<T> box;
	Holder(Box<T> box) { this.box = box; }
	T get() { return box.get(); }
	void set(Box<T> box) { this.box = box; }
}

/** Takes a Box<T> exactly: it adds it to a List<Box<T>>. */
class Sink<T> {
	final java.util.List<Box<T>> boxes = new java.util.ArrayList<Box<T>>();
	void put(Box<T> box) { boxes.add(box); }
}

interface Listener<K> { void on(Box<K> box); }

interface Named { void on(Box<String> box); }

interface Factory<T> { Holder<T> make(Box<T> box); }

interface Left<T> { void on(Box<T> box); }

interface Right<T> { void on(Box<T> box); }

interface Both<T> extends Left<T>, Right<T> { }

interface Maker<T> { Box<T> make(); }

/** Implements Listener as a class: it overrides on, so its parameter keeps
 *  the interface's type. */
class Printer<K> implements Listener<K> {
	public void on(Box<K> box) {
		System.out.println(box.get());
	}
}
