# سجل البوابات — GATE_REGISTRY

> مولَّد من قياس فعلي، مش منقول. الشجرة: `integ10` = `4de9502`. القياس: `python3 tools/gates.py .` على ٢٢٩ بوابة محلية (٢٣٢ في `GATES`؛ ٣ CI-only).

> **حدود القياس:** الساندبوكس ٢ جيجا رام وسقف الجلسة ١٢٠ ثانية. البوابات اللي اتقتلت بـOOM أو ماخلصتش مكتوب عليها `not measured` بالسبب — **مش PASS ومش FAIL**.

## الحصيلة

| الحكم | العدد | من |
|---|---|---|
| PASS | 158 | 229 |
| FAIL | 41 | 229 |
| N/A | 6 | 229 |
| not measured | 24 | 229 |

**من الـ41 الحمرا: 25 بتمنع التسليم · 16 مؤجلة.**

**بوابات مش بتحكم (N/A / not measured):** G17 (N/A: مفيش loadAll) · G80 (N/A: مفيش كيستور على الجهاز — المقارنة مش مقاسة (N/A مش PASS) · دوّرنا في: /downloads) · G82 (N/A: مفيش رسم متولد (app/build/test-out/screens/render) — التست مرسمش، فالمراجع مش مق) · G107 (OOM/SIGKILL في الساندبوكس) · G122 (OOM/SIGKILL في الساندبوكس) · G123 (OOM/SIGKILL في الساندبوكس) · G124 (OOM/SIGKILL في الساندبوكس) · G179 (OOM/SIGKILL في الساندبوكس) · G137 (OOM/SIGKILL في الساندبوكس) · G170 (OOM/SIGKILL في الساندبوكس) · G183 (N/A: غير مقيس: tools/fuzz_baseline.tsv مش موجود — الليلي لسه ما ولّدش الـbaseline) · G206 (N/A: محتاج APK مبني وإثباته جنبه (ZAD_APK/ZAD_ATTESTATION) — الإثبات مش مقيس) · G622 (N/A: مفيش RESULTS/backup_restore.json — إثبات الاسترجاع مش متشغّل (N/A مش PASS)) · G227 (OOM/SIGKILL في الساندبوكس) · G301 (OOM/SIGKILL في الساندبوكس) · G400 (لم يكتمل داخل سقف التشغيل) · G401 (لم يكتمل داخل سقف التشغيل) · G402 (لم يكتمل داخل سقف التشغيل) · G403 (لم يكتمل داخل سقف التشغيل) · G404 (لم يكتمل داخل سقف التشغيل) · G580 (لم يكتمل داخل سقف التشغيل) · G581 (لم يكتمل داخل سقف التشغيل) · G582 (لم يكتمل داخل سقف التشغيل) · G480 (لم يكتمل داخل سقف التشغيل) · G481 (لم يكتمل داخل سقف التشغيل) · G303 (لم يكتمل داخل سقف التشغيل) · G372 (لم يكتمل داخل سقف التشغيل) · G690 (لم يكتمل داخل سقف التشغيل) · G700 (لم يكتمل داخل سقف التشغيل) · G413 (لم يكتمل داخل سقف التشغيل)

## الجدول

