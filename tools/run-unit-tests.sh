#!/bin/bash
# Run ALL unit tests (plain JUnit + Robolectric screen tests) on this VM.
#
# Why not `./build.sh testDebugUnitTest`? On this VM the Gradle test
# worker process dies at startup (its loopback channel to the Gradle
# process is intercepted — the same reason the daemon is disabled).
# Project practice (same as tenki-no-kotae): compile with Gradle, then
# run JUnitCore directly with the exact classpath Gradle would have
# used (dumped by tools/test-classpath.init.gradle). On a normal
# machine `./gradlew testDebugUnitTest` works as-is.
#
# Usage: tools/run-unit-tests.sh [TestClass ...]   (default: all)
set -e
cd "$(dirname "$0")/.."
ROOT="$PWD"

export JAVA_HOME=~/workspace/tools/jdk21
JAVA="$JAVA_HOME/bin/java"

# Robolectric offline android-all jars: SDK 34 (our @Config sdk) AND
# SDK 35 (the app's targetSdk — Robolectric loads the app package with
# the target SDK's jar as well).
DEPS_DIR="$ROOT/.local/robolectric-deps"
mkdir -p "$DEPS_DIR"
fetch_all_jar() {
  local ver="$1"
  local jar="$DEPS_DIR/android-all-instrumented-$ver.jar"
  if [ ! -f "$jar" ]; then
    if ! curl -s -o /dev/null --max-time 3 http://127.0.0.1:18080/central/; then
      (cd ~/workspace/tools && nohup python3 mirror.py > /tmp/mirror.log 2>&1 &)
      sleep 2
    fi
    curl -s --max-time 900 -o "$jar" \
      "http://127.0.0.1:18080/central/org/robolectric/android-all-instrumented/$ver/android-all-instrumented-$ver.jar"
  fi
}
fetch_all_jar "14-robolectric-10818077-i7"
fetch_all_jar "15-robolectric-12650502-i7"

# Compile + dump classpath (producer tasks named explicitly so no
# intermediate on the classpath is stale).
./build.sh :app:compileDebugUnitTestKotlin \
  :app:bundleDebugClassesToRuntimeJar \
  :app:packageDebugUnitTestForUnitTest \
  :app:generateDebugUnitTestConfig \
  -I tools/test-classpath.init.gradle :app:printTestClasspath
CP="$(cat app/build/test-classpath.txt)"

if [ "$#" -gt 0 ]; then
  CLASSES="$@"
else
  TEST_CLASSES_DIR="$ROOT/app/build/tmp/kotlin-classes/debugUnitTest"
  CLASSES="$(cd "$TEST_CLASSES_DIR" && find . -name "*Test.class" \
    ! -name "*\$*" | sed 's|^\./||; s|\.class$||; s|/|.|g' | sort)"
fi
echo "Running: $CLASSES"

# Working dir must be the app module dir (test_config.properties paths
# are module-relative), exactly as in a Gradle test run.
cd "$ROOT/app"
export TMPDIR="$ROOT/.local/tmp"
mkdir -p "$TMPDIR"
"$JAVA" -Xmx1g -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true \
  -Djava.io.tmpdir="$TMPDIR" \
  --add-opens java.base/java.io=ALL-UNNAMED \
  --add-opens java.base/java.lang=ALL-UNNAMED \
  --add-opens java.base/java.lang.invoke=ALL-UNNAMED \
  --add-opens java.base/java.nio=ALL-UNNAMED \
  --add-opens java.base/java.util=ALL-UNNAMED \
  --add-opens java.base/java.util.concurrent=ALL-UNNAMED \
  --add-opens java.base/sun.nio.ch=ALL-UNNAMED \
  -Drobolectric.offline=true \
  -Drobolectric.dependency.dir="$DEPS_DIR" \
  -cp "$CP" org.junit.runner.JUnitCore $CLASSES
