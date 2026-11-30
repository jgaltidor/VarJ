#!/usr/bin/env bash
# Temporary: runs VarJ's command-line tools the way src/VarJFrontend/test.sh
# and docker/legacy/run-baseline.sh did, and compares the outputs with
# experiments/baseline-legacy. Phase 6 (JUnit tests and the experiment
# harness) replaces it.
#
# Usage: tools/compare-baseline/compare.sh [unittests|jpaul|apache|all]
#
# Needs:
#   JAVA8_HOME  a JDK 8 to run VarJ (default: SDKMAN's current Zulu 8 install)
#   JDK7_RT     JDK 7's rt.jar, the class library the baseline analyzed against.
#               If unset, it is copied out of the varj-legacy-build Docker
#               image (built by docker/legacy/run-baseline.sh).
#   python3     to compare the stats JSON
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

(cd "$ROOT" && ./gradlew -q installDist)
CP="$ROOT/build/install/varj/lib/*"

status=0
pass() { echo "PASS  $*"; }
fail() { echo "FAIL  $*"; status=1; }

# varj LOG TOOL ARGS...: runs ui.TOOL against JDK 7's class library.
varj() {
  local log=$1 tool=$2; shift 2
  if "$JAVA8_HOME/bin/java" -Xmx2g -ea -cp "$CP" "ui.$tool" \
       -j -bootclasspath -j "$JDK7_RT" "$@" > "$log" 2>&1; then
    return 0
  fi
  fail "$tool exited with an error (see $log)"; return 1
}

# The legacy tool's log order varies between runs, so compare sorted lines.
same_log() {  # NAME BASELINE ACTUAL
  if diff <(sort "$2") <(sort "$3") > "$OUT/$1.diff"; then pass "$1: rewrite log identical"
  else fail "$1: rewrite log differs ($(grep -c '^[<>]' "$OUT/$1.diff") lines, see $OUT/$1.diff)"; fi
}
same_json() {  # NAME BASELINE ACTUAL (runningTime is ignored)
  if python3 - "$2" "$3" <<'EOF'
import json, sys
def load(p):
    libs = json.load(open(p))
    for lib in libs: lib.pop("runningTime", None)
    return libs
sys.exit(load(sys.argv[1]) != load(sys.argv[2]))
EOF
  then pass "$1: stats identical"; else fail "$1: stats differ ($2 vs $3)"; fi
}
same_file() {  # NAME BASELINE ACTUAL
  if diff "$2" "$3" > "$OUT/$1.diff"; then pass "$1: identical"
  else fail "$1: differs (see $OUT/$1.diff)"; fi
}

