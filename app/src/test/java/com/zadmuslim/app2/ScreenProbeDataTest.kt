/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.muhasaba.MuhasabaBank
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بيانات شاشات الـregistry على JVM خالص (بلا Robolectric وبلا Compose): كل شاشة مسجّلة عندها `probe` بيرجّع
 * نصًا لازم يكون على الشاشة، ومأخوذًا من البيانات مش مكتوبًا بالإيد (Screens.kt:17).
 *
 * التسمية مقصودة: ده **بيانات الشاشة اتأكدت**، مش «الشاشة اتغطت». إن الـcomposable بيرسم النص ده محتاج
 * Compose، وده مش مقيس هنا.
 *
 * ثلاث حالات، وكل واحدة ليها اسم:
 *  - CONFIRMED: نص الـprobe موجود حرفيًا في الملفات المشحونة.
 *  - UNVERIFIED: نص موجود بس مش لاقيه في الملفات — محسوب أو من أصل لسه مش عندنا. مش فشل ومش تأكيد.
 *  - NO_DATA: فاضي أو «—» أو استثناء.
 *
 * رسائل الـassert بالإنجليزي عن قصد: كونسول الرن بيحوّل العربي لـ«؟؟؟» فتصعّب قراءة الفشل.
 * الأصول بتتقرا من مسار نسبي بيتحل من مجلد التشغيل، فالتست بيمشي من `app/` تحت Gradle ومن جذر الريبو
 * تحت `JUnitCore` مباشرة.
 */
class ScreenProbeDataTest {

    /**
     * Shipped assets, resolved from the current directory: the test runs from `app/` under Gradle and from the repo
     * root under a plain JUnitCore command, and both must resolve to the same bytes.
     */
    private val assetRoot: File by lazy {
        val candidates = ArrayList<File>()
        var d = File("").absoluteFile
        repeat(6) {
            candidates.add(File(d, "app/src/main/assets"))
            candidates.add(File(d, "src/main/assets"))
            d = d.parentFile ?: d
        }
        candidates.firstOrNull { it.isDirectory }
            ?: throw IllegalStateException(
                "assets not found: looked for app/src/main/assets and src/main/assets walking up from " +
                    File("").absolutePath)
    }

    private fun assetText(name: String): String? = File(assetRoot, name).takeIf { it.isFile }?.readText()

