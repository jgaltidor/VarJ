#!/usr/bin/env bash
# Builds VarJ: fetches the ExtendJ submodule if it's missing, checks the JDK
# that will run Gradle, then runs ./gradlew installDist, which puts the varj
# launcher in build/install/varj/bin/.
#
# Usage: scripts/build.sh
#
# An existing extendj/ checkout is never changed: if it isn't at the commit
# this repository pins, the script warns and builds with it anyway.
# (build.gradle also fetches a missing extendj/ while Gradle configures the
# project, e.g. on an IDE's import; the script does it first, with its own
# messages.)
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"

# 1. The ExtendJ submodule.
if [ ! -e extendj/jastadd_modules ]; then
  if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    echo "extendj/ is missing, and this isn't a git checkout, so it can't be fetched." >&2
    echo "Clone the repository with: git clone --recurse-submodules https://github.com/jgaltidor/VarJ.git" >&2
    exit 1
  fi
  echo "Fetching the ExtendJ submodule (git submodule update --init)..."
  git submodule update --init
else
  status=$(git submodule status extendj 2>/dev/null || true)
  case "$status" in
    +*) echo "Warning: extendj/ isn't at the commit this repository pins; building with it anyway." >&2
        echo "         To use the pinned commit: git submodule update extendj" >&2 ;;
  esac
fi

# 2. The JDK that runs Gradle: JAVA_HOME's, or else the java on PATH.
# It must be 17 to 24: Gradle 8.14 can't run on 25 or later, and the plugin
# that downloads a missing JDK 8 (settings.gradle) needs 17 or later. VarJ's
# docs and CI use JDK 21.
java_cmd=${JAVA_HOME:+$JAVA_HOME/bin/}java
if ! command -v "$java_cmd" >/dev/null 2>&1; then
  echo "No JDK found: install JDK 21 and set JAVA_HOME (or put its java on PATH)." >&2
  exit 1
fi
version=$("$java_cmd" -version 2>&1 | sed -n 's/.*version "\([^"]*\)".*/\1/p' | head -1)
major=${version%%.*}
[ "$major" = 1 ] && major=$(echo "$version" | cut -d. -f2)   # 1.8.0_x -> 8
if [ -n "$major" ] && { [ "$major" -ge 25 ] || [ "$major" -lt 17 ]; }; then
  echo "Gradle would run on JDK $major here; it needs JDK 17 to 24 (Gradle 8.14 can't run" >&2
  echo "on 25 or later). Set JAVA_HOME to a JDK 21. (VarJ itself compiles with a JDK 8," >&2
  echo "which Gradle finds, or downloads if none is installed.)" >&2
  exit 1
fi
echo "Gradle will run on JDK ${version:-unknown} ($java_cmd)."

# 3. Build.
./gradlew installDist

echo
echo "Built. The launcher is build/install/varj/bin/varj."
echo "(The \"Include pattern does not match anything\" and \"no contributions for this"
echo "collection attribute\" warnings are expected; see DEVELOPMENT.md, \"Expected warnings\".)"
echo "Next:"
echo "  scripts/demo.sh   # see varj run on examples/"
echo "  ./gradlew test    # all the checks (needs python3)"
