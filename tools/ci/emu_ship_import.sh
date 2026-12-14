#!/usr/bin/env bash
# 2026-12-14 (مقاس · رن 49182560462 و49175054799): الـstep ده كان بيمشي **سطر ورا سطر في `sh -c` مستقل**
# لأن `reactivecircus/android-emulator-runner` بينفّذ `script:` كده بالظبط. فأي متغيّر بيتحط في سطر
# ويُستخدم في اللي بعده بيبقى فاضي (`APKFILE` ⇒ APK_MISSING والـAPK موجود · `PID` ⇒ APP_NOT_RUNNING كدب)،
# وأي `if/for/\` متعدد الأسطر بيتبتر. الحل الجذري: السكربت كله في ملف واحد بيتنفّذ بـshell واحد.
set -uo pipefail
set -uo pipefail
mkdir -p shots
adb shell settings put global window_animation_scale 0
adb install -r -t out/app-ship.apk || { echo "::error::SHIP_INSTALL_FAILED"; exit 1; }
adb install -r -t out/app-ship-androidTest.apk || { echo "::error::TEST_APK_INSTALL_FAILED"; exit 1; }
adb push out/zad_corpus.pack /sdcard/Download/zad_corpus.pack
adb shell ls -l /sdcard/Download/zad_corpus.pack
adb logcat -c || true
adb shell am start -W -n "$APP_ID/.MainActivity" | tee start.txt
sleep 20
adb exec-out screencap -p > shots/01_first_open.png || echo "::warning::SCREENCAP_1_FAIL"
PID="$(adb shell pidof "$APP_ID" | tr -d '\r')"; echo "PID_AFTER_20S=[$PID]"
[ -n "$PID" ] || { echo "::error::APP_NOT_RUNNING_AFTER_20S"; adb logcat -d -b crash | tail -40; }
adb exec-out screencap -p > shots/02_import_screen.png || echo "::warning::SCREENCAP_2_FAIL"
adb shell am instrument -w -r -e packPath /sdcard/Download/zad_corpus.pack \
  -e class com.zadmuslim.app2.ShipCorpusSmokeTest \
  "$APP_ID.test/androidx.test.runner.AndroidJUnitRunner" > smoke.txt 2>&1
echo "SMOKE_EXIT=$?"
tail -40 smoke.txt
adb exec-out screencap -p > shots/03_library.png || echo "::warning::SCREENCAP_3_FAIL"
adb shell dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity' > resumed.txt || true
adb logcat -d -b crash > crash.txt 2>/dev/null || true
echo "SHOTS=$(ls shots/*.png 2>/dev/null | wc -l)"