    /** يعمّر نفس الحقول اللي `loadAll` في MainActivity بيعمّرها، من الملفات مباشرة. */
    private fun loadData(): String {
        val raw = StringBuilder()
        fun take(n: String): String? = assetText(n)?.also { raw.append(it).append('\n') }

        take("quran.js")?.let { Data.quran = zadcore.Quran.parse(it) }
        val content = LinkedHashMap<String, Any?>()
        for (n in listOf("content1.js", "content2.js", "content3.js")) take(n)?.let { zadcore.DataAll.parse(it, content) }
        @Suppress("UNCHECKED_CAST") (content["content"] as? Map<*, *>)?.let { Data.content = it }
        // `loadAll` بينشر الخريطة كلها (مش `content` بس): `guides` و`recoveryFull` جذور في content3.js،
        // وشاشة «الأدلة خطوة بخطوة» بتقراها من هنا بدل قراءة الملف تاني.
        Data.contentRoots = content
        take("cities.js")?.let { Data.cities = zadcore.DataAll.parse(it)["cities"] as List<*> }
        take("riyad.js")?.let { Data.riyad = zadcore.DataAll.parse(it)["riyad"] as Map<*, *> }
        take("pages.js")?.let { val pj = zadcore.DataAll.parse(it); Data.pages = zadcore.QTools.table(pj["pages"]); Data.juz = zadcore.QTools.table(pj["juz"]) }
        take("azkar.js")?.let { Data.azkar = zadcore.DataJs.parse(it, "azkar") as Map<*, *> }
        take("dua_jami107.js")?.let { Data.dua = zadcore.DataJs.parse(it, "duaJami") as Map<*, *> }
        take("hijri.js")?.let { Data.hij = zadcore.Hijri.table(zadcore.DataJs.parse(it, "umalqura")) }
        take("wisdom.js")?.let {
            Data.ws = zadcore.Wisdom.list(zadcore.DataJs.parse(it, "wisdomQ"), zadcore.DataJs.parse(it, "wisdomH"), zadcore.DataJs.parse(it, "wisdomR"))
        }
        Assets.asd = take("asd_index.js") ?: ""
        Assets.bz = take("bz_index.js") ?: ""
        Assets.bzd = take("bzd_index.js") ?: ""
        Assets.bzj = take("bzj_index.js") ?: ""
        Assets.bzn = take("bzn_index.js") ?: ""
        Assets.oi = take("oi_books.json") ?: ""
        Assets.oiIndex = take("oi_index.js") ?: ""
        Assets.hijri = take("hijri.js") ?: ""
        Assets.guide = take("guide.js") ?: ""
        Assets.holidays = take("holidays_declared.js") ?: ""
        Assets.events = take("events.js") ?: ""
        // 2026-12-14 (عائلة أ): الست شاشات اللي كانت بترجع NO_DATA وهي مش في القايمة كانت بتقرا محتواها من
        // مسار محتاج `Context` (`DataStore.txtG` — مفيش DataStore على JVM) أو من حقل أصل الإقلاع بيملاه
        // (`Assets.*`) والهارنس ده ما كانش بيعمّره. السطور دي بتعمّر نفس الحقول اللي `loadAll` بيعمّرها،
        // من نفس الملفات المشحونة، وبعدها البروب بيمشي على نفس دالة الشاشة.
        // 2026-12-14: تلات أصول كان الهارنس بيسيبها فاضية، وبروباتها بترجّع `"0"` — والصفر موجود في الكوربس
        // فبيتصنّف CONFIRMED ببيانات صفر. الحقن هنا بيمنع النجاح الكاذب ده من أصله.
        take("places_all.js")?.let { Assets.places = it }
        take("places_content.js")?.let { Assets.placeContent = it }
        take("story_timeline_42.js")?.let { Assets.stories = it }
        take("feelings_states.js")?.let { Assets.feelings = it }
        take("world_z0_3.js")?.let { Assets.worldZ03 = it }
        take("emergency_v3.json")?.let { Assets.emergencyV3 = it }
        take("daily_hadith.json")?.let { com.zadmuslim.app2.dailyhadith.DailyHadith.loadText(it) }
        // الكاشات اللي بتتحسب من الأصل لازم تتفضّى بعد حقن النص، وإلا البروب بيقرا نتيجة تشغيل سابق.
        FeelingStates.resetForTest()
        ZWorld.reset()
        // 2026-12-14: `DataStore.read` بيحتاج `dir` و`assetsRef` (Context)، فكل قراءة منه كانت بترجع `null` على JVM —
        // وكل شاشة محتواها من الشجرة (زي `surahmap`) كانت بتبان فاضية والسبب اتسجل استثناءً في `allowedMissing`.
        // بنحقن نفس الملفات المشحونة بنفس النص، فالقارئ بيرجّع اللي التطبيق بيرجّعه بالحرف: مفيش التفاف على
        // القارئ، ومفيش قراءة تانية، وملفات الأصول مش بتتضاف لكوربس التصنيف فالحكم على البروب ما بيلينش.
        val injected = LinkedHashMap<String, String>()
        fun inject(n: String) { assetText(n)?.let { injected[n] = it } }
        // كل اسم بينده عليه `DataStore.txtG` في الشجرة (`grep -rn 'DataStore.txtG' app/src/main`).
        for (n in listOf("emergency_v3.json", "adhkar_hisn61.json", "content3.js", "LICENSES.txt",
                         "world_z0_3.js", "world_z4_6.js", "world_z7_9.js", "ar-stems.tsv", "basmala.txt",
                         "footnote_spans.bin", "quran_pages.json", "had_arbaeen.js",
                         // 2026-12-14: `ZadAskReader` بيقرا `quran.js` و`riyad.js` بـ`DataStore.txtG` لبناء فهرس
                         // «اسأل التطبيق». من غيرهم الفهرس بيتبني فاضي و`askCalc` بترجّع صفر ⇒ NO_DATA على
                         // بيانات مشحونة. الحقن بيديهم القارئ نفسه، ومش بيضيفهم لكوربس التصنيف.
                         "quran.js", "riyad.js")) inject(n)
        // التانيين بروبهم بيرجّع نص الشاشة نفسه (عنوان «حدث في مثل هذا اليوم» / «حقائق»)، فلو حقنّاهم بلا
        // ما يدخلوا الكوربس يبقوا UNVERIFIED بسبب الهارنس مش بسبب البيانات. `take` بيعمل الاتنين.
        for (n in listOf("onthisday.json", "facts.json")) take(n)?.let { injected[n] = it }
        File(assetRoot, "surah_maps").listFiles()?.sortedBy { it.name }?.forEach {
            if (it.isFile && it.name.endsWith(".json")) injected["surah_maps/" + it.name] = it.readText()
        }
        DataStore.injectTexts(injected)
        return raw.toString()
    }

