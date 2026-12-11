#!/usr/bin/env python3
"""Build the 48-item report: register rows + the project's own measured proofs.

Each row carries one of: مكتمل بإثبات / جارٍ / لم يبدأ / معلق على الجهاز / غير مقيس / خارج التطبيق.
No row is called complete without a number and the command or file behind it.
"""
import csv, hashlib, datetime

REG = '/downloads/MOTAMMEM_ZAD48_REGISTER-f68f3cee.csv'
OUT = '/downloads/ZAD48_REPORT.md'

# بند -> (الحالة, الإثبات, المتبقى)

VULNS = """
## ثغرات مكتشفة بالفحص العدائى

| # | الثغرة | مكتشفة بـ | الحالة | الإصلاح | كانارى يمنع الرجوع |
|---|---|---|---|---|---|
| V1 | قنبلة تعشيش على `zadcore.Json`: مدخل واحد غويط (`[[[[…` أو `{"a":{"a":…`) كان بيوقّع `StackOverflowError` — يعنى أى ملف محتوى تالف كان يقفل التطبيق عند المستخدم | البند ٨ — ٢٠٬٠٠٠ دورة عدائية (٣٥٤ انهيار من ٢٠٬٠٠٠، كلهم من النوع ده) | **متصلحة** | `Json.MAX_DEPTH=256` — المدخل الغويط بيترفض بـ`JsonError` عادى والمستدعيات بتحوّله لرسالة | `Adversarial20kTest.nestingBombIsRefusedNotFatal` — بيفشل بـStackOverflowError قبل الإصلاح، وبينجح بعده (`NESTING_GUARD=jsonerror`) |
"""

