# Development container for VarJ on ExtendJ (Roadmap: Repo 1, Phase 5).
# - JDK 21 (the base image's, /usr/lib/jvm/msopenjdk-current, also SDKMAN's
#   default: JAVA_HOME and the java on PATH in every shell) runs Gradle;
#   Gradle 8.14 can't run on 25+.
# - JDK 8 (installed through SDKMAN) is the toolchain that compiles VarJ and
#   ExtendJ. The tools run on either.
# - JDK 7's rt.jar is the class library the paper and the legacy baseline
#   analyzed against; JDK7_RT points to it (see tools/fetch-jdk7-rt.sh).
FROM mcr.microsoft.com/devcontainers/java:1-21-bookworm

# If you change it, change the JDK 8 path in devcontainer.json too.
ARG JDK8_VERSION=8.0.512.0+9-zulu

# The base image's Yarn apt source has a key that no longer verifies, and
# VarJ doesn't use Yarn.
RUN rm -f /etc/apt/sources.list.d/yarn.list \
 && apt-get update \
 && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends python3 \
 && rm -rf /var/lib/apt/lists/*

# JDK 8 through the base image's SDKMAN; Gradle finds it there. The base
# image's JDK 21 is registered with SDKMAN too (no download), as its default:
# login and interactive shells (VS Code's postCreateCommand and terminals) load
# SDKMAN from /etc/bash.bashrc, which sets JAVA_HOME and the java on PATH to
# SDKMAN's default, and Gradle must run on JDK 17+.
RUN su vscode -c ". /usr/local/sdkman/bin/sdkman-init.sh \
      && sdk install java ${JDK8_VERSION} < /dev/null \
      && sdk install java 21-base /usr/lib/jvm/msopenjdk-current < /dev/null \
      && sdk default java 21-base \
      && sdk flush"
ENV SDKMAN_CANDIDATES_DIR=/usr/local/sdkman/candidates \
    JAVA8_HOME=/usr/local/sdkman/candidates/java/${JDK8_VERSION}

# devcontainer.json mounts named volumes at ~/.gradle (Gradle's cache),
# ~/.claude (Claude Code's login and settings) and ~/.config/gh (gh's login).
# Docker creates a new volume with the ownership of the directory in the image,
# and as root if it doesn't exist, which would stop Gradle with "permission
# denied" and make `claude` and `gh auth login` fail to save their logins.
RUN mkdir -p /home/vscode/.gradle /home/vscode/.claude /home/vscode/.config/gh \
 && chown vscode:vscode /home/vscode/.gradle /home/vscode/.claude \
      /home/vscode/.config /home/vscode/.config/gh

COPY tools/fetch-jdk7-rt.sh /tmp/fetch-jdk7-rt.sh
RUN /tmp/fetch-jdk7-rt.sh /opt/jdk7/rt.jar && rm /tmp/fetch-jdk7-rt.sh
ENV JDK7_RT=/opt/jdk7/rt.jar