    /**
     * 2026-12-14: بروبات نصّها **ثابت** — مش بتقيس محتوى أصلًا، بتقيس إن الشاشة بتوصل. (`settings` ·
     * `ayahComplete` · `ayahNow`) نصوصهم موجودة في الكوربس، فكانوا بيتصنّفوا CONFIRMED وده مش دليل على أي
     * بيانات. ليهم حالة رابعة: LITERAL، بره CONFIRMED وبره الأرضية. و`answer` خرج من هنا ٢٠٢٦-١٢-١٤:
     * بروبها بقى بيرجّع **نص آية** من `zadAnswerSituation` — نص حقيقي من `quran.js` المشحون.
     */
    private val literals = setOf(
        "settings",
        "ayahComplete", "ayahNow", "libLicenses",
        // 2026-12-14: `aboutApp` (سطر الإصدار من `BuildConfig`) و`ruler` (سطر المسطرة من `Ruler.MAX_CM`) —
        // **ثابتان بطبيعتهما** زي `libLicenses`: الشاشة كلها سطر واحد مكتوب في الكود، مفيش بيانات تتقاس.
        // دخولهم هنا بيخرجهم من `UNVERIFIED` بلا سبب ويسيبهم `LITERAL` باسمهم.
        "aboutApp", "ruler",
        // 2026-12-14: `mosques` و`takhrij` اتصلحوا (عدّاد من `MosqueIndex` و`TakhrijIndex`) فخرجوا من هنا.
        // و`kbank` · `hifzHide` · `pdfReader` بيرجّعوا ثابت (`"الحديث"` · `HIFZ_HIDE_TITLE` · `PDF_TITLE`)
        // وكانوا بيتصنّفوا CONFIRMED لو نصوصهم في الكوربس — فدخلوا الحالة الرابعة زي باقي الثوابت.
        "kbank", "hifzHide", "pdfReader",
        // 2026-12-21 (مقيس · رن 50710343000 على 3154a80): `breathingDhikr` نصه ثابت حرفيًا في
        // `Screens.kt:283` («شهيق ٤ · حبس ٧ · زفير ١١») — زي `kbank`/`hifzHide` بالظبط.
        "breathingDhikr",
        // 2026-12-21: `asd` مفتاحه `usdg` **مش في كتالوج المكتبة** (٠ مطابقة في `oi_books.json`)، و`usdg`
        // في `MISSING_BOOKS.txt` سطر ٢٠٣. الشاشة بتعرض كارت «الكتاب مش جاهز» بقرار المالك 2026-12-11،
        // والبروب بقى بيرجّع نص الكارت نفسه — فتصنيفه LITERAL مش UNVERIFIED.
        "asd",
        // 2026-12-14: `challenge` · `honor` · `clock` · `situation` خرجوا من هنا لأنهم بقوا **يقرأوا بيانات**:
        // التلاتة الأولى بترجّع حالة صريحة «المخزن مش متاح على JVM» (مش عذر — أثر إن الحاجة مش متقاسة)،
        // و`situation` بقى بيقرأ `Data.quran` ويجيب جوابًا من `zadAnswerSituation`. تصنيفهم UNVERIFIED في
        // `allowedUnverified`، مش LITERAL، عشان الأثر يفضل باين.
    )

    private class Row(val screen: String, val state: String, val value: String)

    private fun runProbes(): List<Row> {
        val corpus = loadData()
        val rows = ArrayList<Row>()
        for (d in Registry.all()) {
            val v = try {
                d.probe().trim()
            } catch (e: Throwable) {
                rows.add(Row(d.id, "NO_DATA", "threw " + e.javaClass.simpleName + ": " + (e.message ?: "").take(90)))
                continue
            }
            val state = when {
                d.id in literals -> "LITERAL"
                v.isEmpty() -> "NO_DATA"
                v == "—" -> "NO_DATA"
                corpus.contains(v) -> "CONFIRMED"
                else -> "UNVERIFIED"
            }
            rows.add(Row(d.id, state, v))
        }
        return rows
    }

    /** الشاشات المسجّلة يدويًا فقط (الـ٧٣)، مش الشاشات المولّدة. */
    private fun handIds(): Set<String> {
        val src = File(assetRoot.parentFile, "java/com/zadmuslim/app2/Screens.kt")
        if (!src.isFile) throw IllegalStateException("Screens.kt not found at " + src.path)
        // 2026-12-11: الشاشة الموصوفة بتتسجّل بـ`SpecRegistry.of("id")` كمان، والعدد ٨٢ ما اتغيّرش
        // لأنها لسه شاشات يد (بقت موصوفة، مش مولّدة).
        // 2026-12-14: العدّ على **نص الملف** كامل، والتعليقات بتتعدّ معاه. النهارده الأثر صفر — كل معرّف مكتوب في
        // تعليق (`azkar` · `placeItem` · `hifzHide` · `pdfReader`) له تعريف حقيقي كمان، فالمجموعة ١٣٢ قبل وبعد.
        // بس العدد مصدره النص، فأي تعليق بمعرّف مش موجود هيدخل العدّ من غير ما حد يقصد. التعليقات بتتشال الأول
        // فالعدّ على تعريفات حقيقية بس. (الحل الأمثل العدّ من `Registry.all()` نفسه، بس ده بيلغي الفرق بين شاشة
        // يد وشاشة مولّدة اللي التست ده موجود عشانه.)
        val text = withoutComments(src.readText())
        return (Regex("ScreenDef\\(\"([a-zA-Z0-9]+)\"").findAll(text).map { it.groupValues[1] } +
            Regex("SpecRegistry\\.of\\(\"([a-zA-Z0-9_]+)\"\\)").findAll(text).map { it.groupValues[1] }).toSet()
    }

