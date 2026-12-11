#!/bin/sh
# تشغيل تستات JVM بلا Gradle وبلا Robolectric — سريع وبيشتغل في أي بوكس فيه JDK.
# الاستخدام:  sh tools/jvm_tests.sh [اسم_الكلاس ...]     (الافتراضي: PrayerInstantTest + ScreenModelTest)
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
JAVA_HOME=${JAVA_HOME:-/downloads/toolchain/jdk-17.0.13+11}
KS=$(find "$HOME/.gradle" -name "kotlin-stdlib-1.9*.jar" 2>/dev/null | head -1)
JUNIT=${JUNIT:-/downloads/toolchain/gradle-8.7/lib/junit-4.13.2.jar}
HAMCREST=${HAMCREST:-/downloads/toolchain/gradle-8.7/lib/hamcrest-core-1.3.jar}
# Compose runtime (Snapshot) و android.jar — تستات بتمس Snapshot.withMutableSnapshot محتاجاهم.
CRT="$ROOT/app/build/tmp/crt/classes.jar"
if [ ! -f "$CRT" ]; then
  AAR=$(find "$HOME/.gradle" -path "*runtime-android/1.7.0*" -name "runtime-release.aar" 2>/dev/null | head -1)
  [ -z "$AAR" ] && AAR=$(find "$HOME/.gradle" -name "runtime-release.aar" 2>/dev/null | head -1)
  if [ -n "$AAR" ]; then mkdir -p "$ROOT/app/build/tmp/crt"; (cd "$ROOT/app/build/tmp/crt" && unzip -o -q "$AAR" classes.jar); fi
fi
AJ=$(ls "${ANDROID_HOME:-/downloads/android-sdk}"/platforms/*/android.jar 2>/dev/null | head -1)
COLL=$(find "$HOME/.gradle" -name "collection-jvm-*.jar" 2>/dev/null | head -1)
CP="$ROOT/app/build/tmp/kotlin-classes/debug:$ROOT/app/build/tmp/kotlin-classes/debugUnitTest:$ROOT/core/build/classes/kotlin/main:$ROOT/zpk/build/classes/kotlin/main:$KS:$JUNIT:$HAMCREST:$CRT:$AJ:$COLL"
cd "$ROOT/app"
for t in "$@"; do
  echo "== $t"
  "$JAVA_HOME/bin/java" -cp "$CP" org.junit.runner.JUnitCore "com.zadmuslim.app2.$t" | tail -4
done
