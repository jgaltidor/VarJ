# The OOPSLA 2014 artifact

[`artifact_overview.pdf`](artifact_overview.pdf) is the usage guide written for the paper's 2014 artifact evaluation. It describes VarJ **as it was then**, not the current `main` branch: an Ant build, Scala command-line tools, and scripts under `src/VarJFrontend/scripts/`. On `main` the tools, build, and expected results have changed (see [`docs/roadmap.md`](../roadmap.md)).

To use the guide, check out one of these tags:
- [`VarJ-oopsla14-aec`](https://github.com/jgaltidor/VarJ/tree/VarJ-oopsla14-aec): the version evaluated in 2014.
- [`VarJ-pre-modernization`](https://github.com/jgaltidor/VarJ/tree/VarJ-pre-modernization): the last version before the modernization. It works the same way, plus a script to download Scala.

`docker/legacy/run-baseline.sh` builds a tag in a JDK 7 container and runs its tests and the jpaul and Apache analyses. Its outputs are in `experiments/baseline-legacy/`.

## Setup at those tags

Some libraries that were bundled with the original artifact are no longer in this repository:

* **Scala 2.9.2** (used to build and run VarJ). At `VarJ-pre-modernization`, run `src/3rd_party_libs/fetch-deps.sh` to download it from Maven Central.
* **JDK 1.6.0_06 source code** (analyzed as the "Java" library in the paper). Its license doesn't permit redistribution. To reproduce that analysis, place the source in `analyzed_libs/jdk1.6.0_06_src/`. The OpenJDK 6 source is an open-source alternative, though results may differ slightly from those in the paper.
* **Java 5 class library** (`classes.jar`, needed on the classpath when analyzing Guava). Set the `JAVA5_CLASSES` environment variable to the `rt.jar` (or `classes.jar`) of a Java 5 or 6 runtime.

## Reproducing the paper's numbers on `main`

The experiment harness (`scripts/experiments.py`) runs the current tools on the same libraries and compares the results with the paper's Figures 7 and 8 (`experiments/paper-oopsla2014.json`). The numbers differ from the paper's, for reasons explained in `experiments/explained-differences.md`.
