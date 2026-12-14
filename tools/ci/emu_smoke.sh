#!/usr/bin/env bash
# 2026-12-14 (مقاس · رن 49182560462 و49175054799): الـstep ده كان بيمشي **سطر ورا سطر في `sh -c` مستقل**
# لأن `reactivecircus/android-emulator-runner` بينفّذ `script:` كده بالظبط. فأي متغيّر بيتحط في سطر
# ويُستخدم في اللي بعده بيبقى فاضي (`APKFILE` ⇒ APK_MISSING والـAPK موجود · `PID` ⇒ APP_NOT_RUNNING كدب)،
# وأي `if/for/\` متعدد الأسطر بيتبتر. الحل الجذري: السكربت كله في ملف واحد بيتنفّذ بـshell واحد.
set -uo pipefail
set -uo pipefail
adb shell settings put global window_animation_scale 0
# 2026-12-13 (مقاس على run 49065616241): المحاكي **قلع في 28,719 مللي ثانية** بعد chmod 666
# على /dev/kvm، والـAPK اتبني (app-ciTest.apk = 259,441,270 بايت) — والفشل كان في **اسم الملف**:
# الخطوة بتدوّر على `zad-ciTest-*.apk` والبناء بيكتب `app-ciTest.apk` ⇒ APK فاضي ⇒ adb install فشل.
# 2026-12-13 (مقاس على run 49066398857): المحاكي قلع في 25,788 مللي والـAPK اتبني
# (app-ciTest.apk = 259,441,270 بايت) — والفشل كان إن `APK=` بيروح في `sh -c` لوحده:
# الـaction بينفّذ كل سطر في shell مستقل، فالمتغيّر مابيوصلش للسطر اللي بعده وطلع فاضي.
# الحل: مسار حرفي واحد + فحص وجود قبل التسطيب، مش متغيّر.
# 2026-12-14 (مقاس على رن 49175054799 · هيد 5e883d37): `out/` كان فيه `app-ship.apk`
# **434,827,682 بايت** والخطوة قالت `APK_MISSING`. السبب إن الـaction بينفّذ **كل سطر في
# shell مستقل**، فـ`APKFILE` اللي اتعيّن في سطر بيروح، والسطر اللي بعده بيقيس `[ -s "" ]`
# ويفشل. التعليق القديم بيقول «الحل: مسار حرفي واحد» — والسطر كان لسه متغيّر على سطرين.
# الحل هنا: **سطر واحد** فيه الاختيار والفحص والتسطيب، فالمتغيّر يفضل في نفس الـshell.
if [ -s out/app-ship.apk ]; then APK=out/app-ship.apk; else APK=out/app-ciTest.apk; fi; [ -s "$APK" ] || { echo "::error::APK_MISSING — اللي في out:"; ls -l out; exit 1; }; echo "APK=$APK bytes=$(wc -c < "$APK")"; adb install -r -t "$APK" || { adb kill-server; adb start-server; adb wait-for-device; adb install -r -t out/app-ciTest.apk; }; [ -s out/app-ciTest-androidTest.apk ] && adb install -r -t out/app-ciTest-androidTest.apk || true
# 2026-12-13 (قرار main): تلات أدلة على إن النسخة اتسطّبت واتفتحت — مش استنتاج من اللوج.
# «مش متسطّب» غير «مش بيفتح» غير «بيسقط بعد الفتح»، ولازم الفرق يبان في اللوج.
adb shell pm list packages | grep -F "$APP_ID" | tee installed.txt
grep -qF "package:$APP_ID" installed.txt || { echo "::error::NOT_INSTALLED — الـAPK اتبنى بس مااتسطّبش"; exit 1; }
echo "INSTALLED=yes"
adb shell pm grant "$APP_ID" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true
adb shell am force-stop "$APP_ID"
adb shell am start -W -n "$APP_ID/.MainActivity" | tee start.txt
sleep 15
PID="$(adb shell pidof "$APP_ID" | tr -d '\r')"; echo "PID_AFTER_15S=[$PID]"; [ -n "$PID" ] || { echo "::error::APP_NOT_RUNNING_AFTER_15S"; adb logcat -d -b crash | tail -40; }
# الدليل التالت: النشاط اللي في المقدمة فعلًا، مش مجرد عملية شغالة.
adb shell dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity' | tee resumed.txt || echo "::warning::مفيش سطر نشاط في المقدمة"
grep -qF "$APP_ID" resumed.txt || { echo "::error::NOT_IN_FOREGROUND — العملية شغالة والنشاط مش في المقدمة"; }
adb exec-out screencap -p > home.png || echo "::error::SCREENCAP_FAIL"
mkdir -p shots
mv home.png shots/00_home.png
adb logcat -d -b crash > crash.txt 2>/dev/null || true
# السويب الحقيقي: كل شاشة مسجّلة، صورة لكل واحدة، والحالة من الرندر نفسه.
# 2026-12-14 (عطل مقيس · رن 49182560424): السطر ده علّق **٤٦ دقيقة** (بدأ 00:18:44 وانتهى بالإلغاء
# 01:04:51) من غير أي سقف — الرن كله اتاكل وأرتفاكت الصور طلع صفر. المحاكي نفسه كان سليم
# (adb شغال 00:18:23 والتطبيق في المقدمة) فالعطل في `am instrument` مش في الـAVD.
# السقف هنا ١٥ دقيقة، وبعده بنطبع آخر ٢٠ سطر من sweep.txt عشان السبب يبان مش يتخبى.
timeout 900 adb shell am instrument -w -r -e class com.zadmuslim.app2.ZadLiveSweepTest "$APP_ID.test/androidx.test.runner.AndroidJUnitRunner" > sweep.txt 2>&1; echo "SWEEP_EXIT=$?" | tee -a sweep.txt
tail -20 sweep.txt
adb pull "/sdcard/Android/data/$APP_ID/files/screens/." shots/ || echo "::warning::سحب صور الشاشات فشل"
adb pull "/data/data/$APP_ID/files/../cache/." shots_cache/ 2>/dev/null || true
echo "SHOTS=$(ls shots/*.png 2>/dev/null | wc -l)"
# 2026-12-13: إثبات استرجاع النسخة (بوابة G622). التست بيكتب JSON في مجلد التطبيق،
# والمولّد بينشره في RESULTS/ — من غيره البوابة بتفضل N/A للأبد (ثقب سلسلة إثبات).
adb shell am instrument -w -r -e class com.zadmuslim.app2.BackupRestoreProofTest "$APP_ID.test/androidx.test.runner.AndroidJUnitRunner" > restore.txt 2>&1; echo "RESTORE_EXIT=$?"
tail -25 restore.txt
grep -q "FAILURES!!!" restore.txt && { echo "::error::BACKUP_RESTORE_TEST_FAILED"; exit 1; } || true
adb pull "/sdcard/Android/data/$APP_ID/files/RESULTS/backup_restore.json" backup_restore.json \
  || adb exec-out run-as "$APP_ID" cat files/backup_restore.json > backup_restore.json || true
python3 tools/backup_restore_publish.py backup_restore.json --device \
  || { echo "::error::BACKUP_RESTORE_PROOF_FAILED"; exit 1; }
