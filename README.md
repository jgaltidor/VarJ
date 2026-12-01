# VarJ: refactoring Java generics by inferring wildcards

VarJ infers the *definition-site variance* of Java's generic type parameters (whether a class like `Iterator<E>` only produces `E`, only consumes it, both, or neither) and uses it to rewrite Java sources with more general *use-site wildcards*: `? extends` and `? super`. The rewritten code accepts more arguments and still compiles. For example:

```java
static <T> void addAndLog(Iterator<T> itr, List<T> dest)              // before
static <T> void addAndLog(Iterator<? extends T> itr, List<T> dest)    // after
```

VarJ is the tool from the OOPSLA 2014 paper [*Refactoring Java Generics by Inferring Wildcards, In Practice*](http://dl.acm.org/citation.cfm?doid=2660193.2660203) by John Altidor and Yannis Smaragdakis. It's written as [JastAdd](https://jastadd.org) aspects woven into the [ExtendJ](https://extendj.org) Java compiler.

> **The 2014 version.** The paper's artifact-evaluation guide describes VarJ as it was in 2014. That version is at the `VarJ-oopsla14-aec` and `VarJ-pre-modernization` tags; see [`docs/oopsla14-artifact/`](docs/oopsla14-artifact/). The tools and expected results on `main` differ from it.

## Quick start

### With the devcontainer (recommended)

The devcontainer has everything: JDK 21 (to run Gradle), JDK 8 (to compile VarJ), JDK 7's class library, and Python 3.

1. Clone with the ExtendJ submodule: `git clone --recurse-submodules https://github.com/jgaltidor/VarJ.git`
2. Open the folder in VS Code and choose **Reopen in Container** (requires Docker and the Dev Containers extension). Or use any tool that supports [devcontainers](https://containers.dev).
3. The container builds VarJ when it's created (`./gradlew installDist`). Check it with `./gradlew test`.

### With Docker, without an editor

```bash
git clone --recurse-submodules https://github.com/jgaltidor/VarJ.git && cd VarJ
docker build -t varj-dev -f .devcontainer/Dockerfile .
docker run --rm -it -u vscode -v "$PWD":/workspace -w /workspace varj-dev bash
# inside the container:
./gradlew installDist test
```

### On your own machine

You need:
- **JDK 21** to run Gradle (Gradle 8.14 can't run on JDK 25+).
- **JDK 8**, which Gradle uses to compile VarJ; it finds an installed one itself, e.g. through SDKMAN.
- **Python 3**, for the experiment harness.

Then:

```bash
git submodule update --init      # if you didn't clone with --recurse-submodules
./gradlew installDist            # the tools, in build/install/varj/
./gradlew test                   # about a minute and a half
```

CI runs `./gradlew test` on every pull request and push to `main` (`.github/workflows/test.yml`).

## Using VarJ

`build/install/varj/bin/varj` runs `ui.RewriteAllSources`, which rewrites every declaration it can generalize. Pass source files or directories, a file for the list of edits (`-m`), and a directory for the rewritten copies (`-d`). Your sources aren't modified.

```bash
build/install/varj/bin/varj -m edits.txt -d rewritten src/test/resources/unittests/PaperExample.java
```

```
$ cat edits.txt
src/test/resources/unittests/PaperExample.java|19|28|19|38|Iterator<T>|Iterator<? extends T>
src/test/resources/unittests/PaperExample.java|-1|-1|-1|-1| | 
```

Each edit is `file|line|column|end line|end column|old type|new type`; a line with `-1`s ends each file's edits. The rewritten copy is under `rewritten/`, at the same relative path.

Common options (all tools):
- `--bodies`: also analyze method bodies, which finds more wildcards (see the paper).
- `--allprivate`: also analyze private members.
- `-j <arg>`: pass an argument to the compiler, e.g. `-j -classpath -j lib/a.jar:lib/b.jar` for your code's dependencies.
- `-v 1..3`: more logging.

The other tools run with `java -cp 'build/install/varj/lib/*' ui.<Tool>`:

| Tool | What it does |
|---|---|
| `InferStats` | Statistics for one or more libraries (`dir:Name`): variances, rewritable and rewritten declarations. Writes LaTeX (`--texout`), JSON (`--json`), and per-type-parameter and per-declaration results (`--details`). |
| `RewriteClasses` | Rewrites only the given types (`-t pkg.Type`). |
| `RewriteSelected` | Rewrites the declarations selected in a JSON file (`--declsfile`). |
| `AnalyzeType`, `LookupVar` | Print the inferred variance of a type's parameters. |
| `FilesCLParser`, `PrintFBoundInfo` | Parse the inputs; print F-bounded type information. |
| `TexTable` | Builds the paper's tables from `InferStats` JSON files. |

Each tool prints its options with `--help`.

### Limits

- **Java 11 and older.** ExtendJ parses Java up to 11, so VarJ can't read sources that use newer features: records, sealed types, switch expressions, text blocks, pattern matching, and so on.
- **The class library matters.** VarJ analyzes the library classes your code uses. By default these are the classes of the JVM running VarJ (any JDK 8 to 21). Results can differ between JDK versions: from Java 8 on, default methods make `Iterable`, `Consumer` and `Comparator` invariant under the paper's rules. To analyze against a specific library, pass it with `-j -bootclasspath -j <rt.jar>`. The paper used JDK 7's, which `tools/fetch-jdk7-rt.sh` downloads (the devcontainer sets `JDK7_RT` to it).
- **Some rewrites don't compile.** In rare cases the analysis generalizes a declaration in a way javac rejects. [`docs/known-unsafe-rewrites.md`](docs/known-unsafe-rewrites.md) lists the known cases, so compile the rewritten sources before using them.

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

`CLAUDE.md` describes the code in more detail. [`docs/jastadd-lessons.md`](docs/jastadd-lessons.md) explains how the analysis is evaluated, when to use an attribute or a method, and what to know before adding attributes.

## Status

VarJ is being modernized ([`docs/roadmap.md`](docs/roadmap.md)). This repository has been ported to ExtendJ, with a Gradle build, a devcontainer, and tests. Planned next: a reimplementation on Eclipse JDT (supporting current Java), and IDE plugins.

## License

MIT; see [`LICENSE`](LICENSE).