    /** نص المصدر بلا تعليقات: قوس-نجمة … نجمة-سلاش، و`// …` — عشان الـregex ما يعدّش تعريفًا مكتوبًا في تعليق. */
    private fun withoutComments(t: String): String =
        Regex("/\\*[\\s\\S]*?\\*/").replace(t, " ").lineSequence().joinToString("\n") { l ->
            val i = l.indexOf("//")
            if (i >= 0) l.substring(0, i) else l
        }

    /**
     * Screens with no data on a tree that has the small content files but not the pack: each one is here with its
     * reason. A screen outside this map fails the test; a screen leaving it is allowed (an improvement).
     */
    private val allowedMissing = mapOf(
        "hisn" to "book text lives in the pack",
        "library" to "book text lives in the pack",
        "asd" to "كتالوج المكتبة (Oi.load) — البروب من الكتالوج زي باقي الكتب",
        "bukhari" to "pack", "muslim" to "pack", "tirmidhi" to "pack",
        "abudawud" to "pack", "nasai" to "pack", "ibnmajah" to "pack",
        "malik" to "pack", "darimi" to "pack", "ibnhibban" to "pack",
        "ibnkhuzaymah" to "pack", "adabmufrad" to "pack",
        "fiqhTopics" to "topics are built from the Oi pack",
        "wd117" to "wikidata rows are not in the shipped small files",
        "wiki118" to "wikipedia rows are not in the shipped small files",
        "wikt120" to "wiktionary rows are not in the shipped small files",
        "emergencyCorner" to "reads EmergencyCorner.load(ctx): needs a Context",
        // 2026-12-14 (عائلة أ): المصدر موجود ومشحون (`surah_maps/surah_map_001.json` · ١١٤ ملف)، والبروب
        // بيمشي على نفس دالة الشاشة (`SurahMap.load(Nav.arg)`)، بس `load` بيقرا من `DataStore.txtG` والـDataStore
        // محتاج `Context` — فبيرجع null على JVM. ده نفس عطل القراءة اللي بيمنع القارئ من إرجاع أي محتوى على JVM،
        // وإصلاحه في مسار القارئ نفسه (مش هنا) — ما بنكررش الإصلاح ولا بنلتف عليه. لما يتحل، الشاشة تطلع من
        // القايمة دي لوحدها (الخروج منها مسموح).
        "surahmap" to "SurahMap.parse was on org.json (an android.jar stub on the JVM): parse threw, Guard.safe in load returned null, probe threw. Fixed in the reader (zadcore.Json) on 2026-12-14",
    )

    /** Non-empty probe text that is not found verbatim in the files: either computed or from data not shipped yet. */
    private val allowedUnverified = setOf(
        "about", "asma", "bookmarks", "calc", "calendars", "changelog", "datecalc", "dedication", "guide", "hijri",
        "jumua", "juzMap", "licenses", "muezzin", "mushaf", "prayer", "qTour", "quran", "selfcheck", "settings",
        // محسوبة من دوال الخطة نفسها (KhatmaPlan/WirdPlan)، مش نصًا مشحونًا في الأصول:
        "khatma", "wird",
        "sirpop139", "sources", "surah", "surahSearch", "tafsirBaghawi", "tafsirJalalayn", "tafsirMokhtasar",
        "tafsirMuyassar", "tafsirSadi", "tasbih", "textStats", "themes22", "wisdom",
        // بروبات محسوبة من الدالة نفسها (مش نصًا في الأصول): الغريب · فهرس موضوعي · خزانة الأرقام
        "gharib", "numbersVault",
        // 2026-12-14 (عائلة أ): البيانات بقت موجودة (الأصل مشحون ومقروء)، والبروب بيرجّع عدّادًا مركّبًا
        // («دليل ١٠ · <عنوان>» · «طبقة z0-3: ١٦٧ دولة») — النص المركّب مش موجود حرفيًا في أي ملف، فالتصنيف
        // الصح UNVERIFIED مش CONFIRMED. تحويله لـCONFIRMED يحتاج نصًا ترسمه الشاشة حرفيًا (قرار شاشات، مش هنا).
        "guides", "worldmap",
        // 2026-12-14: `surahmap` بعد ما القارئ بقى بياخد نص الشجرة المحقون (`DataStore.injectTexts`) بقى يرجع
        // عدّادًا مركّبًا «محور 1» من `SurahMap.load(1).blocks.size` — نفس حالة `guides` و`worldmap`: البروب صح،
        // والنص مش موجود حرفيًا في أي ملف، فالتصنيف UNVERIFIED مش CONFIRMED. سايبه في `allowedMissing` كمان
        // لحد ما الرن يوري حالته الفعلية: واحد من الاتنين لازم يتغطى، وإلا التست بيقع على تحسّن.
        "surahmap",
        // 2026-12-14: الحالة الصريحة «المخزن مش متاح على JVM» (DeedsStore · ChallengeStore · ClockAlarms.saved
        // كلهم `Context`-bound) — نص عربي مركّب مش موجود حرفيًا في أي ملف. و`situation` بيرجّع «موقف مطابق» من
        // `zadAnswerSituation`، والنص مش في الكوربس.
        "challenge", "honor", "clock", "situation",
        // 2026-12-14: `masjid` بترجّع «مفيش مسجد محفوظ بعد» أو اسم المسجد المحفوظ — نص من المخزن مش من
        // الأصول، و`clockdate` بترجّع «ساعة الجهاز مش متاحة على JVM — مش مقاسة». الاتنين حالة صريحة بسبب.
        "masjid", "clockdate",
        // 2026-12-14: `askCalc` بترجّع «آيات <عدد>» — نص مركّب من `need`، مش موجود حرفيًا في أي ملف.
        // (`answer` خرجت من هنا: بروبها بقى بيرجّع نص آية من `Data.quran`، وهو نص مشحون حرفيًا في
        // `quran.js` — فتصنيفها CONFIRMED، مش UNVERIFIED. ونص المكتبة في الشاشة اتوصّل بـ`CorpusSearchIndex`.)
        "askCalc",
    )

