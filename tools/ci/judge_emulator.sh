#!/usr/bin/env bash
# judge — دليل الجهاز: تثبيت، فتح، لقطة، logcat. سكربت واحد لأن
# `reactivecircus/android-emulator-runner` بينفّذ `script:` سطر ورا سطر في `sh -c` مستقل.
set -uo pipefail

APP_ID=com.zadmuslim.app2
OUT=judge-out
mkdir -p "$OUT"

if [ ! -s out/app-ciTest.apk ]; then
  echo "::error::APK_MISSING — اللي في out:"
  ls -l out 2>/dev/null || true
  exit 1
fi
echo "APK=out/app-ciTest.apk bytes=$(wc -c < out/app-ciTest.apk)"

adb install -r -t out/app-ciTest.apk || { adb kill-server; adb start-server; adb wait-for-device; adb install -r -t out/app-ciTest.apk; }
adb shell pm list packages | grep -F "$APP_ID" > "$OUT/installed.txt" || true
grep -qF "package:$APP_ID" "$OUT/installed.txt" || { echo "::error::NOT_INSTALLED"; exit 1; }

adb logcat -c || true
adb shell am force-stop "$APP_ID" || true
adb shell am start -W -n "$APP_ID/.MainActivity" | tee "$OUT/start.txt"

sleep 20
PID="$(adb shell pidof "$APP_ID" | tr -d '\r')"
echo "PID_AFTER_20S=[$PID]"
if [ -z "$PID" ]; then
  echo "::error::APP_NOT_RUNNING_AFTER_20S"
  adb logcat -d -b crash | tail -60 || true
fi

adb exec-out screencap -p > "$OUT/judge.png" || true
echo "SCREENSHOT_BYTES=$(wc -c < "$OUT/judge.png" 2>/dev/null || echo 0)"
adb logcat -d > "$OUT/logcat.txt" || true
adb shell dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity' | tee "$OUT/resumed.txt" || true
echo "JUDGE_DEVICE_DONE"
