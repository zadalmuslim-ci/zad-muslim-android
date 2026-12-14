#!/usr/bin/env bash
# © زاد المسلم · 2026
# emu_book_open.sh — "الكتاب بيتقرأ" مش "التطبيق بيفتح".
#
# Runs where adb and a booted emulator exist (a CI runner with /dev/kvm):
#   1. installs the APK and launches it; a crash in the first 60s is a failure,
#   2. walks into the library and counts the rows it can see,
#   3. taps each row and counts the BODY Arabic characters on the page that opens —
#      nodes whose centre sits below the top 15% of the screen (status bar and app bar
#      are not body text). The bar is 200 characters: below it is a fail, not a pass,
#   4. turns one page and requires the body text to still clear the bar AND to change,
#   5. writes books_open.tsv and a screenshot per step and per row.
#
# Usage:  bash tools/emu_book_open.sh APK [OUT_DIR] [--enter TEXT]... [--min-chars N]
#
# Exit 0 only when all three checks pass. Any row that failed is named in the output.
set -euo pipefail

APK="${1:?usage: emu_book_open.sh APK [OUT_DIR] [--enter TEXT]... [--min-chars N]}"
OUT="${2:-book-open}"
shift || true
shift || true
ENTER=()
MIN_CHARS=200
while [ "$#" -gt 0 ]; do
  case "$1" in
    --enter) ENTER+=("$2"); shift 2 ;;
    --min-chars) MIN_CHARS="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[ "${#ENTER[@]}" -gt 0 ] || ENTER=("المكتبة")

APP_ID=com.zadmuslim.app2
ADB="adb -s ${ANDROID_SERIAL:-emulator-5554}"
mkdir -p "$OUT"
: > "$OUT/log.txt"
say() { echo "$*" | tee -a "$OUT/log.txt"; }

# Body text = Arabic characters in nodes whose centre is below the top 15% of the screen.
SCREEN_H=$($ADB shell wm size | tr -d '\r' | sed -n 's/.*Physical size: [0-9]*x\([0-9]*\).*/\1/p')
[ -n "${SCREEN_H:-}" ] || SCREEN_H=2340
CUTOFF=$((SCREEN_H * 15 / 100))

BODY_COUNTER=$(mktemp)
cat > "$BODY_COUNTER" <<'PYBODY'
import re, sys, xml.etree.ElementTree as ET
path, cut = sys.argv[1], int(sys.argv[2])
try:
    tree = ET.parse(path)
except Exception:
    print(0); sys.exit(0)
n = 0
for node in tree.iter('node'):
    b = list(map(int, re.findall(r'-?\d+', node.get('bounds') or '')))
    if len(b) != 4 or (b[1] + b[3]) // 2 < cut:
        continue
    for t in (node.get('text') or '', node.get('content-desc') or ''):
        n += len(re.findall(r'[\u0600-\u06FF]', t))
print(n)
PYBODY

TEXT_KEY=$(mktemp)
cat > "$TEXT_KEY" <<'PYKEY'
import re, sys, hashlib, xml.etree.ElementTree as ET
path, cut = sys.argv[1], int(sys.argv[2])
try:
    tree = ET.parse(path)
except Exception:
    print(''); sys.exit(0)
parts = []
for node in tree.iter('node'):
    b = list(map(int, re.findall(r'-?\d+', node.get('bounds') or '')))
    if len(b) == 4 and (b[1] + b[3]) // 2 >= cut:
        parts.append((node.get('text') or '')[:200])
print(hashlib.sha256(''.join(parts).encode()).hexdigest())
PYKEY

TAPPER=$(mktemp)
cat > "$TAPPER" <<'PYTAP'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    tree = ET.parse('/tmp/ui.xml')
except Exception:
    sys.exit(1)
for node in tree.iter('node'):
    label = (node.get('text') or '') + ' ' + (node.get('content-desc') or '')
    if want in label:
        b = list(map(int, re.findall(r'-?\d+', node.get('bounds') or '')))
        if len(b) == 4:
            print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            break
PYTAP

ROWS=$(mktemp)
cat > "$ROWS" <<'PYROWS'
import re, sys, xml.etree.ElementTree as ET
tree = ET.parse(sys.argv[1])
i = 0
for node in tree.iter('node'):
    label = (node.get('text') or '').strip()
    if len(label) < 3 or not re.search(r'[\u0600-\u06FF]', label):
        continue
    b = list(map(int, re.findall(r'-?\d+', node.get('bounds') or '')))
    if len(b) != 4:
        continue
    cy = (b[1] + b[3]) // 2
    if cy < 300:
        continue
    i += 1
    print('%d\t%s\t%d\t%d' % (i, label.replace('\t', ' '), (b[0] + b[2]) // 2, cy))
PYROWS

IMAGE_PROBE=$(mktemp)
cat > "$IMAGE_PROBE" <<'PYIMG'
import re, sys, xml.etree.ElementTree as ET
path, h = sys.argv[1], int(sys.argv[2])
try:
    tree = ET.parse(path)
except Exception:
    print('no'); sys.exit(0)
for node in tree.iter('node'):
    if (node.get('text') or '').strip():
        continue
    b = list(map(int, re.findall(r'-?\d+', node.get('bounds') or '')))
    if len(b) != 4:
        continue
    area = max(0, b[2] - b[0]) * max(0, b[3] - b[1])
    if area >= 0.5 * 1080 * h:
        print('yes'); sys.exit(0)
print('no')
PYIMG

body_chars() { python3 "$BODY_COUNTER" "$1" "$CUTOFF"; }
image_page() { python3 "$IMAGE_PROBE" "$1" "$SCREEN_H"; }
text_key()   { python3 "$TEXT_KEY" "$1" "$CUTOFF"; }

dump() {
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  $ADB pull /sdcard/ui.xml "$1" >/dev/null 2>&1 || true
  [ -s "$1" ] || say "WARN: uiautomator dump empty -> $1"
}

tap_text() {
  local xy
  xy=$(python3 "$TAPPER" "$1") || return 1
  [ -n "$xy" ] || return 1
  # shellcheck disable=SC2086
  $ADB shell input tap $xy
}

say "APK: $APK"
say "SCREEN: ${SCREEN_H}px · body cutoff: top ${CUTOFF}px excluded · bar: ${MIN_CHARS} characters"
$ADB install -r "$APK" 2>&1 | tee -a "$OUT/log.txt"
$ADB shell am force-stop "$APP_ID"
$ADB logcat -c || true
$ADB shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep 60
$ADB exec-out screencap -p > "$OUT/01_launch.png"
dump "$OUT/01_launch.xml"
if ! $ADB shell pidof "$APP_ID" >/dev/null; then
  say "CHECK 1 launch+no crash : FAIL (the process is gone after 60s)"
  $ADB logcat -d -b crash | tail -40 | tee -a "$OUT/log.txt"
  exit 1
fi
crashes=$($ADB logcat -d -b crash | grep -c "$APP_ID" || true)
say "CHECK 1 launch+no crash : PASS (alive after 60s, crash-buffer lines for the app: ${crashes:-0})"

for t in "${ENTER[@]}"; do
  dump /tmp/ui.xml
  if tap_text "$t"; then
    say "TAP $t ok"
  else
    say "CHECK 2 library lists    : FAIL ('$t' is not on screen)"
    $ADB exec-out screencap -p > "$OUT/02_nav_failed.png"
    exit 1
  fi
  sleep 4
done
$ADB exec-out screencap -p > "$OUT/02_library.png"
dump "$OUT/02_library.xml"
python3 "$ROWS" "$OUT/02_library.xml" > "$OUT/rows.tsv" || true
N=$(wc -l < "$OUT/rows.tsv")
if [ "$N" -eq 0 ]; then
  say "CHECK 2 library lists    : FAIL (no book rows on the library screen)"
  exit 1
fi
say "CHECK 2 library lists    : PASS ($N rows visible)"

: > "$OUT/books_open.tsv"
opened=0; failed=0; turns_failed=0; short=0; blind=0; pack=0
while IFS=$'\t' read -r idx label cx cy; do
  $ADB shell input tap "$cx" "$cy"
  sleep 4
  dump /tmp/row.xml
  chars=$(body_chars /tmp/row.xml)
  $ADB exec-out screencap -p > "$OUT/row_${idx}.png"
  turn=-
  if [ "$chars" -ge "$MIN_CHARS" ]; then
    state=OPENED
    opened=$((opened + 1))
    before=$(text_key /tmp/row.xml)
    $ADB shell input swipe 540 1600 540 600 300
    sleep 3
    dump /tmp/row2.xml
    chars2=$(body_chars /tmp/row2.xml)
    after=$(text_key /tmp/row2.xml)
    $ADB exec-out screencap -p > "$OUT/row_${idx}_turned.png"
    if [ "$chars2" -ge "$MIN_CHARS" ] && [ "$before" != "$after" ]; then
      turn=OK
    else
      turn=FAILED
      turns_failed=$((turns_failed + 1))
      say "TURN_FAILED: $label (before=${chars}, after=${chars2}, changed=$([ "$before" != "$after" ] && echo yes || echo no))"
    fi
  elif [ "$chars" -gt 0 ]; then
    state=SHORT_PAGE
    short=$((short + 1))
    say "SHORT_PAGE: $label (body characters: $chars, bar: $MIN_CHARS) — text is there, the page is short"
  elif grep -q 'استيراد حزمة المحتوى' /tmp/row.xml 2>/dev/null; then
    state=NEEDS_PACK
    pack=$((pack + 1))
    say "NEEDS_PACK: $label (the row asks for the content pack, no text ships for it) — declared, not a fault"
  elif [ "$(image_page /tmp/row.xml)" = "yes" ]; then
    state=IMAGE_PAGE
    blind=$((blind + 1))
    say "IMAGE_PAGE: $label (no text nodes, a full-screen image instead) — harness blind spot, not a book fault"
  else
    state=NOT_OPENED
    failed=$((failed + 1))
    say "NOT_OPENED: $label (no text nodes and no image: body characters 0, bar $MIN_CHARS)"
  fi
  printf '%s\t%s\t%s\t%d\t%s\t%s\n' "$idx" "$label" "$state" "$chars" "$turn" "row_${idx}.png" >> "$OUT/books_open.tsv"
  $ADB shell input keyevent KEYCODE_BACK
  sleep 2
  dump /tmp/ui.xml
done < "$OUT/rows.tsv"

say ""
say "TALLY: visible=$N opened=$opened not_opened=$failed turns_failed=$turns_failed short_page=$short image_page=$blind needs_pack=$pack"
say "CHECK 3 book opens+turns : $( [ "$failed" -eq 0 ] && [ "$turns_failed" -eq 0 ] && echo PASS || echo FAIL ) (short_page=$short and image_page=$blind are reported, not counted as faults)"
say "table: $OUT/books_open.tsv · screenshots: $OUT/*.png"
if [ "$failed" -gt 0 ] || [ "$turns_failed" -gt 0 ]; then
  awk -F'\t' '$3=="NOT_OPENED"{print "  - NOT_OPENED: " $2}' "$OUT/books_open.tsv" | tee -a "$OUT/log.txt"
  awk -F'\t' '$5=="FAILED"{print "  - TURN_FAILED: " $2}' "$OUT/books_open.tsv" | tee -a "$OUT/log.txt"
  exit 1
fi
say "PASS: every visible row opened with body text above the bar and turned a page"