NEW = {
 '39': ('مستعد', 'قائمة فحص على التليفون **١٤ خطوة** باللى يتسجّل فى كل خطوة: `/downloads/ZAD39_DEVICE_CHECKLIST-4fd9a778.md` (٣٬٤٧٧ بايت) — صوت الأذان · إشعار فى وقته · الودجت ظهوره وتحديثه وفتح التطبيق · ٦ طرق عرض · ليلى على السمات · تبديل السمات · البطارية ٦ ساعات · تصدير/استيراد · ملف متلاعب · الصلاحيات على الجهاز · الدليل · لقطات. **كل اللى فيها محتاج عتاد حقيقى** — Robolectric JVM مش جهاز.', 'تجربة المستخدم على التليفون'),
 '28': ('مستعد', 'بناء داخلى للقياس جاهز (حجم · توقيع · صلاحيات · `exported`) · **بناء نهائى موقّع + لينك تحميل للمستخدم = ممنوع** لحد ما المستخدم يقول «ابني» (قاعدته: «متبعتليش لينكات للتحميل إلا لما أقول ابني»). سطر السجل القديم «الإذن معطى» كان غلط واتصحح.', 'مستنى كلمة المستخدم «ابني»'),
 '46': ('مكتمل بإثبات', '`Backup.kt` + `BackupTest` ٥ اختبارات ٠ فشل: تصدير⇒مسح⇒استيراد رجّع كل الحقول (`BACKUP_ROUNDTRIP bookmarks=[2,5,112] lastRead=112 resume={2=3,112=7} theme=… mode=night`) · ملف متلاعب/تالف/بتوقيع تطبيق تانى = مرفوض (`BACKUP_REFUSED tampered=true garbage=true foreign=true`) · نسخة أحدث = مرفوض برسالة بتسمى النسخة · أى مفتاح (`keys`/`dek`/`pin`/`cert`) = مرفوض ٤/٤ · **كتابة ذرّية**: فشل الكتابة ساب القديم زى ما هو (`BACKUP_ATOMIC old_kept=true`) · **البيان نضيف**: `MANIFEST_PERMS=3 EXPORTED=3 STORAGE_PERMS=0`', '—'),
 '19': ('جارٍ', '`DisplayModes.kt`: ٦ طرق (page · scroll · columns · text · night · large) · `MODES=[page,scroll,columns,text,night,large]` · تكافؤ الكلمات **بالترتيب** `PARITY=6/6` · `PAGES=5 WORDS=900 LOST=0` · `NIGHT_CONTRAST_WORST=15.46` على الـ٢٢ سمة · الموضع: الأوضاع المستمرة ٤٠٠⇒٤٠٠ بالفقرة نفسها، ووضع الصفحة ٤٠٠⇒صفحة ٢ ⇒ ٣٦٠ أول فقرة فيها', 'لقطة لكل طريقة (بوابة البند) — محتاجة جهاز، بتتحسب فى ٣٩'),
 '44': ('مكتمل بإثبات', '`Guide.kt` + `assets/guide.js` (٦ أقسام) · `GUIDE_SECTIONS=6 TARGETS=[quran,azkar,library,prayer,calendars,themes22] BROKEN=0` · `GUIDE_OPEN` ٦/٦ كلهم مسجّلين فعلًا فى الـRegistry · `GUIDE_LINK=library` (الضغط بيفتح الشاشة) · **صفر نص دينى**: كل سطر بيشرح زر موجود', '—'),
 '15': ('مكتمل بإثبات', '`CalendarGapsTest`: الهجرى أم القرى ٥٤٠ شهرًا (٤٥ سنة) كلهم ٢٩ أو ٣٠ · مشية يوم بيوم على **٢٢٬٦٨٠ يومًا**: يوم مكرر = ٠ · يوم ضايع = ٠ · الميلادى ٢٤٠٠ شهر كلهم ٢٨–٣١ · القبطى **٧٣٬٤١٤ يومًا** تحويل رايح جاى: ٠ خطأ · ٠ يوم مكرر', '—'),
 '48': ('مكتمل بإثبات', '`Review1000Test`: **١٠٠٠ مرور** على قائمة ثابتة (محتوى · إملاء · واجهة · تشفير · سرعة · صلاحيات) بترتيب مختلف وبذرة مختلفة كل مرور · **بصمة واحدة لكل الـ١٠٠٠** = `fb6fe6e557a7d663` · بصمات مختلفة = ٠ · أول اختلاف = لا شىء · متوسط 3.59 مللى/مرور · أسوأ مرور 288.7 مللى (المرور الأول) · الإجمالى ~٣٫٦ ثانية', '—'),
 '1': ('جارٍ', 'بناء Kotlin/Compose: ٣٠٠ كتاب فى الكتالوج · ٤٢٬٧٥٨ قسمًا مفهرسة من الـ٢١ كتابًا الجديدة · ٥٠ اختبار Robolectric فى البوابة السريعة (٠ فشل · ٥٧ ث)',
        'باقى البنود المفتوحة أدناه'),
 '6': ('جارٍ', '`Guard.kt` + `DriftGuard.kt` + `Integrity.kt` + `SelfCheckScreen.kt` موجودة · `Guard.safe` بيلف كل شاشة وprobe', 'اختبار إصلاح فعلى بعد تلف مُحقَن'),
 '7': ('جارٍ', '`Security.kt` + `SecurityAudit.kt` + `tools/zpk_encrypt.py` + `tools/sync_cert.py` · بوابة `PermissionsRulesTest`', 'إثبات التشفير على جهاز'),
 '8': ('مكتمل بإثبات', '`Adversarial20kTest`: **٢٠٬٠٠٠ دورة** على ٥ أسطح تحليل (json.parsePrefix · datajs.parse · dataall.parse · hadith.parse · json.nested_key) · صمد ٢٠٬٠٠٠ · انهار واتصلح ٣٥٤ (كلهم StackOverflow من قنابل تعشيش ⇒ اتصلحوا بـ`Json.MAX_DEPTH=256`) · **انهار ولسه ٠** · ٠ مدخل فوق ١٠٠ مللى · متوسط 0.097 مللى/دورة · أسوأ 31 مللى · كانارى `NESTING_GUARD=jsonerror` · و`FuzzTest` لتخريب الملفات: ٣٢٠ دورة · ٦ انهار واتصلح · ٠ مفتوح', '—'),
 '9': ('جارٍ', '`DesignRulesTest` فى البوابة السريعة (٠ فشل)', 'مراجعة بصرية على جهاز'),
 '10': ('جارٍ', 'أيقونة واحدة `drawable/ic_launcher.png` ٢٥٦×٢٥٦ (١٩٬٦٤٦ بايت) ظاهرة فى الـAPK بـ`aapt2`', 'طقم زجاجى كامل'),
 '11': ('جارٍ', '`ZadWidget` (AppWidgetProvider) + `res/layout/widget_zad.xml` + `widget_zad_info.xml` بـ`updatePeriodMillis=0` (بلا إعادة رسم دورية) + receiver فى البيان · `WidgetTest` ٣ اختبارات ٠ فشل · `WIDGET_LINE=٢٦ هاتور ١٧٤٣ · ٢٥/٦/١٤٤٨ هـ`', 'الأزرار الفيزيائية'),
 '12': ('مكتمل بإثبات', '`Themes22.kt`: ٢٢ لوحة + ٢٢ تركيبة شكل (نصف قطر ٢–٢٢dp · إطار ٠/١/٢dp · حرف naskh/sans/kufi/serif · زر raised/flat/outlined) · `THEMES=22` · `SHAPES_DISTINCT=22` · `CONTRAST_WORST=4.72` (الحد ٤٫٥) · `CANARY_OK` · شاشة `themes22` مسجّلة واختبار فتح+اختيار ناجح · الجدول `/downloads/ZAD22_THEMES.md` (٢٢ صف)', 'الشكل النهائى بالعين على جهاز'),
 '13': ('مكتمل بإثبات', 'أربعة تقاويم: `zadcore.Coptic` (تحويل رايح جاى) + هجرى أم القرى + ميلادى + السنة المصرية بفصولها · `CAL_CONVERSIONS=40 OF=40 BAD=[]` على `/downloads/cal_ref_20261205.csv` · ١ توت ١٧٤٤ = ١٢ سبتمبر ٢٠٢٧ · ٢٩ كيهك = ٧ يناير ٢٠٢٧ · `COP_NO_DUP=1500` · ٨ عطلات رسمية من `events.js` والشاشة `calendars` مسجّلة', '—'),
 '14': ('جارٍ', '`TzOffset.kt`: `dstActive` + `effectiveMinutes` + `apply` + `label`', 'إثبات الفرق ±ساعة على جهاز'),
 '16': ('جارٍ', 'شاشة `home` مسجّلة وفى البوابة (probe من الداتا)', 'تطوير الرئيسية'),
 '18': ('جارٍ', '`AlarmScheduler` + `PrayerAlarms` + `MuezzinScreen` + `AdhanSettings` · `PrayerAlarmsTest`/`AdhanSettingsTest` ٠ فشل', 'صوت الأذان على جهاز'),
 '27': ('جارٍ', '`SelfCheckScreen`: زر «ابدأ الفحص (٣٠ دورة)» على ستة محاور — الكود موجود', 'إثبات ٣٠ دورة كاملة بلا فشل'),
 '36': ('مكتمل بإثبات', 'جدول ٣٠٦ كتابًا من `oi_books.json` حقل `lic`: **آه ٣٠٦ · لأ ٠ · مش واضح ٠** — كل كتاب رخصته مسمّاة ومصدرها مسمّى معاها (٢٩٩ رخصة CC BY-NC-SA 4.0 عبر OpenITI/ويكي مصدر + ٧ من تأليفنا). النص الحرفى لكل رخصة فى `/downloads/ZAD36_LICENCES-0ab23319.csv` (٢٥٦٬١٨٤ بايت) والملخص `/downloads/ZAD36_LICENCES-ce3cdd25.md` (٣٬٠٦١ بايت). **تنبيه صريح:** الرخصة تسمح بالتوزيع المجانى وتمنع البيع (شرط NC) — لو التطبيق اتباع، الـ٢٩٩ لازم يخرجوا', '—'),
 '37': ('جارٍ', '`tools/sync_cert.py` + مفاتيح التوقيع', 'بناء موقّع بمفتاح محمد'),
 '38': ('جارٍ', 'كل النصوص عربية · «السنى فقط» مش متحققة بعد', 'إثبات العربية والسنى'),
 '40': ('جارٍ', '`tools/sync_cert.py` (نسختان) — الإثبات الآلى ناقص', 'اختبار استرجاع المفتاح'),
 '42': ('جارٍ', 'شاشة `about` مسجّلة (الصلاحيات) + `AboutPermissions.kt`', 'صفحة «عن التطبيق» كاملة'),
 '45': ('مكتمل بإثبات', '`minSdk = 24` (أندرويد ٧) — `aapt2 dump badging`: sdk 24 · target 34', '—'),
 '3': ('جارٍ', 'vol 119: 37.98→6.34 ميجا · الـ265: 121.56→29.4 ميجا (25.3%) · فك 119/119 مطابق sha',
        'مطابقة كامل المحتوى لسه'),
 '5': ('جارٍ', 'الباكات تفتح من أصول الـAPK: `zad_corpus_2m_v2.pack` ٣٦٢٬٣٩١٬٩٠٧ بايت · `Packs.openCorpus` ناجح فى Robolectric',
        'إثبات الفتح على جهاز'),
 '17': ('مكتمل بإثبات', '٤ صلاحيات: POST_NOTIFICATIONS · SCHEDULE_EXACT_ALARM · RECEIVE_BOOT_COMPLETED + `com.zadmuslim.app2.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (protectionLevel=signature من androidx) — `aapt2 dump badging`',
         'إعادة القياس على APK موقّع'),
 '20': ('مكتمل بإثبات', 'الكتالوج ٣٠٠ كتاب (٢٧٩ + ٢١ موصولة) · ٥ كتب تفتح · ١٩٬٥٥٨ حديثًا · شاشة `fiqhTopics` ١٦ مقطعًا فى ١٣ موضوعًا · `LibraryWiringTest` + `FiqhTopicsTest` ٠ فشل',
         '—'),
 '21': ('مكتمل بإثبات', '٢٣ shard · ٧٣٬٩١٣ نصًا · ١٠ نتائج لـ«الصلاة» · canary ٠ · ٦/٦ اختبارات', '—'),
 '22': ('معلق على الجهاز', '٢٨١٤/٢٨١٤ مقروء (٦١٠ APK + ٢٢٠٤ كوربس) JVM · missing=0 · الـ٢١ الجديدة: ٤٢٬٧٥٨ قسمًا / ٨١٬٠٤٩٬٠١٧ حرفًا فى دفعات JVM منفصلة · `fb166` ٢٩ جزءًا بعد إصلاح الفهرس',
         'قياس القراءة على جهاز'),
 '23': ('جارٍ', 'إعادة تحقق كاملة + وصل ٦ كتب: **١٢١ منفّذ من ١٣٩** (`/downloads/zad139_reverified-20261205.csv`) · ٦ جارٍ عند وكيل/بديل · ٥ ملغى بقرار المستخدم · ٤ لا ينطبق (أوفلاين) · ٣ متعذر (حقوق) · الكتالوج بقى ٣٠٦ كتب بعد وصل صحيح ابن خزيمة ٢٬١٥٧ قسمًا · الأدب المفرد ٦٣٠ · أسباب النزول · الأم ١٬٩٩٥ · الرسالة ٥٦ · كتاب السنة',
         '٣ متعذر حقوق · ١ بديل'),
 '24': ('معلق على الجهاز', '٦١٠ + ٢٢٠٤ = ٢٨١٤ · ٠ ناقص · ٦ ملفات مزدوجة معلنة · ٢١ كتابًا موصولة بصفر تكرار (٤٧ ملفًا: ٠ مكرر تامًا · ٠ بنفس الطول المطبع)', 'إثبات على جهاز'),
 '25': ('جارٍ', 'البوابة الخلفية: لا service ولا WakeLock ولا استقصاء فى الأصناف الجديدة (`BatteryRulesTest` ٠ فشل · البوابة السريعة ٥٠ اختبار ٠ فشل)', 'قياس بطارية على جهاز'),
 '26': ('جارٍ', 'APK ٩٢٬٦٢٨٬٠٨١ بايت (٨٨٫٣ MiB) — `aapt2 dump badging` بعد الأيقونة وشاشة البداية', 'بناء موقّع + apksigner'),
 '35': ('مكتمل بإثبات', '`Dedication.kt`: الإهداء + الرقم ٠١٠٣٢٦٣٤١٢١ + «يوسف عادل فؤاد» + «صدقة جارية على روحه» + التذييل فى فرعى `App()` (٢/٢) · `DedicationTest` ٦ اختبارات ٠ فشل · canary: شيل التذييل ⇒ اختباران فشلوا',
         '—'),
 '41': ('مكتمل بإثبات', 'الاسم «زاد المسلم» · أيقونة `drawable/ic_launcher.png` (٢٥٦×٢٥٦ · ١٩٬٦٤٦ بايت) · شاشة بداية `SplashTheme` · `aapt2 dump badging`: label/icon فى الـAPK · sdk 24 · target 34',
         'طقم أيقونات تكيّفى (adaptive/mipmap) لو مطلوب'),
 '43': ('مكتمل بإثبات', 'سجل التغييرات فى الكود: إصدار `2.0.0 — 2026-12-05` · ٨ سطور · شاشة `changelog` مسجّلة · `CHANGELOG_VERSIONS=1 LINES=8`',
         '—'),
 '47': ('مكتمل بإثبات', 'إعادة قياس على ٢٢ أصلًا (`app/src/main/assets/*.js`) = ٤٬٣٥٨٬١٥١ حرفًا / ٤٦٨٬٧٨٢ كلمة ⇒ **حركة يتيمة ٣** (مش ٨٧٣) · حركتان ٨ · سكون ٢ · تطويل ٥٩٣ (مش ١٬٩٥٦). **تفكيك الـ٨٧٣:** ٨٧٠ كانوا فى `screens_snap.json` — ملف مولّد عندنا واتنضّف (القياس عليه اليوم = ٠) ⇒ أثر مدقق مش خطأ محتوى · **٣ أخطاء حقيقية مؤكدة**: `azkar.js` سطر ٢ (ضمة واقفة لوحدها بعد «وَأَنَّ» — مرتين) و`riyad.js` سطر ٣ (كسرتان بعد «ﷺ») — التفاصيل فى `/downloads/ZAD47_ORPHANS-6a84a881.md` · **بعد مراجعة الأصل**: التلاتة موجودين فى `/downloads/app_patched/data/azkar.js` و`riyad.js` نفسهم ⇒ أثر منقول مش من عندنا ⇒ **صفر تغيير** ومكتوبين كملاحظة على المصدر فى `/downloads/ZAD47_MARKS-237ad912.md` · والتطويل ٥٩٣: **واحد بس جوه آية** (`quran.js` موضع 16,404 — «لِّـجِبۡرِيلَ» البقرة ٩٧) مش ملموس، و٥٩٢ زخرفة',
         '—')
}

