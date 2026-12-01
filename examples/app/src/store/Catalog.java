package store;

import java.util.List;

/** Operations on lists of products. Each one only reads its list or only adds
 *  to it, but the parameter types say List<Product> or List<Book>, so callers
 *  with a List<Book> or a List<Object> can't use them. VarJ (with --bodies)
 *  generalizes them with wildcards. */
public class Catalog {
    /** Only reads the list. */
    public static double total(List<Product> items) {
        double sum = 0;
        for (Product p : items) {
            sum += p.price();
        }
        return sum;
    }

    /** Only reads the list. */
    public static Product cheapest(List<Product> items) {
        Product best = null;
        for (Product p : items) {
            if (best == null || p.price() < best.price()) {
                best = p;
            }
        }
        return best;
    }

    /** Only adds Books to the list. */
    public static void addBestsellers(List<Book> shelf) {
        shelf.add(new Book("Dune", "Frank Herbert", 9.99));
        shelf.add(new Book("Emma", "Jane Austen", 7.50));
    }

    /** Reads from one list and adds to the other. */
    public static void copyCheaperThan(List<Product> from, List<Product> to, double limit) {
        for (Product p : from) {
            if (p.price() < limit) {
                to.add(p);
            }
        }
    }
}
