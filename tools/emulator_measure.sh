set -x
# 2026-12-11: الرن الثاني فشل بخطأ صياغة عندي، مش عند الرانر: الـaction بيشغّل كل سطر
# من الـscript في `sh -c` لوحده، فحلقة for متعددة السطور بتتقطع. الحل: كل بناء في سطر واحد.
# والمحاكي أصلاً بيقلع (Boot completed in 38450 ms) وadb بيشتغل — فالانتظار ده شبكة أمان فقط.
adb devices -l
# كل سطر في sh -c لوحده، فالمتغيّر BOOTED مش بيعيش للسطر اللي بعده — بنكتبه في ملف.
echo 0 > /tmp/booted; for i in $(seq 1 120); do b="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"; if [ "$b" = "1" ]; then echo 1 > /tmp/booted; break; fi; sleep 5; done; echo "BOOT_COMPLETED=$(cat /tmp/booted) after $((i*5))s"
adb devices -l
if [ "$(cat /tmp/booted)" != "1" ]; then echo "EMULATOR_NOT_BOOTED — لا قياس، الأجهزة فوق"; exit 1; fi
APK=""; APK_N=0; for f in out/zad-ciTest-*.apk; do [ -f "$f" ] || continue; APK_N=$((APK_N+1)); [ -n "$APK" ] || APK="$f"; done
echo "APK_CANDIDATES=$APK_N APK=$APK"
[ -n "$APK" ] || { echo "::error::مفيش APK في out/"; exit 1; }
adb install -r "$APK" || { adb kill-server; adb start-server; adb wait-for-device; adb install -r "$APK"; }
adb shell pm list packages | grep "$APP_ID"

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

# Cold start, timed by the platform
adb shell am force-stop "$APP_ID"
adb logcat -c
adb shell am start -W -n "$APP_ID/.MainActivity" | tee start.txt
sleep 25
adb shell dumpsys meminfo "$APP_ID" > meminfo-home.txt
adb shell dumpsys meminfo "$APP_ID" | grep -E "TOTAL PSS|TOTAL RSS|Java Heap|Native Heap" | tee meminfo-home.txt
adb exec-out screencap -p > 01-home.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-home.xml || true

# Settings
tap_text "الإعدادات" && sleep 4 && adb exec-out screencap -p > 02-settings.png \
  && adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-settings.xml || true
adb shell input keyevent KEYCODE_BACK; sleep 2

# Page mushaf
tap_text "المصحف بالصفحات" && sleep 6 && adb exec-out screencap -p > 03-mushaf.png \
  && adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-mushaf.xml || true
adb shell dumpsys meminfo "$APP_ID" > meminfo-mushaf.txt
adb shell dumpsys meminfo "$APP_ID" | grep -E "TOTAL PSS|TOTAL RSS" | tee -a meminfo-mushaf.txt

# «كبير وواضح»: نفتحه من الإعدادات، نصوّره، وبعدين **نقفل التطبيق ونرجّعه** — الصورة التانية
# هي إثبات إن الحفظ شغّال، مش تعليق في الكود (2026-12-12).
tap_text "الإعدادات" && sleep 4
tap_text "كبير وواضح" && sleep 4 && adb exec-out screencap -p > 04-bigclear.png \
  && adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-bigclear.xml || true
adb shell am force-stop "$APP_ID"; sleep 2
adb shell am start -W -n "$APP_ID/.MainActivity" | tee start-bigclear.txt; sleep 20
adb exec-out screencap -p > 05-bigclear-after-restart.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-bigclear-after-restart.xml || true
# دليل نصّي، مش صورة بس: الـ٣ أزرار لازم يكونوا في الشجرة بعد إعادة التشغيل.
for w in "الصلاة الجاية" "المصحف" "الأذكار"; do grep -q "$w" ui-bigclear-after-restart.xml || echo "BIGCLEAR_MISSING_AFTER_RESTART: $w"; done
grep -q "الصلاة الجاية" ui-bigclear-after-restart.xml && echo "BIGCLEAR_RESTART_OK" || echo "BIGCLEAR_RESTART_FAILED"

# خريطة السورة — إثبات إن الـ٢٣٣ سبب نزول اللي في الداتا بيتقروا على الشاشة (نص الآية + كلام الواحدي)،
# وإن المدخل الناقص مش بيرسم سطر فاضي. الصورة + الشجرة مع بعض، مش صورة بس (2026-12-12).
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "المصحف" && sleep 5
tap_text "البقرة" && sleep 6
if tap_text "خريطة السورة"; then sleep 6; else echo "SHOT_NOT_REACHED 06-surahmaps: زرار «خريطة السورة» مش في الشجرة"; fi
adb exec-out screencap -p > 06-surahmaps.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-surahmaps.xml || true
grep -q "سبب النزول" ui-surahmaps.xml 2>/dev/null && echo "ASBAB_ON_SCREEN_OK" || echo "ASBAB_ON_SCREEN_MISSING"
# نرجع من الأول عشان خطوة ٠٧ تبدأ من نفس الحالة اللي كانت بتشتغل عليها.
adb shell am force-stop "$APP_ID"; sleep 2
adb shell am start -W -n "$APP_ID/.MainActivity" >/dev/null; sleep 20

# الغريب — نص متن بخط ١٤/١٥: الصورة دي هي اللي تحكم على تحويل المقاس (D-07).
# «قبل» بييجي من نفس الـworkflow بـ`ref` قديم، و«بعد» من الهيد — نفس الجهاز ونفس الخطوات.
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "الغريب" && sleep 6 && adb exec-out screencap -p > 07-gharib.png \
  && adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-gharib.xml || true

# Anything that crashed is evidence, not noise
adb logcat -d -s AndroidRuntime:E ZAD:V *:F | tail -200 > logcat.txt || true
ls -l *.png *.txt 2>/dev/null
