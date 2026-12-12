# Development

How to work on VarJ: the build, where the code is, the tests and the experiment harness, and the conventions for changes and releases. The [README](README.md) covers installing and using VarJ; `CLAUDE.md` summarizes the architecture and commands for Claude Code; [`docs/roadmap.md`](docs/roadmap.md) is the record of the modernization and its decisions.

## Quick start

Set up with the devcontainer, Docker or your own JDKs as in the README's [Quick start](README.md#quick-start). Then the loop is:

```bash
./gradlew installDist     # build build/install/varj/bin/varj (scripts/build.sh does this the first time)
./gradlew test            # all the checks, about a minute and a half
scripts/demo.sh           # varj on examples/, a smoke test of the command line
scripts/demo-app.sh       # a program before and after the rewrite: it runs the same, and a client now compiles
```

CI (`.github/workflows/test.yml`) runs `./gradlew test` and both demo scripts, so a change that passes them locally passes CI. It runs only for changes to the implementation, the build, the test inputs and reference results, or the scripts it runs (the list in the workflow's `changes` job); a change to docs or other Markdown files alone skips its jobs. Its `ci` job passes when every other job passed or was skipped, and it's the check `main`'s ruleset requires before a merge. Add a path there if the tests come to depend on a new file.

## How the build works

VarJ is a set of [JastAdd](https://jastadd.org) aspects woven into the [ExtendJ](https://extendj.org) Java compiler. The build has three steps:

1. **Weave** (`./gradlew generateAst`): the JastAdd Gradle plugin combines ExtendJ's `java11` modules (`extendj/jastadd_modules`) with VarJ's aspects (`src/main/jastadd/`) and generates the compiler's Java source into `build/generated-src/` (package `org.extendj.ast`).
2. **Compile** (`./gradlew compileJava`): the generated compiler, ExtendJ's hand-written classes, and VarJ's Java code (`src/main/java/`), with a JDK 8 toolchain.
3. **Install** (`./gradlew installDist`): the `varj` launcher in `build/install/varj/bin/` and all the jars in `build/install/varj/lib/`.

Versions:
- **Gradle** runs on JDK 17 to 24 (Gradle 8.14 can't run on JDK 25+); the devcontainer uses JDK 21.
- **JDK 8** compiles VarJ and ExtendJ, and the tests run on it. Gradle finds an installed one or downloads it (the Foojay plugin in `settings.gradle`). The tools run on JDK 8 through 21.
- **Gradle, the JastAdd plugin and JastAdd** are the versions ExtendJ uses. Keep them in step with ExtendJ, not with the latest releases (Dependabot ignores them).
- **JCommander, Gson and JUnit** are the newest versions that still run on Java 8.

### Expected warnings in the build output

A build prints warnings that are all expected; none of them means something is wrong:

| Warning | Where it comes from |
|---|---|
| `Include pattern does not match anything: "frontend/*.jadd"` (and `grammar/*.ast`, `parser/*.parser`), seven lines | ExtendJ's module definitions (`extendj/java9`, `java10`, `java11`/`jastadd_modules`) list files those modules don't have: one in `java9`, three each in `java10` and `java11`. |
| `Warning at .../InfluenceAnalysis.jrag:<line>: no contributions for this collection attribute`, four lines | A false warning from JastAdd for a collection attribute declared on an interface (`InfluenceNode.assignedTo()`), once per implementing class. The contributions are collected. See the comment there and [`docs/jastadd-lessons.md`](docs/jastadd-lessons.md). |
| `Note: Some input files use or override a deprecated API` and `... unchecked or unsafe operations` | javac, mostly on ExtendJ's generated and hand-written code. |
| `Deprecated Gradle features were used in this build, making it incompatible with Gradle 9.0` | The JastAdd Gradle plugin, which stays at ExtendJ's version. `./gradlew help --warning-mode all` lists the two deprecations. |
| `Old file ".../OriginalScanner.java" saved as ".../OriginalScanner.java~"` | JFlex keeps a backup of the generated scanner in `build/`. |
| `Warning: attempting to parse classfile version 65.0 ... up to 55.x (Java 11) are supported` (from `varj`, not the build) | ExtendJ reads class files up to Java 11; on JDK 12 or later it warns when reading the JDK's own classes. The analysis still works. |

`extendj/` is a git submodule pinned to one commit. Don't modify it: put replacements for JastAddJ APIs that ExtendJ removed in `src/main/jastadd/ExtendJCompat.jrag`. To move to a newer ExtendJ commit, check it out in `extendj/`, commit the submodule change, and run `./gradlew test`; any change in results needs an explanation (see [Changing results](#changing-results)).

## Code layout

| Path | Contents |
|---|---|
| `src/main/jastadd/` | The analysis, as JastAdd aspects (`.ast`, `.jrag`, `.jadd`). |
| `src/main/java/ui/` | The command-line tools. `Varj` is the `varj` launcher (JCommander commands `rewrite` and `variance`); the tools share `BaseCLParser`, and the rewriting tools `RewriteCLParser`. |
| `src/main/java/backend/` | The variance lattice (`Val`) and the text rewriter (`txtreplace/`). |
| `src/test/java/ui/` | JUnit tests. |
| `src/test/resources/` | Test inputs: `unittests/` (the legacy `test.sh` inputs), `knownissues/` (reduced unsafe-rewrite examples), `baseline-differences.json`. |
| `examples/` | Inputs for `scripts/demo.sh`, `scripts/demo-app.sh` (`app/`) and the README. |
| `experiments/` | The harness configuration (`libraries.json`), the paper's numbers, the legacy and reference runs, and the explained differences. |
| `analyzed_libs/` | The libraries analyzed in the paper: inputs, kept verbatim. Don't edit or reformat them. |
| `scripts/` | `build.sh`, `demo.sh`, `demo-app.sh`, `experiments.py` (the harness), `analyze-all-libraries.sh`. |
| `tools/` | `fetch-jdk7-rt.sh`; `tex-tables/` renders the LaTeX tables. |
| `docker/legacy/` | Builds and runs the 2014 version from a git tag, in a JDK 7 container. |
| `docs/` | The roadmap, design notes, the phase reports, and the 2014 artifact guide. |

The aspects follow the analysis pipeline (CLAUDE.md, "Architecture", has more detail):
1. Variance expressions: `VExpr.ast`, `VExpr.jrag`, `VExprJ.ast`, `VExprJ.jrag`.
2. Constraint generation: `AnalysisBase.jrag`, `AnalyzeSig.jrag`, `AnalyzeMethodBody.jrag`, `VirtualMethods.jrag`, `FBound.jrag`.
3. Solving: `ConstraintSystem.jrag`, run by `PhasedEvaluation.jrag`.
4. Influence analysis: `InfluenceAnalysis.jrag`, `Reachability.jrag`, and the rules that keep rewrites type-safe (`ConditionalBranches.jrag`, `Overloads.jrag`, `UnresolvedCalls.jrag`).
5. Rewriting: `RewriteWildcardsBase.jadd`, `RewritesSelected.jadd`.
6. Statistics: `Stats.jrag`, `Details.jrag`.

## Working on the aspects

- **Read [`docs/jastadd-lessons.md`](docs/jastadd-lessons.md) before adding attributes.** Inside a circular evaluation, JastAdd 2.3 caches even `lazy` attributes only per iteration, so the analysis is evaluated in phases after compilation (`Program.evaluateInPhases()`). Prefer lazy attributes evaluated in a phase over memo fields in methods.
- Circular attributes compare values with `Object.equals`, so value classes need `equals` and `hashCode`.
- `ASTNode.toString()` is for debugging; use `prettyPrint()` for source text.
- Never edit the generated Java in `build/generated-src/`; change the aspects and build again.
- `GenericTypeDecl` is package-private in ExtendJ, so code in `ui/` uses `TypeDecl.typeParamDVars()` and `TypeDecl.printGenericInfo()` (in `ExtendJCompat.jrag`).
- **Organize the aspects by analysis phase, not by Java version.** ExtendJ keeps a directory per Java version (`java4` … `java11`), because each is a JastAdd module that builds a compiler for that version. VarJ is always built on the `java11` frontend, and its rules are read by phase. Put a rule for a Java 8+ feature in its own aspect file named for what it does, next to the others in `src/main/jastadd/`, and start the file with a comment that names the feature, the Java version, the issue it fixes in `docs/known-unsafe-rewrites.md`, and the phase in which it's evaluated. `NewerJavaFeatures.jrag` (guards for lambdas, method references and `var`, issues 11 and 13) and `NestedInference.jrag` (Java 8's nested inference, issue 14) are examples. Keep such rules out of the files for Java 7 features, so the code Java 7 programs exercise stays easy to find. If rules for newer features grow to several files, they could move to a subdirectory such as `src/main/jastadd/java8/`, still woven as part of VarJ's one module.
- IDEs treat the aspect files as plain text, and show references to `org.extendj.ast` as errors until `./gradlew compileJava` has generated it. The README's [In an IDE](README.md#in-an-ide) section has the setup.

**The correctness criterion for rewrites:** VarJ makes code more general in a type-safe way. A fix may give up rewrites but must not allow one that breaks compilation. Give up return-type generalizations first, since they don't make methods more reusable, and prefer rules that users can understand. `docs/known-unsafe-rewrites.md` has the cases found so far.

## Working on the command line

- Add a `varj` command by registering it in `ui.Varj` and giving the tool a `run()` method.
- The other tools run with `java -cp 'build/install/varj/lib/*' ui.<Tool> ...`.
- `ui.CommandLineTest` tests the options and messages, and `ui.ShowVarianceTest` tests `varj variance`.
- If you change `examples/`, update the expected results in `scripts/demo.sh` or `scripts/demo-app.sh` and `examples/README.md`.

## Tests

`./gradlew test` runs:

| Test | Checks |
|---|---|
| `EndToEndTest` | The legacy `test.sh`: each tool on `src/test/resources/unittests/`, compared with `experiments/baseline-legacy/test/`. Differences from the legacy tool are listed, with reasons, in `src/test/resources/baseline-differences.json`. |
| `UnsafeRewriteRegressionTest` | The reduced examples in `src/test/resources/knownissues/`: the rewritten code compiles. Each example is a directory there (`varargsarguments`: unsafe rewrite 15; `parseerrors`: 16; `enumconstants`: 17; `anonymousarguments`: 18). The Java 8 examples (`lambdas`, `methodrefs`, `functionalmethods`, `nestedinference`, `parseerrors`, `varlocals`) are analyzed against the test JDK's (JDK 8's) class library; `varlocals` is compiled at `--release 11` by the JDK running Gradle (`varj.newjdk`). |
| `LibraryRegressionTest` | The harness's `check` on each paper library with a reference run (JScience, Apache, Guava, Trove, JPaul): the results match `experiments/baseline-extendj/`. |
| `CommandLineTest`, `ShowVarianceTest` | The `varj` commands and the rewriting tools' options. |

The tests analyze against JDK 7's `rt.jar`, as the baselines did: `$JDK7_RT` if set (the devcontainer and CI set it), or else Gradle downloads it into `build/jdk7/`. They also need `python3`. When running the tools by hand to compare with a baseline, pass `--bootclasspath <rt.jar>`.

Test reports are in `build/reports/tests/test/`; CI uploads them when a run fails. Run one test class with `./gradlew test --tests ui.ShowVarianceTest`.

## The experiment harness

`scripts/experiments.py` runs VarJ on the libraries in `experiments/libraries.json` (signatures only, with method bodies, and rewrite then compile) and compares results:

```bash
scripts/experiments.py run --lib JPaul                     # one library
scripts/experiments.py compare --lib JPaul                 # paper -> baseline -> current, per metric, and per-item diffs
scripts/experiments.py check                               # fail on any difference from the reference run
scripts/analyze-all-libraries.sh                           # all libraries and the comparison with the paper, under a minute
```

The "Java" row of the paper needs the JDK 1.6.0_06 source, which can't be redistributed; place it in `analyzed_libs/jdk1.6.0_06_src/` (gitignored) to run it.

### Changing results

When a change alters inferred variances, rewrites or statistics on purpose:
1. Explain the differences in `experiments/explained-differences.md` (and in `src/test/resources/baseline-differences.json` if the unit-test outputs change).
2. Update the affected libraries' reference results: `scripts/experiments.py save-reference --run <run dir>` for one library, or `scripts/analyze-all-libraries.sh --save` for all ([`experiments/baseline-extendj/README.md`](experiments/baseline-extendj/README.md)).
3. Note the change in `CHANGELOG.md`.

Differences from the paper or the legacy tool must be explained, not necessarily eliminated.

## Conventions

- **Branches and pull requests.** Each change gets its own branch off `main` and its own pull request; CI must pass before merging. For modernization work, read `docs/roadmap.md` first and update its status when a phase finishes.
- **Changelog.** Add notable changes to the `[Unreleased]` section of `CHANGELOG.md` in the same pull request: new or changed options and output, changed results, and fixes.
- **Formatting.** `.editorconfig` sets the whitespace rules most editors follow: tabs in the Java and JastAdd sources under `src/main/` and `src/test/java/`, two spaces in shell scripts, Gradle, YAML and JSON, four in Python and in `examples/`. It leaves `analyzed_libs/`, test inputs and baselines alone. `.gitattributes` checks text files out with LF line endings on every OS (except `gradlew.bat`, CRLF), so scripts run in the devcontainer from a Windows checkout.
- **Dependencies.** Dependabot opens weekly pull requests for GitHub Actions and the Maven dependencies (`.github/dependabot.yml`). Merge them only if CI passes, which also checks that a new version still runs on Java 8.
- **The devcontainer image** is built from the repository root, but `.dockerignore` sends only the files the Dockerfile copies. If you add a `COPY` to `.devcontainer/Dockerfile`, add its source to `.dockerignore`'s allowlist.

## Releasing

1. Move the `[Unreleased]` entries in `CHANGELOG.md` to a new version section with the date, choosing the version by [Semantic Versioning](https://semver.org): major for incompatible changes to the command line or output formats, minor for new features, and patch for fixes. Update the comparison links at the end of the file.
2. Merge that change to `main` through a pull request.
3. Tag the merge commit and push the tag:

   ```bash
   git tag -a v1.2.3 -m "VarJ 1.2.3"
   git push origin v1.2.3
   ```

4. Create a GitHub release from the tag, with the changelog section as its notes: `gh release create v1.2.3 --verify-tag --title "VarJ 1.2.3" --notes-file <notes>` (a `[#45]` link reference in the section becomes a plain `#45`, since the link's definition isn't part of it). It becomes the repository's Latest.