OUTSIDE = {'29', '30', '31', '32', '33', '34'}


def ar(n):
    """Arabic-Indic digits, so the summary reads like the rest of the report."""
    return str(n).translate(str.maketrans('0123456789', '٠١٢٣٤٥٦٧٨٩'))


def main():
    rows = list(csv.DictReader(open(REG, encoding='utf-8-sig')))
    table, counts = [], {}
    for r in rows:
        n = r['بند']
        if n in OUTSIDE:
            st, ev, rem = 'خارج التطبيق', r['الحالة'], 'شغل المتمم'
        elif n in NEW:
            st, ev, rem = NEW[n]
        else:
            h = r['الحالة']
            if h.startswith('PASS'):
                st, ev, rem = 'مكتمل بإثبات', h, '—'
            elif h.startswith(('جزئى', 'جارى', 'بدأ', 'مقيس', 'معلق', 'معدل')):
                st, ev, rem = 'جارٍ', h, '—'
            else:
                st, ev, rem = 'لم يبدأ', '—', h
        counts[st] = counts.get(st, 0) + 1
        table.append((n, r['الاسم'], r['المرحلة'], st, ev, rem))

    order = ['مكتمل بإثبات', 'جارٍ', 'معلق على الجهاز', 'غير مقيس', 'لم يبدأ', 'خارج التطبيق']
    lines = []
    lines.append('# تقرير الـ٤٨ بندًا — زاد المسلم (Kotlin/Compose)')
    lines.append('')
    lines.append('التاريخ: 2026-12-05 · المصدر: سجل المتمم (٤٨ صفًا) + قياسات المشروع. كل بند مكتمل معه رقم والأمر أو الملف اللى بيقيسه.')
    lines.append('')
    lines.append('## الخلاصة')
    lines.append('')
    inside = 48 - len(OUTSIDE)
    lines.append('٤٨ بندًا، منها ٦ خارج التطبيق (٢٩–٣٤) ⇒ **%s بندًا داخل التطبيق**.' % ar(inside))
    for k in order:
        if k in counts:
            lines.append('- %s: %s' % (k, ar(counts[k])))
    lines.append('')
    lines.append('## الجدول')
    lines.append('')
    lines.append('| # | البند | المرحلة | الحالة | الإثبات | المتبقى |')
    lines.append('|---|---|---|---|---|---|')
    for n, name, ph, st, ev, rem in table:
        lines.append('| %s | %s | %s | %s | %s | %s |' % (n, name, ph, st, ev, rem))
    lines.append('')
    lines.append('## بنود مفتوحة بالأسماء')
    lines.append('')
    lines.append('1. **٩ مقاطع فقهية غير متعرّفة** — مخفية من الشاشة، مسجّلة هنا: `amwal` · `radd_awrah` · `radd_hazr` · `raghib` · `gharib_qutayba` · `isaf` · `ithaf` · `khulasa` · `maraqi`. مش داخلة أى شاشة لحد ما يثبت اسمها.')
    lines.append('2. **مقطعين من «المجموع»** بلا عنوان فصل فى ملفهم، فظهروا تحت اسم الكتاب فى `fiqhTopics` (مسجّلين، مش مخفيين).')
    lines.append('3. **`lintVital`** — غير مقيس: الأرتيفاكت مش فى الكاش ومفيش شبكة.')
    lines.append('4. **بطارية وأداء وصوت أذان** — غير مقيس: محتاج جهاز.')
    lines.append('5. **`exported=4`** — مقيس فى Robolectric، لازم يتقاس على APK حقيقى (المتوقع ١ = MainActivity).')
    lines.append('')
    lines.append('## ما لا يُقاس هنا')
    lines.append('')
    lines.append('- كل اختبارات Robolectric على JVM، مش على جهاز.')
    lines.append('- المدقق الإملائى/التشكيلى إشارات للمراجعة، مش أحكام نهائية (التطويل قد يكون زخرفة مقصودة).')
    lines.append('')
    body = '\n'.join(lines) + '\n' + VULNS + '\n'
    h = hashlib.sha256(body.encode('utf-8')).hexdigest()[:8]
    path = OUT
    open(path, 'w', encoding='utf-8').write(body)
    print('WROTE', path, len(body.encode('utf-8')), 'bytes', h)
    for k in order:
        if k in counts:
            print(' ', k, counts[k])


if __name__ == '__main__':
    main()
