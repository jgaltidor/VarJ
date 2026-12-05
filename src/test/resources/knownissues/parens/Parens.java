import java.util.List;

/**
 * Method-body analysis: a parameter used in parentheses as a qualifier,
 * (p).m(...), is a use of p like p.m(...) (unsafe rewrite 9,
 * docs/known-unsafe-rewrites.md).
 */
public class Parens {
    /** Writes into xs through (xs).add: xs must stay a List<Number>, or become List<? super Number>. */
    static void fill(List<Number> xs, Number n) {
        (xs).add(n);
    }

    /** Reads a field through (b).value: Box<? extends Number> would do. */
    static Number read(Box<Number> b) {
        return (b).value;
    }

    /** Writes a field through (b).value: Box<? super Number> would do. */
    static void write(Box<Number> b, Number n) {
        (b).value = n;
    }

    /** Iterates over (xs): List<? extends Number> would do. */
    static double sum(List<Number> xs) {
        double s = 0;
        for (Number x : (xs)) {
            s += x.doubleValue();
        }
        return s;
    }
}

class Box<T> {
    T value;
}
