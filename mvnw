#!/usr/bin/env sh
set -eu
MAVEN_VERSION=3.9.9
SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
MVN_HOME="$SCRIPT_DIR/.mvn/apache-maven-$MAVEN_VERSION"
MVN_BIN="$MVN_HOME/bin/mvn"
if [ ! -x "$MVN_BIN" ]; then
  mkdir -p "$SCRIPT_DIR/.mvn"
  ZIP="$SCRIPT_DIR/.mvn/apache-maven.zip"
  URL="https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.zip"
  echo "Descargando Maven $MAVEN_VERSION..."
  if command -v curl >/dev/null 2>&1; then curl -L "$URL" -o "$ZIP"; else wget -O "$ZIP" "$URL"; fi
  unzip -o "$ZIP" -d "$SCRIPT_DIR/.mvn"
  rm -f "$ZIP"
fi
exec "$MVN_BIN" "$@"
