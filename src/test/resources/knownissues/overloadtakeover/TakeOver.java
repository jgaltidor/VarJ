package overloadtakeover;

import java.util.concurrent.Future;

/** A future that can also take listeners: Future's subtype. */
interface LFut<V> extends Future<V> {
	void addListener(Runnable r);
}

/**
 * Why only the least specific overload's parameters may change. m(LFut<Number>)
 * is the more specific overload, but call's argument, an LFut<Integer>, isn't
 * an LFut<Number>, so the call goes to m(Future<? extends Number>).
 * Generalizing the more specific m to m(LFut<? extends Number>) keeps it more
 * specific, but it now accepts the argument too, and takes the call over:
 * call no longer compiles, and ignoresResult silently calls the other m. The
 * motivating example of the overload rule (unsafe rewrite 3,
 * docs/known-unsafe-rewrites.md), which keeps m(LFut<Number>) fixed.
 */
class TakeOver {
	static String m(Future<? extends Number> f) {
		return "general";
	}

	static Integer m(LFut<Number> f) {
		return 1;
	}

	static void call(LFut<Integer> f) {
		String s = m(f);
	}

	static void ignoresResult(LFut<Integer> f) {
		m(f);
	}
}
