package conditional;

/** Reduced from Guava's Predicates.equalTo: both returned types became
 *  Pred<? super T>, but javac (source 1.6) types the conditional
 *  expression as Pred<? extends Object>. So a declaration whose type
 *  determines a conditional branch's type isn't generalized (isNull, the
 *  parameter in choose, the field in viaField); the others still are. */
interface Pred<T> {
	boolean apply(T t);
}

class EqPred<T> implements Pred<T> {
	private final T target;
	EqPred(T target) { this.target = target; }
	public boolean apply(T t) { return target.equals(t); }
}

class Preds {
	static <T> Pred<T> isNull() {
		return new Pred<T>() {
			public boolean apply(T t) { return t == null; }
		};
	}

	static <T> Pred<T> equalTo(T target) {
		return (target == null)
			? Preds.<T>isNull()
			: new EqPred<T>(target);
	}

	// a parameter as a branch, and a nested conditional
	static <T> Pred<T> choose(boolean a, boolean b, Pred<T> p, T target) {
		return a ? p : (b ? new EqPred<T>(target) : Preds.<T>alwaysFalse());
	}

	static <T> Pred<T> alwaysFalse() {
		return new Pred<T>() {
			public boolean apply(T t) { return false; }
		};
	}

	// not used in a conditional: still generalized
	static <T> Pred<T> notNull() {
		return new Pred<T>() {
			public boolean apply(T t) { return t != null; }
		};
	}

	Pred<String> field = new EqPred<String>("a");

	Pred<String> viaField(boolean c) {
		return c ? field : new EqPred<String>("b");
	}
}
