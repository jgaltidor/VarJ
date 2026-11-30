#!/usr/bin/env bash
# Temporary (Phase 3): compare the ExtendJ build's rewrites with
# experiments/baseline-legacy. Phase 4 adds the real CLI and Phase 6 the
# JUnit tests and experiment harness; both replace this script.
#
# Usage: tools/compare-baseline/compare.sh [unittests|jpaul|apache|all]
#
# Needs:
#   JAVA8_HOME  a JDK 8 to run VarJ (default: SDKMAN's current Zulu 8 install)
#   JDK7_RT     JDK 7's rt.jar, the class library the baseline analyzed against.
#               If unset, it is copied out of the varj-legacy-build Docker
#               image (built by docker/legacy/run-baseline.sh).
# The build itself runs on whatever JAVA_HOME Gradle uses (JDK <= 24).
set -euo pipefail

WHAT=${1:-all}
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
OUT=$ROOT/build/compare-baseline
BL=$ROOT/experiments/baseline-legacy
JAVA8_HOME=${JAVA8_HOME:-$(ls -d "$HOME"/.sdkman/candidates/java/8.*-zulu 2>/dev/null | tail -1)}
[ -x "$JAVA8_HOME/bin/java" ] || { echo "Set JAVA8_HOME to a JDK 8" >&2; exit 2; }

mkdir -p "$OUT"
if [ -z "${JDK7_RT:-}" ]; then
  JDK7_RT=$OUT/jdk7-rt.jar
  if [ ! -s "$JDK7_RT" ]; then
    echo "Copying JDK 7 rt.jar out of the varj-legacy-build image..."
    docker run --rm --platform linux/amd64 varj-legacy-build \
      bash -c 'cat "$(dirname "$(readlink -f "$(which java)")")/../lib/rt.jar"' > "$JDK7_RT"
  fi
fi

(cd "$ROOT" && ./gradlew -q compileJava)
CP=$ROOT/build/classes/java/main:$ROOT/build/resources/main:$OUT/classes
mkdir -p "$OUT/classes"
"$JAVA8_HOME/bin/javac" -nowarn -cp "$CP" -d "$OUT/classes" "$ROOT/tools/compare-baseline/RewriteAll.java"

status=0
# run NAME BASELINE_LOG_DIR CWD SRC [extra args...]
run() {
  local name=$1 bldir=$2 cwd=$3 src=$4; shift 4
  for mode in sig bodies; do
    local flag=""; [ $mode = bodies ] && flag=--bodies
    local log=$OUT/${name}_${mode}_rewriteinfo.txt dir=$OUT/${name}_${mode}_rewritten base
    rm -rf "$dir"
    (cd "$cwd" && "$JAVA8_HOME/bin/java" -Xmx2g -ea -cp "$CP" RewriteAll $flag \
       -j -bootclasspath -j "$JDK7_RT" "$@" -m "$log" -d "$dir" "$src" > "$OUT/${name}_$mode.log" 2>&1)
    if [ "$name" = unittests ]; then base=$bldir/rewriteinfo2_$mode.txt; else base=$bldir/${name}_${mode}_rewriteinfo.txt; fi
    # The legacy tool's log order varies between runs, so compare sorted lines.
    if diff <(sort "$base") <(sort "$log") > "$OUT/${name}_$mode.diff"; then
      echo "$name $mode: rewrite log identical"
    else
      echo "$name $mode: rewrite log differs ($(grep -c '^[<>]' "$OUT/${name}_$mode.diff") lines, see $OUT/${name}_$mode.diff)"
      status=1
    fi
    if [ "$name" = unittests ]; then
      if diff -r -x '*.class' "$BL/test/rewrittenSources2_$mode" "$dir" > /dev/null; then
        echo "$name $mode: rewritten sources identical"
      else
        echo "$name $mode: rewritten sources differ"; status=1
      fi
    fi
  done
}

LIBS=$ROOT/analyzed_libs
# Same arguments as the baseline (docker/legacy/run-baseline.sh), run from
# src/VarJFrontend so that file paths in the logs match.
LIBCP=:$LIBS/trove-2.1.0/lib/junit.jar:$LIBS/jscience-4.3/lib/javolution.jar:$LIBS/jscience-4.3/lib/geoapi.jar:$LIBS/guava-libraries-read-only/lib/jsr305.jar
case $WHAT in unittests|all) run unittests "$BL/test" "$ROOT/src/test/resources" unittests ;; esac
case $WHAT in jpaul|all) run jpaul "$BL/libs" "$ROOT/src/VarJFrontend" ../../analyzed_libs/jpaul-2.5.1/src -j -classpath -j "$LIBCP" ;; esac
case $WHAT in apache|all) run apache "$BL/libs" "$ROOT/src/VarJFrontend" ../../analyzed_libs/collections-generic-4.01/src/java ;; esac
exit $status
