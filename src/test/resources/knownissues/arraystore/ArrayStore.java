import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Values stored into array elements, a[i] = v: v's type must still fit the
 * array's element type after rewriting (unsafe rewrite 12,
 * docs/known-unsafe-rewrites.md). Box is read-only, so covariant.
 */
public class ArrayStore<K, V> {
    Map<K, V>[] maps;
    Box<Number>[] fixed;   // pin() keeps it as it is
    ArrayStore<K, V> other;

    List<Box<Number>> pin() { return Arrays.asList(fixed); }
    Map<K, V>[] getMaps() { return maps; }

    // Method-body analysis: m's V must fit Map<K, V>, in every form of store.
    Set<K> plain(Map<K, V> m) { maps[0] = m; return m.keySet(); }
    Set<K> viaThis(Map<K, V> m) { this.maps[0] = m; return m.keySet(); }
    Set<K> viaOther(Map<K, V> m) { other.maps[0] = m; return m.keySet(); }
    Set<K> viaCall(Map<K, V> m) { getMaps()[0] = m; return m.keySet(); }
    Set<K> viaParens(Map<K, V> m) { (maps)[0] = m; return m.keySet(); }
    Set<K> twoDims(Map<K, V> m, Map<K, V>[][] mm) { mm[0][0] = m; return m.keySet(); }

    // Both analyses: b can't change, since fixed can't.
    void viaThisFixed(Box<Number> b) { this.fixed[0] = b; }
    void viaOtherFixed(Box<Number> b) { other.fixed[0] = b; }
    void cast(Box<Number> b, Object o) { ((Box<Number>[]) o)[0] = b; }
    void conditional(Box<Number> b, boolean c) { (c ? fixed : other.fixed)[0] = b; }

    // A local array that can change, and b with it.
    void local(Box<Number> b) { Box<Number>[] a = fixed; a[0] = b; }

    // A variable-arity parameter's value is an array: its elements fit fixed's.
    void varargs(Box<Number>... bs) { fixed = bs; }
}

class Box<T> {
    private T t;
    T get() { return t; }
}
