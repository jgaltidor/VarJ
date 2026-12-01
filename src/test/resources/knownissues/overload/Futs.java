package overload;

import java.util.concurrent.Future;

/** Reduced from Guava's Futures.compose (signature analysis): the first
 *  overload's parameter stays Future<I> (an anonymous class captures it), but
 *  the second's becomes LFut<? extends I>. Then neither overload is more
 *  specific, so the call in the first is ambiguous. */
interface LFut<V> extends Future<V> {
	void addListener(Runnable r);
}

interface Fn<F, T> {
	T apply(F input);
}

class Futs {
	static abstract class Holder<T> {
		abstract T value() throws Exception;
		Future<T> future() { return null; }
	}

	static <I, O> Future<O> compose(final Future<I> future, final Fn<? super I, ? extends O> fn) {
		if (future instanceof LFut) {
			return compose((LFut<I>) future, fn);
		}
		return new Holder<O>() {
			O value() throws Exception { return fn.apply(future.get()); }
		}.future();
	}

	static <I, O> LFut<O> compose(LFut<I> future, Fn<? super I, ? extends O> fn) {
		return null;
	}
}
