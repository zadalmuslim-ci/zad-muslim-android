#!/usr/bin/env bash
# 2026-12-14 (مقاس · رن 49182560462 و49175054799): الـstep ده كان بيمشي **سطر ورا سطر في `sh -c` مستقل**
# لأن `reactivecircus/android-emulator-runner` بينفّذ `script:` كده بالظبط. فأي متغيّر بيتحط في سطر
# ويُستخدم في اللي بعده بيبقى فاضي (`APKFILE` ⇒ APK_MISSING والـAPK موجود · `PID` ⇒ APP_NOT_RUNNING كدب)،
# وأي `if/for/\` متعدد الأسطر بيتبتر. الحل الجذري: السكربت كله في ملف واحد بيتنفّذ بـshell واحد.
set -uo pipefail
set -uo pipefail
# 2026-12-14 (مقاس · رن 49182560462): المحاكي قلع (`Emulator booted.` 00:13:33) والـAPK موجود
# (`out/app-ciTest.apk` = 454,805,176 بايت) — والخطوة قالت APK_MISSING. السبب: الـaction بينفّذ
# كل سطر في `sh -c` مستقل، فـ`APKFILE` ما بيعيشش للسطر اللي بعده و`[ -s "" ]` بترجع خطأ.
# نفس عيب smoke خطوة ١١. الحل: المسار بالحرف في كل سطر، والفحص والطباعة في سطر واحد.
[ -s out/app-ciTest.apk ] || { echo "::error::APK_MISSING — اللي في out:"; ls -l out; exit 1; }
echo "APK=out/app-ciTest.apk bytes=$(wc -c < out/app-ciTest.apk)"
adb install -r -t out/app-ciTest.apk || { adb kill-server; adb start-server; adb wait-for-device; adb install -r -t out/app-ciTest.apk; }
adb shell pm list packages | grep -F "$APP_ID" > installed.txt || true
grep -qF "package:$APP_ID" installed.txt || { echo "::error::NOT_INSTALLED"; exit 1; }
adb logcat -c || true
adb shell am force-stop "$APP_ID"
adb shell am start -W -n "$APP_ID/.MainActivity" | tee start.txt
sleep 20
PID="$(adb shell pidof "$APP_ID" | tr -d '\r')"; echo "PID_AFTER_20S=[$PID]"
[ -n "$PID" ] || { echo "::error::APP_NOT_RUNNING_AFTER_20S"; adb logcat -d -b crash | tail -40; }
adb shell dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity' | tee resumed.txt || true
grep -qF "$APP_ID" resumed.txt || echo "::error::NOT_IN_FOREGROUND"
mkdir -p screens
adb exec-out screencap -p > screens/fast-lane-open.png || echo "::error::SCREENCAP_FAIL"
ls -l screens/fast-lane-open.png || true
echo "FAST_LANE=done"
