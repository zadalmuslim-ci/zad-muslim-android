#!/usr/bin/env bash
# © زاد المسلم · 2026
# أدلة الجهاز للبوابات النصية — الطبقة التاسعة (2026-12-12).
#
# المشكلة اللي الملف ده بيحلها: ٧٣ بوابة من ١٢٠ بتقيس **نص** مش سلوك. الملف ده بيحوّل
# سبعة منهم (G11 · G113 · G24 · G13 · G16 · G62 · G59) لقياس سلوك حقيقي على محاكي:
# بيزرع عطل، وبيشوف الأثر اللي المستخدم أو السجل بيشوفه.
#
# ⚠️ **حالة التسليم: غير منفّذة محليًا.** الكاتب ماعندوش adb/emulator/gradle.
#    التنفيذ على CI (`.github/workflows/emulator.yml`) أو على جهاز وكيل الريبو.
#
# قاعدة القبول: **السيناريو يفشل لو العطل المزروع ما اتلقطش.** وانهيار المحاكي مش دليل
# على التطبيق: لو المحاكي نفسه وقع ⇒ **INCONCLUSIVE** مسمّاة، مش PASS ومش FAIL صامت.
#
# السطور المطبوعة (كل سطر بوابة واحدة):
#   GATE_FAULT gate=G11 detected=<0|1|INCONCLUSIVE> sha=<short-sha> ms=<n> note=<...>
# أكواد الخروج: 0 = كل الأعطال اتلقطت · 1 = واحد على الأقل ما اتلقطش · 2 = غير حاسم
#
# الاستخدام:
#   tools/gate_faults.sh --all          # الستة، ويكتب tools/DEVICE_FAULTS.tsv
#   tools/gate_faults.sh 3              # سيناريو واحد
#   tools/gate_faults.sh --clean        # يمسح الأدلة القديمة
set -uo pipefail

PKG="${PKG:-com.zadmuslim.app2}"
ACT="${ACT:-$PKG/.MainActivity}"
SHA="${GITHUB_SHA:-$(git rev-parse --short HEAD 2>/dev/null || echo unknown)}"
WAIT_MS="${WAIT_MS:-30000}"
OUT_TSV="${OUT_TSV:-tools/DEVICE_FAULTS.tsv}"
SC="${1:-}"

CUR_GATES=()
now_ms() { date +%s%3N; }
device_alive() { adb get-state >/dev/null 2>&1; }
inconclusive() {  # $1=ms $2=note
  local g; for g in "${CUR_GATES[@]}"; do
    echo "GATE_FAULT gate=$g detected=INCONCLUSIVE sha=$SHA ms=$1 note=$2"
  done
  exit 2
}
fail() {  # $1=note
  local g; for g in "${CUR_GATES[@]}"; do
    echo "GATE_FAULT gate=$g detected=0 sha=$SHA ms=0 note=$1"
  done
  echo "GATE_FAULTS: FAIL — $*" >&2
  exit 1
}
ok() {  # $1=gate $2=ms $3=note
  echo "GATE_FAULT gate=$1 detected=1 sha=$SHA ms=$2 note=$3"
}

log_read() {
  adb shell run-as "$PKG" cat files/errors.log 2>/dev/null \
    || adb shell cat "/data/data/$PKG/files/errors.log" 2>/dev/null
}
log_clear() {
  adb shell run-as "$PKG" rm -f files/errors.log 2>/dev/null \
    || adb shell rm -f "/data/data/$PKG/files/errors.log" 2>/dev/null
}
in_data() { adb shell run-as "$PKG" sh -c "$1" 2>/dev/null || adb shell su 0 sh -c "cd /data/data/$PKG && $1" 2>/dev/null; }
launch() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell am start -W -n "$ACT" >/dev/null 2>&1
}
resumed() {
  adb shell dumpsys activity activities 2>/dev/null | grep -E 'mResumedActivity' | grep -q "$PKG"
}

