#!/usr/bin/env bash
# 2026-12-13 — سكربت المحاكي، مستقل في ملف لأن `reactivecircus/android-emulator-runner@v2`
# **بينفّذ كل سطر من `script:` في شل منفصل** (`/usr/bin/sh -c <سطر>`).
#
# القياس اللي ولّد الملف (job 151035194138 · run 49099837571 · كوميت 29875bae):
#   10:52:07.072  [command]/usr/bin/sh -c APK=out/app-ship.apk; [ -s "$APK" ] || APK=out/app-ciTest.apk
#   10:52:07.079  [command]/usr/bin/sh -c [ -s "$APK" ] || { echo "::error::APK_MISSING"; ls -l out; exit 1; }
#   10:52:07.084  ##[error]APK_MISSING
#   10:52:07.094  -rw-r--r-- 1 runner runner 359842118 Dec 13 10:51 app-ship.apk
# المتغير `APK` اتظبط في شل، واتقرا في شل تاني ⇒ فاضي ⇒ `[ -s "" ]` كاذب ⇒ APK_MISSING
# والملف موجود. ونفس السبب كان بيكسر `for t in 15 30 60; do … done` (كل سطر في شل لوحده).
# الحل: السكربت كله في ملف واحد، والـworkflow بينده سطر واحد: `bash tools/emulator_smoke.sh`.
#
# الاستخدام:  bash tools/emulator_smoke.sh [APK]
# بيطبع سطر ARGS أول حاجة (قاعدة الشغل: أي سكربت بيتنده من workflow يطبع اللي وصله).
# كل حالة «مش مقاسة» بتخرج بكود غير صفري: مفيش APK · التطبيق مش شغّال · صفر لقطة.
set -uo pipefail

APP_ID="${APP_ID:-com.zadmuslim.app2}"
WANT="${1:-}"
echo "ARGS: APK_ARG=[$WANT] APP_ID=[$APP_ID] PWD=[$PWD]"

# ---- اختيار الـAPK: الأولوية للـship، وبعدها ciTest، وبعدها أي APK في out/ ----
APK=""
if [ -n "$WANT" ] && [ -s "$WANT" ]; then
  APK="$WANT"
else
  for c in out/app-ship.apk out/app-ciTest.apk; do
    if [ -s "$c" ]; then APK="$c"; break; fi
  done
fi
if [ -z "$APK" ]; then
  APK="$(ls -1 out/*.apk 2>/dev/null | head -1)"
fi
if [ -z "$APK" ] || [ ! -s "$APK" ]; then
  echo "::error::APK_MISSING — مفيش APK صالح في out/"
  ls -l out 2>&1 || true
  find app/build/outputs/apk -name '*.apk' 2>&1 || true
  exit 1
fi
echo "INSTALL_APK=$APK bytes=$(wc -c < "$APK")"

# ---- التركيب: محاولة، وبعدها إعادة تشغيل adb مرة واحدة ----
if ! adb install -r -t "$APK"; then
  echo "ADB_INSTALL retry: kill-server + wait-for-device"
  adb kill-server || true
  adb start-server || true
  adb wait-for-device || true
  if ! adb install -r -t "$APK"; then
    echo "::error::ADB_INSTALL_FAILED apk=$APK bytes=$(wc -c < "$APK")"
    exit 1
  fi
fi

adb shell pm grant "$APP_ID" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true
adb shell am start -W -n "$APP_ID/.MainActivity" | tee start.txt
sleep 15

PID="$(adb shell pidof "$APP_ID" | tr -d '\r')"
echo "PID_AFTER_15S=[$PID]"

if ! adb exec-out screencap -p > home.png; then
  echo "::error::SCREENCAP_FAIL"
  SCREEN_OK=0
else
  SCREEN_OK=1
fi
ls -l home.png
adb shell cat /proc/meminfo | head -3

# 2026-12-13: فرضية main = قتل LMK عند تحميل الكوربس. بناخد عيّنات رام قبل أي قتل،
# وبنسأل الـkernel نفسه مين قتل العملية، بدل ما نخمّن من crash buffer فاضي.
for t in 15 30 60; do
  sleep "$t"
  P="$(adb shell pidof "$APP_ID" | tr -d '\r')"
  echo "SAMPLE+${t}s PID=[$P]"
  if [ -n "$P" ]; then
    adb shell dumpsys meminfo "$APP_ID" | grep -E 'TOTAL PSS|TOTAL RSS|Native Heap|Dalvik Heap' | head -4
  fi
done

adb exec-out screencap -p > home_late.png || true
echo "== kill evidence =="
adb logcat -d -b all | grep -iE 'lmkd|lowmemory|am_kill|Killing|ANR in|Process .* has died' | tail -25 || true
adb shell dumpsys activity processes | grep -E "$APP_ID" | head -6 || true
adb logcat -d -b crash > crash.txt 2>/dev/null || true
adb logcat -d > logcat.txt 2>/dev/null || true
adb shell getprop ro.build.version.sdk > sdk.txt 2>/dev/null || true
adb shell dumpsys activity processes | grep -E "$APP_ID|ProcessRecord" > procs.txt 2>/dev/null || true
grep -nE 'BOOT_LOOP|SafeMode|FATAL|AndroidRuntime|ZadApp|BootCounter' logcat.txt | tail -40 || true

# ---- الحكم: كل حالة مش مقاسة بتفشل، وباسمها ----
rc=0
if [ "$SCREEN_OK" -ne 1 ] || [ ! -s home.png ]; then
  echo "::error::SCREENSHOT_MISSING — مفيش home.png، الصورة هي المخرج الوحيد للخطوة"
  rc=1
fi
if [ -z "$PID" ]; then
  echo "::error::APP_NOT_RUNNING_AFTER_15S — التطبيق مات خلال ١٥ ثانية من الفتح"
  adb logcat -d -b crash | tail -40 || true
  rc=1
fi
echo "SMOKE_EXIT=$rc"
exit "$rc"
