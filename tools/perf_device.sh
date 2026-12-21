#!/usr/bin/env bash
# tools/perf_device.sh — قياس النعومة على جهاز/محاكي **بلا أي تغيير في التطبيق**.
#
# الفكرة: `dumpsys gfxinfo framestats` بيطلّع توقيت كل إطار من غير ما نضيف مكتبة ولا سطر كود.
# ده أسرع طريق لرقم حقيقي، وبيشتغل على نفس الـAPK اللي بيتسلّم.
#
# الاستخدام:
#   bash tools/perf_device.sh
#   APP_ID=com.zadmuslim.app2 ITERATIONS=5 OUT_DIR=perf-results bash tools/perf_device.sh
#
# المخرجات: $OUT_DIR/<scenario>-<i>.frames.txt  (الخرج الخام)
#           $OUT_DIR/results.tsv                  (صف لكل سيناريو لكل تكرار)
#           $OUT_DIR/startup.tsv                  (am start -W لكل تكرار)
#
# قواعد (tools/MEASUREMENT_RULES.md):
#   * سيناريو ما اتوصلش لشاشته = NOT_REACHED، مش صفر ومش PASS.
#   * ملف إطارات فاضي = FAIL من perf_frames.py، ومش بيتحوّل لرقم.
#   * كل رقم في results.tsv جنبه اسم السيناريو والتكرار والكوميت.
set -uo pipefail

PKG="${APP_ID:-com.zadmuslim.app2}"
ACT="${APP_ACTIVITY:-$PKG/.MainActivity}"
OUT="${OUT_DIR:-perf-results}"
ITER="${ITERATIONS:-5}"
COMMIT="${GIT_COMMIT:-$(git rev-parse --short HEAD 2>/dev/null || echo unknown)}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"

fail() { echo "PERF_FAIL: $*" >&2; exit 1; }
# خرج كامل في الملف: كل أمر وردّ `adb` بيتحفظوا، مش ٦٠ سطر بس.
exec > >(tee -a "$OUT/perf_run.log") 2>&1
echo "PERF_LOG → $OUT/perf_run.log"

command -v adb >/dev/null || fail "adb مش موجود"
adb wait-for-device || fail "مفيش جهاز موصول"
BOOTED="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
[ "$BOOTED" = "1" ] || fail "الجهاز مش مقلع بالكامل (sys.boot_completed=$BOOTED) — مفيش قياس"

printf 'scenario\titer\tcommit\tframes\tjank_pct\tover_32ms\tover_32ms_pct\tmissed_vsync\tp50_ms\tp90_ms\tp99_ms\tmax_ms\n' > "$OUT/results.tsv"
printf 'scenario\titer\tcommit\ttotal_time_ms\twait_time_ms\n' > "$OUT/startup.tsv"

ui_dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
}

# tap_text: بيدوّر على النص في شجرة الـUI، ولو مش لاقيه بيسحب لتحت وبيحاول تاني.
tap_text() {
  local want="$1" i=0 xy
  while [ "$i" -lt 6 ]; do
    ui_dump
    xy="$(python3 "$HERE/perf_ui.py" tap "$OUT/ui.xml" "$want" 2>/dev/null)"
    if [ -n "$xy" ]; then
      # الساعة واللمس في **نفس** نداء adb: لو أخدت الوقت في نداء منفصل، الفرق بين النداءين
      # (٥٠-١٥٠ مللي) بيتحسب على إنه زمن فتح، والرقم يطلع أكبر من الحقيقة.
      local stamp
      stamp="$(adb shell "cat /proc/uptime; input tap $xy" 2>/dev/null)"
      stamp="${stamp%%$'\n'*}"
      LAST_TAP_NS="$(printf '%s' "$stamp" | awk '{printf "%d", $1*1000000000}')"
      sleep 1
      return 0
    fi
    adb shell input swipe 540 1700 540 700 300
    sleep 1
    i=$((i + 1))
  done
  echo "NOT_FOUND: $want" >&2
  return 1
}

frames_reset() { adb shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1; }

# ساعة الجهاز المونوتونية بالنانو ثانية. نفس الساعة اللي framestats بيستعملها،
# فالمقارنة بين لحظة اللمس وأول إطار بعدها دقيقة — من غير مؤقّت جوه التطبيق.
device_ns() { adb shell cat /proc/uptime | awk '{printf "%d", $1*1000000000}'; }

