#!/usr/bin/env bash
# © زاد المسلم · 2026
# صور «قبل/بعد» للشاشات اللي بيتغيّر شكلها من تحويل المقاسات المكتوبة بالإيد (D-07).
#
# بيشتغل جوه نفس الـemulator step بعد tools/emulator_measure.sh، بنفس الجهاز ونفس الخطوات.
# SHOT_PREFIX بييجي من الـworkflow: `before` على الكوميت القديم و`after` على الجديد — فالملفات
# بتطلع `before-whereami.png` و`after-whereami.png` وتتحط في artifact واحد.
#
# ⚠️ كل شاشة بتطلع معاها شجرة uiautomator بتاعتها (`<prefix>-<name>.xml`): الصورة بتقول «شكلها إيه»،
# والشجرة بتقول «إيه اللي كان على الشاشة فعلًا» — من غيرها صورة شاشة غلط بتبان زي صورة صح.
set -x
APP_ID="${APP_ID:-com.zadmuslim.app2}"
PREFIX="${SHOT_PREFIX:-shot}"
APK="$(ls out/zad-ciTest-*.apk 2>/dev/null | head -1)"
[ -n "$APK" ] && { adb install -r "$APK" || true; }

tap_text() {
  want="$1"
  i=0
  while [ "$i" -lt 8 ]; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    xy="$(python3 tap.py "$want")"
    if [ -n "$xy" ]; then adb shell input tap $xy; return 0; fi
    adb shell input swipe 540 1700 540 700 300
    sleep 1
    i=$((i + 1))
  done
  echo "NOT FOUND: $want"
  return 1
}

shoot() {
  name="$1"; shift
  found=1
  for lbl in "$@"; do if tap_text "$lbl"; then found=0; break; fi; done
  if [ "$found" != "0" ]; then echo "SHOT_NOT_REACHED $name label=$*"; return 1; fi
  sleep 6
  adb exec-out screencap -p > "$PREFIX-$name.png"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml "$PREFIX-$name.xml" >/dev/null 2>&1
  echo "SHOT_OK $name"
  adb shell input keyevent KEYCODE_BACK
  sleep 3
}

# ⚠️ مفيش `pm clear`: مسح البيانات بيرجّع شاشة الاستيراد قبل الرئيسية، فالصور هتبقى للاستيراد مش للشاشات.
# «خزنة الأعمال» فاضية أصلًا على المحاكي (محدش سجّل عمل)، فـZadStateView بتظهر من غير مسح.
adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
adb shell am start -W -n "$APP_ID/.MainActivity" >/dev/null; sleep 25

# الشاشات الست اللي ليها ScreenDef
shoot whereami     "أنا فين"
shoot answer       "اسأل التطبيق"
shoot ayahcomplete "كمّل الآية"
shoot situation    "اسأل بموقفك"
shoot ayahnow      "آية اللحظة"
shoot deeds        "خزنة الأعمال"

# خريطة كنوز المعرفة: جزء من «بنك المعرفة» وبيظهر لما مربع البحث فاضي (KBank.kt:185) — ٣٠٠dp فوق.
shoot knowledgemap "بنك المعرفة"

# صفحة المصحف (MushafPageImage) جوه «المصحف بالصفحات»
shoot mushaf "المصحف بالصفحات" "المصحف"

# ورقة مشاركة الآية (AyahShareScreen) جوه «آية اللحظة»
if tap_text "آية اللحظة"; then
  sleep 6
  if tap_text "مشاركة" || tap_text "شارك"; then
    sleep 4
    adb exec-out screencap -p > "$PREFIX-ayahshare.png"
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml "$PREFIX-ayahshare.xml" >/dev/null 2>&1
    echo "SHOT_OK ayahshare"
  else
    echo "SHOT_NOT_REACHED ayahshare (مفيش زر مشاركة بالنص)"
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 2
fi
adb shell input keyevent KEYCODE_BACK; sleep 3

# ZadStates: الحالة الفاضية. بحث بكلمة مش موجودة ⇒ ZadListState فاضية.
if tap_text "بحث شامل" || tap_text "بحث"; then
  sleep 5
  adb shell input text "zzzqqq"; sleep 5
  adb exec-out screencap -p > "$PREFIX-zadstate-empty.png"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml "$PREFIX-zadstate-empty.xml" >/dev/null 2>&1
  echo "SHOT_OK zadstate-empty"
fi
adb shell input keyevent KEYCODE_BACK

ls -l "$PREFIX"-*.png 2>/dev/null
echo "SHOTS_DONE prefix=$PREFIX count=$(ls "$PREFIX"-*.png 2>/dev/null | wc -l)"
