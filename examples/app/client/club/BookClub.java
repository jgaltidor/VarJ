package club;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import store.Book;
import store.Catalog;
import store.Product;

/** Code written against Catalog that VarJ never sees. It doesn't compile
 *  against the original Catalog: a List<Book> isn't a List<Product>, and a
 *  List<Object> isn't a List<Book>. It compiles against VarJ's rewrite. */
public class BookClub {
    public static void main(String[] args) {
        List<Book> picks = Arrays.asList(
            new Book("Beloved", "Toni Morrison", 14.00),
            new Book("Ulysses", "James Joyce", 12.00),
            new Book("Dracula", "Bram Stoker", 18.50));

        System.out.printf("Picks total: $%.2f%n", Catalog.total(picks));       // needs List<? extends Product>
        System.out.println("Cheapest pick: " + Catalog.cheapest(picks));       // needs List<? extends Product>

        List<Object> giftBag = new ArrayList<Object>();
        giftBag.add("a bookmark");
        Catalog.addBestsellers(giftBag);                                       // needs List<? super Book>
        System.out.println("Gift bag: " + giftBag);

        List<Product> bargains = new ArrayList<Product>();
        Catalog.copyCheaperThan(picks, bargains, 15.00);                       // needs List<? extends Product>
        System.out.println("Picks under $15: " + bargains);
    }
}
