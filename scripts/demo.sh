#!/usr/bin/env bash
# A short demonstration of running varj from the command line, which doubles
# as a basic check that it works: it writes a small Java file, lists the
# rewrites VarJ finds (--dry-run), writes the rewritten copy, shows the diff,
# and fails if the expected wildcards are missing.
#
# Usage: scripts/demo.sh [work-dir]   (default: a new temporary directory)
#
# Builds the launcher (./gradlew installDist) if it isn't built yet. VarJ
# analyzes against the class library of the JDK running it; on JDK 12+ ExtendJ
# warns that it supports class files up to Java 11, and the analysis still works.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
VARJ=$ROOT/build/install/varj/bin/varj

if [ ! -x "$VARJ" ]; then
  echo "Building the varj launcher (./gradlew installDist)..."
  (cd "$ROOT" && ./gradlew -q installDist)
fi

TMP=${TMPDIR:-/tmp}
WORK=${1:-$(mktemp -d "${TMP%/}/varj-demo.XXXXXX")}
mkdir -p "$WORK/src/demo"
cd "$WORK"

cat > src/demo/Stats.java <<'EOF'
package demo;

import java.util.*;

public class Stats {
    /** Sums any numbers: the list is only read. */
    public static double sum(List<Number> numbers) {
        double total = 0;
        for (Number n : numbers) {
            total += n.doubleValue();
        }
        return total;
    }

    /** Adds 0..count-1 to a list: the list is only written to. */
    public static void fill(List<Integer> dest, int count) {
        for (int i = 0; i < count; i++) {
            dest.add(i);
        }
    }

    /** Copies what an iterator produces into a collection. */
    public static <T> void copy(Iterator<T> from, Collection<T> to) {
        while (from.hasNext()) {
            to.add(from.next());
        }
    }
}
EOF

# Prints a command as `$ varj ...`, then runs it.
run() {
  echo
  echo "\$ ${*/#$VARJ/varj}"
  "$@"
}

echo "Working in $WORK, on src/demo/Stats.java."
echo "--bodies looks at how method bodies use each parameter: sum only reads"
echo "its list, fill only writes to its list, and copy only adds to 'to'."

run "$VARJ" --bodies --dry-run src
run "$VARJ" --bodies src
run diff -u src/demo/Stats.java varj-out/demo/Stats.java || true

# The basic check: the three expected rewrites are in the copy.
missing=0
for expected in 'List<? extends Number> numbers' 'List<? super Integer> dest' 'Collection<? super T> to'; do
  if ! grep -qF "$expected" varj-out/demo/Stats.java; then
    echo "MISSING: $expected" >&2
    missing=1
  fi
done
echo
if [ $missing -ne 0 ]; then
  echo "Demo FAILED: varj didn't make the expected rewrites (see above)." >&2
  exit 1
fi
echo "Demo passed: the rewritten copy is $WORK/varj-out/demo/Stats.java"
echo "(the original, src/demo/Stats.java, is unchanged)."
