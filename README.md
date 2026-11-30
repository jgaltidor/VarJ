Java Generics Refactoring Tool for Inferring Wildcards
=======================================================

VarJ is the Java refactoring tool presented in the [OOPSLA 2014][ooplsa14]
conference paper, [Refactoring Java Generics by Inferring Wildcards,
In Practice][ooplsa14_paper]. It infers the definition-site variance of
generic type parameters and rewrites Java sources to add use-site
wildcards (`? extends`, `? super`).

> **Modernization in progress.** On `main`, VarJ is being ported to
> the ExtendJ compiler with a Gradle build (see
> [`docs/roadmap.md`](docs/roadmap.md)). It builds with
> `./gradlew installDist` (after `git submodule update --init`), which
> puts the command-line tools in `build/install/varj/` (see `CLAUDE.md`).

**The 2014 artifact.** The paper's artifact-evaluation guide, and how to
use the version of VarJ it describes, are in
[`docs/oopsla14-artifact/`](docs/oopsla14-artifact/). That version is
at the `VarJ-oopsla14-aec` and `VarJ-pre-modernization` tags; the
command-line tools and expected results on `main` differ from it.

[ooplsa14]: http://2014.splashcon.org/track/oopsla2014
[ooplsa14_paper]: http://dl.acm.org/citation.cfm?doid=2660193.2660203
