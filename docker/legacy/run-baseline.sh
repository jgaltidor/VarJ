#!/bin/bash
# Builds the pre-modernization VarJ from a git ref inside the legacy
# container, runs test.sh and selected library analyses, and saves the
# outputs as baseline ("golden") files.
#
# Usage: docker/legacy/run-baseline.sh [git-ref] [out-dir]
#   git-ref  defaults to VarJ-pre-modernization
#   out-dir  defaults to experiments/baseline-legacy
#
# The source is streamed in with `git archive`, so the working tree is
# never touched by the in-place Ant build.
set -euo pipefail

REF=${1:-VarJ-pre-modernization}
cd "$(git rev-parse --show-toplevel)"
OUT=${2:-experiments/baseline-legacy}
IMAGE=varj-legacy-build

docker build --platform linux/amd64 -t "$IMAGE" docker/legacy

rm -rf "$OUT"
mkdir -p "$OUT"

git archive "$REF" | docker run --rm -i --platform linux/amd64 "$IMAGE" bash -c '
  set -euo pipefail
  exec 3>&1 1>&2          # stdout carries the result tarball; logs go to stderr
  mkdir -p /out
  tar x
  src/3rd_party_libs/fetch-deps.sh
  cd src/VarJFrontend
  export ANT_OPTS=-Xmx512m
  ant jar 2>&1 | tee /out/build.log

  # 1) test.sh (unittests): rewrites, stats JSON, and recompilation
  bash ./test.sh 2>&1 | tee /out/test.log
  mkdir -p /out/test
  cp -r rewriteinfo*.txt rewrittenSources* sig.json bod.json testtex/table.tex /out/test/

  # 2) Library analyses: same arguments as scripts/analyze_{jpaul,apache}[_bodies].sh,
  #    plus --json for the totals and a RewriteAllSources run for the
  #    per-declaration rewrite log (-m).
  set +u; source ./scripts/setenv.sh; set -u
  mkdir -p /out/libs
  run_lib() {  # name label srcdir [extra InferStats args...]
    local name=$1 label=$2 srcdir=$3; shift 3
    for mode in sig bodies; do
      local flag=""; [ $mode = bodies ] && flag=--bodies
      java $JAVA_OPTS ui.InferStats $flag "$@" --texout /out/libs/${name}_$mode.tex \
           --json /out/libs/${name}_$mode.json $srcdir:$label 2>&1 | tee /out/libs/${name}_$mode.log
      java $JAVA_OPTS ui.RewriteAllSources $flag "$@" -m /out/libs/${name}_${mode}_rewriteinfo.txt \
           -d /tmp/rewritten_${name}_$mode $srcdir 2>&1 | tee /out/libs/${name}_${mode}_rewrite.log
    done
  }
  run_lib jpaul  JPaul  $JPAUL/src -j -classpath -j $LIBCP
  run_lib apache Apache $APACHE/src/java

  java -version 2>&1 | head -1 > /out/toolchain.txt
  ant -version >> /out/toolchain.txt
  tar c -C /out . >&3
' | tar x -C "$OUT"

echo "$REF ($(git rev-parse --short "$REF^{commit}"))" > "$OUT/source-ref.txt"
echo "Baseline written to $OUT"