unittests() {
  local T=$OUT/test; rm -rf "$T"; mkdir -p "$T"
  cd "$ROOT/src/test/resources"   # paths in the logs are relative to here
  # Smoke runs (test.sh checks only that they succeed)
  varj "$T/files1.log" FilesCLParser unittests/Lists.java &&
  varj "$T/files2.log" FilesCLParser unittests &&
  varj "$T/files3.log" FilesCLParser --bodies unittests &&
  varj "$T/lookup1.log" LookupVar --generic test.WList unittests/Lists.java &&
  varj "$T/lookup2.log" LookupVar --generic test.WList -v 3 unittests/Lists.java &&
  varj "$T/analyze1.log" AnalyzeType --type test.Animal unittests &&
  varj "$T/analyze2.log" AnalyzeType --type test.IList unittests &&
  varj "$T/stats0.log" InferStats --texout "$T/table.tex" unittests/Lists.java:lists unittests/PLDITest.java:pldi &&
  pass "unittests: FilesCLParser, LookupVar, AnalyzeType, InferStats (2 libraries) run"

  varj "$T/stats_sig.log" InferStats --texout "$T/table.tex" --json "$T/sig.json" unittests:unitests &&
  same_json unittests_sig "$BL/test/sig.json" "$T/sig.json"
  varj "$T/stats_bodies.log" InferStats --texout "$T/table.tex" --bodies --json "$T/bod.json" unittests:unitests &&
  same_json unittests_bodies "$BL/test/bod.json" "$T/bod.json"
  if "$JAVA8_HOME/bin/java" -cp "$CP" ui.TexTable "$T/table.tex" "$T/sig.json" "$T/bod.json" > "$T/textable.log" 2>&1; then
    same_file unittests_table.tex "$BL/test/table.tex" "$T/table.tex"
  else fail "TexTable exited with an error (see $T/textable.log)"; fi

  local n mode flag
  for n in 1 2 3 4; do
    for mode in sig bodies; do
      flag=""; [ $mode = bodies ] && flag=--bodies
      local log=$T/rewriteinfo${n}_$mode.txt dir=$T/rewrittenSources${n}_$mode
      case $n in
        1) varj "$T/rewrite${n}_$mode.log" RewriteClasses $flag -m "$log" -d "$dir" -t test.Seller -t test.RList unittests ;;
        2) varj "$T/rewrite${n}_$mode.log" RewriteAllSources $flag -m "$log" -d "$dir" unittests ;;
        3) varj "$T/rewrite${n}_$mode.log" RewriteSelected $flag --declsfile unittests/includesExcludes.json -m "$log" -d "$dir" unittests ;;
        4) varj "$T/rewrite${n}_$mode.log" RewriteSelected $flag --declsfile unittests/paperexample.json -m "$log" -d "$dir" unittests/PaperExample.java ;;
      esac || continue
      same_log "unittests_rewrite${n}_$mode" "$BL/test/rewriteinfo${n}_$mode.txt" "$log"
      if diff -r -x '*.class' "$BL/test/rewrittenSources${n}_$mode" "$dir" > /dev/null; then
        pass "unittests_rewrite${n}_$mode: rewritten sources identical"
      else fail "unittests_rewrite${n}_$mode: rewritten sources differ"; fi
      if (mkdir -p "$T/classes${n}_$mode" && cd "$dir/unittests" && "$JAVA8_HOME/bin/javac" -nowarn -d "$T/classes${n}_$mode" *.java > "$T/javac${n}_$mode.log" 2>&1); then
        pass "unittests_rewrite${n}_$mode: rewritten sources compile"
      else fail "unittests_rewrite${n}_$mode: rewritten sources don't compile (see $T/javac${n}_$mode.log)"; fi
    done
  done
}

# lib NAME LABEL SRC [extra args...]: same arguments as the baseline
# (docker/legacy/run-baseline.sh), run from src/VarJFrontend so that file
# paths in the logs match.
lib() {
  local name=$1 label=$2 src=$3; shift 3
  local L=$OUT/libs mode flag; mkdir -p "$L"
  cd "$ROOT/src/VarJFrontend"
  for mode in sig bodies; do
    flag=""; [ $mode = bodies ] && flag=--bodies
    if varj "$L/${name}_$mode.log" InferStats $flag "$@" --texout "$L/${name}_$mode.tex" \
         --json "$L/${name}_$mode.json" "$src:$label"; then
      same_json "${name}_$mode" "$BL/libs/${name}_$mode.json" "$L/${name}_$mode.json"
    fi
    rm -rf "$L/${name}_${mode}_rewritten"
    if varj "$L/${name}_${mode}_rewrite.log" RewriteAllSources $flag "$@" \
         -m "$L/${name}_${mode}_rewriteinfo.txt" -d "$L/${name}_${mode}_rewritten" "$src"; then
      same_log "${name}_$mode" "$BL/libs/${name}_${mode}_rewriteinfo.txt" "$L/${name}_${mode}_rewriteinfo.txt"
    fi
  done
}

LIBS=$ROOT/analyzed_libs
LIBCP=:$LIBS/trove-2.1.0/lib/junit.jar:$LIBS/jscience-4.3/lib/javolution.jar:$LIBS/jscience-4.3/lib/geoapi.jar:$LIBS/guava-libraries-read-only/lib/jsr305.jar
case $WHAT in unittests|all) unittests ;; esac
case $WHAT in jpaul|all) lib jpaul JPaul ../../analyzed_libs/jpaul-2.5.1/src -j -classpath -j "$LIBCP" ;; esac
case $WHAT in apache|all) lib apache Apache ../../analyzed_libs/collections-generic-4.01/src/java ;; esac
exit $status
