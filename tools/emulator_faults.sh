#!/usr/bin/env bash
# © زاد المسلم · 2026
# سيناريوهات كسر على محاكي حقيقي — الطبقة الثامنة (2026-12-12).
#
# ⚠️ **حالة التسليم: غير منفّذة.** الكاتب ماعندوش adb/emulator/gradle. التنفيذ على CI
#    (`reactivecircus/android-emulator-runner` فى `.github/workflows/emulator.yml`) أو على جهاز وكيل الريبو.
#
# قاعدة القبول (قرار المالك): **السيناريو يفشل لو العطل المزروع ما اتلقطش.**
# وانهيار الأداة مش دليل على التطبيق: لو المحاكي نفسه وقع ⇒ **INCONCLUSIVE** مسمّاة،
# **مش PASS ومش FAIL صامت**، وما بتتحسبش نجاح فى أى عدّاد.
#
# السطور المطبوعة:
#   FAULT_MEASURED scenario=<n> detected=<0|1|INCONCLUSIVE> ms=<n> dataloss=<0|1> sha=<commit> note=<...>
# أكواد الخروج: 0 = العطل اتلقط · 1 = ما اتلقطش (FAIL) · 2 = INCONCLUSIVE
#
# الاستخدام: tools/emulator_faults.sh <1..5>
#  ١ kill -9 فى نص الإقلاع   ٢ ملف محتوى تالف   ٣ ضغط رام حقيقي
#  ٤ حلقة إقلاع (٣ قتلات)    ٥ صلاحية مرفوضة
set -uo pipefail

PKG="${PKG:-com.zadmuslim.app2}"
ACT="${ACT:-$PKG/.MainActivity}"
SHA="${GITHUB_SHA:-$(git rev-parse --short HEAD 2>/dev/null || echo unknown)}"
WAIT_MS="${WAIT_MS:-25000}"
SC="${1:-}"

CUR_SC=""
# الفشل بيطلع سطر FAULT_MEASURED detected=0 كمان — عشان الملف المجموع يبقى كامل،
# مش سطور PASS بس. السطر بيفضل مسمّى بالسيناريو.
fail() {
  echo "FAULT: FAIL — $*"
  [ -n "$CUR_SC" ] && echo "FAULT_MEASURED scenario=$CUR_SC detected=0 ms=0 dataloss=0 sha=$SHA note=FAIL"
  exit 1
}
now_ms() { date +%s%3N; }

# الجهاز نفسه لسه عايش؟ لو وقع، النتيجة INCONCLUSIVE مش FAIL.
device_alive() { adb get-state >/dev/null 2>&1; }
inconclusive() {  # $1=scenario $2=ms $3=note
  echo "FAULT_MEASURED scenario=$1 detected=INCONCLUSIVE ms=$2 dataloss=0 sha=$SHA note=$3"
  exit 2
}

log_read() {
  adb shell run-as "$PKG" cat files/errors.log 2>/dev/null \
    || adb shell cat "/data/data/$PKG/files/errors.log" 2>/dev/null
}
log_clear() {
  adb shell run-as "$PKG" rm -f files/errors.log 2>/dev/null \
    || adb shell rm -f "/data/data/$PKG/files/errors.log" 2>/dev/null
}
state_size() {
  adb shell run-as "$PKG" stat -c %s files/state 2>/dev/null \
    || adb shell stat -c %s "/data/data/$PKG/files/state" 2>/dev/null \
    || echo 0
}
in_data() { adb shell run-as "$PKG" sh -c "$1" 2>/dev/null || adb shell su 0 sh -c "cd /data/data/$PKG && $1" 2>/dev/null; }

launch() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell am start -W -n "$ACT" >/dev/null 2>&1
}

