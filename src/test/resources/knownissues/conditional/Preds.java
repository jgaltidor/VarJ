package conditional;

/** Reduced from Guava's Predicates.equalTo: both returned types become
 *  Pred<? super T>, but javac (source 1.6) types the conditional
 *  expression as Pred<? extends Object>. */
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
}
