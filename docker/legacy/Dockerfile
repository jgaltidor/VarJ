# Toolchain for building and running the pre-modernization VarJ
# (JastAddJ R9401 + JastAdd2 R20121122 via Ant, Scala 2.9.2).
#
# Scala 2.9.2 cannot run on JDK 8+, so this uses JDK 7. Zulu 7 images are
# amd64-only; on Apple silicon this runs under emulation.
# Used by docker/legacy/run-baseline.sh (Roadmap: Repo 1, Phase 0).
FROM --platform=linux/amd64 azul/zulu-openjdk:7

ARG ANT_VERSION=1.9.16

RUN apt-get update \
 && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
      ca-certificates curl perl python2 \
 && ln -s /usr/bin/python2 /usr/local/bin/python \
 && rm -rf /var/lib/apt/lists/*

RUN curl -fsSL https://archive.apache.org/dist/ant/binaries/apache-ant-${ANT_VERSION}-bin.tar.gz \
      | tar xz -C /opt \
 && ln -s /opt/apache-ant-${ANT_VERSION}/bin/ant /usr/local/bin/ant

WORKDIR /varj
