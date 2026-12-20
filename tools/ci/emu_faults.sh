#!/usr/bin/env bash
# 2026-12-14 (مقاس · رن 49182560462 و49175054799): الـstep ده كان بيمشي **سطر ورا سطر في `sh -c` مستقل**
# لأن `reactivecircus/android-emulator-runner` بينفّذ `script:` كده بالظبط. فأي متغيّر بيتحط في سطر
# ويُستخدم في اللي بعده بيبقى فاضي (`APKFILE` ⇒ APK_MISSING والـAPK موجود · `PID` ⇒ APP_NOT_RUNNING كدب)،
# وأي `if/for/\` متعدد الأسطر بيتبتر. الحل الجذري: السكربت كله في ملف واحد بيتنفّذ بـshell واحد.
set -uo pipefail
set -uo pipefail
adb install -r out/zad-ciTest-*.apk
SC="${FAULTS:-2}"
if [ "$SC" = "all" ]; then SCARG=--all; else SCARG="$SC"; fi
echo "FAULT run: $SCARG"
GITHUB_SHA="$GITHUB_SHA" WAIT_MS=30000 OUT=out/faults \
  bash tools/emulator_faults.sh "$SCARG"