    /**
     * Measured floor. Two trees were measured: this partial tree (small content files, no pack) gives 23, and the
     * full tree at HEAD c4e5e51 gives 21. The floor is the lower of the two so it holds on both; it may only rise,
     * and a drop on the full tree is a real regression rather than a number to adjust.
     *
     * 2026-12-14: ٢١ ⇒ **١٣**، والنزول مقصود مش تصليح. الـ٢١ كانت فيها ٤ عدّادات بترجّع `"0"` على بيانات صفر
     * (`places` · `stories` · `placeDetail` · `adhkarHisn`) و٤ نصوص ثابتة (`settings` · `answer` · `ayahComplete` ·
     * `ayahNow`) — التمانية كانوا بيتصنّفوا CONFIRMED وهم مش بيقيسوا محتوى. العدّادات بقت `need(...)` بترمي على
     * صفر، والحرفيين بقوا حالة رابعة `LITERAL`. الرقم الصح هو اللي في سطر الرن (`CONFIRMED=`)، وممنوع يتظبّط
     * لفوق عشان يفضل زي ما هو.
     */
    /**
     * 2026-12-14 (رن `49248859940` على `999330f0`، فرع `fix/uitest-keys`): `CONFIRMED=27`.
     *
     * **و٢٧ دي مش سقف الشجرة دي، واتسجّلت كمعلومة مش كرقم.** الرن ده ترجم واشتغل (`tests=1 failures=1`)،
     * فالشجرة اللي قاسها **مفيهاش** الكوميتات بتاعة البروبات (`f9fc5178` · `5156db92` عند الدمج) — يعني
     * الـ٢٧ بتقيس شجرة تانية، ومينفعش تبقى سقفًا لشجرة فيها الشغل ده. السقف مابيتغيّرش على رن مش فيه الشغل.
     *
     * **السقف يفضل ١٣** لحد ما رن على `integ10` يترجم ويطلّع `CONFIRMED=` من سطر `PROBE_TOTAL` نفسه.
     * وساعتها بس: ينزل بالرقم وسبب مكتوب، أو يطلع لو الشاشات اللي اتصلحت بقت مقاسة. ومهما حصل،
     * السقف **حاجز انحدار مش شهادة صحة**: البروب اللي بيرجّع رقمًا بيتصنّف `CONFIRMED` لأن أي رقم ٠–١٦٧
     * موجود في الكوربس. الباقي عليه بند مفتوح في `ERRORS.md`: **مصدر معلن لكل بروب رقمي**.
     */
    private val confirmedFloor = 13

    /**
     * 2026-12-21: `asd` مصنّف `literals` لأن مفتاحه `usdg` مش في كتالوج المكتبة، والشاشة بتعرض كارت
     * «الكتاب مش جاهز» (قرار المالك 2026-12-11). لو `usdg` ظهر في الكتالوج يوم، الـliteral بيبقى كذبة
     * بصمت والتست بتفضل خضرا وهي مش بتقيس حاجة — التست دي بتمنع ده: سطر واحد، بيفشل أول ما الكتاب يوصل.
     */
    @Test fun asdKeyStaysOutOfTheCatalogueUntilTheScreenIsWired() {
        val oi = assetText("oi_books.json") ?: ""
        assertTrue("oi_books.json مش مقروء — الحارس مش بيقيس حاجة", oi.isNotBlank())
        assertFalse(
            "usdg بقى في الكتالوج — asd لازم يخرج من literals ويتقاس ككتاب حقيقي",
            oi.contains("\"usdg\""),
        )
    }

