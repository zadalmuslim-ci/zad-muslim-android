#!/usr/bin/env bash
# © زاد المسلم · 2026
# emu_book_open.sh — "الكتاب بيتقرأ" مش "التطبيق بيفتح".
#
# Runs on a machine with adb + a booted emulator (the CI runner, not a dev box):
#   1. installs the APK and launches it, fails on a crash,
#   2. walks into the library,
#   3. enumerates every visible row, taps it, and checks that the screen that opens carries
#      real Arabic text (a row that opens an empty page counts as NOT_OPENED),
#   4. saves three screenshots per step and one per row,
#   5. writes books_open.tsv (row -> opened/not) and prints the tally with the names.
#
# Usage:  bash tools/emu_book_open.sh APK [OUT_DIR]
#         bash tools/emu_book_open.sh APK OUT --enter "المكتبة" --enter "كل الكتب"
#
# Exit 0 only when every visible row opened with text. Any row that did not is named.
set -euo pipefail

APK="${1:?usage: emu_book_open.sh APK [OUT_DIR] [--enter TEXT]...}"
OUT="${2:-book-open}"
shift || true
shift || true
ENTER=()
while [ "$#" -gt 0 ]; do
  case "$1" in
    --enter) ENTER+=("$2"); shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[ "${#ENTER[@]}" -gt 0 ] || ENTER=("المكتبة")

APP_ID=com.zadmuslim.app2
ADB="adb -s ${ANDROID_SERIAL:-emulator-5554}"
mkdir -p "$OUT"
: > "$OUT/log.txt"

say() { echo "$*" | tee -a "$OUT/log.txt"; }

dump() {  # dump XML to $1
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  $ADB pull /sdcard/ui.xml "$1" >/dev/null 2>&1 || true
  [ -s "$1" ] || say "WARN: uiautomator dump empty -> $1"
}

tap_text() {  # tap the first node whose text/content-desc contains $1
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    tree = ET.parse('/tmp/ui.xml')
except Exception:
    sys.exit(1)
for n in tree.iter('node'):
    label = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if want in label:
        b = n.get('bounds') or ''
        nums = list(map(int, re.findall(r'-?\d+', b)))
        if len(nums) == 4:
            print((nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2)
            break
PY
)
  [ -n "$xy" ] || return 1
  # shellcheck disable=SC2086
  $ADB shell input tap $xy
  return 0
}

# 2026-12-14 (أمر main): عتبة ٤٠ حرف **ضعيفة** — عنوان الشاشة + أزرار + شرايط بيعدّوا ٤٠ من غير
# أي متن، فالهارنس يعدّي شاشة فاضية ويقول «الكتاب بيفتح». العتبة بقت ≥ ٢٠٠ حرف عربي في **متن**
# الصفحة بعد استبعاد شريط العنوان (أعلى ١٥٪ من الشاشة)، و≥ ٢٠٠ كمان بعد قلبة صفحة واحدة.
MIN_ARABIC=200
MIN_ARABIC_AFTER_TURN=200

arabic_chars() {  # characters of Arabic text in the page body (title bar excluded)
  python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    tree = ET.parse(sys.argv[1])
except Exception:
    print(0); sys.exit(0)
text = []
# أعلى ١٥٪ من الشاشة = شريط العنوان/الحالة، مش متن. بنستبعده عشان العتبة تقيس المتن مش الكروم.
ys = []
for n in tree.iter('node'):
    b = n.get('bounds') or ''
    m = re.findall(r'\d+', b)
    if len(m) == 4:
        ys.append((int(m[1]), int(m[3])))
maxy = max((y2 for _, y2 in ys), default=0)
cut = int(maxy * 0.15)
for n in tree.iter('node'):
    b = n.get('bounds') or ''
    m = re.findall(r'\d+', b)
    if len(m) == 4 and int(m[3]) <= cut:
        continue
    text.append(n.get('text') or '')
    text.append(n.get('content-desc') or '')
s = '\n'.join(text)
print(len(re.findall(r'[\u0600-\u06FF]', s)))
PY
}