# الشاشة الرئيسية = **شرط بنيوى**: الحزمة هى mResumedActivity.
# النص («جارٍ التحميل» اختفت) شرط إضافى مش أساسى — النص بيعفّن، والـdumpsys لأ.
resumed() {
  adb shell dumpsys activity activities 2>/dev/null \
    | grep -E 'mResumedActivity' | grep -q "$PKG"
}
wait_home() {
  local t0 dump; t0=$(now_ms)
  while :; do
    device_alive || return 2
    if resumed; then
      dump=$(adb shell uiautomator dump /dev/tty 2>/dev/null)
      # الشرط الإضافى: لو النص موجود، لسه بتحمّل. لو النص اتغيّر مستقبلًا، الشرط البنيوى لوحده بيمنع التعدية الغلط.
      if ! echo "$dump" | grep -q "جارٍ التحميل"; then
        echo $(( $(now_ms) - t0 )); return 0
      fi
    fi
    [ $(( $(now_ms) - t0 )) -gt "$WAIT_MS" ] && return 1
    sleep 0.5
  done
}

wait_log() {  # $1 = نمط grep -E
  local pat="$1" t0; t0=$(now_ms)
  while :; do
    device_alive || return 2
    log_read | grep -Eq "$pat" && { echo $(( $(now_ms) - t0 )); return 0; }
    [ $(( $(now_ms) - t0 )) -gt "$WAIT_MS" ] && return 1
    sleep 0.5
  done
}

report() { echo "FAULT_MEASURED scenario=$1 detected=$2 ms=$3 dataloss=$4 sha=$SHA note=$5"; }

s1() {  # إغلاق مفاجئ فى نص الإقلاع
  CUR_SC=1
  local before after ms rc; before=$(state_size)
  launch; sleep 0.4
  local pid; pid=$(adb shell pidof "$PKG" | tr -d '\r')
  [ -z "$pid" ] && fail "s1: مفيش عملية بعد الإطلاق — الإطلاق نفسه فشل"
  adb shell kill -9 "$pid" >/dev/null 2>&1 || adb shell su 0 kill -9 "$pid" >/dev/null 2>&1
  sleep 1
  ms=$(wait_home); rc=$?
  [ "$rc" = 2 ] && inconclusive 1 0 "المحاكي وقع بعد kill -9"
  [ "$rc" = 1 ] && fail "s1: التطبيق ما رجعش للشاشة الرئيسية بعد kill -9"
  after=$(state_size)
  report 1 1 "$ms" "$([ "$before" = "$after" ] && echo 0 || echo 1)" "kill-9 pid=$pid"
}

s2() {  # ملف محتوى تالف
  CUR_SC=2
  log_clear
  in_data "dd if=/dev/zero of=data/quran.js bs=1 count=64 seek=1024 conv=notrunc" >/dev/null \
    || fail "s2: مش قادر أخرّب data/quran.js"
  launch
  local ms rc; ms=$(wait_log "HEALED_FROM="); rc=$?
  [ "$rc" = 2 ] && inconclusive 2 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "s2: خرّبت quran.js ومفيش HEALED_FROM — العطل ما اتلقطش"
  report 2 1 "$ms" 0 "$(log_read | grep -m1 -o 'HEALED_FROM=[a-z_]*' | tr -d '\r')"
}

s3() {  # ضغط رام حقيقي: عملية بتاكل رام لحد ما النظام يبدأ يقتل
  CUR_SC=3
  local hog='v=$(head -c 300000000 /dev/zero | tr "\0" x); sleep 45'
  adb shell "sh -c '$hog'" >/dev/null 2>&1 &
  local hp=$!
  sleep 3
  adb shell am kill-all >/dev/null 2>&1
  launch
  local ms rc; ms=$(wait_home); rc=$?
  kill "$hp" 2>/dev/null
  adb shell "pkill -f 'head -c 300000000' " >/dev/null 2>&1
  [ "$rc" = 2 ] && inconclusive 3 0 "المحاكي وقع تحت ضغط الرام — مش دليل على التطبيق"
  [ "$rc" = 1 ] && fail "s3: التطبيق ما وصلش الرئيسية تحت ضغط رام حقيقي"
  report 3 1 "$ms" 0 "ram-hog 300MB + am kill-all"
}

