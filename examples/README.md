# Examples

Small inputs for trying `varj`. `scripts/demo.sh` runs it on `shapes/` and `Stats.java`, shows the changes, and prints the inferred variances of the types in `shapes/`; the rewritten copies go to `build/demo/`. `scripts/demo-app.sh` runs the program in `app/` before and after the rewrite (in `build/demo-app/`). These files aren't modified.

| Input | Shows | VarJ's changes |
|---|---|---|
| `shapes/` | a source directory with packages. `util.Source<T>` only produces `T`, and `util.Sink<T>` only consumes it, so VarJ infers that `Source` is covariant and `Sink` contravariant. | in `geometry/Shapes.java`: `Source<? extends Shape>` and `Sink<? super Square>`; with `--bodies`, also `List<? extends Shape>` |
| `Stats.java` | a single file, using only the JDK's `List`, which is invariant | with `--bodies` only: `List<? extends Number>` and `List<? super Integer>` |
| `app/` | a program with a `main` method (`app/src/`), and client code that VarJ doesn't see (`app/client/`). `store.Catalog`'s methods only read a `List<Product>` or only add to a `List<Book>`. The client calls them with a `List<Book>` and a `List<Object>`, which only the rewritten `Catalog` accepts. | with `--bodies`, in `store/Catalog.java`: `List<? extends Product>` (three parameters), `List<? super Book>` and `List<? super Product>`; `Main` prints the same output before and after |

To run `varj` on them yourself (after `./gradlew installDist`):

```bash
build/install/varj/bin/varj --dry-run examples/shapes
build/install/varj/bin/varj --bodies -d build/demo/stats examples/Stats.java
build/install/varj/bin/varj variance util.Source util.Sink examples/shapes   # T: + and T: -
```

The program in `app/`, by hand:

```bash
javac -d build/app/classes examples/app/src/store/*.java && java -cp build/app/classes store.Main
javac -cp build/app/classes -d build/app/client examples/app/client/club/BookClub.java      # errors: List<Book> isn't a List<Product>, ...
build/install/varj/bin/varj --bodies -d build/app/rewritten examples/app/src
javac -d build/app/rewritten-classes build/app/rewritten/store/*.java
javac -cp build/app/rewritten-classes -d build/app/client examples/app/client/club/BookClub.java
java -cp build/app/rewritten-classes:build/app/client club.BookClub
```
