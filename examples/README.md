# Examples

Small inputs for trying `varj`. `scripts/demo.sh` runs it on them, shows the changes, and prints the inferred variances of the types in `shapes/`; the rewritten copies go to `build/demo/`, and these files aren't modified.

| Input | Shows | VarJ's changes |
|---|---|---|
| `shapes/` | a source directory with packages. `util.Source<T>` only produces `T`, and `util.Sink<T>` only consumes it, so VarJ infers that `Source` is covariant and `Sink` contravariant. | in `geometry/Shapes.java`: `Source<? extends Shape>` and `Sink<? super Square>`; with `--bodies`, also `List<? extends Shape>` |
| `Stats.java` | a single file, using only the JDK's `List`, which is invariant | with `--bodies` only: `List<? extends Number>` and `List<? super Integer>` |

To run `varj` on them yourself (after `./gradlew installDist`):

```bash
build/install/varj/bin/varj --dry-run examples/shapes
build/install/varj/bin/varj --bodies -d build/demo/stats examples/Stats.java
build/install/varj/bin/varj variance util.Source util.Sink examples/shapes   # T: + and T: -
```
