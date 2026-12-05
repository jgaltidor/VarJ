import java.util.List;

/**
 * Method-body analysis: the collection of an enhanced for doesn't flow to the
 * loop variable, which receives an element: an element of
 * List<? extends Box<Number>> is a Box<Number>
 * (experiments/explained-differences.md, section 9).
 */
public class EnhancedFor {
    /** Only iterates over boxes: List<? extends Box<Number>> would do. */
    static double sum(List<Box<Number>> boxes) {
        double s = 0;
        for (Box<Number> b : boxes) {
            s += b.value.doubleValue();
        }
        return s;
    }

    /** The same, with the collection in parentheses. */
    static int count(List<Box<Number>> boxes) {
        int n = 0;
        for (Box<Number> b : (boxes)) {
            n++;
        }
        return n;
    }

    /** Also assigns boxes to a list it adds to: boxes keeps its type. */
    static void addTo(List<Box<Number>> boxes) {
        List<Box<Number>> all = boxes;
        all.add(new Box<Number>());
        for (Box<Number> b : boxes) {
            b.value = 0;
        }
    }
}

class Box<T> {
    T value;
}
