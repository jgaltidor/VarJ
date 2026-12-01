package store;

public class Book extends Product {
    private final String author;

    public Book(String title, String author, double price) {
        super(title, price);
        this.author = author;
    }

    public String author() {
        return author;
    }
}
