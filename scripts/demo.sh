#!/usr/bin/env bash
# A short demonstration of running varj from the command line, on the inputs
# in examples/, which doubles as a basic check that it works:
#   1. examples/shapes/ (a source directory), signatures only, --dry-run
#   2. examples/shapes/ with --bodies, written to build/demo/shapes/, and the diff
#   3. examples/Stats.java (a single file) with --bodies, and the diff
#   4. varj variance: the inferred variances of a JDK type and of the types in
#      examples/shapes/
# (varj PATH... is short for varj rewrite PATH....)
# It fails if an expected wildcard or variance is missing. The examples aren't modified:
# the rewritten copies go to build/demo/, which is cleared first.
#
# Usage: scripts/demo.sh
#
# Builds the launcher (./gradlew installDist) if it isn't built yet.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
VARJ=$ROOT/build/install/varj/bin/varj
cd "$ROOT"

if [ ! -x "$VARJ" ]; then
  echo "Building the varj launcher (./gradlew installDist)..."
  ./gradlew -q installDist
fi
rm -rf build/demo

# Prints a command as you'd type it (`$ varj ...`), then runs it.
run() {
  echo
  echo "\$ ${*/#$VARJ/varj}"
  "$@"
}

# Like run, and also keeps the command's standard output in $output.
run_capture() {
  echo
  echo "\$ ${*/#$VARJ/varj}"
  output=$("$@")
  echo "$output"
}

step() {
  echo
  echo "=== $*"
}

missing=0
expect() {  # expect FILE TEXT: the rewritten FILE contains TEXT
  if ! grep -qF "$2" "$1"; then
    echo "MISSING in $1: $2" >&2
    missing=1
  fi
}
expect_line() {  # expect_line OUTPUT LINE: OUTPUT has LINE
  if ! grep -qxF "$2" <<< "$1"; then
    echo "MISSING in the output: $2" >&2
    missing=1
  fi
}

echo "VarJ adds wildcards (? extends, ? super) to Java declarations where that"
echo "makes them more general and the code still compiles. (On JDK 12 or later,"
echo "ExtendJ warns that it supports class files up to Java 11; that's harmless.)"

step "1. A source directory, signatures only (the default), without writing anything"
echo "Source<T> only produces T and Sink<T> only consumes it, so VarJ infers that"
echo "Source is covariant and Sink contravariant, and generalizes their uses."
echo "(varj PATH... is short for varj rewrite PATH....)"
run "$VARJ" --dry-run examples/shapes

step "2. The same directory with --bodies, written to build/demo/shapes"
echo "--bodies also looks at how method bodies use each parameter, so it can"
echo "generalize parameters of invariant types such as List."
run "$VARJ" --bodies -d build/demo/shapes examples/shapes
run diff -ru -x varj-edits.txt examples/shapes build/demo/shapes || true
expect build/demo/shapes/geometry/Shapes.java 'Source<? extends Shape> shapes'
expect build/demo/shapes/geometry/Shapes.java 'Sink<? super Square> out'
expect build/demo/shapes/geometry/Shapes.java 'List<? extends Shape> shapes'

step "3. A single file, with --bodies, written to build/demo/stats"
run "$VARJ" --bodies -d build/demo/stats examples/Stats.java
run diff -u examples/Stats.java build/demo/stats/Stats.java || true
expect build/demo/stats/Stats.java 'List<? extends Number> numbers'
expect build/demo/stats/Stats.java 'List<? super Integer> dest'

step "4. The inferred variances of types: varj variance"
echo "A type in the class library needs only its name. For types in your code, also"
echo "give the sources. + is covariant, - contravariant, o invariant, * bivariant."
run_capture "$VARJ" variance java.util.Iterator java.util.List
expect_line "$output" "  E: + (covariant)"
expect_line "$output" "  E: o (invariant)"
run_capture "$VARJ" variance util.Source util.Sink examples/shapes
expect_line "$output" "util.Source<T>"
expect_line "$output" "  T: + (covariant)"
expect_line "$output" "  T: - (contravariant)"

echo
if [ $missing -ne 0 ]; then
  echo "Demo FAILED: varj didn't give the expected results (see above)." >&2
  exit 1
fi
echo "Demo passed. The rewritten copies are in build/demo/; examples/ is unchanged."
