#!/usr/bin/env bash
# Runs a small program before and after VarJ rewrites it, to show what the
# rewrite buys: the program (examples/app/src/) behaves the same, and code
# that couldn't call it before (examples/app/client/) now compiles and runs.
#   1. Compile and run the original program.
#   2. Try to compile the client against it: javac rejects it.
#   3. varj --bodies rewrites the program into build/demo-app/rewritten/; the diff.
#   4. Compile and run the rewritten program: the same output as in step 1.
#   5. Compile the client against the rewritten program, and run it.
# It fails if any step doesn't turn out as described. examples/ isn't modified;
# everything goes to build/demo-app/, which is cleared first.
#
# Usage: scripts/demo-app.sh
#
# Needs javac and java on the PATH (any JDK 8 or later). Builds the launcher
# (./gradlew installDist) if it isn't built yet.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
VARJ=$ROOT/build/install/varj/bin/varj
APP=examples/app
OUT=build/demo-app
cd "$ROOT"

for tool in javac java; do
  if ! command -v "$tool" > /dev/null; then
    echo "demo-app.sh needs $tool on the PATH (a JDK, 8 or later)." >&2
    exit 1
  fi
done
if [ ! -x "$VARJ" ]; then
  echo "Building the varj launcher (./gradlew installDist)..."
  ./gradlew -q installDist
fi
rm -rf "$OUT"
mkdir -p "$OUT"

# Prints a command as you'd type it (`$ varj ...`), then runs it.
run() {
  echo
  echo "\$ ${*/#$VARJ/varj}"
  "$@"
}

step() {
  echo
  echo "=== $*"
}

fail() {
  echo
  echo "Demo FAILED: $*" >&2
  exit 1
}

# The program's sources under a directory, one per line (no spaces in these paths).
sources() {
  find "$1" -name '*.java' | sort
}

echo "examples/app/src/ is a small store program: Catalog has methods that only"
echo "read a List<Product> or only add to a List<Book>, and Main uses them."
echo "examples/app/client/ is code that VarJ never sees, written against Catalog."

step "1. Compile and run the original program"
# shellcheck disable=SC2046  # word splitting of the source list is intended
run javac -d "$OUT/original-classes" $(sources "$APP/src")
echo
echo "\$ java -cp $OUT/original-classes store.Main"
java -cp "$OUT/original-classes" store.Main | tee "$OUT/original-output.txt"

step "2. Compile the client against the original program"
echo "A List<Book> isn't a List<Product>, and a List<Object> isn't a List<Book>,"
echo "so javac rejects the client's calls:"
if run javac -cp "$OUT/original-classes" -d "$OUT/client-classes" "$APP/client/club/BookClub.java" \
     2> "$OUT/client-errors.txt"; then
  fail "the client compiled against the original program; it shouldn't."
fi
grep -E 'error:' "$OUT/client-errors.txt" | sed "s|^$APP/client/||"

step "3. Rewrite the program with varj --bodies"
echo "--bodies looks at how each method uses its parameters: total and cheapest"
echo "only read their list, addBestsellers only adds to it. (On JDK 12 or later,"
echo "ExtendJ warns that it supports class files up to Java 11; that's harmless.)"
run "$VARJ" --bodies -d "$OUT/rewritten" "$APP/src"
run diff -u "$APP/src/store/Catalog.java" "$OUT/rewritten/store/Catalog.java" || true
for expected in 'total(List<? extends Product> items)' \
                'cheapest(List<? extends Product> items)' \
                'addBestsellers(List<? super Book> shelf)' \
                'copyCheaperThan(List<? extends Product> from, List<? super Product> to'; do
  grep -qF "$expected" "$OUT/rewritten/store/Catalog.java" \
    || fail "the rewritten Catalog.java doesn't have: $expected"
done

step "4. Compile and run the rewritten program"
# shellcheck disable=SC2046
run javac -d "$OUT/rewritten-classes" $(sources "$OUT/rewritten")
echo
echo "\$ java -cp $OUT/rewritten-classes store.Main"
java -cp "$OUT/rewritten-classes" store.Main | tee "$OUT/rewritten-output.txt"
if ! cmp -s "$OUT/original-output.txt" "$OUT/rewritten-output.txt"; then
  fail "the rewritten program's output differs from the original's."
fi
echo "(The same output as the original program.)"

step "5. Compile the client against the rewritten program, and run it"
run javac -cp "$OUT/rewritten-classes" -d "$OUT/client-classes" "$APP/client/club/BookClub.java" \
  || fail "the client didn't compile against the rewritten program."
run java -cp "$OUT/rewritten-classes:$OUT/client-classes" club.BookClub

echo
echo "Demo passed: VarJ's rewrite kept the program's behavior and made Catalog"
echo "usable from code that couldn't call it before. Everything is in $OUT/."
