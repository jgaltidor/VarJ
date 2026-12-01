package store;

import java.util.ArrayList;
import java.util.List;

/** A small program that uses Catalog. It compiles and prints the same output
 *  before and after VarJ's rewrite. */
public class Main {
    public static void main(String[] args) {
        List<Product> stock = new ArrayList<Product>();
        stock.add(new Product("Lamp", 24.00));
        stock.add(new Product("Mug", 6.25));
        stock.add(new Book("Ulysses", "James Joyce", 12.00));

        List<Book> shelf = new ArrayList<Book>();
        Catalog.addBestsellers(shelf);
        System.out.println("Bestsellers: " + shelf);

        List<Product> bargains = new ArrayList<Product>();
        Catalog.copyCheaperThan(stock, bargains, 15.00);
        System.out.println("Under $15: " + bargains);

        System.out.printf("Stock total: $%.2f%n", Catalog.total(stock));
        System.out.println("Cheapest: " + Catalog.cheapest(stock));
    }
}
