#!/usr/bin/env bash
# 2026-12-14 (مقاس · رن 49182560462 و49175054799): الـstep ده كان بيمشي **سطر ورا سطر في `sh -c` مستقل**
# لأن `reactivecircus/android-emulator-runner` بينفّذ `script:` كده بالظبط. فأي متغيّر بيتحط في سطر
# ويُستخدم في اللي بعده بيبقى فاضي (`APKFILE` ⇒ APK_MISSING والـAPK موجود · `PID` ⇒ APP_NOT_RUNNING كدب)،
# وأي `if/for/\` متعدد الأسطر بيتبتر. الحل الجذري: السكربت كله في ملف واحد بيتنفّذ بـshell واحد.
set -uo pipefail
set -x
adb install -r app/build/outputs/apk/ciTest/*.apk
adb install -r app/build/outputs/apk/androidTest/ciTest/*.apk
adb shell am instrument -w -e class com.zadmuslim.app2.MotionPerfTest \
  com.zadmuslim.app2.test/androidx.test.runner.AndroidJUnitRunner | tee instrument.txt
# جهاز ما قاسش = A7 مش مقيسة، وده مش نجاح: الملف لازم ينزل أو الرن يفشل.
if ! adb pull /sdcard/Android/data/$APP_ID/files/motion.tsv motion.tsv; then
  echo "::error::NO motion.tsv على الجهاز — القياس مش حاصل، مش نجاح"
  exit 1
fi
echo "--- motion.tsv ---"; cat motion.tsv
python3 tools/motion_publish.py motion.tsv --device | tee publish.txt
echo "--- RESULTS/motion.json ---"; cat RESULTS/motion.json
# A7 بتقرا motion.json (كانت بتقرا perf.json بس) — والـratchet بيمسك أي تراجع.
python3 tools/apple8.py . --ratchet