    @Test fun everyHandScreenProbeIsCalledAndCounted() {
        val rows = runProbes()
        val hand = handIds()
        val mine = rows.filter { it.screen in hand }
        val confirmed = mine.filter { it.state == "CONFIRMED" }.map { it.screen }.sorted()
        val unverified = mine.filter { it.state == "UNVERIFIED" }.map { it.screen }.sorted()
        val missing = mine.filter { it.state == "NO_DATA" }.map { it.screen }.sorted()
        val literal = mine.filter { it.state == "LITERAL" }.map { it.screen }.sorted()
        println("PROBE_TOTAL=" + mine.size + " CONFIRMED=" + confirmed.size +
            " UNVERIFIED=" + unverified.size + " NO_DATA=" + missing.size)
        println("PROBE_CONFIRMED " + confirmed.joinToString(", "))
        println("PROBE_UNVERIFIED " + unverified.joinToString(", "))
        // Each screen without data prints its reason and its raw value (exception, empty, or the dash marker):
        // the cause has to be measured, not assumed.
        for (r in mine.filter { it.state == "NO_DATA" }) {
            println("PROBE_NO_DATA " + r.screen + " | " + (allowedMissing[r.screen] ?: "UNKNOWN") + " | " + r.value)
        }

        // Every screen prints what its probe actually returned, so a number that differs between trees can be
        // explained from the run output instead of guessed at.
        for (r in mine) println("PROBE_VALUE " + r.screen + " | " + r.state + " | " + r.value)

        // 2026-12-11: الرقم كان ٧٣ والسجل فيه ٨٠ (سبع شاشات اتضافت من غير ما الرقم يتحدّث)،
        // وبعد تسجيل «خطة الختمة» و«ورد المراجعة» بقى ٨٢. الرقم لازم يطابق السجل، وإلا التست مش بيقيس حاجة.
        // 2026-12-11: كان ١٠٥؛ شاشة `topicIndex` المكرّرة اتشالت من Screens.kt (بقى `topics` بس)،
        // فالعدد نزل واحد. الرقم ده لازم يطابق عدد الشاشات اليدوية في السجل، وإلا التست مش بيقيس حاجة.
        // 2026-12-14 (عائلة أ): كان `assertEquals(..., 104, mine.size)` — رقم مكتوب بالإيد جنب سجل بيتغيّر
        // (104 ≠ 132 في الرن). **مفيش عدّاد مولّد هنا، والسبب مسمّى:** العدد هو عدد الشاشات اليدوية في
        // `Screens.kt` نفسه — مصدره الكود مش ملف مشحون — والعقد الحقيقي مش العدد، هو إن كل شاشة بتتقاس
        // **مرة واحدة** بالظبط: مفيش شاشة مكرّرة ولا شاشة غايبة من العدّ.
        assertEquals("every hand-registered screen must be probed exactly once",
            mine.size, mine.map { it.screen }.toSet().size)
        assertTrue("no screen confirmed from the data at all: assets=" + assetRoot.path +
            " -> the measurement itself is broken", confirmed.size >= confirmedFloor)
        assertEquals("screens with no data that are not in the known list",
            emptyList<String>(), missing - allowedMissing.keys)
        assertEquals("screens that came back UNVERIFIED outside the known list",
            emptyList<String>(), unverified - allowedUnverified)
        // 2026-12-11: الرقم كان ١٠٥ هنا و١٠٤ فوق — رقمين مكتوبين بالإيد بيتناقضوا مع أول تعديل.
        // الشرط الحقيقي: التلات مجموعات تغطي mine بالظبط، فبيتقاس على mine.size مش على رقم ثابت.
        assertEquals("a screen fell out of every bucket", mine.size,
            (confirmed + unverified + missing + literal).size)
    }
    // ═══════════════════════════════════════════════════════════════════════════════════════════
    // 2026-12-21 (قرار main، مكتوب هنا عشان يفضل فوق كل اللي تحته):
    // **البروب بيرجّع اللي الشاشة بتعرضه، والتحقق لازم يمشي في مسار تاني عن مسار الشاشة.**
    // أي حل بيخلّي الاتنين يستخدموا نفس الدالة مش تحقق — ده تأكيد ذاتي.
    // ═══════════════════════════════════════════════════════════════════════════════════════════

    /** رقم من نص فيه أرقام عربية-هندية أو لاتينية. null = مفيش رقم، وده فشل مش تخطّي. */
    private fun digitsOf(s: String): Int? {
        val m = Regex("[0-9٠-٩]+").find(s) ?: return null
        var n = 0
        for (c in m.value) n = n * 10 + (if (c in '٠'..'٩') c - '٠' else c - '0')
        return n
    }

    /** الرقم اللي بعد تسمية معيّنة: «خطوات ٤ · مسارات ٣» ⇒ (خطوات)=4 · (مسارات)=3. */
    private fun numberAfter(label: String, text: String): Int? {
        val m = Regex(Regex.escape(label) + "\\s*([0-9٠-٩]+)").find(text) ?: return null
        return digitsOf(m.groupValues[1])
    }

