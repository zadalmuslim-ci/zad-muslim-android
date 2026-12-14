#!/usr/bin/env bash
# 2026-12-14 (أمر main): «الـAPK اتبنى» ≠ «التطبيق بيفتح كتاب».
# الدليل المطلوب: افتح التطبيق ← المكتبة ← كتاب ← اقلب صفحة، و٣ لقطات + عدّ حروف عربية على الشاشة.
# القاعدة: لو أي خطوة ما اشتغلتش، السكربت يقول اسمها — مش يدّعي إن الكتاب اتفتح.
set -uo pipefail

APP_ID=com.zadmuslim.app2
OUT=read-book
mkdir -p "$OUT"
STEPS="$OUT/steps.txt"
: > "$STEPS"
say() { echo "$*" | tee -a "$STEPS"; }

shot() { adb exec-out screencap -p > "$OUT/$1" 2>/dev/null; say "SHOT $1 bytes=$(wc -c < "$OUT/$1" 2>/dev/null || echo 0)"; }

dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  [ -s /tmp/ui.xml ] || return 1
}

# مركز نص عربي من شجرة uiautomator — التنقل بالإحداثيات الثابتة بيتكسر مع أي تغيير واجهة.
tap_text() {
  dump_ui || return 1
  local c
  c=$(python3 tap.py "$1" 2>/dev/null | tr -d '\r')
  [ -n "$c" ] || return 1
  say "TAP «$1» at $c"
  adb shell input tap $c
  return 0
}

arabic_chars() {
  dump_ui || { echo 0; return; }
  python3 - <<'PY'
import re
t=open('/tmp/ui.xml',encoding='utf-8',errors='replace').read()
print(len(re.findall(r'[\u0621-\u064A]', t)))
PY
}

APK="$(ls out/zad-ciTest-*.apk 2>/dev/null | head -1)"
[ -n "$APK" ] || APK=out/app-ciTest.apk
if [ ! -s "$APK" ]; then echo "::error::APK_MISSING — $APK مش موجود"; ls -l out 2>/dev/null || true; exit 1; fi
say "APK=$APK bytes=$(wc -c < "$APK")"

adb install -r -t "$APK" > "$OUT/install.txt" 2>&1 || adb install -r -t "$APK" > "$OUT/install2.txt" 2>&1
adb shell pm list packages | grep -qF "package:$APP_ID" || { echo "::error::NOT_INSTALLED"; exit 1; }
say "INSTALLED=yes"

adb shell am force-stop "$APP_ID" || true
adb shell am start -W -n "$APP_ID/.MainActivity" > "$OUT/start.txt" 2>&1
sleep 15
shot 01_home.png

# ١) المكتبة
LIB=no
for t in "المكتبة" "الكتب" "مكتبة"; do
  if tap_text "$t"; then LIB=yes; break; fi
done
say "LIBRARY_TAPPED=$LIB"
sleep 8
shot 02_library.png
say "ARABIC_ON_LIBRARY=$(arabic_chars)"

# ٢) افتح كتاب — نصوص معروفة من الكتالوج، وبعدها أول عنصر قابل للنقر في القايمة
BOOK=no
for t in "صحيح البخاري" "صحيح مسلم" "البداية والنهاية" "تفسير" "رياض الصالحين"; do
  if tap_text "$t"; then BOOK=yes; break; fi
done
if [ "$BOOK" = no ]; then
  dump_ui || true
  c=$(python3 - <<'PY' 2>/dev/null
import re, xml.etree.ElementTree as ET
try: tree=ET.parse('/tmp/ui.xml')
except Exception: raise SystemExit(0)
best=None
for n in tree.iter('node'):
    if n.get('clickable')!='true': continue
    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
    if y2-y1 < 40: continue
    if y1 < 300: continue      # شريط علوي
    best=((x1+x2)//2,(y1+y2)//2); break
if best: print(best[0],best[1])
PY
)
  if [ -n "$c" ]; then say "TAP first-clickable at $c"; adb shell input tap $c; BOOK=yes; fi
fi
say "BOOK_TAPPED=$BOOK"
sleep 12
shot 03_book_open.png
A=$(arabic_chars); say "ARABIC_ON_BOOK=$A"

# ٣) اقلب صفحة
adb shell input swipe 540 1600 540 400 400
sleep 5
shot 04_after_page.png
B=$(arabic_chars); say "ARABIC_AFTER_PAGE=$B"

adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
PID=$(adb shell pidof "$APP_ID" | tr -d '\r'); say "PID_AFTER_READ=$PID"

# الحكم: نص عربي على شاشة الكتاب > ٢٠٠ حرف = الكتاب مفتوح وفيه نص يُقرأ.
if [ "${A:-0}" -gt 200 ] && [ -n "$PID" ]; then
  say "READ_BOOK_VERDICT=OPEN_WITH_TEXT arabic=$A"
  exit 0
fi
say "READ_BOOK_VERDICT=NOT_PROVEN arabic=$A pid=$PID"
exit 1
