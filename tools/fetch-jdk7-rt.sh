#!/usr/bin/env bash
# Downloads JDK 7's class library (rt.jar), which is what the legacy
# baseline (experiments/baseline-legacy/) and the paper's experiments
# analyzed against. VarJ's results depend on the class library (JDK 8's
# Iterable gets a different variance, for example), so pass this jar to the
# tools to reproduce them:
#
#   java -cp 'build/install/varj/lib/*' ui.InferStats \
#        -j -bootclasspath -j "$JDK7_RT" ...
#
# Usage: tools/fetch-jdk7-rt.sh [DEST]
#   DEST defaults to $JDK7_RT, or else build/jdk7/rt.jar. Does nothing if
#   DEST already holds the right jar, and refuses to overwrite any other
#   file. Prints DEST.
#
# The jar comes from Zulu 7.56.0.11 (OpenJDK 7u352, GPLv2 with the
# Classpath Exception), the same build as the baseline's Docker image: it
# is byte-identical to that image's rt.jar. Both the download and the jar
# are checked against pinned SHA-256 sums. The linux_x64 archive is used on
# every platform; rt.jar's Java API classes don't depend on the platform.
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
DEST=${1:-${JDK7_RT:-$ROOT/build/jdk7/rt.jar}}

NAME=zulu7.56.0.11-ca-jdk7.0.352-linux_x64
# Azul's CDN first, then an unmodified copy in a GitHub release of VarJ
# (https://github.com/jgaltidor/VarJ/releases/tag/jdk7-rt-mirror), in case
# Azul stops serving Java 7. VARJ_JDK7_URLS overrides the list (for testing).
URLS=${VARJ_JDK7_URLS:-"https://cdn.azul.com/zulu/bin/$NAME.tar.gz https://github.com/jgaltidor/VarJ/releases/download/jdk7-rt-mirror/$NAME.tar.gz"}
TAR_SHA256=8a7387c1ed151474301b6553c6046f865dc6c1e1890bcf106acc2780c55727c8
RT_SHA256=b7e1f8d3248ab22e4f4c313211938b7abb3d0736a36de230bda4f9248e887f6e

sha256() {
  if command -v sha256sum > /dev/null; then sha256sum "$1" | cut -d' ' -f1
  else shasum -a 256 "$1" | cut -d' ' -f1; fi
}

if [ -e "$DEST" ]; then
  if [ "$(sha256 "$DEST")" = "$RT_SHA256" ]; then echo "$DEST"; exit 0; fi
  echo "$DEST exists and isn't Zulu 7u352's rt.jar; not overwriting it" >&2
  exit 1
fi

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
ok=""
for url in $URLS; do
  echo "Downloading $url" >&2
  if curl -fsSL -o "$TMP/jdk.tar.gz" "$url"; then
    if [ "$(sha256 "$TMP/jdk.tar.gz")" = "$TAR_SHA256" ]; then ok=1; break; fi
    echo "Checksum mismatch for $url" >&2
  fi
done
[ -n "$ok" ] || { echo "Couldn't download $NAME.tar.gz" >&2; exit 1; }
tar -xzf "$TMP/jdk.tar.gz" -C "$TMP" "$NAME/jre/lib/rt.jar"
[ "$(sha256 "$TMP/$NAME/jre/lib/rt.jar")" = "$RT_SHA256" ] \
  || { echo "Checksum mismatch for rt.jar" >&2; exit 1; }
mkdir -p "$(dirname "$DEST")"
mv "$TMP/$NAME/jre/lib/rt.jar" "$DEST"
echo "$DEST"
