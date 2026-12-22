#!/usr/bin/env bash
# Builds build/tcirviz.jar against a TornadoVM SDK with the TC compiler (TORNADOVM_HOME), or against
# TCIRVIZ_CP when set. No other dependency.
set -euo pipefail
cd "$(dirname "$0")"
CP="${TCIRVIZ_CP:-${TORNADOVM_HOME:?set TORNADOVM_HOME to a TornadoVM SDK with TC}/share/java/tornado/*}"
rm -rf build && mkdir -p build/classes
# The SDK's jars need the JDK it was built for: a jdk21 SDK has JDK 21 preview class files, a jdk22plus one JDK 22 ones.
JDK_FILE="${TORNADOVM_HOME:-}/etc/tornado.jdk"
RELEASE=$(sed -n 's/^tornado\.jdk\.floor=//p' "$JDK_FILE" 2>/dev/null || true)
PREVIEW=$(grep -q '^tornado\.jdk\.preview=true' "$JDK_FILE" 2>/dev/null && echo --enable-preview || true)
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" --release "${RELEASE:-21}" $PREVIEW -proc:none -Xlint:all,-serial,-processing,-preview -Werror -g -cp "$CP" -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/. build/classes/
mkdir -p build/classes/META-INF && cp LICENSE NOTICE build/classes/META-INF/
VERSION=$(git describe --tags --always --dirty 2>/dev/null || echo dev)
printf 'Main-Class: io.github.mikepapadim.tcirviz.TcIrViz\nImplementation-Title: tcirviz\nImplementation-Version: %s\n' "$VERSION" > build/MANIFEST.MF
"${JAVA_HOME:+$JAVA_HOME/bin/}jar" --create --file build/tcirviz.jar --manifest build/MANIFEST.MF -C build/classes .
echo "built build/tcirviz.jar ($VERSION)"