    /** عناصر قائمة في خريطة JS محلولة، اللي منها مفتاح [field] نصه مش فاضي — نفس شرط القارئ. */
    private fun rowsWithText(root: Map<*, *>?, key: String, field: String): List<Map<*, *>> {
        val l = root?.get(key) as? List<*> ?: return emptyList()
        return l.mapNotNull { it as? Map<*, *> }.filter { (it[field] as? String)?.isNotBlank() == true }
    }

    private fun content2(): Map<*, *>? =
        zadcore.DataAll.parse(assetText("content2.js") ?: "")["content"] as? Map<*, *>

    private fun content3(): Map<*, *>? = zadcore.DataAll.parse(assetText("content3.js") ?: "")

    /** ملفات الشاشات في الشجرة — للتحقق إن الثابت اللي البروب بيقيسه هو نفسه اللي الشاشة بترسمه. */
    private fun appSources(): List<File> {
        val dir = File(assetRoot.parentFile, "java/com/zadmuslim/app2")
        return dir.listFiles()?.filter { it.isFile && it.name.endsWith(".kt") } ?: emptyList()
    }

    /** الثابت مستعمل بره `Screens.kt` (يعني الشاشة بترسمه) — مش بس جوّه البروب. */
    private fun constantIsDrawn(symbol: String): Boolean =
        appSources().any { it.name != "Screens.kt" && it.readText().contains(symbol) }

    /**
     * الـ٣ عدّادات اللي مصدرها أصل مشحون: البروب بيرجّع «تسمية + رقم»، والرقم بيتعدّ هنا من الملف
     * المحقون نفسه (content2.js · content3.js · world_z0_3.js) — من غير نداء `RgData` ولا `ZWorld`.
     */
    @Test fun everyCounterProbeMatchesACountFromTheAsset() {
        loadData()
        val values = runProbes().associate { it.screen to it.value }

        val rec = values["recovery"] ?: ""
        val steps = rowsWithText(content2()?.get("recovery") as? Map<*, *>, "steps", "t").size
        val tracks = rowsWithText(content3()?.get("recoveryFull") as? Map<*, *>, "tracks", "t").size
        assertEquals("recovery: خطوات البروب مش عدد content2.js/content.recovery.steps", steps, numberAfter("خطوات", rec))
        assertEquals("recovery: مسارات البروب مش عدد content3.js/recoveryFull.tracks", tracks, numberAfter("مسارات", rec))

        val guidesText = values["guides"] ?: ""
        val guideList = (content3()?.get("guides") as? List<*> ?: emptyList<Any?>())
            .mapNotNull { it as? Map<*, *> }
            .filter { (it["id"] as? String)?.isNotBlank() == true && (it["t"] as? String)?.isNotBlank() == true }
        assertEquals("guides: عدد الأدلة في البروب مش عدد content3.js/guides", guideList.size, numberAfter("دليل", guidesText))
        val firstTitle = guideList.firstOrNull()?.get("t") as? String ?: ""
        assertTrue("guides: عنوان أول دليل مش في نص البروب", firstTitle.isNotBlank() && guidesText.contains(firstTitle))

        val worldText = values["worldmap"] ?: ""
        val countries = (zadcore.DataAll.parse(assetText("world_z0_3.js") ?: "")["countries"] as? List<*>)?.size ?: 0
        assertEquals("worldmap: عدد الدول في البروب مش عدد world_z0_3.js/countries", countries, numberAfter("دولة", worldText))

        val rootText = values["rootSearch"] ?: ""
        val root = rootText.substringAfter("الجذر:").trim()
        assertTrue("rootSearch: البروب رجّع جذر فاضي", root.isNotBlank())
        assertTrue("rootSearch: الجذر «$root» مش في ar-stems.tsv", (assetText("ar-stems.tsv") ?: "").contains(root))
    }

    /**
     * الثوابت: الرقم بيتقارن بالثابت **و**الثابت لازم يكون مستعمل بره `Screens.kt`.
     * الرقم لوحده مش كفاية — الربط هو اللي بيمنع «ثابت اتغير والشاشة لأ».
     */
    @Test fun everyConstantCounterIsTheSameConstantTheScreenDraws() {
        loadData()
        val values = runProbes().associate { it.screen to it.value }

        assertEquals("tafsirList", TAFSIR_ROWS.size, numberAfter("تفسير", values["tafsirList"] ?: ""))
        assertTrue("TAFSIR_ROWS مش مستعمل بره Screens.kt", constantIsDrawn("TAFSIR_ROWS"))

        assertEquals("hadithBooks", TakhrijIndex.READABLE.size, numberAfter("كتابًا", values["hadithBooks"] ?: ""))
        assertTrue("TakhrijIndex.READABLE مش مستعمل بره Screens.kt", constantIsDrawn("TakhrijIndex.READABLE"))

        assertEquals("ruler", zadcore.Ruler.MAX_CM.toInt(), numberAfter("·", values["ruler"] ?: ""))
        assertTrue("Ruler.MAX_CM مش مستعمل بره Screens.kt", constantIsDrawn("Ruler.MAX_CM"))

        assertEquals("wirdAdvisor", WirdAdvice.MIN_PER_PAGE, numberAfter("دقايق", values["wirdAdvisor"] ?: ""))
        assertTrue("WirdAdvice.MIN_PER_PAGE مش مستعمل بره Screens.kt", constantIsDrawn("MIN_PER_PAGE"))

        // muhasaba نص مش رقم: البروب لازم يرجّع سؤالًا من بنك الأسئلة نفسه، والبنك مستعمل في الشاشة.
        val muh = values["muhasaba"] ?: ""
        val bank = (MuhasabaBank.CORE + MuhasabaBank.ROTATING).map { it.text }
        assertTrue("muhasaba: نص البروب «$muh» مش سؤالًا من MuhasabaBank", bank.any { muh.contains(it) })
        assertTrue("MuhasabaBank مش مستعمل بره Screens.kt", constantIsDrawn("MuhasabaBank"))
    }