# open.tsv: زمن فتح الشاشة (لحظة اللمس → نهاية أول إطار بعدها).
printf 'screen\titer\tcommit\topen_ms\n' > "$OUT/open.tsv"
record_open() {  # $1=screen $2=iter $3=frames file $4=tap ns
  local open_ms
  open_ms="$(python3 "$HERE/perf_frames.py" "$3" --after-ns "$4" --json 2>/dev/null \
    | python3 -c 'import json,sys; d=json.load(sys.stdin); v=d.get("open_ms"); print(v if v is not None else "NOT_MEASURED")' 2>/dev/null)"
  # قيمة مستحيلة = ساعة الجهاز مش متزامنة مع framestats، مش تطبيق بطيء: بتتكتب SUSPECT مش رقم.
  if [ -n "$open_ms" ] && [ "$open_ms" != "NOT_MEASURED" ] && ! awk -v v="$open_ms" 'BEGIN{exit !(v>0 && v<60000)}' 2>/dev/null; then
    echo "OPEN_IMPLAUSIBLE: $1 open_ms=$open_ms tap_ns=$4" >&2
    open_ms="SUSPECT_$open_ms"
  fi
  printf '%s\t%s\t%s\t%s\n' "$1" "$2" "$COMMIT" "${open_ms:-NOT_MEASURED}" >> "$OUT/open.tsv"
}

frames_dump() {  # $1 = ملف الوجهة
  adb shell dumpsys gfxinfo "$PKG" framestats > "$1" 2>/dev/null
  [ -s "$1" ] || { echo "FRAMES_EMPTY: $1" >&2; return 1; }
}

record() {  # $1 = scenario  $2 = iter  $3 = ملف الإطارات
  local json
  if ! json="$(python3 "$HERE/perf_frames.py" "$3" --json)"; then
    printf '%s\t%s\t%s\tFAIL\tFAIL\tFAIL\tFAIL\tFAIL\tFAIL\tFAIL\tFAIL\tFAIL\n' "$1" "$2" "$COMMIT" >> "$OUT/results.tsv"
    return 1
  fi
  printf '%s\t%s\t%s\t' "$1" "$2" "$COMMIT" >> "$OUT/results.tsv"
  python3 -c "
import json,sys
d=json.loads(sys.argv[1])
print('\t'.join(str(d[k]) for k in ('frames','jank_pct','over_32ms','over_32ms_pct','missed_vsync','p50_ms','p90_ms','p99_ms','max_ms')))
" "$json" >> "$OUT/results.tsv"
}

restart_home() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  sleep 1
  adb shell am start -W -n "$ACT" > "$OUT/.start.txt" 2>/dev/null
  sleep 4
}

cold_start() {
  local i="$1"
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  sleep 1
  frames_reset
  adb shell am start -W -n "$ACT" > "$OUT/.start.txt" 2>/dev/null
  local total wait
  total="$(grep -m1 '^TotalTime:' "$OUT/.start.txt" | tr -dc '0-9')"
  wait="$(grep -m1 '^WaitTime:' "$OUT/.start.txt" | tr -dc '0-9')"
  printf 'cold_start\t%s\t%s\t%s\t%s\n' "$i" "$COMMIT" "${total:-FAIL}" "${wait:-FAIL}" >> "$OUT/startup.tsv"
  sleep 3
  frames_dump "$OUT/cold_start-$i.frames.txt" && record "cold_start" "$i" "$OUT/cold_start-$i.frames.txt"
}

mushaf_open() {
  local i="$1" tap_ns
  restart_home
  frames_reset
  if tap_text "المصحف بالصفحات"; then
    tap_ns="$LAST_TAP_NS"
    sleep 5
    frames_dump "$OUT/mushaf_open-$i.frames.txt" && record "mushaf_open" "$i" "$OUT/mushaf_open-$i.frames.txt"
    record_open "mushaf_open" "$i" "$OUT/mushaf_open-$i.frames.txt" "$tap_ns"
  else
    printf 'mushaf_open\t%s\t%s\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\n' "$i" "$COMMIT" >> "$OUT/results.tsv"
  fi
}

library_scroll() {
  local i="$1"
  restart_home
  frames_reset
  if tap_text "المكتبة"; then
    sleep 3
    frames_reset
    local n=0
    while [ "$n" -lt 5 ]; do adb shell input swipe 540 1600 540 600 200; sleep 1; n=$((n + 1)); done
    frames_dump "$OUT/library_scroll-$i.frames.txt" && record "library_scroll" "$i" "$OUT/library_scroll-$i.frames.txt"
  else
    printf 'library_scroll\t%s\t%s\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\n' "$i" "$COMMIT" >> "$OUT/results.tsv"
  fi
}