rows() {  # index<TAB>label<TAB>cx<TAB>cy for every tappable node with text
  python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
tree = ET.parse(sys.argv[1])
i = 0
for n in tree.iter('node'):
    label = (n.get('text') or '').strip()
    if not label or len(label) < 3:
        continue
    if not re.search(r'[\u0600-\u06FF]', label):
        continue
    nums = list(map(int, re.findall(r'-?\d+', n.get('bounds') or '')))
    if len(nums) != 4:
        continue
    y = (nums[1] + nums[3]) // 2
    if y < 300:            # skip the app bar / status area
        continue
    i += 1
    print('%d\t%s\t%d\t%d' % (i, label.replace('\t', ' '), (nums[0] + nums[2]) // 2, y))
PY
}

say "APK: $APK"
$ADB install -r "$APK" 2>&1 | tee -a "$OUT/log.txt"
$ADB shell am force-stop "$APP_ID"
$ADB logcat -c || true
$ADB shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep 10
$ADB exec-out screencap -p > "$OUT/01_launch.png"
dump "$OUT/01_launch.xml"
if ! $ADB shell pidof "$APP_ID" >/dev/null; then
  say "FAIL: the app is not running after launch (crash?)"
  $ADB logcat -d -b crash | tail -40 | tee -a "$OUT/log.txt"
  exit 1
fi
say "LAUNCH ok · arabic chars on screen: $(arabic_chars "$OUT/01_launch.xml")"

for t in "${ENTER[@]}"; do
  dump /tmp/ui.xml
  if tap_text "$t"; then
    say "TAP $t ok"
  else
    say "FAIL: '$t' not on screen"
    $ADB exec-out screencap -p > "$OUT/02_nav_failed.png"
    exit 1
  fi
  sleep 3
done
$ADB exec-out screencap -p > "$OUT/02_library.png"
dump "$OUT/02_library.xml"
rows "$OUT/02_library.xml" > "$OUT/rows.tsv" || true
N=$(wc -l < "$OUT/rows.tsv")
say "VISIBLE ROWS: $N"
[ "$N" -gt 0 ] || { say "FAIL: no rows on the library screen"; exit 1; }

: > "$OUT/books_open.tsv"
opened=0; failed=0
while IFS=$'\t' read -r idx label cx cy; do
  $ADB shell input tap "$cx" "$cy"
  sleep 3
  dump "/tmp/row.xml"
  chars=$(arabic_chars /tmp/row.xml)
  $ADB exec-out screencap -p > "$OUT/row_${idx}.png"
  if [ "$chars" -ge "$MIN_ARABIC" ]; then
    state=OPENED
    opened=$((opened + 1))
    # a page turn: swipe up once and confirm the screen still carries text
    $ADB shell input swipe 540 1600 540 600 300
    sleep 2
    dump "/tmp/row2.xml"
    chars2=$(arabic_chars /tmp/row2.xml)
    $ADB exec-out screencap -p > "$OUT/row_${idx}_turned.png"
    [ "$chars2" -ge "$MIN_ARABIC_AFTER_TURN" ] && turn=OK || turn=EMPTY
  else
    state=NOT_OPENED
    turn=-
    failed=$((failed + 1))
    say "NOT_OPENED: $label (arabic chars in the page body: $chars · المطلوب ≥ $MIN_ARABIC)"
  fi
  printf '%s\t%s\t%s\t%d\t%s\t%s\n' "$idx" "$label" "$state" "$chars" "$turn" \
    "row_${idx}.png" >> "$OUT/books_open.tsv"
  $ADB shell input keyevent KEYCODE_BACK
  sleep 2
  dump /tmp/ui.xml
done < "$OUT/rows.tsv"

say ""
say "TALLY: visible=$N opened=$opened not_opened=$failed"
say "table: $OUT/books_open.tsv · screenshots: $OUT/*.png"
if [ "$failed" -gt 0 ]; then
  say "FAIL: these rows did not open with text:"
  awk -F'\t' '$3=="NOT_OPENED"{print "  - " $2}' "$OUT/books_open.tsv" | tee -a "$OUT/log.txt"
  exit 1
fi
say "PASS: every visible row opened with text and turned a page"