| G## | الحكم | الملف:السطر | بتقيس إيه | السبب لو حمرا | عطل منتج/بوابة | بتمنع/مؤجلة | المالك | الكاناري | إيه اللي محتاج يتعمل |
|---|---|---|---|---|---|---|---|---|---|
| G1 | PASS | tools/gates.py:127 | V-الصلاحيات: كل صلاحية معلنة مسجّلة بالاسم في قائمة واحدة، ومفيش شبكة | — | — | — | agent | yes (AndroidManifest.xml) | — |
| G2 | PASS | tools/gates.py:162 | المكوّنات المكشوفة: كل exported=true لازم معاه permission | — | — | — | agent | yes (AndroidManifest.xml) | — |
| G3 | PASS | tools/gates.py:182 | مفيش منبّه متكرر | — | — | — | agent | yes (AlarmScheduler.kt) | — |
| G4 | PASS | tools/gates.py:195 | AlarmScheduler فيه فحص الإذن + بديل غير دقيق + التقاط SecurityException | — | — | — | agent | yes (AlarmScheduler.kt) | — |
| G5 | PASS | tools/gates.py:209 | V58: المواقيت من PrayerSettings مش إحداثيات ثابتة | — | — | — | agent | yes (MainActivity.kt) | — |
| G6 | PASS | tools/gates.py:218 | V57: اسم ملف مؤقت فريد (مش target.name + ".tmp") | — | — | — | agent | yes (AtomicIo.kt) | — |
| G7 | PASS | tools/gates.py:228 | V56: DataStore.init محمى (synchronized/علم) ومش جوه مسار بيتنادى مع كل onCreate | — | — | — | agent | yes (Guard.kt, __files__) | — |
| G8 | FAIL | tools/gates.py:258 | V69: مفيش !! في كود كوتلن — في الشجرة كلها، مش في ملف واحد. | !!=5 · ملفات=939 · تستات_مستثناة=335 · كود_مقيس=4578477 حرف · app/src/main/java/com/zadmuslim/app2/ContentScreen.kt(1) · app/src/main/java/com/zadmusl | عطل منتج | بتمنع | agent | yes (ZpVerify.kt) | !!=5 · ملفات=939 · تستات_مستثناة=335 · كود_مقيس=4578477 حرف · app/src/main/java/com/zadmuslim/app2/ContentScreen.kt(1) · |
| G9 | PASS | tools/gates.py:299 | V86: decode بيرجّع S? **و**علامة التلف بتوصل للمستخدم (قراءة خارج ملف التعريف). | — | — | — | agent | yes (MainActivity.kt, PrayerAlarms.kt) | — |
| G10 | PASS | tools/gates.py:323 | V60/V62: مسار الرسم (@Composable) ممنوع فيه تحويل عارٍ على بيانات — إلا جوّه Guard.safe/try. | — | — | — | agent | yes (Screens.kt) | — |
| G11 | PASS | tools/gates.py:342 | V71: loadFailed لازم يكون مقروء. بيتكتب ومبيتقراش = شاشة تحميل أبدية بلا إعادة محاولة. | — | — | — | agent | yes (MainActivity.kt) | — |
| G12 | PASS | tools/gates.py:354 | V74: QTools.juz بلا فهرسة غير مفحوصة (j[n-1] / q[en[1]-2]) | — | — | — | agent | yes (QTools.kt) | — |
| G13 | PASS | tools/gates.py:369 | V75: parseManifest بيتعامل مع ملف فاضى قبل lines[0] | — | — | — | agent | yes (ZpkReader.kt, __files__) | — |
| G14 | PASS | tools/gates.py:396 | فشل صامت: Data.kt ميفقدش مفتاح بلا إشعار | — | — | — | agent | yes (Data.kt) | — |
| G15 | PASS | tools/gates.py:405 | Hijri.table بلا cast غير مفحوص | — | — | — | agent | yes (Data.kt) | — |
| G16 | PASS | tools/gates.py:420 | V51: كل باك مشحون داخل شرط ready (newReader مش برّه) | — | — | — | agent | yes (Packs.kt) | — |
| G17 | N/A | tools/gates.py:433 | V80: كل ملف بيتقرأ فى loadAll ليه schema — مفيش ملف بيدخل بلا فحص | — | — | — | agent | yes (MainActivity.kt) | توفير الدليل الناقص: مفيش loadAll |
| G18 | PASS | tools/gates.py:450 | V46: مفيش Data.quran[n-1] بلا فحص حدود + الاستيراد بيفلتر 1..114 | — | — | — | agent | yes (Backup.kt) | — |
| G19 | PASS | tools/gates.py:461 | صفر catch فاضى في شجرة التطبيق | — | — | — | agent | yes (Screens.kt) | — |
| G20 | PASS | tools/gates.py:485 | V45: النسخة الاحتياطية ليها وضعان — keystore + كلمة سر PBKDF2، والقديم لسه مقبول | — | — | — | agent | yes (Backup.kt) | — |
| G21 | PASS | tools/gates.py:503 | V76/V78: الباك بيترفض بلا مانيفست، وفشل نسخ المانيفست بيتسجل | — | — | — | agent | yes (Packs.kt) | — |
| G22 | FAIL | tools/gates.py:532 | V47: كل كتابة حالة مشفّرة لازم تتفوّض لخيط منفصل. القاعدة على الشجرة كلها (مش Store.kt بس): | مواضع_كتابة_مباشرة=18 بره_writer.execute=16 ['ZadIdentity.kt:221', 'Themes22.kt:192', 'BackupIo.kt:240'] · متزامنة_مسجّلة=1 ['Store.kt:persistNow'] ·  | عطل منتج | بتمنع | agent | yes (Security.kt) | مواضع_كتابة_مباشرة=18 بره_writer.execute=16 ['ZadIdentity.kt:221', 'Themes22.kt:192', 'BackupIo.kt:240'] · متزامنة_مسجّل |
| G23 | PASS | tools/gates.py:564 | V73: أدوات الفحص (fun main) مش بتتشحن — كل موديول فيه fun main لازم يستثنيه من الـjar. | — | — | — | agent | yes (__files__) | — |
| G24 | PASS | tools/gates.py:606 | V59: مفيش قراءة باك بلا تحقق من كود التطبيق. | — | — | — | agent | yes (Screens.kt) | — |
| G25 | PASS | tools/gates.py:640 | V44: المواقيت بتتحول للمنطقة الزمنية مش بجمع حسابى على منتصف الليل | — | — | — | agent | yes (PrayerAlarms.kt) | — |
| G26 | FAIL | tools/gates.py:649 | V67: حالة الكاش زوج واحد غير قابل للتغيير (مفيش سباق بين حقلين) | ملفات_مطابقة=1 · حقول_متزامنة=3 · زوج_واحد=1 · حقلين_منفصلين=0 · حقول_شاردة=1 // حقول شاردة: lastRejected | عطل منتج | بتمنع | agent | yes (KBank.kt, __files__) | ملفات_مطابقة=1 · حقول_متزامنة=3 · زوج_واحد=1 · حقلين_منفصلين=0 · حقول_شاردة=1 // حقول شاردة: lastRejected |
| G27 | PASS | tools/gates.py:678 | V89: الباك بيمر على التحقق جوه DataStore.init (مش بيتخطى) وهاشه مسجّل في التقرير | — | — | — | agent | yes (Guard.kt, __files__) | — |
| G28 | PASS | tools/gates.py:741 | فهرس محسوب (فيه + أو -) داخل مسار الرسم بلا فحص حدود — لازم getOrNull/indices/coerceIn. | — | — | — | agent | yes (Screens.kt) | — |
| G29 | PASS | tools/gates.py:716 | V89: مسار واحد للباكات — القارئ بياخد من DataStore.dir ومفيش نسخة تانية في filesDir/packs | — | — | — | agent | yes (Packs.kt, __files__) | — |
| G35 | PASS | tools/gates.py:772 | ودجت الشاشة الرئيسية معلن ومكمّل: لكل receiver فيه meta-data appwidget.provider لازم | — | — | — | agent | yes (AndroidManifest.xml) | — |
| G30 | PASS | tools/gates.py:811 | الزجاج: المواصفة موجودة بأرقامها، وفيه تنفيذ حقيقى بياخد رقمه من التوكن. | — | — | — | agent | yes (HomeScreen.kt) | — |
| G33 | PASS | tools/gates.py:858 | القارئات مصمتة: النص الشرعى مش بيتحط على طبقة مميّعة. | — | — | — | agent | yes (ZadDesign.kt, __files__) | — |
| G53 | PASS | tools/gates.py:995 | كل كتاب في الكتالوج ملفه بيفتح بالماركر اللي الكود بيدوّر عليه. | — | — | — | agent | yes (__cat__) | — |
| G54 | PASS | tools/gates.py:1056 | حضور الكتاب من **مانيفست الباكات**، مش من فك الباكات. | — | — | — | agent | yes (__cat__) | — |
| G55 | PASS | tools/gates.py:1101 | صفوف `src:"direct"` لازم تكون قابلة للفتح فعلًا: shape وglob وfiles، وعدد الأجزاء قد عدد الملفات. | — | — | — | agent | yes (__cat__) | — |
| G189 | PASS | tools/gates.py:943 | كل id في ZAD_READER_IDS له شاشة فعلية: `ScreenDef(id)` أو `SpecRegistry.of(id)`. | — | — | — | agent | yes (__files__) | — |
| G232 | PASS | tools/gates.py:1291 | سجل تخصيص أرقام البوابات: رقم واحد = مالك واحد. (2026-12-13: G228 اتكتب مرتين عند وكيلين.) | — | — | — | agent | yes (__files__) | — |
| G233 | PASS | tools/gates.py:1184 | ملف مولّد بيتغيّر بمولّده، مش بإيد. (2026-12-13: Integrity.kt اتعدّل بإيد مرتين.) | — | — | — | agent | yes (__files__) | — |
| G234 | PASS | tools/gates.py:1198 | شِردة فيها فشل لازم تفشل: السكربت بيتنفّذ بأرقام مزروعة، مش بيتقرا كنص. | — | — | — | agent | yes (__files__) | — |
| G235 | PASS | tools/gates.py:1209 | باتش بيتحسب «اتطبق» بس لما يتطبق فعلًا والنتيجة تُصرَّف (2026-12-13: ستة عيوب عدّت --check). | — | — | — | agent | yes (__files__) | — |
| G236 | PASS | tools/gates.py:1230 | نص حالة التنبيه من رمز واحد — التستات ما بتقيسش الكلام العربي. (AE1) | — | — | — | agent | yes (__files__) | — |
| G237 | FAIL | tools/gates.py:1235 | تست بيفتح الرئيسية لازم يتخطى بوابة استيراد المصحف. (AE2) | 23 ملف بيفتح الرئيسية · 7 منهم بلا تخطي: app/src/test/java/com/zadmuslim/app2/NavDiagTest.kt, app/src/test/java/com/zadmuslim/app2/SigBlockedTest.kt,  | عطل منتج | مؤجلة | agent | yes (__files__) | 23 ملف بيفتح الرئيسية · 7 منهم بلا تخطي: app/src/test/java/com/zadmuslim/app2/NavDiagTest.kt, app/src/test/java/com/zadm |
| G238 | FAIL | tools/gates.py:1239 | `grep / head` ممنوع كحكم في سكربتات الأدوات (2026-12-13: head -20 خبّى السطر ٥٩٢). | SCANNED=553 HITS=121 · PIPE_HEAD tools/perf_device.sh:57 — stamp="$(adb shell "cat /proc/uptime; input tap $xy" 2>/dev/null / head -1)"; PIPE_HEAD too | عطل منتج | مؤجلة | agent | yes (__files__) | SCANNED=553 HITS=121 · PIPE_HEAD tools/perf_device.sh:57 — stamp="$(adb shell "cat /proc/uptime; input tap $xy" 2>/dev/n |
| G465 | PASS | tools/gates.py:1248 | الواجهة تقول الحقيقة: صفر نتيجة قوية ⇒ NO_STRONG، والضعيف يتعلّم «قريب». (2026-12-13) | — | — | — | agent | yes (__files__) | — |
| G36 | PASS | tools/gates.py:2686 | M6-ب: عدّاد البطارية دقيق — يساوي الصلوات المجدولة، مش «أقل من السقف» | — | — | — | agent | yes (SelfRepairM6.kt) | — |
| G37 | PASS | tools/gates.py:2724 | M6-ج: حاجز خطأ لكل شاشة — مسار فتح واحد، الـprobe جوّه ScreenBarrier.open، والحاجز العام مركّب | — | — | — | agent | yes (SelfRepairM6.kt) | — |
| G38 | PASS | tools/gates.py:2748 | M6-د: سجل أخطاء داخلى محدود بلا إنترنت | — | — | — | agent | yes (SelfRepairM6.kt) | — |
| G39 | FAIL | tools/gates.py:2766 | M6-هـ: زرار فحص شامل ٣٠ دورة بنتيجة رقمية | الزرار مش بينادى SelfCheck.run(30) | عطل منتج | بتمنع | agent | yes (SelfRepairM6.kt) | الزرار مش بينادى SelfCheck.run(30) |
| G40 | PASS | tools/gates.py:2780 | M6-و: حارس أداء — زمن فتح الشاشة والبحث | — | — | — | agent | yes (SelfRepairM6.kt) | — |
| G41 | PASS | tools/gates.py:2810 | M6-أ: فحص بصمة عند البدء + إصلاح من الأصل. | — | — | — | agent | yes (SelfRepairM6.kt) | — |
| G42 | PASS | tools/gates.py:2871 | M3: سقف ١٠٠ ميجا محروس في البناء + حزمة المحتوى مخرج بناء منفصل ببصمتها. | — | — | — | agent | yes (__files__) | — |
| G43 | PASS | tools/gates.py:2924 | M3: استيراد حزمة المحتوى ما بيعلقش الشاشة ولا بيسيب ملف ناقص. | — | — | — | agent | yes (__files__) | — |
| G44 | PASS | tools/gates.py:2961 | M8: بوابة البصمات بتقيس البايتات اللي هتتشحن، ومفاتيحها نسبة لجذر assets. | — | — | — | agent | yes (__files__) | — |
| G45 | PASS | tools/gates.py:3010 | M7: ملف مرجع غايب ما يفشّلش تستات مالهاش علاقة بيه (مفيش TestPaths.ref في مُهيّئ صنف) | — | — | — | agent | yes (CalendarTest.kt) | — |
| G46 | PASS | tools/gates.py:3034 | M7: عدّاد تغطية السلوك مسقوف بالأسماء ومتقاس من الشجرة، مش رقم بيتزحلق | — | — | — | agent | yes (BehaviorCoverageTest.kt) | — |
| G47 | PASS | tools/gates.py:3073 | M7: عيّنة VolIntegrityWiringTest لازم تكون مسار متثبّت — مسار مش في الخريطة بيرمي NPE قبل أي تأكيد | — | — | — | agent | yes (VolIntegrityWiringTest.kt) | — |
| G48 | FAIL | tools/gates.py:3111 | M7: أي تست بيرسم صورة لازم يتأكد إن الصورة اتكتبت — غير كده بيعدّي وهو مش بيمحر أي حاجة | BigClearShotsTest.kt: بيسجل من غير record / BigClearShotsTest.kt: بيسجل من غير record | عطل بوابة/سجل | مؤجلة | agent | yes (ScreenRenderTest.kt) | BigClearShotsTest.kt: بيسجل من غير record / BigClearShotsTest.kt: بيسجل من غير record |
| G49 | FAIL | tools/gates.py:3151 | M7: كتالوج oi_books.json لازم يعدي شروط القارئ: أنواع صحيحة، تصنيفات معروفة، أسماء فريدة، وبصمة مطابقة | VERDICT: FAIL -> LicencesTest.noTwoVisibleBooksShareAName, PackPinsTest.oiBooksMatchesItsPin | عطل منتج | بتمنع | agent | yes (__cat__) | VERDICT: FAIL -> LicencesTest.noTwoVisibleBooksShareAName, PackPinsTest.oiBooksMatchesItsPin |
| G50 | PASS | tools/gates.py:3193 | M8: محتوى الباك — مدخل نصّه رسالة خطأ شبكة أو بلا حرف عربي واحد مايعديش البوابة. | — | — | — | agent | yes (__pack__) | — |
| G56 | PASS | tools/gates.py:3410 | مسار شجرة = مسار مدخل باك متشحن => الباك بيخفي الاصلاح. مانيفست يتيم = N/A بسبب. | — | — | — | agent | yes (__shadow__) | — |
| G57 | PASS | tools/gates.py:3431 | screens_snap.json سليم بنيويًا — والعدد مقيس/محتاج مطبوع، والنقص مش سبب فشل. | — | — | — | agent | yes (__snap__) | — |
| G58 | FAIL | tools/gates.py:3461 | `tools/TREE_MANIFEST.txt` مطابق للشجرة. الملف ده بيتقرا كدليل، | انحراف=212 · هاش_اتغيّر=139 · زايد_في_المانيفست=2 · ناقص_منه=71 · ملفات=3686 · .github/workflows/app-tests.yml · .github/workflows/ci-apk.yml · .githu | عطل بوابة/سجل | مؤجلة | agent | yes (__manifest__) | انحراف=212 · هاش_اتغيّر=139 · زايد_في_المانيفست=2 · ناقص_منه=71 · ملفات=3686 · .github/workflows/app-tests.yml · .github |
| G59 | PASS | tools/gates.py:3520 | الإصلاح الذاتي مدمج في دورة حياة التطبيق (2026-12-10). | — | — | — | agent | yes (MainActivity.kt) | — |
| G60 | PASS | tools/gates.py:3597 | «فحص شامل» في الإعدادات = دورة واحدة، والأرقام المعروضة من نتيجة التشغيل مش من نص ثابت. | — | — | — | agent | yes (SelfCheckScreen.kt) | — |
| G61 | PASS | tools/gates.py:3698 | بوابة التناغم: الأداة موجودة، وبتقيس التلاتة، **وبتمسك عطل مزروع في كل واحدة**. | — | — | — | agent | yes (harmony_gate.py) | — |
| G62 | PASS | tools/gates.py:3823 | المهام اللي اتبدت ومخلصتش بتتسجل قبل ما تبدأ، وبتتقرا بعد كده. | — | — | — | agent | yes (OpLedger.kt) | — |
| G156 | PASS | tools/gates.py:3868 | G156: الإقامة تُعرض كتفضيل مستخدم، مش كمواقيت مسجد معلنة. | — | — | — | agent | yes (__files__) | — |
| G63 | PASS | tools/gates.py:3920 | المصحف مقيس: ١١٤ سورة، مجموع الآيات في quran.js = عدد مفاتيح quran_pages.json، | — | — | — | agent | yes (__quran__) | — |
| G64 | PASS | tools/gates.py:4019 | حرف واحد اتغيّر في المصحف ⇒ البصمة تتغيّر ⇒ FAIL. المقارنة على النص العادي (مسافات موحّدة). | — | — | — | agent | yes (__qurantext__) | — |
| G65 | PASS | tools/gates.py:4064 | quran_pages.json = [صفحة، جزء ١-٣٠، حزب ١-٦٠، ربع ١-٢٤٠، سجدة ٠/١] لكل آية. | — | — | — | agent | yes (__quranidx__) | — |
| G66 | PASS | tools/gates.py:4169 | عقد الـ١٥ سطر في صفحة المصحف (2026-12-10). بوابة بنيوية: بتقيس **الترتيب والربط** في كود MushafFlow.kt، | — | — | — | agent | yes (MushafFlow.kt) | — |
| G67 | FAIL | tools/gates.py:4239 | التقويمات الأربعة: العدّادات المسجّلة في tools/calendar_ref.json لازم تكون كاملة، وبصمات كود التقويم | كود التقويم اتغيّر بعد آخر قياس (Coptic.kt) — أعِد: python3 tools/calendar_ref.py . | عطل منتج | بتمنع | agent | yes (Coptic.kt) | كود التقويم اتغيّر بعد آخر قياس (Coptic.kt) — أعِد: python3 tools/calendar_ref.py . |
| G68 | PASS | tools/gates.py:4485 | كتلة المصحف ٨٤٪ — البوابة في tools/g68_content_lines.py، وهنا التنفيذ + شرط إن التصميم موجود. | — | — | — | agent | yes (__mushaf__) | — |
| G70 | PASS | tools/gates.py:4546 | تدقيق نصّي حرف حرف على كل أصل مشحون | — | — | — | agent | yes (__text__) | — |
| G71 | PASS | tools/gates.py:4643 | الأحداث والحقائق: صفر مدخل بلا مصدر · مفتاح صحيح · صفر تكرار متضارب · التغطية المسجّلة = المقيسة. | — | — | — | agent | yes (__otd__, __otdwire__) | — |
| G72 | PASS | tools/gates.py:4929 | الحفظ: الجدولة مسقوفة ومحكومة — الفشل مايوسّعش، الفاصل في 1..365، ease ماينزلش تحت 1.3. | — | — | — | agent | yes (__edit__) | — |
| G155 | PASS | tools/gates.py:5050 | G155: مخزن تقدّم واحد للحفظ — مفيش جدول مراجعة تاني في التطبيق. | — | — | — | agent | yes (__append__) | — |
| G73 | PASS | tools/gates.py:4961 | الختمة: الصفحات متصلة 1..605، الورد اليومي مسقوف، ومفيش حالة بتضيع. | — | — | — | agent | yes (__edit__) | — |
| G74 | PASS | tools/gates.py:4985 | البحث: التطبيع العربي متماثل وثابت — نفس الدالة على النص وعلى أجزائه، والتست بيثبت التماثل. | — | — | — | agent | yes (__edit__) | — |
| G75 | PASS | tools/gates.py:5014 | السند والتخريج: الحالة من {ok,no-chain,empty,timeout} بس، وmatnAt داخل حدود النص، والتست موجود. | — | — | — | agent | yes (__edit__) | — |
| G79 | PASS | tools/gates.py:5193 | كل شاشة مسجّلة: مصدر بيانات مقروء من الشجرة · كل موديول له مستهلك · كل شاشة ليها مصدر مغطاة بتست. | — | — | — | agent | yes (Screens.kt, __files__) | — |
| G157 | PASS | tools/gates.py:5234 | G157: initialLayout في res/xml لكل ودجت = الـlayout اللي الكلاس بيرفعه فعلًا. | — | — | — | agent | yes (__edit__) | — |
| G76 | PASS | tools/gate_qask.py:21 | محرك الأسئلة المحسوب: ٤ أنواع و٤٠ سؤالًا مطبَّعة بـSearchNorm | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G125 | PASS | tools/gate_reach.py:266 | صفر تعريف خامل — كل تعريف علوي في main وcore له مستهلك بره ملفه | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__append__) | — |
| G127 | PASS | tools/gates.py:5327 | أي ملف في مدخل androidTest (app/src/androidTest أو rig) بيستورد سطح مكتب ⇒ FAIL. | — | — | — | agent | yes (__append__) | — |
| G128 | PASS | tools/gate_owners.py:92 | ملكية الملفات — ملف واحد مالك واحد، وپاتش مش بيلبس حد ملف مش بتاعه | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (ZadPlantedUnowned128.kt) | — |
| G129 | PASS | tools/gate_cities.py:22 | المدن: إحداثي متحقق لكل مدينة، ومفيش مدينة بره مصر، والعدد ما ينقصش | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__append__) | — |
| G131 | PASS | tools/gate/gate_lzma_format.py:44 | كل ملف .lzma في الشجرة بصيغة LZMA-alone (مش XZ) | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G126 | PASS | tools/gate_mushaf_manifest.py:24 | مانيفست حزمة المصحف = ناتج توليدها من بايتاتها (صفر انحراف) | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__append__) | — |
| G77 | PASS | tools/gates.py:5402 | ميزانية الطاقة + التوافق: كل بند مقيس من الشجرة، وواجهة حديثة واحدة غير محمية تفشّل البوابة. | — | — | — | agent | yes (__files__) | — |
| G78 | FAIL | tools/gates.py:5459 | الوصول: روابط ميتة = صفر، وشاشات بلا مسار = صفر. الفشل بالأسماء، مش بكلمة. | مسجّلة=280 · أهداف_تنقّل=30 · روابط_ميتة=0 · مسارات_قديمة_ميتة=0 · روابط_ميتة_من_بيانات=0 · بلا_مسار_وصول=0 · غير_مقيس=13 — غير مقيس جديد مش مسجّل=1:  | عطل منتج | بتمنع | agent | yes (__files__) | مسجّلة=280 · أهداف_تنقّل=30 · روابط_ميتة=0 · مسارات_قديمة_ميتة=0 · روابط_ميتة_من_بيانات=0 · بلا_مسار_وصول=0 · غير_مقيس=1 |
| G80 | N/A | tools/gates.py:5599 | 2026-12-11: النسخة الأنضج — بتفشل كمان على pin مكان بديل، ومش بترجع PASS من غير كيستور. | — | — | — | agent | yes (__files__) | توفير الدليل الناقص: مفيش كيستور على الجهاز — المقارنة مش مقاسة (N/A مش PASS) · دوّرنا في: /downloads/zadbuild/ |
| G82 | N/A | tools/gates.py:5762 | لقطة مرجعية لكل شاشة · أي فرق بصري فوق عتبة الضجيج = FAIL · مرجع بلا رسم = FAIL. | — | — | — | agent | yes (__golden__, __goldenall__) | توفير الدليل الناقص: مفيش رسم متولد (app/build/test-out/screens/render) — التست مرسمش، فالمراجع مش مقارنة (N/A  |
| G83 | PASS | tools/gates.py:5864 | كل شاشة مسجّلة ليها مواصفة بيانات · العدد اليدوي مسقوف في ملف، وزيادته FAIL. | — | — | — | agent | yes (__spec__) | — |
| G84 | FAIL | tools/gates.py:5958 | الفحص الإملائي لنصوص الكتب: أي خطأ اتصلح ما يرجعش | باك اتغيّر أو جديد بلا تثبيت: app/src/main/assets/oi_new6.pack — أعد التدقيق وpin | عطل منتج | بتمنع | agent | yes (__files__) | باك اتغيّر أو جديد بلا تثبيت: app/src/main/assets/oi_new6.pack — أعد التدقيق وpin |
| G86 | PASS | tools/gates.py:6027 | G86: بصمات الحزم المشحونة. | — | — | — | agent | yes (__pack__) | — |
| G92 | PASS | tools/gates.py:6137 | شاومي/هواوي وغيرها: جدول الرومات + الكاشف + <queries> + سلسلة الرجوع — كلهم مقيسين. | — | — | — | agent | yes (__edit__) | — |
| G87 | PASS | tools/gates.py:6194 | لمس ٤٤: حد اللمس من توكن ≥ ٤٤، وكل مسار ضغط بياخده بعد الـclickable (قبله مساحة اللمس بتفضل صغيرة). | — | — | — | agent | yes (DesignSpec.kt) | — |
| G88 | PASS | tools/gates.py:6199 | تباين ٤٫٥: محسوب على لوحة الأدوار اللي الشاشات بترسم بيها لكل سمة واتجاه، + قاعدة إن التمييز (٣٫٠) ما يتلوّنش بيه نص صغي | — | — | — | agent | yes (__files__) | — |
| G89 | PASS | tools/gates.py:6204 | حركة ٢٠٠–٣٠٠ بمنحنى واحد: كل انتقال في المدى، صفر مدة مكتوبة بالإيد، منحنى واحد، والضغط والتتابع بحدودهم. | — | — | — | agent | yes (__files__) | — |
| G91 | PASS | tools/gates.py:6282 | المحتوى هو البطل: نص الورقة واخد عرضها وطولها، شريط السورة تزيين صغير، الكروم برّه الورقة محدود، دور المحتوى أكبر دور، و | — | — | — | agent | yes (__files__) | — |
| G90 | PASS | tools/gates.py:6365 | سقف تكبير لكل دور موجود، ومطبَّق فعلاً في رسم النص، ومتزايد مع صغر الدور. | — | — | — | agent | yes (__edit__) | — |
| G95 | PASS | tools/gates.py:6409 | توافق النسخ الاحتياطي: الملف القديم بيتقرا ويتنقل، مش بيضيع — وبلا تخمين في الحفظ. | — | — | — | agent | yes (__files__) | — |
| G94 | PASS | tools/gates.py:6466 | الإجراء الأساسي في النص السفلي: الشريط موجود ومظبوط، كل زر مصنّف، والمصنّف «تحت» جوّه الشريط فعلاً. | — | — | — | agent | yes (__files__) | — |
| G96 | PASS | tools/gates.py:6536 | أرقام البطارية مقيسة: صفر رقم مكتوب بالإيد، الخطة محسوبة من الكود، والفحص بيقرا من الجهاز. | — | — | — | agent | yes (__files__) | — |
| G97 | PASS | tools/gates.py:6581 | أي `onClick = {}` في كود التطبيق = زر ميت. والنص القرائي لازم يبقى كارت مش صف قابل للضغط. | — | — | — | agent | yes (__append__) | — |
| G99 | PASS | tools/gates.py:6699 | كل موديول له نداء مباشر من ملف تاني، أو مسجّل بالاسم كقرار في INTEGRATION_BASELINE.tsv. | — | — | — | agent | yes (__files__) | — |
| G101 | PASS | tools/gates.py:6798 | رد الفعل على اللمس والأيقونات: كل جزء معلن في tools/INTERACTION.txt موجود في ملفه، | — | — | — | agent | yes (__files__) | — |
| G107 | not measured | tools/gates.py:6972 | العنوان معزول عن المتن — بالدليل، مش بالترقيم. | — | — | — | agent | yes (__g107prov__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G140 | PASS | tools/gates.py:7129 | علامات البنية (ms### · $BIO_MAN$) ما تظهرش في العرض + الحروف العربية قبل = بعد | — | — | — | agent | yes (__empty__, __files__) | — |
| G108 | FAIL | tools/gates.py:7143 | صفر بوابة ميتة: كل تسجيل (append · extend · القائمة الأولية) قبل نقطة الدخول، | بوابات مسجّلة بعد نقطة الدخول (مش بتتنفّذ أبدًا): G413 · المكتوب قبلها=172 · المسجّل=232 | عطل منتج | بتمنع | agent | yes (__self__) | بوابات مسجّلة بعد نقطة الدخول (مش بتتنفّذ أبدًا): G413 · المكتوب قبلها=172 · المسجّل=232 |
| G85 | PASS | tools/gates.py:7205 | نصوص التطبيق: أي خطأ إملائي اتصلح ما يرجعش | — | — | — | agent | yes (__files__) | — |
| G111 | FAIL | tools/gates.py:7326 | البوابة الحيّة: الحكم المحلي + موديول `tools/gate_snap_keys.py`. | معروض=277 (يدوي=194 · مواصفة=10 · مولّد بمحتوى/مسار=83) · بلا محتوى=0 · مخزون=3 // السجل فيه شاشات ليها محتوى=7: arbaeenT · b20Mutash · imam169 · matn | عطل بوابة/سجل | مؤجلة | agent | yes (__files__) | معروض=277 (يدوي=194 · مواصفة=10 · مولّد بمحتوى/مسار=83) · بلا محتوى=0 · مخزون=3 // السجل فيه شاشات ليها محتوى=7: arbaeen |
| G117 | FAIL | tools/gates.py:7451 | كل بصمة في Integrity.kt لازم تطابق الملف اللي على القرص — بالاسم والرقم. | بصمات مش مطابقة=1 · مفقود=0 — oi_books.json (مثبّت 4afd450b/341962 · فعلى 6cd18258/350859) | عطل منتج | بتمنع | agent | yes (__files__) | بصمات مش مطابقة=1 · مفقود=0 — oi_books.json (مثبّت 4afd450b/341962 · فعلى 6cd18258/350859) |
| G118 | PASS | tools/gates.py:7492 | ممنوع مسار مكرّر في Integrity.FILES: المكرر بيخلي البصمة الأولى ميتة مش بتتقاس. | — | — | — | agent | yes (__files__) | — |
| G112 | PASS | tools/gates.py:7525 | zpk: كل قراءة بحجم معلن من الفهرس بيتسبق بسقف الجهاز قبل الحجز. | — | — | — | agent | yes (__files__) | — |
| G113 | PASS | tools/gates.py:7572 | content: كل فشل قراءة باك بيتسجل بالاسم — صفر catch صامت، والسجل مسقوف. | — | — | — | agent | yes (__files__) | — |
| G114 | PASS | tools/gates.py:7620 | cryptolab: مخبر تشفير على الـJVM بس — ممنوع أي موديول يشحنه أو كود التطبيق يستورده. | — | — | — | agent | yes (__files__) | — |
| G102 | PASS | tools/gates.py:7665 | تغطية الحالات: عدد شاشات القوايم اللي بتستخدم مكوّن الحالات الموحّد ما يقلّش. | — | — | — | agent | yes (__files__) | — |
| G116 | PASS | tools/gates.py:7715 | المحتوى سنّي فقط: مصدر كل كتاب في الكتالوج من المدرسة السنّية | — | — | — | agent | yes (__files__) | — |
| G119 | PASS | tools/gates.py:7762 | كل *Test.kt فيه @Test واحد على الأقل — الاسم لوحده مش دليل. | — | — | — | agent | yes (__files__) | — |
| G120 | PASS | tools/gates.py:7801 | مُعرِّف SCREAMING_SNAKE مستخدم لازم تعريف في نفس الـpackage (مش تحليل أنواع) | — | — | — | agent | yes (__files__) | — |
| G121 | PASS | tools/gates.py:7871 | شاشة معلنة لازم لها مسار وصول مقيس · وكل مفتاح Prefs له كاتب وقارئ (مش مفتاح ميت). | — | — | — | agent | yes (__files__) | — |
| G122 | not measured | tools/gates.py:7984 | عنوان أطول من ١٢٠ حرفًا — عنوان مش عنوان، ده فقرة اتاخدت مكان العنوان. | — | — | — | agent | yes (__g107__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G123 | not measured | tools/gates.py:7995 | عنوان مكرر من أول المتن — **بس لما إحنا نكون كررناه**. | — | — | — | agent | yes (__g107__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G124 | not measured | tools/gates.py:8039 | قسم بمتن فاضي — **يفشل على اللي بلا سند من المصدر بس**. | — | — | — | agent | yes (__g107__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G179 | not measured | tools/gates.py:8110 | ضم أقسام oi وقت العرض: صفر كتلة بلا نص، والحروف قبل = بعد | — | — | — | agent | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G133 | PASS | tools/gate_removed.py:285 | سجل الحذف — كل بند اتقرر حذفه غايب، ومفيش بند بيرجع | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G137 | not measured | tools/gate_idx_parts.py:166 | الفهرس مطابق للأجزاء | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__edit__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G134 | PASS | tools/gate_names.py:22 | صفر تعارض أسماء — WORK_NAMES.tsv هو المرجع الواحد | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G139 | PASS | tools/gate_work_paths.py:64 | كل عمل بيشحن نص له صف واحد بالمسار المعلن — صفر مجلد بلا صف وصفر صف بلا ملف | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__, __files_rm__) | — |
| G135 | PASS | tools/gate_hidden.py:111 | الصفوف المخفية مسجّلة ومفسّرة — صفر إخفاء بلا سبب مكتوب | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G138 | PASS | tools/gates.py:8219 | خريطة الصفحات تطابق توزيع الآيات المشحونة | — | — | — | agent | yes (__files__) | — |
| G141 | PASS | tools/gates.py:8253 | كتالوج السمات واحد (SPEC + EXTRA) ومفيش كتالوج تاني | — | — | — | agent | yes (__files__) | — |
| G441 | PASS | tools/gate/gate_guard_discard.py:115 | (ok, detail) لـgates.py — None = غير مقيسة، مش نجاح. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G442 | PASS | tools/gate/gate_regex_alt_order.py:109 | (ok, detail) لـgates.py — وNone معناها غير مقيسة، مش نجاح. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G443 | PASS | tools/gate/gate_test_tag_exists.py:288 | كل تاج بيشاور عليه تست موجود في كود الإنتاج (testTag · tag = · الثوابت · القوالب · fixtures بالاسم) | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G328 | FAIL | tools/gates.py:8306 | تقسيم أقسام oi مطابق للمصدر: بصمة العناوين + نسبة التقسيم | كتب=1 · 1 مخالف: olr: عناوين المشحون ≠ عناوين المصدر | عطل منتج | بتمنع | agent | yes (__files__) | كتب=1 · 1 مخالف: olr: عناوين المشحون ≠ عناوين المصدر |
| G329 | PASS | tools/gates.py:8330 | 2026-12-14 (main): البوابة بقت من المصدر نفسه — بايت ببايت، مش رقم مكتوب بالإيد. | — | — | — | agent | yes (__files__) | — |
| G366 | FAIL | tools/gate_markup_parity.py:72 | صفر أثر ترميز في المتن المشحون | 3 ملف ظاهر فيه أثر ترميز من 707 · hidden_markup=1 من 9 (umdat01.lzma): dalil14007.lzma: <span×1 · dalil14008.lzma: <span×1 · jarh01.lzma: </span×6 | عطل منتج | بتمنع | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | 3 ملف ظاهر فيه أثر ترميز من 707 · hidden_markup=1 من 9 (umdat01.lzma): dalil14007.lzma: <span×1 · dalil14008.lzma: <span |
| G142 | PASS | tools/gates.py:8382 | صفر علامة تعارض في الشجرة (ملف بعلامة = مش مبني) | — | — | — | agent | yes (__files__) | — |
| G143 | FAIL | tools/gates.py:8401 | صفر ملف فاضي/تالف في الأصول (٠ بايت أو بصمة مختلفة) | G143 FAIL · 1 مخالفة · ملفات 1294 · مانيفست 1994 · 572.9 MB | عطل بوابة/سجل | بتمنع | agent | yes (__files__) | G143 FAIL · 1 مخالفة · ملفات 1294 · مانيفست 1994 · 572.9 MB |
| G170 | not measured | tools/gates.py:8434 | أقواس البنية في oi_lz: العدّ والرأس زي خط الأساس + كاناري | — | — | — | agent | yes (__lzma__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G146 | PASS | tools/gate_screen_origin.py:112 | أصل الشاشة: كل شاشة يدوية ScreenDef · العدد مسقوف · GenEntry سليمة | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G145 | PASS | tools/gate_topic_pages.py:247 | ١١٤ صفحة مقاسة من المحتوى المشحون. (ok, رسالة) — ورسالة فيها كل الأرقام. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__topicpages__) | — |
| G147 | PASS | tools/gate_no_composed_tags.py:179 | شكل البوابة اللي `tools/gates.py` بينادي عليه: (ok, رسالة). | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G148 | FAIL | tools/gate_tests_filters.py:143 | كل --tests في أي workflow بيطابق ملف متتبَّع (Gradle بيرجّع نجاح على صفر مطابقة) | فلاتر ما بتطابقش أي ملف=1 من 11 [judge.yml: $F] | عطل منتج | مؤجلة | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | فلاتر ما بتطابقش أي ملف=1 من 11 [judge.yml: $F] |
| G144 | FAIL | tools/gates.py:8569 | وصلة الميزات: جرد مولَّد من الكود، وكل `wired` مشاور على رمز حيّ | ميزات=189 (wired=109 · partial=4 · queued=2 · owed=3 · unavailable=63 · missing=8) · شاشات=132 · جديد=2 · دليل ميت=3 [مولّد: home — النمط راح من Gen71 | عطل بوابة/سجل | مؤجلة | agent | yes (__files__) | ميزات=189 (wired=109 · partial=4 · queued=2 · owed=3 · unavailable=63 · missing=8) · شاشات=132 · جديد=2 · دليل ميت=3 [مو |
| G159 | PASS | tools/gates.py:8675 | كل شاشة معلنة ملفها موجود — شاشة بلا أصل = FAIL | — | — | — | agent | yes (__append__) | — |
| G158 | FAIL | tools/gates.py:8688 | مخازن البصمات متسقة مع القرص — صفر بصمة متأخرة | مدخلات=8199 · مقيسة=6237 · مش على القرص=1962 · متأخرة=141 // Integrity.kt: oi_books.json (مسجّل 4afd450bea60… · القرص 6cd18258c6c6…) · assets_sha256.t | عطل بوابة/سجل | بتمنع | agent | yes (__files__) | مدخلات=8199 · مقيسة=6237 · مش على القرص=1962 · متأخرة=141 // Integrity.kt: oi_books.json (مسجّل 4afd450bea60… · القرص 6c |
| G164 | PASS | tools/gate_gate_hygiene.py:118 | (ok, msg) — الشكل اللي gates.py بيتوقعه. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__registry__) | — |
| G161 | FAIL | tools/gates.py:8703 | صفر عنوان قسم فيه علامة أداة داخلية (علامة شغل مؤقتة · CHECK · …) في مجلد ظاهر | مجلدات=559 · عناوين فيها علامة=6 · مجلدات مصابة=6 // ola01.lzma (1) «### // CHECK [حديث أبي برزة الأسلمي]» · olf01.lzma (1) «تتمة كتاب البر والإحسان · | عطل منتج | بتمنع | agent | yes (__files__) | مجلدات=559 · عناوين فيها علامة=6 · مجلدات مصابة=6 // ola01.lzma (1) «### // CHECK [حديث أبي برزة الأسلمي]» · olf01.lzma  |
| G165 | FAIL | tools/gates.py:8718 | صفر عنوان قسم رقم صفحة فوق الأساس المسجّل | 15 كتاب فوق الأساس: asbahan: جديد بـ498 عنوان · khtb: جديد بـ93 عنوان · oja: 1783 > الأساس 1782 · ojy: جديد بـ51 عنوان · old: جديد بـ3787 عنوان · ole: | عطل منتج | بتمنع | agent | yes (__files__) | 15 كتاب فوق الأساس: asbahan: جديد بـ498 عنوان · khtb: جديد بـ93 عنوان · oja: 1783 > الأساس 1782 · ojy: جديد بـ51 عنوان · |
| G167 | PASS | tools/gates.py:8745 | توازن تعليقات الكتلة في كوتلن — صفر ملف غير متوازن (ماسح بيتخطّى النصوص) | — | — | — | agent | yes (__files__) | — |
| G168 | PASS | tools/gates.py:8768 | بوابة تكرار الـAPK: موجودة، كودها معنوي، وبتمسك عطلها المزروع وتعدّي النضيف | — | — | — | agent | yes (__files__) | — |
| G169 | PASS | tools/gate_ci_exit.py:74 | سكربتات الـworkflow: كود خروج مقيس ومستخدم، و`am instrument` بيوقف الـjob | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G171 | FAIL | tools/gates.py:8974 | كل ملف بوابة مكتوب في راسه رقم بوابته؛ الرقم ده لازم يكون من أرقام تسجيله في GATES. | مخالف=1 · gate_catalogue_counts: الراس G367 · مش مسجّل في GATES ولا في workflow بيشغّله | عطل بوابة/سجل | مؤجلة | agent | yes (__files__) | مخالف=1 · gate_catalogue_counts: الراس G367 · مش مسجّل في GATES ولا في workflow بيشغّله |
| G166 | PASS | tools/gates.py:9046 | كل مسار تنبيه محروس وبيوصل للمستخدم (٧ مسارات) | — | — | — | agent | yes (__files__) | — |
| G172 | PASS | tools/gates.py:9077 | أرضية ٣٤: كل `heightIn(min = X)` إما رقم مقروء من الشجرة (≥٣٤) أو «غير مقيس» بالاسم. | — | — | — | agent | yes (__files__) | — |
| G173 | FAIL | tools/gates.py:9098 | إملاء نصوص الواجهة: ٧١ شكل ممنوع مايرجعش (٠ خطأ مطلوب) | scope=app/src/main+core/src/main · rules=71 · allow=8 · files=403 · strings=5484 · hits=1 ·   FAIL U15 app/src/main/java/com/zadmuslim/app2/SpecRegist | عطل منتج | بتمنع | agent | yes (__empty__, __files__) | scope=app/src/main+core/src/main · rules=71 · allow=8 · files=403 · strings=5484 · hits=1 ·   FAIL U15 app/src/main/java |
| G175 | PASS | tools/gates.py:9132 | بيانات شخصية للمالك مش في الشجرة (اسم · موبايل · إيميل · عنوان) | — | — | — | agent | yes (__empty__, __files__) | — |
| G176 | PASS | tools/gates.py:9176 | معرّف شاشة واحد لكل شاشة في السجل | — | — | — | agent | yes (__files__) | — |
| G177 | PASS | tools/gates.py:9214 | مفتاح صف القايمة رقم فريد مش عنوان | — | — | — | agent | yes (__empty__, __files__) | — |
| G178 | PASS | tools/gates.py:9257 | بصمات ملفات الحديث في HADITH_FILES مطابقة للقرص | — | — | — | agent | yes (__files__) | — |
| G174 | PASS | tools/gates.py:9312 | صفر كاميرا وميكروفون في المانيفست المدموج | — | — | — | agent | yes (__files__) | — |
| G180 | PASS | tools/gate_lib_licenses.py:137 | واجهة البوابة لـgates.py: نفس الفحص، و(نجاح، سطر) زي باقي البوابات. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G181 | PASS | tools/gates.py:9371 | شاشات بيانات المستخدم موصولة n/m (الأرضية ٦٢) — أحمر لو أقل أو لو بتقارن صفر | — | — | — | agent | yes (__files__) | — |
| G182 | PASS | tools/gates.py:9390 | موديول القياس benchmark متماسك ومربوط (include · com.android.test · @Test · نوع بناء) | — | — | — | agent | yes (__files__) | — |
| G183 | N/A | tools/gates.py:9413 | القياس الثقيل: الـbaseline محدَّث (بصمة FuzzTest) وصفر فشل | — | — | — | agent | yes (__files__) | توفير الدليل الناقص: غير مقيس: tools/fuzz_baseline.tsv مش موجود — الليلي لسه ما ولّدش الـbaseline |
| G184 | PASS | tools/gates.py:9449 | المكتبة: كتاب مخفي ونصّه مشحون في الحزمة لازم يكون له سبب مسجّل | — | — | — | agent | yes (__files__) | — |
| G185 | FAIL | tools/gates.py:9452 | المكتبة: كتاب ظاهر مدخله في الفهرس بأقسام فاضية = بيفتح على فراغ | 4 كتاب ظاهر مدخله في الفهرس بأقسام فاضية — بيفتح على فراغ (من 286 معروض) — z147 · x087 · lisan · kitsunna | عطل منتج | بتمنع | agent | yes (__files__) | 4 كتاب ظاهر مدخله في الفهرس بأقسام فاضية — بيفتح على فراغ (من 286 معروض) — z147 · x087 · lisan · kitsunna |
| G186 | PASS | tools/gate_manifest_all.py:70 | مانيفست الباكات: MANIFEST_ALL مطابق لمانيفست كل حزمة سطر بسطر | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G187 | PASS | tools/gates.py:9485 | نداء API تجريبي في Compose لازم يكون جوّه @OptIn (نطاق app/src/main · صفر Gradle) | — | — | — | agent | yes (__files__) | — |
| G190 | PASS | tools/gates.py:9499 | شاشة حاسبة بتحسب رقم لازم معادلة معلنة نصًّا (rule) — صفر مدخلات = أحمر | — | — | — | agent | yes (__files__) | — |
| G188 | PASS | tools/gate/gate_adhan_java.py:122 | adhan-java (MIT): التبعية + الرخصة + بصمة الجار + مطابقة الهيئة المصرية ≤ ٢ دقيقة | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G191 | FAIL | tools/gate_content_hash_parity.py:313 | عقد البوابات: (ok, detail) على شجرة. | محرّف 1 مدخل (أولها data/oi_books.json · oi_books.json: متوقع 4afd450bea60 والفعلي 6cd18258c6c6) · ناقص 0 | عطل منتج | بتمنع | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | محرّف 1 مدخل (أولها data/oi_books.json · oi_books.json: متوقع 4afd450bea60 والفعلي 6cd18258c6c6) · ناقص 0 |
| G670 | PASS | tools/gate/gate_gradle_heap.py:41 | (ok, msg) — الشرح فوق. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G672 | FAIL | tools/gate/gate_harness_called.py:58 | كل أداة بوابة ليها مستدعٍ فعلي (مستوردة في gates.py أو منادى عليها في workflow) | 88/161 أداة بوابة مالهاش مستدعٍ: gate_apk_parity · gate_apk_raw · gate_arabic_digits3 · gate_asset_pack_parity · gate_assets_tracked · gate_basmala | عطل منتج | مؤجلة | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | 88/161 أداة بوابة مالهاش مستدعٍ: gate_apk_parity · gate_apk_raw · gate_arabic_digits3 · gate_asset_pack_parity · gate_as |
| G671 | FAIL | tools/gate/gate_text_markers.py:57 | صفر علامة ميتاداتا/ناشر في أي متن مشحون (#VERS# · ISSUES### · .completed · masaha.org · URI#) | 7/1074 ملف فيه علامة ميتاداتا — bk11002.lzma[.completed] · bk11003.lzma[.completed] · bk11004.lzma[.completed] · bk11005.lzma[.completed] · bk11006.lz | عطل منتج | بتمنع | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | 7/1074 ملف فيه علامة ميتاداتا — bk11002.lzma[.completed] · bk11003.lzma[.completed] · bk11004.lzma[.completed] · bk11005 |
| G192 | FAIL | tools/gates.py:9582 | كل كلمة في `spelling_log.csv` اتصححت لازم تفضل مصححة في مقطع كتابها. | 218 كلمة اتصححت رجعت غلط: app/src/main/assets/vol/data/oi_lz/fb16607.lzma:40 ← الان · app/src/main/assets/vol/data/oi_lz/fb16610.lzma:323 ← الإسم · ap | عطل منتج | بتمنع | agent | yes (__files__) | 218 كلمة اتصححت رجعت غلط: app/src/main/assets/vol/data/oi_lz/fb16607.lzma:40 ← الان · app/src/main/assets/vol/data/oi_lz |
| G193 | PASS | tools/gates.py:9650 | كل مسار بحث لازم يمرّر النص على `Markers.resolve` أو يفوّض لمسار بيعمل كده. | — | — | — | agent | yes (__files__) | — |
| G194 | FAIL | tools/gates.py:9689 | كل بصمة في Integrity.kt تطابق بايتات الملف على القرص | 1 بصمة مش مطابقة من 1294: oi_books.json (+8897 بايت) | عطل بوابة/سجل | بتمنع | agent | yes (__files__) | 1 بصمة مش مطابقة من 1294: oi_books.json (+8897 بايت) |
| G195 | PASS | tools/gates.py:9787 | كاروسيل الأربعين: نص الشرائح = نص الشجرة بالحرف، صفر طفح/قص/سطر يتيم، وكاناري حيّ | — | — | — | agent | yes (__files__) | — |
| G196 | PASS | tools/gates.py:9846 | صفر منبّه بيضرب قبل وقته المحسوب (قمع AlarmManager · حارس adjustTrigger · قياس في التست) | — | — | — | agent | yes (__files__) | — |
| G197 | PASS | tools/gates.py:9942 | كل موديول فيه تست لازم يكون فيه وركفلو بيشغّله (صفر تست مش بيتنفّذ) | — | — | — | agent | yes (__files__) | — |
| G198 | PASS | tools/gates.py:9968 | بوابة التنفيذ: كل ملف تست له نتيجة XML — موصولة وبتفشل فعلًا | — | — | — | agent | yes (__files__) | — |
| G199 | FAIL | tools/gates.py:10027 | صفر تجاهل صامت: كل @Ignore/@Disabled/assumeTrue مسجّل بسببه | 2 تجاهل غير مسجّل: app/src/androidTest/java/com/zadmuslim/app2/SelfCheckDeviceTimingTest.kt:48 · app/src/test/java/com/zadmuslim/app2/BooksPack2026120 | عطل منتج | مؤجلة | agent | yes (__files__) | 2 تجاهل غير مسجّل: app/src/androidTest/java/com/zadmuslim/app2/SelfCheckDeviceTimingTest.kt:48 · app/src/test/java/com/z |
| G200 | FAIL | tools/gates.py:10079 | النص القرآني مطابق بالبايت لبصماته — صفر تعديل بلا مصدر معلن | FAIL — 1 ملف قرآني اتغيّر بلا مصدر معلن: app/src/main/assets/quran.js (1368557 بايت · 6bf164744a6d1c08) | عطل منتج | بتمنع | agent | yes (__files__) | FAIL — 1 ملف قرآني اتغيّر بلا مصدر معلن: app/src/main/assets/quran.js (1368557 بايت · 6bf164744a6d1c08) |
| G201 | PASS | tools/gates.py:10094 | الكاناري: بايت واحد في quran.js ⇒ البوابة لازم تفشل. لو عدّى، البوابة نفسها FAIL. | — | — | — | agent | yes (__files__) | — |
| G202 | PASS | tools/gates.py:10111 | كل زرار له هدف: التنقّل لشاشة مسجّلة · صفر معالِج فاضي · صفر مدخلات = أحمر | — | — | — | agent | yes (__files__) | — |
| G340 | PASS | tools/gates.py:10137 | الحكم بيتهرّب: مرفوض مش «مش متقاس» · وكل سؤال بصمة بيسأل كل الخرايط | — | — | — | agent | yes (__files__) | — |
| G342 | FAIL | tools/gates.py:10154 | تدقيق المقامات: كل بوابة تعدّ الكون المشحون أو تعلن مقامها بسبب مكتوب | 26 بوابة بتلمس الأصول من 141 · معلنة 14 · بلا إعلان: G116, G138, G159, G168, G175, G303, G329, G61, G700, G92 · إعلان ناقص (مفيش «فين الباقي بيتحقق»): | عطل منتج | مؤجلة | agent | yes (__files__) | 26 بوابة بتلمس الأصول من 141 · معلنة 14 · بلا إعلان: G116, G138, G159, G168, G175, G303, G329, G61, G700, G92 · إعلان نا |
| G211 | PASS | tools/gate_release_needs_verify.py:133 | صفر نشر بلا تحقق قبله في نفس الـjob — كل release مسبوق بخطوة تحقق حقيقية | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G212 | PASS | tools/gates.py:10255 | نتيجة الكتابة: مفيش حفظ فاشل بيتبلع (Guard.safe · دوال الكتابة · نقطة الاختناق). | — | — | — | agent | yes (__files__) | — |
| G203 | FAIL | tools/gates.py:10303 | تغطية البوابات: صفر موديول ميت · صفر بوابة بلا كاناري · صفر عيب مقفول بلا حارس | 2 مشكلة: 18 موديول بوابة مش متوصّل: gate_all_wire, gate_apk_raw, gate_asset_names, gate_commit_bytes, gate_dup_rows, gate_measure_stamp, gate_no_impli | عطل منتج | مؤجلة | agent | yes (__files__) | 2 مشكلة: 18 موديول بوابة مش متوصّل: gate_all_wire, gate_apk_raw, gate_asset_names, gate_commit_bytes, gate_dup_rows, gat |
| G204 | PASS | tools/gates.py:10327 | مسارات بوابات الـCI بتسمع app/core/zpk/assets — مش tools/** بس | — | — | — | agent | yes (__files__) | — |
| G205 | PASS | tools/gates.py:10331 | الأصل المشال frame_d09 والكود اللي بيستدعيه ما رجعوش | — | — | — | agent | yes (__files__) | — |
| G206 | N/A | tools/gates.py:10422 | إثبات البناء: حتمي · موقّع بمفتاح مستقل · مطابق للـAPK بايت ببايت | — | — | — | agent | yes (__files__) | توفير الدليل الناقص: محتاج APK مبني وإثباته جنبه (ZAD_APK/ZAD_ATTESTATION) — الإثبات مش مقيس |
| G209 | PASS | tools/gates.py:10473 | حزم التست: مسار واحد — صفر TestPaths.ref("*.pack") وصفر "testdata/..." مكتوب في ملف تست. | — | — | — | agent | yes (__files__) | — |
| G210 | PASS | tools/gates.py:10478 | سقف انتظار الواجهة: مصدر واحد — صفر رقم مكتوب بالإيد تحت ٣٠٠٠٠ مللي. | — | — | — | agent | yes (__files__) | — |
| G221 | FAIL | tools/gates.py:10512 | خطوات الـworkflow اللي بتقول «مامقاسش» لازم تفشل، مش تعدّي. | verdict=FAIL | عطل منتج | مؤجلة | agent | yes (__files__) | verdict=FAIL |
| G223 | PASS | tools/gates.py:10527 | A11Y-REDUCE-MOTION: التطبيق بيحترم «تقليل الحركة» — مصدر واحد + مدخل الحركة بيحترمه + تست بالاسم. | — | — | — | agent | yes (__files__) | — |
| G224 | FAIL | tools/gates.py:10542 | C-08: الشاشات الستة ليهم تست سلوك موجود فعلًا، والسقف (BASELINE_MAX) صفر. | verdict=FAIL | عطل منتج | مؤجلة | agent | yes (__files__) | verdict=FAIL |
| G226 | PASS | tools/gates.py:10562 | A11Y: كل أيقونة جوه عنصر بيتداس ليها اسم — `contentDescription = null` مسموح للزينة أو جوه نص ظاهر بس. | — | — | — | agent | yes (__files__) | — |
| G620 | FAIL | tools/gate_single_norm.py:144 | عقد gates.py: (ok, تفصيل). ok=False ⇒ FAIL، والتفصيل فيه أول المخالفات بالاسم. | 16 مشكلة: app/src/main/java/com/zadmuslim/app2/SearchHonesty.kt: 1 سطر شيل علامات مش في الجرد (أول سطر 66) · tools/canary_g329_source.py: 2 سطر شيل عل | عطل بوابة/سجل | بتمنع | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | 16 مشكلة: app/src/main/java/com/zadmuslim/app2/SearchHonesty.kt: 1 سطر شيل علامات مش في الجرد (أول سطر 66) · tools/canar |
| G621 | PASS | tools/gates.py:10942 | لوج ما بيسرّبش نص من عند المستخدم (Throwable/متغيّر بلا بصمة) | — | — | — | agent | yes (__append__) | — |
| G624 | PASS | tools/gates.py:10996 | كل مكوّن exported له سبب مكتوب في EXPORTED_ALLOW.tsv | — | — | — | agent | yes (__append__) | — |
| G622 | N/A | tools/gates.py:11042 | إثبات استرجاع النسخة: صدّر ⇒ امسح ⇒ استورد ⇒ نفس العدّادات | — | — | — | agent | yes (__files__) | توفير الدليل الناقص: مفيش RESULTS/backup_restore.json — إثبات الاسترجاع مش متشغّل (N/A مش PASS) |
| G214 | PASS | tools/gate/gate_volumes.py:16 | كل مجلد على القرص شايفه القارئ، وكل مجلد في الفهرس له ملف — FAIL بالاسم والمجلد | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | — |
| G213 | FAIL | tools/gate/gate_titles.py:30 | صفر عنوان معروض يبدأ بماركر آلي (AUTO · EDITOR · CHECK) | عناوين بماركر آلي: 1627 من 1002356 — osndn/sec: CHECK [سنن النسائي] · osndn/sec: CHECK [سنن النسائي] · osndn/sec: CHECK [سنن النسائي] · osndn/sec: CHE | عطل منتج | بتمنع | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | عناوين بماركر آلي: 1627 من 1002356 — osndn/sec: CHECK [سنن النسائي] · osndn/sec: CHECK [سنن النسائي] · osndn/sec: CHECK  |
| G227 | not measured | tools/gate/gate_marker_coverage.py:215 | كل ماركر في البيانات بيتشال من العرض — نوع جديد يفشل بالاسم | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G300 | FAIL | tools/gates.py:11226 | G300: إثبات الكاناري — صفر بوابة بلا كاناري، وصفر كاناري مامسكش، وصفر ملف = MISSING. | حمرّ=170 · بلا_كاناري=7 · فوتت=6 · مستني_رن=33 // بلا_كاناري=['G232', 'G233', 'G234', 'G235', 'G236', 'G237', 'G238'] · فوتت=['G124', 'G165', 'G172',  | عطل بوابة/سجل | مؤجلة | agent | yes (__files__) | حمرّ=170 · بلا_كاناري=7 · فوتت=6 · مستني_رن=33 // بلا_كاناري=['G232', 'G233', 'G234', 'G235', 'G236', 'G237', 'G238'] ·  |
| G302 | FAIL | tools/gates.py:11265 | نظافة الأدوات: بدائل regex مرتبة · صفر \b على عربي · مطابقة عربية سليمة | 5 مشكلة: C: tools/apple_limits.py:254  join بلا ترتيب بالأطول (سياق regex) · C: tools/gate_markers.py:120  join بلا ترتيب بالأطول (سياق regex) · C: to | عطل منتج | مؤجلة | agent | yes (__files__) | 5 مشكلة: C: tools/apple_limits.py:254  join بلا ترتيب بالأطول (سياق regex) · C: tools/gate_markers.py:120  join بلا ترتي |
| G301 | not measured | tools/gates.py:11288 | السجل: كل بوابة مسجّلة ليها كاناري، ومفيش بوابة بتعدّي على شجرة فاضية | — | — | — | agent | yes (__registry__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G400 | not measured | tools/gate/gate_content_numbers.py:171 | تسجيل البوابة في gates.py: ترجع (ok, msg). الملف ده هو اللي بيحمل الاسم والمنطق، | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G401 | not measured | tools/gate/gate_unit_report.py:64 | رقم التستات من unit_report (تفصيل بالـmethod مش بالـrun) | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G402 | not measured | tools/gate/gate_py_compile.py:49 | كل ملف بايثون في tools/ بيتكومبايل | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G403 | not measured | tools/gate/gate_optional_bang.py:79 | صفر !! على nullable في تستات المحتوى (NPE بدل فشل مسمّى) | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G404 | not measured | tools/gate/gate_b64_seam.py:50 | B64 seam بيختار من البيئة · صفر إعادة توصيل في التست | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G580 | not measured | tools/gate/g580_g582.py:34 | أصل *.gz في الشجرة اسمه لازم يطابق اللي الكود بيقراه (AGP بيفكّ *.gz بصمت). | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G581 | not measured | tools/gate/g580_g582.py:39 | لا رقم قياس بلا ختم: sha الشجرة + dirty + المقام. محتاجة --tool و--denominator. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G582 | not measured | tools/gate/g580_g582.py:46 | الملف اللي اتكومّت يطابق بايتات اللي كتبته. محتاجة الأربعة (repo/branch/path/local). | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G480 | not measured | tools/gate/gate_scroll_cap.py:76 | (ok, detail) — عقد البوابات. صفر ملفات مفحوصة = MISSING، مش PASS (قاعدة القياس ٥). | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G481 | not measured | tools/gate/gate_scroll_cap.py:226 | (ok, detail) — صفر نداء على صف بيانات بلا سقف مشتق. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G303 | not measured | tools/gates.py:11416 | أصول بلا مفتاح كتالوج: صفر ملف كتب مشحون ومش موصول | — | — | — | agent | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G372 | not measured | tools/gate_book_key.py:121 | (ok, msg) — FAIL على أي مجلد مفتاحه مش اللي القارئ بيطلبه، وبالاسم والمفتاحين. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G690 | not measured | tools/gate_text_conservation.py:88 | (ok, msg) — بوابة. | — | — | — | agent-01M9SA46N8C91VSY2G6QF1HPZ1 | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G700 | not measured | tools/gates.py:11485 | ثلاث دعاوى، كل واحدة برقم ومقامها: | — | — | — | agent | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |
| G413 | not measured | tools/gates.py:11578 | علامة arity مقيسة: المصدر فوق العلامة وعدد عناصره = المعلن | — | — | — | agent | yes (__files__) | إعادة القياس على جهاز بلا سقف رام/وقت |

## قاعدتان ملزمتان — أمر main، ٢١ ديسمبر ٢٠٢٦

- **كاناري مستهدفه مش موجود = `BROKEN` = فشل.** مش «لاغي»، مش «بيعدي».
- **بوابة بترجع `N/A` أو PASS من غير ما تقيس = `UNMEASURED` = فشل.** مش ناجحة.

**السبب:** الاتنين بيدّوا إحساس أمان كاذب. البوابة اللي مش بتقيس حاجة أسوأ من مفيش بوابة، لأن حد بيتكل عليها.

**قياس ٢١ ديسمبر (١١ شارد من ١٢، محليًا على `f43a8f2c`، `ZAD_SELFTEST_NO_CLEAN=1`):**
`MISSED=8` (`G702` `G329` `G165` `G670` `G671` `G706` `G672` `G709`) · `BROKEN=2` (`G137` `G710`) · الشوارد ١ و٤ و٩ عدّت.

## قاعدة الكاناري — أمر main، ٢١ ديسمبر ٢٠٢٦

**أي كاناري بيستهدف ملف أو نص: لازم يتأكد إن الهدف موجود قبل ما يعدّي. كاناري على هدف مش موجود = `BROKEN` = فشل.**

اللي ضيّع ١٠ شوارد و١٠ عيوب: كاناريهات `__edit__` بتستهدف نص في ملفات مش في الشجرة المصنوعة
(`tools/IDX_PARTS_BASELINE.tsv` · `.github/workflows/apk-only.yml`)، والبوابة كانت تعدّي في صمت.
العلاج: الملف بيتزرع بمساره الحقيقي في `build()` — و`G137` و`G710` بقوا `اتمسك=1/1`.

**ونفس النمط في البوابة نفسها:** `G702` كانت بتقول في وصفها «عدّاد مفاتيح YAML مكررة» ومكانش فيه
عدّاد — `safe_load` بيبلع المفتاح المكرر وياخد الأخير. بقى الكشف على شجرة الـnodes قبل البناء،
وكاناري خامس بيزرع `env:` مرتين. **بوابة بتوصف فحصًا مش موجود = `UNMEASURED` = فشل.**

## الأساس المتحرك — أمر main، ٢١ ديسمبر ٢٠٢٦

**«الرقم ٣٩ مكانش في أي ملف، كان في الكلام.»** لحد النهاردة مكنش فيه `tools/red_baseline.json` خالص،
و`أحمر_دائم` كان رقمًا في محادثة. **رقم في الكلام مش أساس — هو نفس مرض الـ٢٦٩ دعوى.**

**الأساس دلوقتي ملف مقاس:** `tools/red_baseline.json` — `count` · `gates` بالاسم · `measured_at` · `measured_by` · `rule`.
- **الزيادة عن الأساس = `::error` + فشل.** أي بوابة بتبوظ جديدة بتبان في نفس الرن.
- **النقص = `BASELINE_STALE`** لحد ما الأساس يتحدّث في نفس الكوميت. **الأساس ينزل بس.**
- **الرقم بيطبع كل رن** جنبه الأساس والفرق.

**القياس الأول:** ٤٠ على `b9c32809`. **وبعد إصلاح الـfixture: ٣٧** (`G670` · `G702` · `G710` بقوا خضر).

**درس الـfixture:** الشجرة المصنوعة لازم تمثّل الشجرة الحقيقية، وإلا **كل بوابة على الشجرة المصنوعة
بتقيس عالم موازي**. اللي كان ناقص: `gradle.properties` · `runs-on` في الـworkflow المزروع ·
خطوات بناء/تحقق/assemble بالترتيب. **الـfixture الناقص = `DEFECT`، مش دين مقبول.**

**و`G329` — التناقض اللي اتفسّر:** الكاناري بيستهدف `tools/gate_quran_source.py` وهو بيتزرع
**لحالة G329 وحدها**، فـ`MISSED=0` صح. لكن **قياس الشجرة النظيفة** مابيقيسهاش لأن الموديول
مش في الشجرة المصنوعة ⇒ بتطلع «غير مقيسة». **بوابة بتشتغل في شجرة وبتتقاس في تانية — والحالتين صح.**
