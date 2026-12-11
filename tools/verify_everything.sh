#!/usr/bin/env bash
# زاد المسلم — أمر واحد للتحقق الكامل.
# يشغّل: كل تستات الوحدة · كل تستات الجهاز/المحاكي لو موجود · البوابات · تقرير واحد.
# الاستخدام:  bash tools/verify_everything.sh [--avd NAME]
set -u
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
OUT="$ROOT/build/verify_report.txt"; mkdir -p "$ROOT/build"; : > "$OUT"
say(){ printf '%s\n' "$*" | tee -a "$OUT"; }
FAIL=0

say "== زاد المسلم — تحقق كامل: $(date -Is) =="

# 1) الأدوات
JAVA_HOME="${JAVA_HOME:-}"; ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
command -v java >/dev/null || { say "FATAL: java مش موجود"; exit 2; }
GRADLE="$(command -v gradle || true)"
[ -z "$GRADLE" ] && [ -x "$ROOT/gradlew" ] && GRADLE="$ROOT/gradlew"
[ -z "$GRADLE" ] && { say "FATAL: مفيش gradle ولا gradlew"; exit 2; }
say "java: $(java -version 2>&1 | head -1) · gradle: $GRADLE · sdk: ${ANDROID_HOME:-غير مضبوط}"

# 2) البوابات
if [ -f tools/gates.py ]; then
  if python3 tools/gates.py . >>"$OUT" 2>&1; then say "GATES: PASS"; else say "GATES: FAIL"; FAIL=1; fi
fi

# 3) تستات الوحدة
if "$GRADLE" --offline :app:testDebugUnitTest --console=plain >>"$OUT" 2>&1; then
  say "UNIT: PASS"
else
  say "UNIT: FAIL"; FAIL=1
fi
python3 - "$ROOT" <<'PY' >>"$OUT" 2>&1 || true
import glob,sys,xml.etree.ElementTree as ET
root=sys.argv[1]; t=f=s=0
for p in glob.glob(root+"/app/build/test-results/testDebugUnitTest/*.xml"):
    r=ET.parse(p).getroot(); t+=int(r.get("tests",0)); f+=int(r.get("failures",0))+int(r.get("errors",0)); s+=int(r.get("skipped",0))
print(f"UNIT_RESULTS: tests={t} failed={f} skipped={s}")
PY

# 4) محاكي/جهاز
ADB="${ANDROID_HOME:-}/platform-tools/adb"
AVD=""
while [ $# -gt 0 ]; do case "$1" in --avd) AVD="${2:-}"; shift 2;; *) shift;; esac; done
if [ -n "$AVD" ] && [ -x "${ANDROID_HOME:-}/emulator/emulator" ]; then
  say "بدء المحاكي $AVD (headless)…"
  "${ANDROID_HOME}/emulator/emulator" -avd "$AVD" -no-window -no-audio -no-snapshot -gpu swiftshader_indirect >>"$OUT" 2>&1 &
  for i in $(seq 1 60); do
    [ -x "$ADB" ] && [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 5
  done
fi
if [ -x "$ADB" ] && [ -n "$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1; exit}')" ]; then
  say "جهاز متصل: $("$ADB" shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')"
  if "$GRADLE" --offline :app:connectedDebugAndroidTest --console=plain >>"$OUT" 2>&1; then say "DEVICE: PASS"; else say "DEVICE: FAIL"; FAIL=1; fi
else
  say "DEVICE: SKIPPED — مفيش محاكي ولا جهاز متصل (شغّل بـ--avd NAME على جهاز فيه تسريع افتراضي)"
fi

say "== الخلاصة: $([ $FAIL -eq 0 ] && echo PASS || echo FAIL) · التقرير الكامل: $OUT =="
exit $FAIL
