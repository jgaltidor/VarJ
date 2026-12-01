package geometry;

import java.util.List;
import util.Sink;
import util.Source;

public class Shapes {
    /** Only reads from the source: can take a Source of any kind of Shape. */
    public static double totalArea(Source<Shape> shapes) {
        double total = 0;
        while (shapes.hasNext()) {
            total += shapes.next().area();
        }
        return total;
    }

    /** Only writes squares to the sink: can take a Sink of Squares, Shapes or Objects. */
    public static void addSquares(Sink<Square> out, int count) {
        for (int i = 1; i <= count; i++) {
            out.put(new Square(i));
        }
    }

    /** List is invariant (it has both get and add), so VarJ generalizes this
     *  parameter only with --bodies, which sees that the body only reads it. */
    public static Shape largest(List<Shape> shapes) {
        Shape best = null;
        for (Shape s : shapes) {
            if (best == null || s.area() > best.area()) {
                best = s;
            }
        }
        return best;
    }
}
