# VarJ: refactoring Java generics by inferring wildcards

VarJ infers the *definition-site variance* of Java's generic type parameters (whether a class like `Iterator<E>` only produces `E`, only consumes it, both, or neither) and uses it to rewrite Java sources with more general *use-site wildcards*: `? extends` and `? super`. The rewritten code accepts more arguments and still compiles. For example:

```java
static <T> void addAndLog(Iterator<T> itr, List<T> dest)              // before
static <T> void addAndLog(Iterator<? extends T> itr, List<T> dest)    // after
```

**Java versions.** VarJ's rules and tests cover the features of **Java 7 and older**: the generics, wildcards and varargs of Java 5–7, the code the paper analyzed. It reads source written in Java 8 to 11 too, but doesn't model the features those versions added: it gives up rewrites of the declarations that lambdas, method references and `var` locals read, and of the parameters of the methods lambdas and method references implement (`docs/known-unsafe-rewrites.md`, issues 11 and 13). For Java 8's type inference it has one rule, which also covers Java 5–7 code compiled as Java 8 or later: it keeps the return of a generic method called as an argument of another generic call (issue 14). Compile the rewritten code when the sources use these features. It can't read Java 8's type annotations in type arguments (`List<@Nullable String>`), and leaves a file with them, or any syntax error, unchanged (issue 16). It can't read newer features, such as records, sealed types, switch expressions, text blocks and pattern matching. It runs on JDK 8 through 21. See [Limits](#limits).

VarJ is the tool from the OOPSLA 2014 paper [*Refactoring Java Generics by Inferring Wildcards, In Practice*](http://dl.acm.org/citation.cfm?doid=2660193.2660203) by [John Altidor](https://jgaltidor.github.io/) and [Yannis Smaragdakis](https://yanniss.github.io/). It's written as [JastAdd](https://jastadd.org) aspects woven into the [ExtendJ](https://extendj.org) Java compiler.

**For current Java, and in an IDE.** [wildj](https://github.com/jgaltidor/wildj) reimplements VarJ's analysis on the Eclipse JDT compiler, so it reads current Java (it gives up rewrites near the newer features it has no rules for yet), and [wildj-ide](https://github.com/jgaltidor/wildj-ide) is an Eclipse plugin built on it (install it from its [update site](https://jgaltidor.github.io/wildj-ide-updates/)). They are separate projects: VarJ stays the paper's artifact, and the results in this repository are VarJ's.

> **The 2014 version.** The paper's artifact-evaluation guide describes VarJ as it was in 2014. That version is at the `VarJ-oopsla14-aec` and `VarJ-pre-modernization` tags; see [`docs/oopsla14-artifact/`](docs/oopsla14-artifact/). The tools and expected results on `main` differ from it.

## Quick start

### With the devcontainer (recommended)

The devcontainer has everything: JDK 21 (to run Gradle), JDK 8 (to compile VarJ), JDK 7's class library, and Python 3.

1. Clone with the ExtendJ submodule: `git clone --recurse-submodules https://github.com/jgaltidor/VarJ.git`
2. Open the folder in VS Code and choose **Reopen in Container** (requires Docker and the Dev Containers extension). Or use any tool that supports [devcontainers](https://containers.dev).
3. The container builds VarJ when it's created (`scripts/build.sh`). Check it with `./gradlew test`. VS Code gets the Java, Gradle, Python, ShellCheck and GitHub Actions extensions, set up for both JDKs.
4. Optional: the container also has [Claude Code](https://claude.com/claude-code) (the `claude` command and its VS Code extension) and `gh`. Run `claude` and `gh auth login` once to log in; the logins are kept across rebuilds. Or set `CLAUDE_CODE_OAUTH_TOKEN` (from `claude setup-token` on the host) or `ANTHROPIC_API_KEY` in VS Code's environment on the host.

### With Docker, without an editor

```bash
git clone --recurse-submodules https://github.com/jgaltidor/VarJ.git && cd VarJ
docker build -t varj-dev -f .devcontainer/Dockerfile .
docker run --rm -it -u vscode -v "$PWD":/workspace -w /workspace varj-dev bash
# inside the container:
scripts/build.sh && ./gradlew test
```

### On your own machine

You need:
- **JDK 21** to run Gradle (any JDK 17 to 24 works; Gradle 8.14 can't run on JDK 25+).
- **JDK 8**, which Gradle uses to compile VarJ. It finds an installed one itself (e.g. through SDKMAN); if there's none, it downloads one into `~/.gradle/jdks/` (the Foojay plugin, `settings.gradle`). On Apple silicon the downloaded JDK 8 is an Intel build, which needs Rosetta; to avoid that, install a native JDK 8 such as Azul Zulu.
- **Python 3**, for the experiment harness.

Then:

```bash
scripts/build.sh                 # the tools, in build/install/varj/
./gradlew test                   # about a minute and a half
```

`scripts/build.sh` fetches the ExtendJ submodule (`extendj/`) if it's missing (so does any Gradle run, e.g. an IDE's import), checks that the JDK running Gradle is 17 to 24, and runs `./gradlew installDist`. It never changes an existing `extendj/` checkout; if it isn't at the pinned commit, it warns. (Without the script: `git submodule update --init`, then `./gradlew installDist`.)

CI runs `./gradlew test` and the demo scripts on every pull request and push to `main` (`.github/workflows/test.yml`).

### In an IDE

VarJ is a Gradle project, so IntelliJ IDEA (**Open** the folder) and Eclipse (**File > Import > Existing Gradle Project**, with Buildship) can import it without Docker. If the clone doesn't have the ExtendJ submodule yet, Gradle fetches it on the first import.

1. Set the JDK that runs Gradle to **JDK 21**: in IntelliJ, *Settings > Build Tools > Gradle > Gradle JVM*; in Eclipse, *Preferences > Gradle > Java home*. A **JDK 8** must also be installed, for compiling; Gradle finds it. Eclipse also needs it registered as the `JavaSE-1.8` execution environment (*Preferences > Java > Installed JREs*).
2. Run `./gradlew compileJava` once (or build in the IDE), then refresh the Gradle project. Much of the code the tools use (`org.extendj.ast`) is generated into `build/generated-src/` from ExtendJ and VarJ's JastAdd aspects; until it exists, the IDE shows those references as errors.
3. The analysis itself is in `src/main/jastadd/` (`.jrag`, `.jadd` and `.ast` files), which the IDEs treat as plain text. (Eclipse has a JastAdd syntax-highlighting plugin, last updated in 2019, from the update site `https://jastadd.cs.lth.se/update-site/eclipse-syntax/`. VS Code has none; mapping the files to Java gives highlighting, but the Java extension may then report JastAdd syntax as errors.) After editing them, build again to regenerate the Java. Never edit the generated Java.
4. Run the tests through Gradle (IntelliJ does by default; in Eclipse, from the *Gradle Tasks* view). They need system properties that Gradle sets, and JDK 7's `rt.jar`, which Gradle downloads.

## Using VarJ

Build the launcher once with `./gradlew installDist`. To run it as `varj` from anywhere, link it into a directory on your `PATH`, e.g. `ln -s "$PWD/build/install/varj/bin/varj" ~/.local/bin/varj`.

To see it work first, run `scripts/demo.sh`: it builds the launcher if needed, runs `varj` on the inputs in [`examples/`](examples/) (a source directory and a single file), shows the diffs, and prints the variances of a few types. The rewritten copies go to `build/demo/`.

To see what a rewrite buys you, run `scripts/demo-app.sh`. It compiles and runs a small program ([`examples/app/`](examples/app/)) before and after `varj` rewrites it, with the same output. Then it shows client code that javac rejects against the original program and that compiles and runs against the rewritten one. It needs `javac` and `java` on your `PATH`.

`varj` has two commands:

| Command | What it does |
|---|---|
| `varj rewrite PATH...` | Writes copies of Java sources with wildcards added. It's the default: `varj PATH...` is the same. |
| `varj variance TYPE... [PATH...]` | Prints the inferred variance of each type parameter of the given types. |

`varj --help` lists the commands, and `varj COMMAND --help` prints a command's options. Options go after the command name.

### Adding wildcards: `varj rewrite`

Give it Java source files or directories:

```bash
varj src/                    # every .java file under src/ (the same as varj rewrite src/)
varj src/com/x/Example.java  # one file
```

VarJ never modifies your sources. It writes a copy of every input file, with the wildcards it adds, to `varj-out/`, at the same path relative to the input (`src/com/x/A.java` becomes `varj-out/com/x/A.java`), and prints a summary:

```
$ varj src/
  PaperExample.java: 1 change
  Seller.java: 5 changes
  ...
26 changes in 5 of 7 files. Copies of all 7 files are in varj-out
The list of rewrites is in varj-out/varj-edits.txt
To see the changes: diff -r -x varj-edits.txt src/ varj-out
```

For example, in `PaperExample.java`:

```java
static <T> void addAndLog(Iterator<T> itr, List<T> dest)              // before
static <T> void addAndLog(Iterator<? extends T> itr, List<T> dest)    // after
```

Options of `varj rewrite`:

| Option | |
|---|---|
| `-d`, `--outdir <dir>` | where to write the copies (default `varj-out`). VarJ refuses a directory that isn't empty, and never writes into one that contains an input. |
| `--force` | write into a non-empty output directory (files are overwritten, others kept) |
| `-n`, `--dry-run` | list the changes (`file:line: old -> new`) without writing anything |
| `-cp`, `--classpath <path>` | jars or class directories your code depends on, separated by `:` (`;` on Windows); can be repeated |
| `--bootclasspath <path>` | the Java class library to analyze against (default: the classes of the JDK running VarJ); see "Limits" |
| `--bodies` | also analyze method bodies, which finds more wildcards (see the paper) |
| `--allprivate` | also analyze private members |
| `-m`, `--modfile <file>` | where to write the list of edits (default `<outdir>/varj-edits.txt`) |
| `-v 1..3` | more logging |
| `-j <arg>` | pass an argument to the ExtendJ compiler |

Each line of the edits file is `file|line|column|end line|end column|old type|new type`; a line with `-1`s ends each file's edits.

VarJ analyzes code that compiles. If the compiler reports errors, for example because a dependency is missing from `-cp`, VarJ says so after its summary, and some declarations may not be analyzed. If the errors stop the analysis, it says that instead (exit status 2).

### Variances of a type: `varj variance`

Give it fully qualified type names. For types in the class library, that's all:

```
$ varj variance java.util.Iterator java.util.Map.Entry java.util.function.Function
java.util.Iterator<E>
  E: + (covariant)
java.util.Map.Entry<K, V>
  K: + (covariant)
  V: o (invariant)
java.util.function.Function<T, R>
  T: - (contravariant)
  R: + (covariant)
```

For types in your code, also give the sources that define them (files or directories). Any argument that names an existing file or directory is a source:

```
$ varj variance util.Source util.Sink examples/shapes
util.Source<T>
  T: + (covariant)
util.Sink<T>
  T: - (contravariant)
```

The variances are:
- `+` covariant: the type only produces `T`, so `Source<? extends T>` can replace `Source<T>`.
- `-` contravariant: it only consumes `T`, so `Sink<? super T>` can replace `Sink<T>`.
- `o` invariant: it does both, like `List<E>`, and only method-body analysis (`varj rewrite --bodies`) can still generalize a use.
- `*` bivariant: it doesn't use `T` at all.

Nested types are written with dots (`java.util.Map.Entry`). A type is looked up in the sources, then in `-cp` and the class library. `varj variance` takes the analysis options `-cp`, `--bootclasspath`, `--bodies`, `--allprivate`, `-v` and `-j`. The class library you analyze against matters here as well (see "Limits"). The exit status is 1 if a type isn't found, and 2 if the code given doesn't compile well enough to analyze.

The other tools run with `java -cp 'build/install/varj/lib/*' ui.<Tool>`:

| Tool | What it does |
|---|---|
| `InferStats` | Statistics for one or more libraries (`dir:Name`): variances, rewritable and rewritten declarations. Writes LaTeX (`--texout`), JSON (`--json`), and per-type-parameter and per-declaration results (`--details`). |
| `RewriteClasses` | Rewrites only the given types (`-t pkg.Type`). |
| `RewriteSelected` | Rewrites the declarations selected in a JSON file (`--declsfile`). |
| `AnalyzeType`, `LookupVar` | Print a type's inferred variances with the constraints behind them (debugging output; `varj variance` is the readable version). Only types in the given sources. |
| `FilesCLParser`, `PrintFBoundInfo` | Parse the inputs; print F-bounded type information. |
| `TexTable` | Builds the paper's tables from `InferStats` JSON files. |

Each tool prints its options with `--help`. `RewriteClasses` and `RewriteSelected` take the same output options as `varj rewrite`, and every tool takes `-cp` and `--bootclasspath`.

### Limits

- **Rules for Java 7 and older.** VarJ's rules come from the paper, which analyzed Java 5–7 code, and its tests and reference runs use only such code. Lambdas, method references and `var` aren't modeled: VarJ gives up rewrites of the declarations they read, which is sound but gives up more than needed. Java 8's type inference has one rule, for a generic method's call passed to another generic call (`docs/known-unsafe-rewrites.md`, issue 14); other rewrites that Java 7's inference accepts and Java 8's rejects may exist. These rules haven't been run on large Java 8+ code bases. Compile the rewritten code and compare its errors with the original's.
- **Java 11 and older.** ExtendJ parses Java up to 11, so VarJ can't read sources that use newer features: records, sealed types, switch expressions, text blocks, pattern matching, and so on.
- **The class library matters.** VarJ analyzes the library classes your code uses. By default these are the classes of the JVM running VarJ (any JDK 8 to 21). Results can differ between JDK versions: from Java 8 on, default methods make `Iterable`, `Consumer` and `Comparator` invariant under the paper's rules. Running on JDK 12 or later, ExtendJ prints a warning that it supports class files up to Java 11; the analysis still works. To analyze against a specific library, pass it with `--bootclasspath <rt.jar>`. The paper used JDK 7's, which `tools/fetch-jdk7-rt.sh` downloads (the devcontainer sets `JDK7_RT` to it).
- **Compile the rewritten sources before using them.** The rewrites are meant to keep code compiling and calling the same methods, and every unsafe rewrite found so far is fixed: the rewritten sources of all the paper's libraries compile ([`docs/known-unsafe-rewrites.md`](docs/known-unsafe-rewrites.md) explains the cases and the rules that fixed them). But code unlike the cases tested could still break, and so can code that VarJ wasn't given, since it assumes it sees the whole program.

## Reproducing the paper's experiments

The libraries analyzed in the paper are in `analyzed_libs/`, except the JDK 1.6 source, which can't be redistributed (see [`docs/oopsla14-artifact/`](docs/oopsla14-artifact/)). The experiment harness runs VarJ on them, against JDK 7's class library as the paper did, and compares the results with the paper's tables and a saved reference run:

```bash
scripts/experiments.py run --lib JPaul          # one library (seconds to minutes)
scripts/experiments.py compare --lib JPaul      # paper -> reference -> current, per metric
scripts/analyze-all-libraries.sh                # all libraries, under a minute
```

The numbers differ from the paper's, mostly because each declaration is now counted once. Every difference is explained in [`experiments/explained-differences.md`](experiments/explained-differences.md). `tools/tex-tables/` renders the LaTeX tables.

## Repository layout

| Path | Contents |
|---|---|
| `src/main/jastadd/` | the analysis: JastAdd aspects |
| `src/main/java/` | the command-line tools (`ui/`) and the text rewriter (`backend/`) |
| `src/test/` | JUnit tests and their inputs |
| `examples/` | small inputs for trying `varj` (`scripts/demo.sh` runs it on them) |
| `extendj/` | the ExtendJ compiler (a git submodule) |
| `analyzed_libs/` | the libraries analyzed in the paper |
| `experiments/` | the harness's configuration, the paper's numbers, reference results, and explained differences |
| `scripts/`, `tools/` | the experiment harness; helper scripts |
| `docker/legacy/` | builds the 2014 version from a tag, for comparison |
| `docs/` | the roadmap and design notes |

## How it works

1. **Constraints.** For each type parameter, VarJ generates constraints from how the type uses it: in member signatures and, with `--bodies`, in method bodies. Constraints are expressions over the variance lattice: covariant, contravariant, invariant, bivariant.
2. **Solving.** A fixpoint computation (JastAdd circular attributes) finds the most general variances that satisfy the constraints.
3. **Influence analysis.** Generalizing one declaration's type can force others to change, for example a variable it's assigned to. VarJ builds a graph of these dependencies and rewrites a declaration only if everything it reaches can be rewritten too, so the result still type-checks.
4. **Rewriting.** The new types are applied as text edits to copies of the sources.

[`DEVELOPMENT.md`](DEVELOPMENT.md) explains how to work on VarJ: the build, the code layout, the tests and the conventions; `CLAUDE.md` describes the code in more detail. [`docs/jastadd-lessons.md`](docs/jastadd-lessons.md) explains how the analysis is evaluated, when to use an attribute or a method, and what to know before adding attributes.

## Status

VarJ has been modernized ([`docs/roadmap.md`](docs/roadmap.md)): it's ported to ExtendJ, with a Gradle build, a devcontainer, tests and CI.

Changes are listed in [`CHANGELOG.md`](CHANGELOG.md); 1.0.0 is the first version after the modernization.

## License

MIT; see [`LICENSE`](LICENSE).
