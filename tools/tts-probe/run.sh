#!/usr/bin/env bash
set -euo pipefail
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
sdk=${ANDROID_HOME:?}
platform="$sdk/platforms/android-35/android.jar"
bt="$sdk/build-tools/35.0.0"
mkdir "$work/classes" "$work/dex"
javac --release 8 -cp "$platform" -d "$work/classes" tools/tts-probe/Probe.java
jar cf "$work/classes.jar" -C "$work/classes" .
"$bt/d8" --min-api 33 --lib "$platform" --output "$work/dex" "$work/classes.jar"
"$bt/aapt2" link -I "$platform" --manifest tools/tts-probe/AndroidManifest.xml -o "$work/probe.apk"
zip -q -j "$work/probe.apk" "$work/dex/classes.dex"
keytool -genkeypair -keystore "$work/probe.keystore" -storepass probe-only -keypass probe-only -alias probe -keyalg RSA -validity 2 -dname 'CN=TTS disposable diagnostic'
"$bt/apksigner" sign --ks "$work/probe.keystore" --ks-pass pass:probe-only "$work/probe.apk"
adb install "$work/probe.apk"
adb shell getprop ro.build.version.sdk | tee tts-probe.log
adb shell am instrument -w local.ttsprobe/.Probe | tee -a tts-probe.log
grep -q 'INSTRUMENTATION_CODE: -1' tts-probe.log
