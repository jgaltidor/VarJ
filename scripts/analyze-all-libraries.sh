#!/usr/bin/env bash
# Runs the experiment harness on all libraries (under a minute), then
# compares the results with the reference run and the paper. `./gradlew test`
# already checks each library against the reference run (LibraryRegressionTest);
# use this for the comparison with the paper, and with --save to update it.
#
# Usage: scripts/analyze-all-libraries.sh [--save] [run options, e.g. --lib Guava Trove]
#   --save   also replace the reference run (experiments/baseline-extendj/)
#            with these results. Explain the differences in
#            experiments/explained-differences.md first.
#
# Writes to build/experiments/all-<date-time>/: the run, run.log, and
# compare.md (the comparison).
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SAVE=false
if [ "${1:-}" = "--save" ]; then SAVE=true; shift; fi
OUT=$ROOT/build/experiments/all-$(date +%Y%m%d-%H%M%S)
mkdir -p "$OUT"

"$ROOT/scripts/experiments.py" run --out "$OUT" "$@" 2>&1 | tee "$OUT/run.log"
"$ROOT/scripts/experiments.py" compare --current "$OUT" > "$OUT/compare.md"
echo "Comparison with the reference run and the paper: $OUT/compare.md"
grep -E "^## |only in|changed|^Rewrite then compile: FAIL|^- new error" "$OUT/compare.md" || true

if $SAVE; then
  "$ROOT/scripts/experiments.py" save-reference --run "$OUT"
fi