# 2026-12-12: dump عبر ملف مش /dev/tty (أضمن على أندرويد الحديث)، ومطابقة **أنماط متعددة**:
# النص العربي المهرَّب مش مضمون، فبنقبل النص أو نص الزرار أو testTag. والفشل بيطبع مقتطف
# من الـdump عشان يتشخّص بدل ما يبقى لغز.
dump_ui() {
  adb shell uiautomator dump /sdcard/zad_ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/zad_ui.xml 2>/dev/null | tr -d '\r'
}
wait_text_any() {  # $@ = أنماط grep
  local pats=("$@") t0 d p; t0=$(now_ms)
  while :; do
    device_alive || return 2
    d=$(dump_ui)
    for p in "${pats[@]}"; do
      echo "$d" | grep -q -- "$p" && { echo $(( $(now_ms) - t0 )); return 0; }
    done
    [ $(( $(now_ms) - t0 )) -gt "$WAIT_MS" ] && { printf '%s' "${d:0:400}" >&2; return 1; }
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
wait_home() {
  local t0; t0=$(now_ms)
  while :; do
    device_alive || return 2
    resumed && { echo $(( $(now_ms) - t0 )); return 0; }
    [ $(( $(now_ms) - t0 )) -gt "$WAIT_MS" ] && return 1
    sleep 0.5
  done
}

# باك مصنوع على الهوست ثم مدفوع للجهاز. $1=اسم الملف $2=وضع (empty|badpin)
make_pack() {
  python3 - "$1" "$2" <<'PY'
import io, sys, zipfile, hashlib
path, mode = sys.argv[1], sys.argv[2]
man = b"" if mode == "empty" else "deadbeef 1 x.js\n".encode()
body = b"x"
with zipfile.ZipFile(path, "w", zipfile.ZIP_STORED) as z:
    z.writestr("manifest", man)
    z.writestr("x.js", body)
PY
}
push_pack() {  # $1=host path $2=name on device
  adb push "$1" /data/local/tmp/"$2" >/dev/null 2>&1 || return 1
  in_data "cp /data/local/tmp/$2 data/$2 && chmod 644 data/$2" >/dev/null || return 1
}

# ---------------------------------------------------------------- السيناريوهات

# S1: G11 + G113 — عطل واحد، أثرين: شاشة إعادة المحاولة + سطر في السجل.
# التلف لوحده بيتصلّح من الأصل المشحون، فبنقفل الكتابة على المجلد كمان عشان الإصلاح
# نفسه يفشل — وإلا هنقيس الإصلاح مش الفشل.
s1() {
  CUR_GATES=(G11 G113)
  log_clear
  in_data "dd if=/dev/zero of=data/quran.js bs=1 count=64 seek=1024 conv=notrunc" >/dev/null \
    || fail "مش قادر أخرّب data/quran.js"
  in_data "chmod 500 data" >/dev/null || fail "مش قادر أقفل الكتابة على data/"
  launch
  # الشرط البنيوي أولاً: الكود نفسه بيسجل إنه عرض شاشة إعادة المحاولة (MainActivity:261).
  local ms rc
  ms=$(wait_log 'LOAD.*showing the retry screen'); rc=$?
  in_data "chmod 700 data" >/dev/null
  [ "$rc" = 2 ] && inconclusive 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "التلف اتعمل ومسار الإصلاح اتقفل، والكود مسجّلش «showing the retry screen» — loadFailed مش مربوط بالعرض"
  # وبعدين الشرط اللي المستخدم بيشوفه: النص أو نص الزرار أو الـtestTag (العربي ممكن يطلع مهرَّب).
  local msu rcu
  msu=$(wait_text_any "تعذّر تحميل بيانات التطبيق" "إعادة المحاولة" "load_retry"); rcu=$?
  [ "$rcu" = 2 ] && inconclusive "$ms" "المحاكي وقع بعد السطر"
  [ "$rcu" = 1 ] && fail "السجل قال «retry screen» بس الـdump مفيهوش أثر للشاشة (ولا نص ولا زرار ولا tag) — الشاشة مش بتتعرض"
  ok G11 "$ms" "log+ui(${msu}ms)"
  local ms2 rc2
  ms2=$(wait_log 'LOAD.*(content file failed|content load failed)'); rc2=$?
  [ "$rc2" = 2 ] && inconclusive "$ms" "المحاكي وقع بعد الشاشة"
  [ "$rc2" = 1 ] && fail "الشاشة ظهرت بس مفيش سطر LOAD في errors.log — الفشل صامت في السجل"
  ok G113 "$ms2" "$(log_read | grep -m1 -o 'LOAD[^|]*' | tr -d '\r' | cut -c1-80)"
}

# S2: G24 — بايت واحد مقلوب (مش ملف مقصوص): ده اللي بيثبت إن الـchecksum بيمسك.
s2() {
  CUR_GATES=(G24)
  log_clear
  local off
  off=$(in_data "stat -c %s data/quran.js" | tr -d '\r')
  [ -z "$off" ] && fail "مفيش data/quran.js أقيس عليه"
  off=$(( off / 2 ))
  in_data "printf '\\x00' | dd of=data/quran.js bs=1 seek=$off conv=notrunc" >/dev/null \
    || fail "مش قادر أقلب بايت واحد"
  launch
  local ms rc
  ms=$(wait_log 'REPAIR.*(did not match its pin|restored)'); rc=$?
  [ "$rc" = 2 ] && inconclusive 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "بايت واحد مقلوب في $off عدّى من غير ما الـchecksum يمسكه"
  ok G24 "$ms" "$(log_read | grep -m1 -o 'REPAIR[^|]*' | tr -d '\r' | cut -c1-90)"
}

# S3: G13 — باك بمانيفست فاضي: لازم يترفض، مش يتحسب «٠ كتاب».
s3() {
  CUR_GATES=(G13)
  log_clear
  make_pack /tmp/gate_empty.pack empty || fail "مش قادر أصنع الباك الفاضي"
  push_pack /tmp/gate_empty.pack "canary_empty.pack" || fail "مش قادر أدفع الباك للجهاز"
  launch
  local ms rc
  ms=$(wait_log 'PACKS.*(no usable manifest|manifest missing)'); rc=$?
  in_data "rm -f data/canary_empty.pack" >/dev/null
  [ "$rc" = 2 ] && inconclusive 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "باك بمانيفست فاضي عدّى من غير رفض — فحص الفراغ مش بيمنع الفتح"
  ok G13 "$ms" "empty-manifest refused"
}

# S4: G16 — باك واحد تالف وسط السليمة: لازم يترفض هو لوحده، والتطبيق يفضل شغال.
s4() {
  CUR_GATES=(G16)
  log_clear
  make_pack /tmp/gate_badpin.pack badpin || fail "مش قادر أصنع الباك"
  push_pack /tmp/gate_badpin.pack "canary_badpin.pack" || fail "مش قادر أدفع الباك للجهاز"
  launch
  local ms rc
  ms=$(wait_log 'PACKS.*(does not match its pin|no pin and no recorded sha|PACK_REFUSED)'); rc=$?
  in_data "rm -f data/canary_badpin.pack" >/dev/null
  [ "$rc" = 2 ] && inconclusive 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "باك ببصمة غلط عدّى من غير رفض"
  local msh rch
  msh=$(wait_home); rch=$?
  [ "$rch" = 2 ] && inconclusive "$ms" "المحاكي وقع"
  [ "$rch" = 1 ] && fail "الباك التالف وقّف التطبيق كله — باك واحد بايظ مينفعش يمنع الباقي"
  ok G16 "$ms" "bad pack refused · home ok in ${msh}ms"
}

# S5: G62 — قتل وسط الإقلاع: العملية اللي اتبدأت ومخلصتش لازم تتسجل abandoned.
s5() {
  CUR_GATES=(G62)
  log_clear
  launch; sleep 0.5
  local pid; pid=$(adb shell pidof "$PKG" | tr -d '\r')
  [ -z "$pid" ] && fail "مفيش عملية بعد الإطلاق"
  adb shell kill -9 "$pid" >/dev/null 2>&1 || adb shell su 0 kill -9 "$pid" >/dev/null 2>&1
  sleep 1
  launch
  local ms rc
  ms=$(wait_log 'OPS.*abandoned task'); rc=$?
  [ "$rc" = 2 ] && inconclusive 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "قتلت العملية وسط الإقلاع ومفيش «abandoned task» — السجل مش بيسجل اللي خلص ناقص"
  ok G62 "$ms" "$(log_read | grep -m1 -o 'abandoned task[^|]*' | tr -d '\r' | cut -c1-80)"
}

# S6: G59 — قفل مش نضيف + ملف تالف: الإصلاح الذاتي لازم يشتغل ويسجل REPAIR.
s6() {
  CUR_GATES=(G59)
  log_clear
  launch; sleep 0.5
  local pid; pid=$(adb shell pidof "$PKG" | tr -d '\r')
  [ -n "$pid" ] && { adb shell kill -9 "$pid" >/dev/null 2>&1 || adb shell su 0 kill -9 "$pid" >/dev/null 2>&1; }
  sleep 1
  in_data "dd if=/dev/zero of=data/quran.js bs=1 count=64 seek=1024 conv=notrunc" >/dev/null \
    || fail "مش قادر أخرّب الملف"
  launch
  local ms rc
  ms=$(wait_log 'HEAL.*unclean last shutdown'); rc=$?
  [ "$rc" = 2 ] && inconclusive 0 "المحاكي وقع"
  [ "$rc" = 1 ] && fail "قفل مش نضيف وملف تالف ومفيش HEAL — الإصلاح مش مربوط بدورة الحياة"
  local ms2 rc2
  ms2=$(wait_log 'REPAIR.*restored'); rc2=$?
  [ "$rc2" = 2 ] && inconclusive "$ms" "المحاكي وقع"
  [ "$rc2" = 1 ] && fail "HEAL اتسجل بس مفيش REPAIR — الإصلاح اتنادى وما صلّحش"
  ok G59 "$ms2" "heal+repair"
}

run_one() {
  case "$1" in
    1) s1 ;; 2) s2 ;; 3) s3 ;; 4) s4 ;; 5) s5 ;; 6) s6 ;;
    *) fail "سيناريو غير معروف: $1" ;;
  esac
}

