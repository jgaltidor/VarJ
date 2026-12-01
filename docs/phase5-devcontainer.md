# Phase 5: devcontainer and the JDK class library

Date: 2026-11-30. Branch: `devcontainer`.

## Devcontainer

`.devcontainer/` builds on `mcr.microsoft.com/devcontainers/java:1-21-bookworm`:
- **JDK 21** (the image's default) runs Gradle.
- **JDK 8** (Zulu, through the image's SDKMAN) is the toolchain that compiles VarJ and ExtendJ. Gradle finds it through `SDKMAN_CANDIDATES_DIR`. `JAVA8_HOME` points to it.
- **JDK 7's `rt.jar`** is at `/opt/jdk7/rt.jar`, and `JDK7_RT` points to it (next section).
- **`python3`**, which `compare.sh` used (now `scripts/experiments.py`).
- **`devcontainer.json`** adds the Java and Gradle VS Code extensions, a `varj-gradle-cache` volume for `~/.gradle`, and runs `git submodule update --init && ./gradlew installDist` after the container is created.

The base image's Yarn apt source has a signing key that no longer verifies, which breaks `apt-get update`. VarJ doesn't use Yarn, so the Dockerfile deletes that source.

**Tested:** I built the image, then ran `./gradlew installDist` and `tools/compare-baseline/compare.sh unittests` in it, on a copy of the working tree. All 28 checks pass, using the image's `rt.jar`.

## JDK 7's `rt.jar`

VarJ's results depend on the class library it analyzes against (Phase 3). The paper and `experiments/baseline-legacy/` used JDK 7's.

`tools/fetch-jdk7-rt.sh [DEST]` downloads Zulu 7.56.0.11 (OpenJDK 7u352) and extracts `rt.jar`. The default destination is `$JDK7_RT`, or else `build/jdk7/rt.jar`. This is the same build as the legacy baseline's Docker image, and its `rt.jar` is byte-identical to the one the baseline used. Both the archive and the jar are checked against pinned SHA-256 sums. The script never overwrites a different file at the destination.

**Fallback.** Azul's metadata API no longer lists Java 7; only the old CDN link still works. So the script falls back to an unmodified copy of the archive in the [`jdk7-rt-mirror`](https://github.com/jgaltidor/VarJ/releases/tag/jdk7-rt-mirror) release of this repository, checked against the same SHA-256.
- The copy is the whole archive, with Azul's license files, `src.zip`, and Azul's written offer of the source code, which GPLv2 §3(c) requires to accompany a non-commercial redistribution.
- The release notes explain this.
- Tested: the fallback after a dead primary link, failure when every link is dead (no file is left behind), and the normal download.

`compare.sh` uses `JDK7_RT` if it's set, and otherwise runs the fetch script. It no longer needs the legacy Docker image.

## JDK 1.6.0_06 source (the paper's "Java" library)

This source can't be redistributed, so it isn't mirrored. To reproduce that analysis, place it in `analyzed_libs/jdk1.6.0_06_src/` yourself. The directory is gitignored. In the devcontainer it's available at the same path, because the repository is mounted into the container. I chose this manual step over a separate bind mount because it works the same on the host and in the container.

## Can VarJ analyze against a JDK 9+ class library?

**Yes.** There are two ways.

1. **Run VarJ on that JDK, without `-bootclasspath`.** On JDK 9+, `sun.boot.class.path` is empty, so ExtendJ falls back to `SystemResourceClassLoader` (`extendj/java4/frontend/ClassPath.jrag`), which loads classes through the running JVM.
   - Tested on JDK 21: a file using `java.util.concurrent.Flow`, `List.copyOf`, `List.of`, `String.repeat`, and `import java.util.*` compiles with no errors and is rewritten.
   - On JDK 8, the same file fails with "no visible type named java.util.concurrent.Flow", which confirms that the library is the running JDK's.
2. **Pass that JDK's extracted modules as `-bootclasspath`.** ExtendJ's `-bootclasspath` accepts only jars and directories, not `jrt:`, so extract the modules first:
   ```bash
   jimage extract --dir /tmp/jdk21-modules $JDK21/lib/modules          # about 200 MB
   java -cp 'build/install/varj/lib/*' ui.RewriteAllSources \
        -j -bootclasspath -j "$(ls -d /tmp/jdk21-modules/* | paste -sd: -)" ...
   ```
   Tested running on JDK 8: the rewrites are the same as running on JDK 21. This works for any JDK 9+ version, whatever JDK VarJ runs on.

**Limit.** ExtendJ's frontend is Java 11. VarJ can read newer class files, but it can't parse source that uses newer language features (records, sealed types, pattern matching, text blocks). `wildj` (JDT) is meant to cover those.

### Why newer libraries give fewer wildcards

While testing, I found why JDK 8's library changes the results (Phase 3's `Iterable` finding). It's VarJ applying the paper's definition of variance correctly, not a bug:
- **`Consumer` is invariant.** `andThen(Consumer<? super T>)` uses `T` in a contravariant position within a contravariant position, which is a covariant use. Through a `Consumer<? super String>` you couldn't call `andThen` with a `Consumer<String>`. Analyzing a source copy of `Consumer` confirms it: `T` is `o`, and `-` once `andThen` is removed.
- **The same holds for `Comparator`**, because of `thenComparing(Comparator<? super T>)` and similar methods.
- **This cascades.** `Spliterator.getComparator()` returns `Comparator<? super T>`, so `Spliterator` becomes invariant. `Iterable.spliterator()` returns `Spliterator<T>`, so `Iterable` becomes invariant.

So Java 8's default methods lower the inferred variance of core interfaces, and fewer wildcards can be added against JDK 8+ libraries. `Function` and `Supplier` still get wildcards (`Function<? super T, ? extends R>`, `Supplier<? extends T>`). This is worth noting for `wildj` and any follow-up paper.

A side note: a `List<T>` parameter passed to `items.addAll(...)`, and a `Function<T,R>` parameter called in the method body, weren't rewritten, on JDK 8 and JDK 21 alike. I haven't investigated why. It's the same on both JDKs, so it isn't a class-library effect.