book_open() {
  local i="$1" xy
  restart_home
  if tap_text "المكتبة"; then
    sleep 3
    ui_dump
    xy="$(python3 "$HERE/perf_ui.py" first_row "$OUT/ui.xml" 2>/dev/null)"
    if [ -n "$xy" ]; then
      frames_reset
      adb shell input tap $xy
      sleep 5
      frames_dump "$OUT/book_open-$i.frames.txt" && record "book_open" "$i" "$OUT/book_open-$i.frames.txt"
      return 0
    fi
  fi
  printf 'book_open\t%s\t%s\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\n' "$i" "$COMMIT" >> "$OUT/results.tsv"
}

search_open() {
  local i="$1" tap_ns
  restart_home
  frames_reset
  if tap_text "بحث شامل"; then
    tap_ns="$LAST_TAP_NS"
    sleep 4
    frames_dump "$OUT/search_open-$i.frames.txt" && record "search_open" "$i" "$OUT/search_open-$i.frames.txt"
    record_open "search_open" "$i" "$OUT/search_open-$i.frames.txt" "$tap_ns"
  else
    printf 'search_open\t%s\t%s\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\n' "$i" "$COMMIT" >> "$OUT/results.tsv"
  fi
}

# البحث بالكتابة العربية محتاج ADBKeyboard؛ `input text` ما بيكتبش عربي. لو مش موجود،
# السيناريو بيتسجّل NOT_MEASURED — مش صفر.
search_typing() {
  local i="$1"
  if ! adb shell ime list -s 2>/dev/null | grep -q ADBKeyboard; then
    printf 'search_typing\t%s\t%s\tNOT_MEASURED: Arabic typing needs ADBKeyboard\n' "$i" "$COMMIT" >> "$OUT/results.tsv"
    return 0
  fi
  restart_home
  if tap_text "بحث شامل"; then
    sleep 3
    adb shell am broadcast -a ADB_INPUT_TEXT --es msg "صلاة" >/dev/null 2>&1
    frames_reset
    adb shell am broadcast -a ADB_INPUT_TEXT --es msg "الصلاة" >/dev/null 2>&1
    sleep 4
    frames_dump "$OUT/search_typing-$i.frames.txt" && record "search_typing" "$i" "$OUT/search_typing-$i.frames.txt"
  else
    printf 'search_typing\t%s\t%s\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\tNOT_REACHED\n' "$i" "$COMMIT" >> "$OUT/results.tsv"
  fi
}

# فحص مبدئي: لو الشاشة الرئيسية مش فيها الأزرار اللي هنضغطها (مثلًا لأن حزمة المحتوى
# لسه ما اتستوردتش، فالتطبيق واقف على شاشة الاستيراد)، الرن كله هيرجع NOT_REACHED —
# فالفحص ده بيقولها قبل ما نضيّع ٧ دقايق.
restart_home
ui_dump
for w in "المصحف بالصفحات" "المكتبة" "بحث شامل"; do
  if python3 "$HERE/perf_ui.py" has "$OUT/ui.xml" "$w" | grep -q 1; then
    echo "PREFLIGHT FOUND: $w"
  else
    echo "PREFLIGHT MISSING: $w — السيناريو المرتبط بيه هيرجع NOT_REACHED"
  fi
done

echo "PERF_START commit=$COMMIT pkg=$PKG iterations=$ITER out=$OUT"
i=1
while [ "$i" -le "$ITER" ]; do
  echo "--- iteration $i/$ITER"
  cold_start "$i"
  mushaf_open "$i"
  library_scroll "$i"
  book_open "$i"
  search_open "$i"
  search_typing "$i"
  i=$((i + 1))
done

# جدول التقرير (الهدف · المقيس · الحكم) من نفس الملفات الخام — مش بيتكتب بالإيد.
python3 "$HERE/perf_report.py" "$OUT" --md > "$OUT/perf_summary.md" 2>"$OUT/.report.err" \
  || { echo "REPORT_FAIL:"; cat "$OUT/.report.err"; }
echo "SUMMARY → $OUT/perf_summary.md"

echo "PERF_DONE → $OUT/results.tsv"
cat "$OUT/results.tsv"