all() {
  local out="${OUT:-out/gate_faults}" inc=0 rc=0 code n
  mkdir -p "$out" "$(dirname "$OUT_TSV")"
  printf 'gate\tdetected\tsha\tnote\n' > "$OUT_TSV"
  for n in 1 2 3 4 5 6; do
    ( run_one "$n" ) > "$out/s$n.txt" 2>&1
    code=$?
    cat "$out/s$n.txt"
    grep '^GATE_FAULT' "$out/s$n.txt" \
      | sed -E 's/^GATE_FAULT gate=([^ ]+) detected=([^ ]+) sha=([^ ]+) ms=[^ ]+ note=(.*)$/\1\t\2\t\3\t\4/' \
      >> "$OUT_TSV"
    [ "$code" = 1 ] && rc=1
    [ "$code" = 2 ] && inc=$((inc + 1))
  done
  echo "# inconclusive=$inc من ٦ · sha=$SHA" >> "$OUT_TSV"
  # أكتر من واحد غير حاسم ⇒ الرن كله غير صالح، عشان ما نتعوّدش عليه كوضع عادي.
  if [ "$inc" -gt 1 ]; then
    echo "RUN_INVALID inconclusive=$inc" | tee -a "$OUT_TSV"
    rc=1
  fi
  echo "كتبت: $OUT_TSV"
  return $rc
}

if [ "$SC" = "--clean" ]; then rm -f "$OUT_TSV"; echo "مسحت $OUT_TSV"; exit 0; fi

# --- بوابة البيئة: مفيش أدوات ⇒ فشل مسمّى، مش تخطّي صامت ---
command -v adb >/dev/null || { echo "GATE_FAULTS: مفيش adb في البيئة" >&2; exit 1; }
adb get-state >/dev/null 2>&1 || { echo "GATE_FAULTS: مفيش جهاز/محاكي متصل" >&2; exit 1; }
adb shell pm list packages 2>/dev/null | grep -q "$PKG" || { echo "GATE_FAULTS: $PKG مش متسطّب" >&2; exit 1; }

if [ "$SC" = "--all" ]; then all; exit $?; fi
run_one "$SC"
