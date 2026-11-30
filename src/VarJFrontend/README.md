# Legacy build files (not runnable on `main`)

The VarJ sources moved to the standard Gradle layout in Phase 2 (see `docs/roadmap.md`):

| Was | Now |
|---|---|
| `src/VarJFrontend/*.jrag`, `*.jadd`, `*.ast` | `src/main/jastadd/` |
| `src/VarJFrontend/backend/`, `ui/*.java` | `src/main/java/` |
| `src/VarJFrontend/ui/*.scala` | rewritten in Java in Phase 4, in `src/main/java/ui/` |
| `src/VarJFrontend/unittests/` | `src/test/resources/unittests/` |

What's left here is the legacy Ant build and its scripts: `build.xml`, `build.sh`, `varj.sh`, `test.sh`, `clean_generated.sh`, `scripts/`, `testtex/`. They no longer work on `main` and are kept only as reference:
- `test.sh`: Phase 6 ports it to JUnit.
- `scripts/`: Phase 6 replaces it with the experiment harness.
- Phase 7 deletes the Ant files and the old scripts.

To build and run the legacy version, use the `VarJ-pre-modernization` tag, e.g. with `docker/legacy/run-baseline.sh`.
