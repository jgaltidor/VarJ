import java.util.*;

public class Stats {
    /** Sums any numbers: the list is only read. */
    public static double sum(List<Number> numbers) {
        double total = 0;
        for (Number n : numbers) {
            total += n.doubleValue();
        }
        return total;
    }

    /** Adds 0..count-1 to a list: the list is only written to. */
    public static void fill(List<Integer> dest, int count) {
        for (int i = 0; i < count; i++) {
            dest.add(i);
        }
    }
}
