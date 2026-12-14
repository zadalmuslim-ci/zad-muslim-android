#!/usr/bin/env bash
# 2026-12-14 (مقاس · رن 49182560462 و49175054799): الـstep ده كان بيمشي **سطر ورا سطر في `sh -c` مستقل**
# لأن `reactivecircus/android-emulator-runner` بينفّذ `script:` كده بالظبط. فأي متغيّر بيتحط في سطر
# ويُستخدم في اللي بعده بيبقى فاضي (`APKFILE` ⇒ APK_MISSING والـAPK موجود · `PID` ⇒ APP_NOT_RUNNING كدب)،
# وأي `if/for/\` متعدد الأسطر بيتبتر. الحل الجذري: السكربت كله في ملف واحد بيتنفّذ بـshell واحد.
set -uo pipefail
set -uo pipefail
adb install -r out/zad-ciTest-*.apk
mkdir -p out
set +e
GITHUB_SHA="$GITHUB_SHA" WAIT_MS=30000 OUT_TSV=tools/DEVICE_FAULTS.tsv \
  bash tools/gate_faults.sh --all 2>&1 | tee out/device_gates.log
RC=${PIPESTATUS[0]}
set -e
echo "DEVICE_GATES rc=$RC"
grep -E '^GATE_FAULT ' out/device_gates.log || echo "GATE_FAULT: صفر سطر — الأداة ما طلعتش نتيجة (مش PASS)"
if [ "$RC" -eq 2 ]; then
  echo "::error::DEVICE_GATES=INCONCLUSIVE — المحاكي نفسه وقع أو الأداة ما قدرت تقيس. ده مش PASS."
elif [ "$RC" -ne 0 ]; then
  echo "::error::DEVICE_GATES=FAIL — بوابة جهاز ما لقطتش العطل المزروع."
else
  echo "DEVICE_GATES=OK"
fi
exit "$RC"