s4() {  # حلقة إقلاع: ٣ قتلات فى أول ثانيتين من كل إطلاق
  CUR_SC=4
  log_clear
  local i pid
  for i in 1 2 3; do
    adb shell am start -n "$ACT" >/dev/null 2>&1
    sleep 0.6
    pid=$(adb shell pidof "$PKG" | tr -d '\r')
    [ -n "$pid" ] && { adb shell kill -9 "$pid" >/dev/null 2>&1 || adb shell su 0 kill -9 "$pid" >/dev/null 2>&1; }
    device_alive || inconclusive 4 0 "المحاكي وقع أثناء حلقة الإقلاع"
  done
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  launch
  local ms rc; ms=$(wait_log "BOOT_LOOP|SAFEMODE"); rc=$?
  [ "$rc" = 2 ] && inconclusive 4 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "s4: ٣ قتلات ورا بعض ومفيش BOOT_LOOP/SAFEMODE — عدّاد الإقلاع ما اشتغلش"
  report 4 1 "$ms" 0 "$(log_read | grep -m1 -o 'BOOT_LOOP [0-9]*' | tr -d '\r')"
}

s5() {  # صلاحية مرفوضة
  CUR_SC=5
  log_clear
  in_data "chmod 000 data/quran.js" >/dev/null || fail "s5: مش قادر أغيّر صلاحية data/quran.js"
  launch
  local ms rc; ms=$(wait_log "HEALED_FROM=|SAFEMODE|ESSENTIAL_PIN_MISMATCH"); rc=$?
  in_data "chmod 644 data/quran.js" >/dev/null
  [ "$rc" = 2 ] && inconclusive 5 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "s5: صلاحية مقفولة وما اتلقطتش"
  report 5 1 "$ms" 0 "chmod-000"
}

# --- بوابة البيئة: مفيش أدوات ⇒ فشل مسمّى، مش تخطى صامت ---
command -v adb >/dev/null || fail "مفيش adb فى البيئة — السيناريو ما اتنفّذش"
adb get-state >/dev/null 2>&1 || fail "مفيش جهاز/محاكي متصل"
adb shell pm list packages 2>/dev/null | grep -q "$PKG" || fail "التطبيق $PKG مش متسطّب"

run_one() {
  case "$1" in
    1) s1 ;;
    2) s2 ;;
    3) s3 ;;
    4) s4 ;;
    5) s5 ;;
    *) fail "سيناريو غير معروف: $1" ;;
  esac
}

# الرن كله: الخمسة، والملف المجموع، وقاعدة «أكتر من INCONCLUSIVE واحد ⇒ الرن غير صالح».
all() {
  local out="${OUT:-out/faults}" inc=0 rc=0 code n
  mkdir -p "$out"
  : > "$out/FAULT_MEASURED.txt"
  for n in 1 2 3 4 5; do
    ( run_one "$n" ) > "$out/scenario-$n.txt" 2>&1
    code=$?
    cat "$out/scenario-$n.txt"
    grep '^FAULT_MEASURED' "$out/scenario-$n.txt" >> "$out/FAULT_MEASURED.txt" 2>/dev/null
    [ "$code" = 1 ] && rc=1
    [ "$code" = 2 ] && inc=$((inc + 1))
  done
  echo "# inconclusive=$inc من ٥" >> "$out/FAULT_MEASURED.txt"
  # قاعدة المالك: أكتر من واحد ⇒ الرن كله غير صالح، عشان ما نتعوّدش عليه كوضع عادى.
  if [ "$inc" -gt 1 ]; then
    echo "RUN_INVALID inconclusive=$inc" | tee -a "$out/FAULT_MEASURED.txt"
    rc=1
  fi
  return $rc
}

if [ "$SC" = "--all" ]; then
  all
  exit $?
fi
run_one "$SC"