    /**
     * `numbersVault`: قاموس الألفاظ هنا **نسخة تانية**، والعدّ بيتعمل بكود تاني على نفس الآيات
     * اللي `Quran.parse` بيطلّعها. مش بنادي `NumberIndex` — لو ناديناه يبقى تأكيد ذاتي.
     * تطبيع الحروف وشيل السوابق مكتوبين هنا كمان، لأن ده جزء من المواصفة اللي بتتقارن.
     */
    @Test fun numbersVaultCountsTheSameWordsAnotherWay() {
        loadData()
        val probeText = runProbes().firstOrNull { it.screen == "numbersVault" }?.value ?: ""
        val raw = assetText("quran.js") ?: ""
        assertTrue("quran.js مش مقروء", raw.isNotBlank())
        val words = setOf(
            "واحد", "واحده", "واحدا", "واحدو", "اثنان", "اثنين", "اثنتان", "اثنتين", "مثني", "مثنين",
            "ثلاث", "ثلاثه", "ثلاثا", "اربع", "اربعه", "اربعا", "خمس", "خمسه", "خمسا", "ست", "سته", "ستا",
            "سبع", "سبعه", "سبعا", "ثمان", "ثماني", "ثمانيه", "تسع", "تسعه", "تسعا", "عشر", "عشره", "عشرا",
            "عشرون", "عشرين", "ثلاثون", "ثلاثين", "اربعون", "اربعين", "خمسون", "خمسين", "ستون", "ستين",
            "سبعون", "سبعين", "ثمانون", "ثمانين", "تسعون", "تسعين", "مئه", "ميه", "مايه", "مئتان", "مئتين",
            "ميتان", "ميتين", "مايتان", "مايتين", "ثلاثمئه", "ثلاثمايه", "اربعمئه", "اربعمايه", "خمسمئه",
            "خمسمايه", "ستمئه", "ستمايه", "سبعمئه", "سبعمايه", "ثمانمئه", "ثمانمايه", "تسعمئه", "تسعمايه",
            "الف", "الفا", "الفين",
        )
        fun norm(w0: String): String {
            var w = w0.replace('ة', 'ه').replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي')
            if (w.startsWith("ال") && w.length > 3) w = w.substring(2)
            while (w.length > 2 && w[0] in "وفبكل") w = w.substring(1)
            return w
        }
        var mine = 0
        for (s in zadcore.Quran.parse(raw)) for (v in s.verses) for (t in v.split(' ', '\n', '\u00A0', '\t')) {
            val w = t.trim()
            if (w.isNotEmpty() && norm(w) in words) mine++
        }
        assertEquals("numbersVault: عدّاد البروب مش عدّاد الكلمات المستقلة", mine, digitsOf(probeText))
    }

    /**
     * نصوص ثابتة: الحالة `LITERAL` لوحدها مش تحقق — لازم النص نفسه يتطابق مع النص المتوقع.
     * دي الحالات اللي مالهاش بيانات تُعدّ (راية تشغيل، أو مصدر مش مثبّت على JVM).
     */
    @Test fun everyLiteralProbeReturnsItsDeclaredText() {
        loadData()
        val values = runProbes().associate { it.screen to it.value }
        val declared = mapOf(
            "hadithCards" to "٠ حديثًا",      // App.ctx == null على JVM ⇒ 0
            "permissionScan" to "٠ إذن مطلوب",  // requestedPermissions محتاج Context
            "hajj" to "0/0",                  // HajjGuide.source مش مثبّت على JVM ⇒ قائمتين فاضيتين
            "mushafPack" to "مفيش حزمة مستوردة", // App.ctx == null
            "corpusImport" to "اختياري",       // Packs.corpusReady = false
        )
        for ((id, want) in declared) {
            assertEquals("$id: البروب رجّع نصًا غير المتوقع", want, values[id] ?: "(الشاشة مش مقاسة)")
        }
    }

}
