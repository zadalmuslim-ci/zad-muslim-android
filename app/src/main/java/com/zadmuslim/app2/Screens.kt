/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.material3.*

import zadcore.NarratorCards
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.zadmuslim.app2.deeds.DeedCalendar
import com.zadmuslim.app2.deeds.DeedsStore
import zadcore.Coptic
import zadcore.Hijri
import zadcore.Hifz
import zadcore.PrayerCalc
import zadcore.Wisdom
import java.util.Calendar
import androidx.compose.ui.graphics.asImageBitmap

/** مصدر بحث معلَن على الشاشة نفسها: [key] مفتاحه في [Data]، و[label] الاسم اللي بيظهر في «بحث شامل». */
class ScreenSearch(val key: String, val label: String)

/**
 * A screen registered in the app. probe() returns text that must be on screen once it opens (taken from the data, never typed by hand).
 *
 * [search] هو المصدر الوحيد للحقيقة في البحث الموحّد: [ZadIndex] بيقرا من [Registry] مش من قايمة تانية،
 * فأي شاشة بتتسجّل هنا بمصدرها بتدخل البحث من غير سطر إضافي. الشاشة اللي مالهاش مصدر محتوى
 * لسه بتظهر في البحث بعنوانها — وده اللي بيضمن إن مفيش شاشة مخفية.
 */
class ScreenDef(
    val id: String,
    val title: String,
    val probe: () -> String,
    val search: ScreenSearch? = null,
    val content: @Composable () -> Unit,
)

/** أزرار الدوك في معاينات (ج) — نفس الخمسة ونفس الترتيب. */
private val SKIN_C_DOCK_LABELS = listOf("الرئيسية", "المصحف", "الأذكار", "المكتبة", "الإعدادات")
private val SKIN_C_DOCK_ICONS = listOf(VIcon.HOME, VIcon.MUSHAF, VIcon.AZKAR, VIcon.LIBRARY, VIcon.SETTINGS)

object Registry {
    /**
     * شاشات **مخفية من مداخل الوصول** (الرئيسية والفهرس) ومش محذوفة: `situation` و`ayahNow` كانوا
     * نفس فكرة «قول حالتك» بطريقة الكلمات المفتاحية، واتستبدلوا بـ`feelings` (محتوى بمصدر).
     * قرار الوكيل ٢٠٢٦-١٢-١٢: «ما تحذفش حاجة» — الكود بيفضل، والمسار الضعيف بيتشال من الواجهة.
     */
    val HOME_HIDDEN: Set<String> = setOf(
        "situation", "ayahNow",
        /* 2026-12-13 (جرد الـ٣٣ لقطة): ٥ مداخل كانت بتفتح لقطة نص قديم ومحتواها موجود في الكوربس،
           بس توليدها من المصدر لسه ما اتعملش. القاعدة: مفيش مدخل في الرئيسية بيفتح نص ثابت قديم —
           الشاشة تفضل مسجّلة ومخفية لحد ما تتولّد من مصدرها. مسجّلين في tools/CONTENT_BACKLOG.tsv. */
        "matn", "arbaeenT", "qiyam", "mutashabih", "b20Mutash"
    )

    /** الشاشات اللي بتظهر في المداخل: كل المسجّل ما عدا [HOME_HIDDEN]. */
    fun homeEntries(all: List<ScreenDef>): List<ScreenDef> = all.filter { it.id !in HOME_HIDDEN }

    // One validation layer between the stored content and the screen list. A probe is a deferred lambda that runs when
    // the screen opens; before this it indexed lists straight out of the parsed JSON, so one missing key threw and the
    // screen fell back to "تعذّر فتح هذه الشاشة" (V60/V62: 18 unguarded reads in the probes). Every accessor below is
    // total: it returns a dash instead of throwing, and the screen shows its own empty state.
    private fun firstMap(v: Any?): Map<*, *>? = Casts.listOr(v)?.firstOrNull() as? Map<*, *>
    private fun firstText(v: Any?, key: String): String = firstMap(v)?.get(key)?.toString() ?: "—"
    private fun firstStr(v: Any?): String = Casts.listOr(v)?.firstOrNull()?.toString() ?: "—"
    private fun quranFirst(): String = Data.quran.firstOrNull()?.name ?: "—"
    private fun previewCount(): String { val n = SkinCPreviews.size; if (n <= 0) throw IllegalStateException("no previews"); return "معاينات التصميم: " + n }
    /** A probe must touch the data its screen draws. A probe that returns a constant passes while the body throws,
     *  and the process dies in the body instead (V81). Empty or missing data is a failed probe, never a green one. */
    /** 2026-12-14: كتالوج المكتبة بتلات حالات صريحة — فيه / لسه مااتحمّلش / تلف. مفيش `?: ""`.
 *  قبل كده `Oi.load(...) ?: ""` كان بيرجّع نفس النص الفاضي في الحالتين، فالبروب مش بيفرّق
 *  بين «الكتالوج مش جاهز» و«الكتاب مش موجود» و«الملف تلف». */
private fun oiBookProbe(key: String, what: String): String {
    val js = Assets.oi
    if (js.isBlank()) return "كتالوج المكتبة لسه مااتحمّلش — $what"
    val oi = Oi.load(js) ?: return "كتالوج المكتبة تلف — $what مش مقروء"
    val name = oi.book(key)?.name
    // 2026-12-21 (مقيس · رن 50710343000 على 3154a80): لما المفتاح مش في الكتالوج، اللي المستخدم بيشوفه
    // فعلاً هو كارت «الكتاب مش جاهز» (`OiBookHost.kt`، الحالة NOT_IN_CATALOGUE ⇒ الفرع else)، مش رسالة
    // تشخيص. البروب بيرجّع نص الكارت نفسه، والتست بتصنّفه LITERAL — فالتست بتتأكد من اللي المستخدم شايفه.
    return if (name.isNullOrBlank()) BOOK_NOT_READY else name
}
private fun need(what: String, n: Int): String { if (n <= 0) throw IllegalStateException("no data for $what"); return what + " " + n }

    /** The ids the hand-written screens own; genDefs builds the snapshot views for every other id. */
    var lastSkip: Set<String> = emptySet()

    /**
     * الشاشة بالمعرّف — للمداخل القديمة اللي بقت تفتح الشاشة الحقيقية على طول (2026-12-13).
     * الكاش بيتبني مرة واحدة من [all] نفسه، فمفيش نسخة تانية من السجل.
     */
    fun byId(id: String): ScreenDef? {
        val m = lookup ?: all().associateBy { it.id }.also { lookup = it }
        return m[id]
    }
    @Volatile private var lookup: Map<String, ScreenDef>? = null

    /** Extra screens added at run time (used by tests to prove a failing screen does not close the app). */
    val extra = androidx.compose.runtime.mutableStateListOf<ScreenDef>()
    fun all(): List<ScreenDef> {
        val d = Data
        // A key that is missing must not crash the screen list: the registry is built at start-up for every screen,
        // so one absent map used to take the whole home screen down with a NullPointerException (Screens.kt:23).
        val duaItems: List<*> = Casts.listOr(d.dua["items"]) ?: emptyList<Any?>()
        val hand = UserDataSpecs.defs() + listOf(
            // تتبّع الصلاة — الأسبوع. البروب بيقرا من PrayerTracker نفسه (مش نص ثابت)،
            // فالشاشة بتتحرّج لو البيانات مقطوعة.
            ScreenDef("prayerWeek", "تتبّع الصلاة — الأسبوع", {
                val week = PrayerTracker.week()
                val total = week.sumOf { r -> r.second.count { it == 1 } }
                "آخر ٧ أيام: " + total + " صلاة مسجّلة"
            }) {
                ZadGlassPage {
                    // الوسائط في متغيرات قبل النداء: قارئ المواصفات بيتابع النداء المستوي بس.
                    val dark = Theme22Material.active().mode == "dark"
                    val fonts = rememberSkinCFonts()
                    PrayerWeekScreen(
                        dark = dark,
                        fonts = fonts,
                        title = "صلاتي هذا الأسبوع",
                        monthLabel = "إحصاء الشهر الحالي",
                    )
                }
            },
            // الإصلاح والإنعاش: الوصلة اليدوية الوحيدة لـRevive. كان معرّف ومتست ومش بيتنادى من
            // التطبيق خالص (صفر مستهلك في app/src/main غير ملفه)، والتقرير كان بيقول «الإنعاش جاهز» وهو مش موصول.
            // 2026-12-12 (طلب محمد، `monthChallenge`): هدف شهري لعدد الأيام الكاملة، والتقدّم من السجل.
            ScreenDef("challenge", "تحدّي الشهر", { val c = App.ctx; if (c == null) "مخزن التحدّي مش متاح على JVM — مش متقاس" else need("هدف التحدّي", ChallengeStore.load(c)) }) { ZadGlassPage { MonthChallengeScreen() } },
            ScreenDef("repair", "الإصلاح والإنعاش", {
                val n = RepairPass.onDiskCount
                if (n <= 0) throw IllegalStateException("خريطة البصمات فاضية")
                "ملفات بتتفحص على الجهاز: " + n
            }) {
                ZadGlassPage { RepairScreen() }
            },
            ScreenDef("skinPreviews", "معاينات التصميم", { previewCount() }) {
                ZadGlassPage { SkinCPreviewsGallery() }
            },
            // السبحة: صف «السبحة الإلكترونية» في شاشة أدوات بيروح لـ`tasbih`، فالسجل لازم يعرفها.
            ScreenDef("tasbih", "السبحة الإلكترونية", {
                val n = tasbihStep(0, 1)
                if (n != 1) throw IllegalStateException("عدّاد السبحة مش شغّال")
                "عدّاد السبحة جاهز"
            }) {
                ZadGlassPage { TasbihCounterScreen() }
            },
            ScreenDef("settings", "الإعدادات", { "الإعدادات" }) { ZadGlassPage { SettingsHub() } },
            // 2026-12-12 (طلب محمد، `honorBoard`): ترتيب أعمال المستخدم على إنجازه هو — محلي، بلا شبكة.
            ScreenDef("honor", "اللوحة الشرفية", { val c = App.ctx; if (c == null) "مخزن الأعمال مش متاح على JVM — مش متقاس" else need("أعمال", DeedsStore.load(c).days.size) }) { ZadGlassPage { HonorBoardScreen() } },
            // 2026-12-11: بروب بيانات بدل نص ثابت — عدد الرومات المدعومة اللي الشاشة بتعرضه في
            // `autostart_roms` (AutostartScreen.kt:187). `App.ctx` ممكن يكون null وقت بناء السجل،
            // فبنرجع لعنوان الشاشة اللي مطبوع في نفس الشاشة (سطر ٦٤) — الاتنين بيظهروا، فالتست مش بيتأثر.
            ScreenDef("autostart", "التشغيل التلقائي", {
                // ده بروب العنوان الفرعي بس — الشاشة نفسها متسجّلة قبل وبعد. فشل البروب = عنوان ثابت،
                // مش شاشة ناقصة. السبب بيتسجّل عشان الفرق ما يضيعش.
                val n = App.ctx?.let { c ->
                    try {
                        OemAutostart.roms(c).size
                    } catch (e: Throwable) {
                        ErrLog.log("SCREENS", "roms probe failed: " + e.javaClass.simpleName)
                        // 2026-12-14: فشل الفحص كان بيرجّع 0 والعنوان الفرعي بيبقى ثابت بلا ما حد يعرف.
                        ReadFail.fail("screens.roms", "OemAutostart.roms", e.javaClass.simpleName)
                        0
                    }
                } ?: 0
                if (n > 0) "الرومات المدعومة (" + n + ")" else "التشغيل التلقائي"
            }) { ZadGlassPage { AutostartScreen() } },
            // 2026-12-21 (بند «حاجب الإعلانات والإباحية» من مواصفات محمد): شاشة إرشاد لإعداد
            // Private DNS في أندرويد. صفر صلاحيات: مفيش VpnService ومفيش Accessibility،
            // والإعداد نفسه بيتظبط من إعدادات النظام — التفاصيل في `BlockingScreen.kt`.
            // البروب بيقرا عدد الأسماء من القايمة نفسها، والعدد ده مطبوع في الشاشة.
            ScreenDef("blocking", "الحجب", { ar(BlockingDns.OPTIONS.size) + " أسماء DNS" }) {
                ZadGlassPage { BlockingScreen() }
            },
            // «أدوات» كانت مواصفة كاملة في SpecRegistry ومش موصولة بالشجرة (DEFECTS.tsv).
            SpecRegistry.of("calc"),
            SpecRegistry.of("datecalc"),
            SpecRegistry.of("qibla"),
            // 2026-12-21 (طلب محمد): بوصلة حية بجوار الاتجاه الحسابي — الحساب بيفضل زي ما هو، والجديد حساس الدوران.
            ScreenDef("qiblaCompass", "بوصلة القبلة", { "حساس الدوران + زاوية القبلة المحسوبة" }) { QiblaCompassScreen() },
            ScreenDef("quran", "المصحف", { "1. ${quranFirst()}" }, search = ScreenSearch("quran", "المصحف")) {  QuranHost(d.quran) },
            SpecRegistry.of("asma"),
            SpecRegistry.of("azkar"),
            ScreenDef("duaJami", "الأدعية", { firstStr(d.dua["cats"]) }, search = ScreenSearch("dua", "الأدعية")) { 
                CategoryTemplate((Casts.listOr(d.dua["cats"]) ?: emptyList<Any?>()).map { Row(it?.toString() ?: "") }, tag = "duaJami_cats") { c ->
                    duaItems.mapNotNull { Casts.mapOr(it) }.filter { it["c"] == c.title }.map { Row("${it["t"]}", "${it["b"]} ${it["n"]}", "${it["x"]}") } } },
            SpecRegistry.of("emergency"),
            ScreenDef("wisdom", "حكمة اليوم", { need("حكمة", d.ws.size) }) {
                val day = Calendar.getInstance().let { java.time.LocalDate.of(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)).toEpochDay() }
                CardTemplate(d.ws.size, Wisdom.idx(d.ws.size, day, 0)) { i -> val x = WisdomText.of(d.ws[i])
                    if (x == null) Text("تعذّر تحميل النص من بيانات التطبيق")
                    else { Text(x.text, style = MaterialTheme.typography.headlineSmall); Text(x.src, style = MaterialTheme.typography.bodyMedium) } } },
            ScreenDef("riyad", "رياض الصالحين", { firstText(d.riyad["chapters"], "title") }, search = ScreenSearch("riyad", "رياض الصالحين")) { 
                val hs = (Casts.listOr(d.riyad["hadiths"]) ?: emptyList<Any?>()).mapNotNull { Casts.mapOr(it) }
                CategoryTemplate((Casts.listOr(d.riyad["chapters"]) ?: emptyList<Any?>()).mapNotNull { c -> Casts.mapOr(c) }.map { c -> Row("${c["title"]}", null, "${Casts.numOr(c["id"])?.toInt() ?: 0}") }, tag = "riyad_cats") { c ->
                    hs.filter { Casts.numOr(it["ch"])?.toInt() == Casts.numOr(c.body)?.toInt() }.map { h -> Row("${Casts.numOr(h["id"])?.toInt()}. ${(h["t"] as? String ?: "").take(60)}", null, "${h["t"]}") } } },
            SpecRegistry.of("cities"),
            SpecRegistry.of("qisas"),
            ScreenDef("seerah", "السيرة النبوية", { firstText(d.content["seerah"], "t") }, search = ScreenSearch("seerah", "السيرة النبوية")) {  CategoryTemplate(rowsOf(d.content["seerah"]) { Row("${it["t"]}", "${it["d"]}", "${it["b"]}") }, tag = "seerah_cats") { listOf(it) } },
            ScreenDef("ulum", "العلوم", { firstText(d.content["ulum"], "t") }, search = ScreenSearch("ulum", "العلوم")) {  CategoryTemplate(rowsOf(d.content["ulum"]) { Row("${it["t"]}", null, "${it["b"]}") }, tag = "ulum_cats") { listOf(it) } },
            ScreenDef("healthy", "الصحة", { firstText(d.content["healthy"], "t") }, search = ScreenSearch("healthy", "الصحة")) {  CategoryTemplate(rowsOf(d.content["healthy"]) { Row("${it["t"]}", null, "${it["b"]}") }, tag = "healthy_cats") { listOf(it) } },
            SpecRegistry.of("sunan"),
            ScreenDef("occasions", "المناسبات", { firstText(d.content["occasions"], "t") }, search = ScreenSearch("occasions", "المناسبات")) {  CategoryTemplate(rowsOf(d.content["occasions"]) { Row("${it["t"]}", null, "${it["b"]}") }, tag = "occasions_cats") { listOf(it) } },
            ScreenDef("dalil", "دليل حياة المسلم", { "${(Casts.listOr(d.content["dalil"])?.firstOrNull() as? Map<*, *>)?.get("stage") ?: "—"}" }, search = ScreenSearch("dalil", "دليل حياة المسلم")) {
                val st = (Casts.listOr(d.content["dalil"]) ?: emptyList<Any?>()).mapNotNull { Casts.mapOr(it) }
                CategoryTemplate(st.map { Row("${it["stage"]}") }, tag = "dalil_cats") { c -> ((st.firstOrNull { it["stage"] == c.title }?.get("items") as? List<*>) ?: emptyList<Any?>()).mapNotNull { Casts.mapOr(it) }.map { x -> Row("${x["t"]}", null, "${x["d"]}") } } },
            ScreenDef("surahSearch", "بحث في السور", { "1. ${quranFirst()}" }) { SurahSearch() },
            ScreenDef("juzMap", "خريطة سور الأجزاء", { need("جزء", d.juz.size) }) { JuzMap() },
            ScreenDef("qTour", "جولة المصحف", { need("صفحة", d.pages.size) }) { QTour() },
            ScreenDef("textStats", "إحصاءات عددية من النص", { "${zadcore.QTools.totals(d.quran).second}" }) { TextStats() },
            ScreenDef("bookmarks", "علاماتي في المصحف", { need("سورة", d.quran.size) }) { Bookmarks() },
            ScreenDef("surah", "سورة", { need("سورة", d.quran.size) }) { SurahScreen() },
            ScreenDef("mushaf", "المصحف بالصفحات", { need("صفحة", d.pages.size) }) { MushafScreen() },
            // خريطة السورة (2026-12-12): شاشة من بيانات، مدخلها `Nav.arg` = رقم السورة.
            // البروب من المحاور المحمّلة فعلًا، فالـgate بيشوف رقم مش نص ثابت.
            ScreenDef("surahmap", "خريطة السورة", { need("محور", SurahMap.load(Nav.arg)?.blocks?.size ?: 0) }) { SurahMapScreen(Nav.arg) },
            // صفحة السورة (2026-12-12، أمر المالك: «تبقى لكل السور»): ١١٤ صفحة من المحتوى المشحون.
            // المدخل فهرس الـ١١٤، و`topicPage` بتاخد `Nav.arg` = رقم السورة.
            // البروب بيبني الصفحة **بلا تفسير** (المحاور والآيات بس) عشان ما يقراش كتاب تفسير كامل وقت السَّجل.
            // البروب بيرجّع نص الشاشة نفسها («١١٤ سورة» · «٦ فرع») — نص بيتطابق مع اللي مرسوم،
            // مش رقم ASCII ما يظهرش على الشاشة أبدًا.
            ScreenDef("surahPages", "صفحات السور", {
                if (d.quran.isEmpty()) throw IllegalStateException("المصحف المشحون فاضي")
                ar(d.quran.size) + " سورة"
            }) { SurahPagesScreen() },
            ScreenDef("topicPage", "صفحة السورة", {
                val s = Data.quran.getOrNull(Nav.arg - 1)
                    ?: throw IllegalStateException("السورة " + Nav.arg + " مش في المصحف المشحون")
                val pg = TopicPage.build(s, SurahMap.load(s.n), tafsir = { _, _, _ -> null })
                if (pg.ayahs.isEmpty()) throw IllegalStateException("صفحة بلا آيات للسورة " + s.n)
                if (pg.branches.isEmpty()) throw IllegalStateException("صفحة بلا أفرع للسورة " + s.n)
                ar(pg.branches.size) + " فرع"
            }) { TopicPageScreen(Nav.arg) },
            // 2026-12-12: «خط زمني للقصة» — ١٦ قصة · ٤٤ حلقة من `story_timeline.js`.
            // المدخل: عدد القصص (المحتوى المشحون)، مش رقم مكتوب بالإيد.
            ScreenDef("sources", "المراجع والمصادر", { RefTexts.OPENITI.substringBefore(":") }) { ZadGlassPage { ReferencesScreen() } },
            ScreenDef("dedication", "الإهداء", { need("إهداء", Dedication.LINE.length) }) { ZadGlassPage { DedicationScreen() } },
            ScreenDef("changelog", "سجل التغييرات", { Changelog.entries.first().version }) { ZadGlassPage { ChangelogScreen() } },
            ScreenDef("muezzin", "المؤذن", { Muezzins.cached.firstOrNull()?.name ?: Muezzins.originalLabel }) { ZadGlassPage { MuezzinScreen() } },
            // 2026-12-12: شاشة «bidaya» اتشالت — كانت مكتوبة باسم «البداية والنهاية» (ابن كثير) وبتقرا
            // Assets.bid = bid_index.js، والملف مش موجود في الأصول ولا في أي باك (data/bid/ صفر ملفات)
            // ⇒ شاشة بتفتح فاضي. ابن كثير في المكتبة بصفّه bidayan (٢١ جزءًا)، وbidaya = بداية المجتهد لابن رشد.
            // أسد الغابة بقى الطبعة الكاملة (usdg) من المكتبة: النسخة الجزئية السبعة أجزاء اتشالت من الأصول،
            // والشاشة بتفتح الكتاب من صفّه في الكتالوج، وبتقول «يتطلب استيراد المكتبة» لو الحزمة لسه مااستوردتش.
            // 2026-12-11: `usdg` اتشال من الكتالوج (ملفاته `data/asd/asd01..34.js` مش موجودة؛ الموجود `asd_index.js` فهرس).
            // البروب نص ثابت مش مفتاح ميت، والشاشة بتعرض كارت «الكتاب مش جاهز» لحد ما الكتاب يوصل الحزمة.
            // 2026-12-11: كان نصًا ثابتًا، وأخوه `bukhari` بيقرا اسم الكتاب من الكتالوج (`Oi.load`).
            // بقى نفس النوع: الاسم من الكتالوج، ولو الكتالوج مش محمّل بيرجع فراغ (و`asd` مسجّل في
            // `allowedMissing` بسببه، زي باقي كتب المكتبة).
            ScreenDef("asd", "أسد الغابة", { oiBookProbe("usdg", "أسد الغابة") }) { OiBookHost("usdg", "أسد الغابة", "asdlib") },
            ScreenDef("bz", "مجموع فتاوى ومقالات الشيخ ابن باز", { Fatawa.index(Assets.bz, "bzIndex").orEmpty().probeTitle({ it.file }, { it.title }) }) { FatawaScreen(Assets.bz, "bzMeta", "bzIndex", "bz", "bz") },
            ScreenDef("bzd", "فتاوى الدروس", { Fatawa.index(Assets.bzd, "bzdIndex").orEmpty().probeTitle({ it.file }, { it.title }) }) { FatawaScreen(Assets.bzd, "bzdMeta", "bzdIndex", "bzd", "bzd") },
            ScreenDef("bzj", "فتاوى الجامع الكبير", { Fatawa.index(Assets.bzj, "bzjIndex").orEmpty().probeTitle({ it.file }, { it.title }) }) { FatawaScreen(Assets.bzj, "bzjMeta", "bzjIndex", "bzj", "bzj") },
            ScreenDef("bzn", "نور على الدرب", { Fatawa.index(Assets.bzn, "bznIndex").orEmpty().probeTitle({ it.file }, { it.title }) }) { FatawaScreen(Assets.bzn, "bznMeta", "bznIndex", "bzn", "bzn") },
            // 2026-12-21 (طلب محمد): «قسم النساء» — نفس محرّك الفتاوى، والفرق فلتر على حقل الباب.
            // العدد المعروض محسوب من الفهرس وقت العرض؛ والقراءة مصمتة بقاعدة G33 (نص شرعي).
            ScreenDef("nisa", "قسم النساء", { Fatawa.index(Assets.bzj, "bzjIndex").orEmpty().count { Nisa.isWomenCat(it.cat) }.let { ar(it) + " بابًا مطابقًا في الجامع الكبير" } }) { NisaScreen() },
            ScreenDef("fiqhTopics", "الفقه بالموضوع", { if (Assets.oi.isBlank()) "كتالوج المكتبة لسه مااتحمّلش — الفقه بالموضوع" else FiqhTopics.buildFromPack(Oi.load(Assets.oi)).probeTitle({ it.items.firstOrNull()?.title ?: "مفيش عنوان في الفهرس" }, { it.title }) }) { FiqhTopicsScreen(remember { Oi.load(Assets.oi) }) },
            ScreenDef("corpusImport", "استيراد المكتبة", { if (Packs.corpusReady) "مستوردة" else "اختياري" }) { ZadGlassPage { CorpusImportScreen() } },
            ScreenDef("mushafPack", "حزمة صفحات المصحف", { App.ctx?.let { MushafPack.statusLine(it) } ?: "مفيش حزمة مستوردة" }) { ZadGlassPage { MushafPackImportScreen() } },
            ScreenDef("library", "المكتبة", { Oi.load(Assets.oi)?.let { oi -> need("كتالوج", oi.cats.size) } ?: "تعذّر تحميل كتالوج المكتبة" }) { OiLibScreen(remember { Oi.load(Assets.oi) }, Assets.oiIndexOrStart(), "oi", onImport = { Nav.go("corpusImport", 1) }) },
            ScreenDef("tafsirJalalayn", "تفسير الجلالين", { "1. ${quranFirst()}" }) { TafsirScreen("jalalayn") },
            ScreenDef("tafsirBaghawi", "معالم التنزيل", { "1. ${quranFirst()}" }) { TafsirScreen("baghawi") },
            ScreenDef("tafsirSadi", "تيسير الكريم الرحمن", { "1. ${quranFirst()}" }) { TafsirScreen("sadi_qenc") },
            // 2026-12-12: صف الإعدادات «التفاسير» بقى بيفتح القايمة دي بدل تفسير واحد — الوعد بقى مطابق.
            ScreenDef("tafsirList", "التفاسير", {
                if (TAFSIR_ROWS.isEmpty()) throw IllegalStateException("no tafsir rows")
                "تفسير " + TAFSIR_ROWS.size
            }) { ZadGlassPage { TafsirListScreen() } },
            ScreenDef("tafsirMuyassar", "التفسير الميسر", { "1. ${quranFirst()}" }) { TafsirScreen("muyassar") },
            ScreenDef("tafsirMokhtasar", "المختصر في التفسير", { "1. ${quranFirst()}" }) { TafsirScreen("mokhtasar") },
            // 2026-12-21 (قرار الوكيل): «معنى الآية بالعامية» = نص التفسير الميسر نفسه، مش صياغة من عندنا.
            // البروب من النص المشحون (أول آية من سورة الفاتحة)، والشاشة بتعرض الأصل والمعنى جنب بعض.
            // 2026-12-21: خمس أفكار من الـ٦٠٠ كانت ضايعة (صفر أثر) — اتبنت في IdeasBatch.kt.
            // 2026-12-21: آخر أربع أفكار ضايعة — كلها قياس من الجهاز/المشحون، مش تأليف.
            ScreenDef("wirdAdvisor", "مستشار الورد", { ar(WirdAdvice.MIN_PER_PAGE.toString()) + " دقايق للصفحة" }) { WirdAdvisorScreen() },
            ScreenDef("hadithFinder", "كاشف الأحاديث غير الموثّقة", { "لم أجده في الأحاديث المشحونة" }) { HadithFinderScreen() },
            ScreenDef("permissionScan", "ماسح الأذونات", { ar((App.ctx?.let { c -> requestedPermissions(c).size } ?: 0).toString()) + " إذن مطلوب" }) { PermissionScanScreen() },
            ScreenDef("networkScan", "ماسح الاتصال", { "مفيش إذن INTERNET" }) { NetworkScanScreen() },
            // 2026-12-21 (طلب محمد): الساعة · دفتر الميزانية · جدول المدرسة — أوفلاين، بلا صلاحيات، والمخزن هو UserData.
            ScreenDef("stopwatch", "ساعة الإيقاف", { "عدّاد بدقة الميلي ثانية من الطابع الزمني" }) { StopwatchScreen() },
            ScreenDef("budgetBook", "دفتر الميزانية", { "داخل وخارج وباقي على الجهاز" }) { BudgetBookScreen() },
            ScreenDef("schoolTable", "جدول المدرسة", { "حصص الأسبوع بالمادة" }) { SchoolTableScreen() },
            // 2026-12-21 (طلب محمد): «تربية الأبناء» من الأدب المفرد المشحون — صفر نص مؤلّف.
            ScreenDef("tarbiya", "تربية الأبناء", { Tarbiya.SOURCE }) { TarbiyaScreen() },
            // 2026-12-21 (طلب main): «قراءة نص من صورة» — محرّك ضوئي مضموم جوّه التطبيق، أوفلاين، بلا أي صلاحية.
            // البروب بيقرا حجم القاموس من بصمته في Integrity (مش رقم مكتوب)، والشاشة بتعرض نفس السطر.
            ScreenDef("ocr", "قراءة نص من صورة", { OcrEngine.summary() }) { OcrScreen() },
            // 2026-12-21 (قرار main «ب»): «من فهرس المكتبة» — الكتاب ⇒ أبوابه ⇒ متنه، كله مولّد من الفهرس.
            ScreenDef("libIndex", "من فهرس المكتبة", { Oi.load(Assets.oi)?.let { oi -> need("كتب", oi.books.size) } ?: "الفهرس مش محمّل" }) { LibIndexScreen() },
            // 2026-12-21 (طلب محمد): «الصلوات غير المفروضة» — ٥ أبواب من رياض الصالحين بنصها ومصدرها، بلا تعليق.
            ScreenDef("salahNafl", "الصلوات غير المفروضة", { "٥ أبواب من رياض الصالحين" }) { SalahNaflScreen() },
            // 2026-12-21 (طلب محمد): «حلال وحرام» — ٤٠ مدخل بعنوانهم ودليلهم ومصدرهم، بلا حقل حكم مؤلّف.
            ScreenDef("halalHaram", "حلال وحرام", { "٤٠ مدخلًا بدليلها ومصدرها" }) { HalalHaramScreen() },
            ScreenDef("hadithCards", "بطاقات الحديث", { ar(HadithCardGenerator.all(App.ctx).size.toString()) + " حديثًا" }) { HadithCardsScreen() },
            ScreenDef("streakDays", "سلسلة الأيام", { ar(UserData.rows("streakDays").size.toString()) + " يوم مسجّل" }) { StreakScreen() },
            ScreenDef("tawafCounter", "عدّاد الطواف والسعي", { "شوط ١ من ٧" }) { TawafCounterScreen() },
            ScreenDef("rakatCounter", "عدّاد الركعات", { "الركعة ١" }) { RakatCounterScreen() },
            ScreenDef("breathingDhikr", "التنفّس مع الذكر", { "شهيق ٤ · حبس ٧ · زفير ١١" }) { BreathingScreen() },
            ScreenDef("ramadanPlan", "مسار رمضان", { ar(UserData.rows("ramadanPlan").size.toString()) + " من ٣٠ يوم معلّم" }) { RamadanPlanScreen() },
            ScreenDef("maanaAyat", "معنى الآية — من التفسير الميسر", {
                val f = Data.quran.firstOrNull() ?: throw IllegalStateException("المصحف مش محمّل")
                need("آية", f.verses.size)
            }) { MaanaAyatScreen() },
            ScreenDef("whereAmI", "أنا فين", { Store.lastRead.toString() }) { WhereAmIScreen() },
            // 2026-12-14: كان `need(…, manifest()?.total ?: 0)` — والمانيفست بيقرا `data/search/manifest.js` من
            // **حزمة البحث** (مش في الأصول)، فـ`null` ⇒ ٠ ⇒ `need` بيرمي ⇒ NO_DATA على «مفيش بيانات» مش على
            // «الحزمة مش مثبّتة». الحالة بقت صريحة، وباقي المسار بيقيس زي ما هو.
            // 2026-12-14: البروب القديم كان `KBank.manifest()?.total` — **النص الميت** من الشاشة، بينما نصها
            // الحي (كارت الآية من `zadAnswerSituation`) مكانش مقاس هنا خالص. بقى بيقيس الحي: نص آية حقيقي
            // من `Data.quran` (وهو نفسه اللي الشاشة بترسمه في `answer_ayah_card`).
            ScreenDef("answer", "اسأل التطبيق", {
                val a = zadAnswerSituation("خايف")
                if (a == null) throw IllegalStateException("مفيش جواب موقف في البيانات المحمّلة") else a.text
            }) { AnswerScreen() },
            // 2026-12-14: نفس العيب — `ZadAsk.ensure()` بيبني الفهرس من `ZadAskReader` اللي بيقرا
            // `DataStore.txtG("quran.js")`؛ على JVM الملف مش محقون ⇒ فهرس بلا قرآن ⇒ `number = 0` ⇒ NO_DATA.
            // (التست بقى بيحقن `quran.js` و`riyad.js`، فالرقم بيتقاس فعلًا.) ولو الفهرس فضل فاضي، الحالة صريحة.
            ScreenDef("askCalc", "اسأل التطبيق — محسوب", {
                val a = ZadAsk.ask("كم آية في القرآن")
                if (a.number <= 0) "بنك الأسئلة مش متاح على JVM — مش متقاس" else need("آيات", a.number)
            }) { AskComputedScreen() },
            ScreenDef("situation", "اسأل بموقفك", { need("سور", Data.quran.size); zadAnswerSituation("خايف")?.let { "موقف مطابق" } ?: throw IllegalStateException("مفيش موقف مطابق في البيانات المحمّلة") }) { SituationScreen() },
            // «إنت حاسس بإيه؟» — محتوى منتقًى بمصدر من كتب ابن القيم، مش ربط بكلمات مفتاحية.
            // البروب بيقرا نفس الأصل اللي الشاشة بترسمه (FeelingsScreen)، فلو المحتوى ناقص الشاشة بتحمر.
            ScreenDef("feelings", "إنت حاسس بإيه؟", {
                val st = FeelingStates.all()
                if (st.size != FeelingStates.STATES) throw IllegalStateException("حالات ناقصة: " + st.size)
                st.firstOrNull()?.name ?: throw IllegalStateException("مفيش حالات")
            }) { FeelingsScreen() },
            ScreenDef("ayahComplete", "كمّل الآية", { need("سور", Data.quran.size) }) { AyahCompleteScreen() },
            ScreenDef("tafsirCompare", "مقارنة التفاسير", { "1. ${quranFirst()}" }) { TafsirCompareScreen() },
            ScreenDef("ayahNow", "آية اللحظة", { need("سور", Data.quran.size) }) { AyahNowScreen() },
            ScreenDef("ayahframe", "إطار مشاركة الآية", { need("إطار", MushafFrames.COUNT) }) { ZadGlassPage { AyahFrameScreen() } },
            // 2026-12-11: بروب بيانات: وقت الصلاة الجاية اللي الشاشة بتطبعه في `bigclear_next_time`.
            // نفس تعبير الشاشة (`NextPrayer.compute`)، ولو `App.ctx` مش متاح بنرجع للعنوان المطبوع
            // (`nextLabel` = «الصلاة الجاية» في BigClearMode.kt:104).
            ScreenDef("bigclear", "الوضع الكبير", {
                App.ctx?.let { c ->
                    try {
                        NextPrayer.compute(c).second
                    } catch (e: Throwable) {
                        // نفس الحالة: بروب العنوان الفرعي؛ الشاشة موجودة، والسبب مسجّل.
                        ErrLog.log("SCREENS", "next prayer probe failed: " + e.javaClass.simpleName)
                        null
                    }
                } ?: "الصلاة الجاية"
            }) { BigClearHost() },
            ScreenDef("unifiedSearch", "بحث شامل", { need("مصدر", ZadIndex.labels().size) }) { ZadGlassPage { UnifiedSearchScreen() } },
            ScreenDef("hisn", "حصن المسلم", { Hisn.chapters().probeTitle({ it.texts.joinToString("") }, { it.title }) }) { HisnScreen() },
            // 2026-12-12: «الأذكار» كانت **لينك ميت** — زرار «كبير وواضح» (`onAzkar`) وصف في الإعدادات
            // الاتنين بيوّدوا على `azkar` ومفيش `ScreenDef("azkar")`، والكود كامل ومش مستعمل:
            // `AdhkarScreen` + `AdhkarHost` على `adhkar_hisn61.json`. التسجيل نفسه هو الإصلاح — صفر كود جديد.
            // 2026-12-12: «أدوات» كانت في SpecRegistry وبلا تسجيل، وأربع صفوف جواها بتوّدي على شاشات
            // (calc/datecalc/qibla اتحولوا لبنود محتوى وشالهم من هنا). الشاشة بقت مسجّلة عبر `SpecRegistry.byId`.
            // 2026-12-13 (قرار main): المعرّفان `tools` و`azkar` كانوا مسجّلين مرتين — هنا وفوق في
            // `SpecRegistry.of("tools")` / `SpecRegistry.of("azkar")`. الفتح بـ`defs.firstOrNull` في
            // `MainActivity.kt:438` فالأول بيكسب. النسخة **اللي اتعملت كإصلاح في ١٢ ديسمبر** هي اللي
            // فضلت (السجل القديم فوق اتشال)، لأنها هي اللي بتوصل المحتوى الحقيقي.
            ScreenDef("tools", "أدوات", { SpecRegistry.byId("tools")?.probe?.invoke() ?: "أدوات" }) {
                SpecRegistry.byId("tools")?.let { SpecScreen(it) }
            },
            // 2026-12-13 (قرار main): `ScreenDef("azkar")` كان بيعرض `AdhkarScreen` على
            // `adhkar_hisn61.json` (٦١ ذكر في بابين) — ومحتواه موجود أصلًا في `adhkarHisn` تحت.
            // و`azkar` في `SpecRegistry` بيقرا `azkar.js`: ٣٤٥ ذكر في ١٣٥ باب. القياس حكم:
            // الاتنين ليهم محتوى، فالمكرر بيتشال مش المحتوى.
            ScreenDef("wd117", "ويكي بيانات", { Wd117.entries().firstOrNull()?.name ?: "مفيش مدخلات ويكيبيديا محمّلة" }) { Wd117Screen() },
            ScreenDef("wiki118", "مقتطفات من ويكيبيديا", { Wiki118.articles().probeTitle({ it.body }, { it.title }) }) { Wiki118Screen() },
            ScreenDef("wikt120", "ويكاموس", { Wikt120.words().firstOrNull()?.word ?: "مفيش كلمات محمّلة" }) { Wikt120Screen() },
            ScreenDef("kbank", "بنك المعرفة", { KBank.manifest(); "الحديث" }) { ZadGlassPage { KBankScreen() } },
            // 2026-12-12: **شاشة الأماكن** — الـ٥٣ كلهم (اللي على الخريطة واللي بلا دبوس) بآياتهم وأسبابهم،
            // وفيها بحث. القايمة واحدة من الأصل المشحون، والأقسام للقراءة بس.
            ScreenDef("places", "أماكن القرآن والسيرة", { need("مكان", KPlaces.listed().size) }) { ZadGlassPage { PlacesScreen() } },
            // 2026-12-13 (قرار main): **شاشة مستقلة «خريطة العالم»** — نفس الـcomposable اللي في أول شاشة
            // الأماكن، مدخل تاني. السبب: طبقة z0-3 (٥٩ كيلو) بقت بتتعرض من إطار العالم، وشاشة باسمها هي اللي
            // توصلها للمستخدم بدل ما تكون مدفونة في بلاطة «أماكن القرآن والسيرة» (بلاطة من ~١٢٠).
            ScreenDef("worldmap", "خريطة العالم", {
                val n = ZWorld.level(ZWORLD_NAME_Z03)?.countries?.size ?: 0
                if (n <= 0) throw IllegalStateException("خريطة العالم: مفيش طبقة مشحونة")
                "طبقة z0-3: " + n + " دولة"
            }) { ZadGlassPage { ZadWorldMap(Modifier.fillMaxSize()) } },
            // 2026-12-12: **قصص القرآن** — ٤٢ موضوعًا و١١١ مقطعًا من `story_timeline_42.js`،
            // والنوع (`story_kind`) على المقطع: الذكر والجدال والخطاب مش سرد.
            ScreenDef("stories", "قصص القرآن", { need("موضوع", StoryData.topics().size) }) { ZadGlassPage { StoryTimelineScreen() } },
            // 2026-12-12: **تفاصيل المكان** — صفحة بسكرول (ملخص · آيات بنصها · قصة · تفسير · مصادر).
            ScreenDef("placeDetail", "تفاصيل المكان", { need("محتوى", KPlaceContent.byId().size) }) { ZadGlassPage { PlaceDetailScreen() } },
            // 2026-12-12 (طلب محمد، `placeItem`): مدخل الكتالوج «المدينة المنورة (يثرب)» كان بلا شاشة،
            // وصفحة المكان موجودة أصلًا — اللي كان ناقص إن حد يفتحها على مكان محدد.
            // @feature placeItem | المدينة المنورة (يثرب) | app/src/main/java/com/zadmuslim/app2/PlaceDetailScreen.kt::fun placeTitle | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("placeItem" | partial | الشاشة بتفتح · محتواها من places_content.js: آياتها وتفسيرها على قد اللي في البيانات
            ScreenDef("placeItem", "المدينة المنورة (يثرب)", { placeTitle(PLACE_MADINAH) }) {
                ZadGlassPage { PlaceDetailScreen(fixedKey = PLACE_MADINAH) }
            },
            ScreenDef("sirpop139", "سير وقصص", { Folk139.WARNING.take(20) }) { Folk139Screen() },
            ScreenDef("folkSira", "السير الشعبية", { FolkSira.available[0].name }) { FolkSiraScreen() },
            ScreenDef("aboutApp", "عن التطبيق", { AboutApp.versionLine }) { ZadGlassPage { AboutAppScreen(onOpen = { Nav.go(it, 1) }) } },
            // 2026-12-11: نفس قاعدة «null من قارئ محتوى = مش جاهز»: لو ملف الأذكار مش مقروء، الشاشة كانت بتترسم
            // فاضية (التبويبات والأبواب من نفس القايمة). الكارت بيقول السبب ويدّي زر استيراد.
            ScreenDef("adhkarHisn", "أذكار الصباح والمساء", { need("ذكر", AdhkarHost.items().size) }) { ZadGlassPage {
                val adhkarItems = remember { AdhkarHost.items() }
                if (adhkarItems.isEmpty()) BookUnavailableCard("أذكار الصباح والمساء", "adhkarHisn", "محتوى الأذكار مش جاهز. بييجي مع حزمة المحتوى.", { Nav.go("corpusImport", 1) })
                else AdhkarScreen(dark = Theme22Material.active().mode == "dark", fonts = rememberSkinCFonts(), title = "الأذكار", items = adhkarItems, startTab = (Nav.arg - 1).coerceAtLeast(0))
            } },
            ScreenDef("hajj", "الحج والعمرة", { HajjGuide.rites(HajjGuide.Track.OMRA).size.toString() + "/" + HajjGuide.rites(HajjGuide.Track.HAJJ).size }) { ZadGlassPage { HajjHost() } },
            // 2026-12-14: كان `MosqueIndex.ASSET + " " + MosqueIndex.BYTES` — **اسم ملف وحجمه**، مش بيانات.
            // الشاشة بتقرا المسجد المحفوظ (`MasjidStore.load`) والفهرس بيتفتح للاختيار؛ البروب بقى يقيس
            // المسجد المحفوظ نفسه، ويفرّق «مفيش مسجد محفوظ بعد» (أول تشغيل — فاضي بحق) عن «المخزن مش متاح».
            ScreenDef("masjid", "مسجدي والإقامة", {
                App.ctx?.let { c -> MasjidStore.load(c)?.name ?: "مفيش مسجد محفوظ بعد" }
                    ?: "مخزن المسجد مش متاح على JVM — مش متقاس"
            }) { ZadGlassPage { MasjidScreen(onBack = { Nav.go("settings", 1) }) } },
            // 2026-12-12 (طلب محمد، `mosques`): الفهرس المشحون كان بلا شاشة. المسافة بتتحسب من
            // مسجد المستخدم المحفوظ — صفر صلاحيات وصفر شبكة (شوف `MosquesScreen.kt`).
            ScreenDef("mosques", "مساجد قريبة", { App.ctx?.let { c -> need("مساجد", MosqueIndex.all(c).size) } ?: "فهرس المساجد محتاج Context" }) { ZadGlassPage { MosquesScreen() } },
            ScreenDef("about", "الصلاحيات", { AboutPermissions.items[0].title }) { ZadGlassPage { AboutPermissionsScreen() } },
            ScreenDef("jumua", "تذكير الجمعة", { need("جمعة", Jumua.nextLabel(System.currentTimeMillis()).length) }) { ZadGlassPage { JumuaScreen() } },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("bukhari", "صحيح البخاري", { oiBookProbe("bk1681", "صحيح البخاري") }) { OiBookHost("bk1681", "صحيح البخاري", "bkh") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("muslim", "صحيح مسلم", { oiBookProbe("ms1727", "صحيح مسلم") }) { OiBookHost("ms1727", "صحيح مسلم", "msl") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("tirmidhi", "سنن الترمذي", { oiBookProbe("tm140", "سنن الترمذي") }) { OiBookHost("tm140", "سنن الترمذي", "trm") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("abudawud", "سنن أبي داود", { oiBookProbe("daud", "سنن أبي داود") }) { OiBookHost("daud", "سنن أبي داود", "abd") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("nasai", "سنن النسائي", { oiBookProbe("nasi", "سنن النسائي") }) { OiBookHost("nasi", "سنن النسائي", "nsa") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("ibnmajah", "سنن ابن ماجه", { oiBookProbe("maja", "سنن ابن ماجه") }) { OiBookHost("maja", "سنن ابن ماجه", "imj") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("malik", "موطأ مالك", { oiBookProbe("mwt", "موطأ مالك") }) { OiBookHost("mwt", "موطأ مالك", "mlk") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("darimi", "سنن الدارمي", { oiBookProbe("darm", "سنن الدارمي") }) { OiBookHost("darm", "سنن الدارمي", "drm") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("ibnhibban", "صحيح ابن حبان", { oiBookProbe("olf", "صحيح ابن حبان") }) { OiBookHost("olf", "صحيح ابن حبان", "hib") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("ibnkhuzaymah", "صحيح ابن خزيمة", { oiBookProbe("khuz", "صحيح ابن خزيمة") }) { OiBookHost("khuz", "صحيح ابن خزيمة", "khz") },
            // 2026-12-11: كانت بتقرا فورمات `window.HAD_X` القديم، وملفاته مش في الشجرة ولا في الحزمة.
            // بقت على قارئ المكتبة بمفتاح الكتاب في الكتالوج، ومعاها كارت «الكتاب مش جاهز» لو الحزمة لسه مااستوردتش.
            ScreenDef("adabmufrad", "الأدب المفرد", { oiBookProbe("admuf", "الأدب المفرد") }) { OiBookHost("admuf", "الأدب المفرد", "adb") },
            ScreenDef("licenses", "التراخيص", { "${ar(Licences.rows(Assets.oi).size)} كتابًا" }) { ZadGlassPage { LicencesScreen() } },
            ScreenDef("guide", "دليل الاستخدام", { need("قسم", Guide.sections(Assets.guide).size) }) { ZadGlassPage { GuideScreen(onOpen = { Nav.go(it, 1) }) } },
            ScreenDef("emergencyCorner", "ركن الطوارئ", { need("رقم", EmergencyCorner.count()) }) { ZadGlassPage { EmergencyCornerScreen() } },
            ScreenDef("themes22", "السمات", { need("سمة", Themes41.all().size) }) { ZadGlassPage { Themes22Screen() } },
            ScreenDef("digits", "الأرقام", { Digits.mode }) { ZadGlassPage { DigitsScreen() } },
            // 2026-12-11: الورد والخطة بيتخزنوا في المخزن المشفر، فمحتواهم مش من الأصول.
            // 2026-12-11: البروب كان نصًا ثابتًا («ورد المراجعة»)، والرقم اللي على الشاشة (`hifz_due_count`)
            // حالة حقيقية من السجل. بقى من نفس المصدر اللي الشاشة بتقرا منه: مستحق النهاردة من الـdeck.
            ScreenDef("hifz", "مراجعة المحفوظ", {
                "مستحق النهاردة: " + ar(Hifz.stats(HifzStore.loadDeck(), HifzStore.today()).due)
            }) { ZadGlassPage { HifzReviewScreen() } },
            // 2026-12-12 (طلب محمد، `hifzHide`): «مصحف يتكيّف مع حفظك» — الآيات المعلّمة تظهر والباقي يتخفي.
            // التعليم بيتخزّن لكل سورة في المخزن المشفّر؛ صفر شبكة وصفر صلاحية.
            // @feature hifzHide | مصحف يتكيّف مع حفظك | core/src/main/kotlin/zadcore/HifzHide.kt::fun hideMask | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("hifzHide" | wired | الآيات اللي حفظتها تظهر والباقي مخفي وراء ضغطة — التعليم محلي مشفّر
            ScreenDef("hifzHide", "مصحف يتكيّف مع حفظك", { need("سور", Data.quran.size) }) {
                // 2026-12-13: السورة من `Nav.arg` (زرار «مصحف يراعي حالتك» في شاشة السورة)، والافتراضي ٦٧.
                ZadGlassPage { HifzHideScreen(surah = Nav.arg.takeIf { it in 1..114 } ?: 67) }
            },
            // 2026-12-11: بروب حالة معلنة بدل نص ثابت: «لسه مفيش خطة» (khatma_empty) أو «ورد النهاردة»
            // (khatma_portion_head) — الاتنين مطبوعين على الشاشة، فالتست بيمسك إن الشاشة بتعرض حالتها.
            ScreenDef("khatma", "خطة الختمة", {
                if (HifzStore.loadPlan() == null) "لسه مفيش خطة" else "ورد النهاردة"
            }) { ZadGlassPage { KhatmaScreen() } },
            // 2026-12-11: «تخريج الحديث» كان عنوانًا مكررًا للشاشة. الحالة المعلنة على الشاشة هي
            // «اكتب حديثًا أو جزءًا منه» (sub العنوان، `TakhrijScreen.kt:62`) — البروب بقى عليها.
            ScreenDef("takhrij", "تخريج الحديث", { need("كتب التخريج", TakhrijIndex.BOOKS.size) }) { ZadGlassPage { TakhrijScreen() } },
            // 2026-12-11: قارئ الحديث الواحد ([HadithScreen]) كان مبنيًا ومفيش حاجة بتناديه. الباب ده بيوصله:
            // نفس الكتب الأحد عشر اللي التخريج بيقراها من حزمة المحتوى، والبروب عدّادها نفسه.
            ScreenDef("hadithBooks", "كتب الحديث", { ar(TakhrijIndex.READABLE.size) + " كتابًا" }) { ZadGlassPage { HadithBooksScreen() } },
            // 2026-12-13: شاشة الراوي — الاسم بييجي من سطر الراوي في شاشة الحديث ([NarratorRoute])،
            // والبروب من نفس البطاقة اللي الشاشة بتعرضها (مش نص تاني).
            ScreenDef("narrator", "الراوي", {
                if (NarratorRoute.name.isBlank()) NarratorCards.NO_NAME else NarratorCardsApp.of(NarratorRoute.name).name
            }) { ZadGlassPage { NarratorScreen(NarratorRoute.name, ::narratorBack, ::narratorOpenHadith) } },
            // معجم الغريب: الشكل من نفس الملف المشحون (data/gharib6.js)، والبروب من عدّاد القارئ نفسه.
            ScreenDef("gharib", "معجم الغريب", {
                val st = Gharib.stats()
                if (st.accepted > 0) "مواد " + ar(st.accepted) else "معجم الغريب"
            }) { ZadGlassPage { GharibScreen() } },
            ScreenDef("topics", "الفهرس الموضوعي", {
                if (!TopicIndex.isLoaded()) TopicIndex.load()
                // فشل التحميل مش «تعذّر فتح هذه الشاشة»: الشاشة بتفتح وبتعرض السبب في `topic_fault`.
                val f = TopicIndex.fault()
                if (f != null) "الفهرس ما اتقراش" else {
                    // نص البروب لازم يطابق اللي على الشاشة بالحرف: الشاشة بتطبع «٣١٣ موضوع» بأرقام عربية.
                    val n = TopicIndex.topicCount()
                    if (n <= 0) throw IllegalStateException("no data for موضوع")
                    ar(n) + " موضوع"
                }
            }) {
                ZadGlassPage {
                    val dark = Theme22Material.active().mode == "dark"
                    val fonts = rememberSkinCFonts()
                    // التوقيع الفعلي في الشجرة: (dark, fonts, title, hint) — الشحنة كانت بتنادي ١٠
                    // باراميترات مش موجودة في الملف اللي جاي معاها، فالتوقيع هنا هو الحقيقي.
                    TopicIndexScreen(dark = dark, fonts = fonts, title = "الفهرس الموضوعي", hint = "ابحث في المواضيع")
                }
            },
            // خزانة الأرقام: البروب بيعدّ الألفاظ العددية في المصحف المشحون بنفس دالة الشاشة.
            ScreenDef("numbersVault", "خزانة الأرقام", {
                val n = zadcore.NumberIndex.scan(Data.quran).size
                if (n > 0) ar(n) + " موضع" else "خزانة الأرقام"
            }) { ZadGlassPage { NumbersVaultScreen() } },
            // 2026-12-11: حدث اليوم والحقائق — البروب نص من الأصول المشحونة.
            ScreenDef("onthisday", "حدث في مثل هذا اليوم", { OnThisDay.pickFor(AppClock.today())?.title ?: OnThisDay.EMPTY }, search = ScreenSearch("onthisday", "حدث في مثل هذا اليوم")) { ZadGlassPage { OnThisDayScreen() } },
            ScreenDef("facts", "حقائق إسلامية وتاريخية", { DailyFacts.pick(AppClock.today())?.title ?: DailyFacts.EMPTY }, search = ScreenSearch("facts", "حقائق إسلامية وتاريخية")) { ZadGlassPage { FactsScreen() } },
            // أيقونة التطبيق: ١٠ بدائل + الأصلية، والـprobe اسم الأيقونة المختارة من الكتالوج (مش نص مكتوب).
            ScreenDef("appIcons", "أيقونة التطبيق", { AppIcons.labelOf(AppIcons.current) }) { ZadGlassPage { AppIconsScreen() } },
            // 2026-12-12 (طلب محمد، `pdfReader`): «قارئ PDF» كان صف كتالوج بعنوان وبلا شاشة.
            // `PdfRenderer` من أندرويد نفسه: صفر ديپندنسي، صفر إذن (منتقي SAF)، صفر شبكة.
            // @feature pdfReader | قارئ PDF | app/src/main/java/com/zadmuslim/app2/PdfReaderScreen.kt::fun pdfPageLabel | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("pdfReader" | wired | PdfRenderer من أندرويد نفسه — صفر ديپندنسي وصفر إذن، ملف المستخدم من SAF وبيترسم محليًا
            ScreenDef("pdfReader", "قارئ PDF", { "افتح ملف PDF من مكتبتك" }) { ZadGlassPage { PdfReaderScreen() } },
            ScreenDef("calendars", "التقويمات", { Coptic.monthName(Coptic.fromGregorian(AppClock.gregorianToday())[1]) }) { ZadGlassPage { CalendarsScreen() } },
            ScreenDef("hijri", "التاريخ", { need("شهر", d.hijOrNull()?.months?.size ?: 0) }) { ZadGlassPage { HijriHost() } },
            ScreenDef("prayer", "المواقيت", { need("موقّت", PrayerCalc.computeTimes(2026, 1, 1, 30.0444, 31.2357, 2.0, "egypt").size) }) { ZadGlassPage { PrayerHost() } },
            ScreenDef("clock", "المؤقّت والمنبّه", { val c = App.ctx; if (c == null) "منبّهات المخزن مش متاحة على JVM — مش متقاس" else ClockAlarms.saved(c)?.let { "منبّهات محفوظة" } ?: "مفيش منبّهات محفوظة" }) { ZadGlassPage { ClockScreen() } },
            ScreenDef("ruler", "مسطرة ٢٠ سم", { "مسطرة ٢٠ سم · " + zadcore.Ruler.MAX_CM.toInt() + " سم" }) { ZadGlassPage { RulerScreen() } },
            // 2026-12-11: الشاشتان كانتا مولّدتين بلا مدخل في screens_snap (بتظهر «تعذّر تحميل محتوى هذه الشاشة»).
            // بقوا شاشتين حقيقيتين: الخطة بتتحسب من عدد صفحات المصحف المشحون، والورد من مواضع القراءة المحفوظة،
            // والضغط على أي صف بيفتح المصحف على الصفحة الصح (Nav.go("mushaf", page)).
            ScreenDef("wird", "ورد القراءة", { ar(Store.resume.size) + " موضعًا محفوظًا" }) { WirdScreen() },
            // أمر ٤ ديسمبر ٢٠٢٦: تعديل يدوي للساعة، ولليوم الهجري والميلادي.
            // 2026-12-14: `AppClock.get(null)` بترجّع تسمية من حالة فاضية — نص غير مقاس. الحالة بقت صريحة.
            ScreenDef("clockdate", "الساعة والتاريخ", {
                if (App.ctx == null) "ساعة الجهاز مش متاحة على JVM — مش مقاسة"
                else AppClock.label(AppClock.get(App.ctx))
            }) { ZadGlassPage { ClockDateScreen() } },
            // 2026-12-13 (البند الناقص عن المنافس): محاسبة النفس — البروب من خطة اليوم نفسها ومن السجل
            // المشفّر، مش نص مكتوب بالإيد. الشاشة ما بتفتحش لو الخطة فاضية.
            ScreenDef("muhasaba", "محاسبة النفس", {
                val plan = com.zadmuslim.app2.muhasaba.MuhasabaBank.plan(
                    com.zadmuslim.app2.muhasaba.MuhasabaStore.today()
                )
                if (plan.isEmpty()) throw IllegalStateException("no muhasaba questions")
                // البروب لازم يكون نصًّا الشاشة بترسمه فعلًا (قاعدة VisualCoverageTest) — أول سؤال في خطة اليوم.
                plan.first().text
            }) { ZadGlassPage { com.zadmuslim.app2.muhasaba.MuhasabaScreen() } },
            // 2026-12-13: حديث اليوم — البروب من الحديث المختار فعلًا لليوم ده (نفس اختيار الشاشة).
            ScreenDef("dailyHadith", "حديث اليوم", {
                App.ctx?.let { com.zadmuslim.app2.dailyhadith.DailyHadith.load(it) }
                val e = com.zadmuslim.app2.dailyhadith.DailyHadith.ofDay(
                    com.zadmuslim.app2.dailyhadith.DailyHadith.todayEpoch(
                        System.currentTimeMillis(), java.util.TimeZone.getDefault()
                    )
                ) ?: throw IllegalStateException("no daily hadith")
                e.source
            }) { ZadGlassPage { com.zadmuslim.app2.dailyhadith.DailyHadithScreen() } },
            // 2026-12-11: خزنة الأعمال كانت مبنية وموجودة في الشجرة بس مفيش مدخل ليها — الشاشة ماكانتش بتتفتح من أي مكان.
            // البروب من بيانات السجل نفسه (تاريخ النهارده المحسوب من DeedCalendar) مش نص مكتوب بالإيد.
            ScreenDef("deeds", "خزنة الأعمال", {
                val c = DeedCalendar.civilOf(DeedsStore.today())
                "${ar(c.day)} / ${ar(c.month)} / ${ar(c.year)}"
            }) { ZadGlassPage { DeedsScreen() } },
            // 2026-12-11: وضع التلقين كان مبني (منطق + شاشة) ومفيش مدخل ليه في أي مكان — الطفل ماكانش يقدر يوصله.
            // البروب من منطق التلقين نفسه: عدّاد الآية محسوب من عدد آيات السورة المشحونة.
            ScreenDef("talqeen", "التلقين", {
                val verses = Data.quran.getOrNull(TALQEEN_DEFAULT_SURAH - 1)?.verses ?: emptyList()
                // 2026-12-11: البروب من نفس قرار الشاشة. قبل كده كان بيقول «آية ١ من ١» على سورة فاضية.
                if (Talqeen.textAt(verses, 1) == null) Talqeen.emptyReason(TALQEEN_DEFAULT_SURAH)
                else Talqeen.counterLabel(Talqeen.start(TALQEEN_DEFAULT_SURAH, verses.size))
            }) { ZadGlassPage { TalqeenScreen() } },
            // 2026-12-11 (جرد الميزات): المحتوى كان مشحون ومفيش شاشة بتعرضه. البروب بيعدّ اللي الشاشة بترسمه
            // من نفس المصدر (`Data.content["recovery"]` و`content3.js`) — مش نص مكتوب بالإيد.
            ScreenDef("recovery", "ركن التعافي", {
                val steps = RgData.recoverySteps().size
                val tracks = RgData.tracks().size
                if (steps <= 0 && tracks <= 0) throw IllegalStateException("no recovery content")
                "خطوات " + ar(steps) + " · مسارات " + ar(tracks)
            }) { ZadGlassPage { RecoveryScreen() } },
            ScreenDef("guides", "الأدلة خطوة بخطوة", {
                val g = RgData.guides()
                if (g.isEmpty()) throw IllegalStateException("no guides")
                "دليل " + ar(g.size) + " · " + g.first().title
            }) { ZadGlassPage { GuidesScreen() } },
            // 2026-12-11 (دفعة ٢): مشاركة التطبيق — النص من AppShare نفسه، والرابط ثابت واحد.
            ScreenDef("shareApp", "شارك التطبيق", {
                if (AppShare.shareText().isBlank()) throw IllegalStateException("no share text")
                if (AppShare.hasLink()) "مع رابط" else "بلا رابط"
            }) { ZadGlassPage { ShareAppScreen() } },
            // بحث بجذر الكلمة: نفس محرك QAsk (ZadAsk.ask) — الشاشة بتضيف عرض الجذر واسم الكتاب.
            ScreenDef("rootSearch", "بحث بجذر الكلمة", {
                val r = RootSearchData.rootOf("الصابرين")
                if (r.isBlank()) throw IllegalStateException("root engine returned empty")
                "الجذر: " + r
            }) { ZadGlassPage { RootSearchScreen() } },
            // وضع قارئ للمكفوفين: نفس Speaker، قراءة متتابعة مع تنقّل. البروب من المصحف المحمّل.
            ScreenDef("blindReader", "القراءة المتتابعة", {
                val s = Data.quran.firstOrNull() ?: throw IllegalStateException("no quran")
                BlindReaderData.label(s.name, s.verses.size)
            }) { ZadGlassPage { BlindReaderScreen() } },
            // 2026-12-13 (قرار الوكيل: «الزرار ده موجود أساسي»): «فحص شامل» بقى مسجّل في **release** كمان،
            // مش نسخة المطوّر بس. سبع مداخل (deviceCheck · devicecheck149 · appHealth · packCenter ·
            // qmetrics145 · reports · securityCenter) بتودّي عليه، وكانت بتفتح بابًا مقفولًا في الـAPK الرسمي.
            // الزرار بيشتغل **بالضغط بس**: `Startup.auto = false` (Guard.kt:759) من 2026-12-11، فمفيش
            // أي دورات فحص عند الإقلاع — التكلفة صفر على كل فتح.
            ScreenDef("selfcheck", "فحص شامل", { need("سورة", d.quran.size) }) { ZadGlassPage { SelfCheckScreen() } },
            // 2026-12-13 (G125): شاشة الرخص كانت مبنية وصفر مستهلك — مفيش ScreenDef ليها، فمفيش
            // طريق يوصّل لها. الوصل هنا بيفتحها من السجل بدل ما تفضل ملف مش بيتنفّذ في الإنتاج.
            ScreenDef("libLicenses", "تراخيص المكتبات", { "رخص المكتبات المستخدمة — متولّدة من الاعتماديات" }) {
                ZadGlassPage { LicensesScreen() }
            }
        )
        // 2026-12-11: «مدرّب التلقين للأطفال» (b2Talqin) مدخل مولّد بيفتح شاشة أرشيف نصية، مش وضع التلقين.
        // المدخل الحقيقي هو «التلقين» فوق، فالمولّد بيتشال عشان ما يبقاش زرارين بوعدين مختلفين.
        val skip = hand.map { it.id }.toSet() + "b2Talqin"
        lastSkip = skip
        val gen = genDefs(skip)
        // 2026-12-11 (قرار الوكيل): الشاشة اللي مالهاش محتوى متتعرضش — الشاشة اللي بتفتح على
        // «تعذّر التحميل» مش شاشة، دي باب مقفول. مفيش شاشة بتتشال من السجل، بتتخبى من العرض بس.
        lastHidden = gen.filterNot { Showable.yes(it.id, false) }.map { it.id }
        return hand + gen.filter { Showable.yes(it.id, false) }
    }

    var lastHidden: List<String> = emptyList()
}

/** المعروض = اليدوي، أو له مدخل في screens_snap، أو له مسار تنقّل قديم معروف. */
object Showable {
    /**
     * 2026-12-13 (جرد مقيس): شاشات `UDSpec` كانت بتتشال هنا قبل العرض. التلات شروط اللي فوق كلها عن
     * **محتوى مشحون** (`screens_snap`) أو **مسار قديم**، وشاشة بيانات المستخدم مالهاش محتوى مشحون:
     * محتواها بياناته هو، بتتخزن على الجهاز وبتتعرض من `UserDataSpecs.defs()`. فالسطر الرابع مش تسامح
     * مع شاشة فاضية — ده الشرط الصح لنوع الشاشة. قبله: ٠ من ٦٢ واصلها المستخدم. بعده: ٦٢ من ٦٢ بقت
     * مداخل حقيقية في `Registry.all()` (قايمة الشاشات وفهرس البحث).
     */
    fun yes(id: String, hand: Boolean): Boolean =
        hand || Snaps.map.containsKey(id) || LegacyRoutes.destinations.containsKey(id) ||
            UserDataSpecs.BY_ID.containsKey(id) ||
            // 2026-12-14: معرّف له **جسم حقيقي** في `genDefs` ([GEN_REAL_BODY]) هو شاشة شغّالة بلا محتوى مشحون
            // ولا مسار قديم — نفس سبب السطر اللي فوقه بالحرف. قبل السطر ده `b3Group` كان بيتبني في `genDefs`
            // وبعدين يتشال هنا، فالسجل (`Registry.all()`) ما كانش يعرفه والشاشة ما كانتش توصل للمستخدم.
            id in GEN_REAL_BODY
}

fun rowsOf(v: Any?, f: (Map<*, *>) -> Row): List<Row> = Casts.listOr(v)?.mapNotNull { Casts.mapOr(it)?.let(f) } ?: emptyList()

/**
 * الوضع الكبير: شاشة واحدة بخط ضخم و٣ أزرار — لكبير السن واللي إيده مش متظبطة.
 * الصلاة الجاية من [NextPrayer] (نفس مصدر الشاشة والودجت)، فمفيش حساب تاني.
 */

/**
 * أذكار الصباح والمساء من `adhkar_hisn61.json` — النص حرفيًا من الأصل،
 * والعدد والفضل بيتعرضوا بس لو موجودين (الاتنين `null` في الـ٦١ كلهم).
 */
internal object AdhkarHost {
    @Volatile private var cached: List<AdhkarData.Dhikr>? = null
    fun items(): List<AdhkarData.Dhikr> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            // DataStore.txtG بيقرا من assets وبيرجّع "" بدل ما يرمي — نفس نمط oi_index.js.
            val js = Guard.safe("adhkar-read", "") { DataStore.txtG("adhkar_hisn61.json") ?: "" }
            val list = AdhkarData.parse(js)
            cached = list
            return list
        }
    }
}

@androidx.compose.runtime.Composable
private fun HajjHost() {
    HajjGuideScreen(
        dark = Theme22Material.active().mode == "dark",
        fonts = rememberSkinCFonts(),
        title = "الحج والعمرة",
        emptyText = "المحتوى لسه بينزل",
        duaLabel = "الدعاء",
        mistakesLabel = "أخطاء شائعة",
        prevLabel = "السابق",
        nextLabel = "الخطوة الجاية",
    )
}

@androidx.compose.runtime.Composable
private fun BigClearHost() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val np = NextPrayer.compute(ctx)
    BigClearScreen(
        dark = Theme22Material.active().mode == "dark",
        fonts = rememberSkinCFonts(),
        nextLabel = "الصلاة الجاية",
        nextName = np.first,
        nextTime = np.second,
        nextRemaining = if (np.third) "الحساب مش متاح" else "",
        mushafLabel = "المصحف",
        mushafPage = "آخر صفحة وقفت عندها",
        azkarLabel = "الأذكار",
        azkarMeta = "الصباح · المساء",
        backLabel = "رجوع للوضع العادي",
        onNextPrayer = { Nav.go("prayer", 1) },
        onMushaf = { Nav.go("mushaf", 1) },
        onAzkar = { Nav.go("azkar", 1) },
        onExit = {
            // 2026-12-13: الخروج من الوضع الكبير بيقفل المفتاح — والفشل بيتعدّ وبيتسجل، مش بيتبلع.
            if (!BigClearPrefs.set(false)) ErrLog.log("STATE", "big clear flag not saved on exit")
            Nav.go("settings", 1)
        },
    )
}


// ══════════════════════════════════════════════════════════════════
// معاينات تصميم (ج): أربع معاينات **مش شاشات** — بيانات `SkinCPreview`، مش `ScreenDef`،
// فمش بتتحسب في سجل الشاشات ولا في G46/G83. بتتعرض من معرض واحد جوه الإعدادات.
// مكانها في نفس الملف عشان `SKIN_C_DOCK_LABELS`/`SKIN_C_DOCK_ICONS` خاصّين بالملف ده.
// ══════════════════════════════════════════════════════════════════
class SkinCPreview(
    val id: String,
    val title: String,
    val probe: () -> String,
    val content: @Composable () -> Unit,
)

private fun previewQuranFirst(): String = Data.quran.firstOrNull()?.name ?: "—"

private fun previewNeed(what: String, n: Int): String {
    if (n <= 0) throw IllegalStateException("no data for $what")
    return what + " " + n
}

val SkinCPreviews: List<SkinCPreview> = listOf(
    SkinCPreview("skinCHome", "معاينة (ج) — الرئيسية", { "معاينة تصميم (ج) · الرئيسية" }) {
        val dark = Theme22Material.active().mode == "dark"
        val fonts = rememberSkinCFonts()
        SkinC.SkinCHome(
            dark = dark,
            fonts = fonts,
            date = "معاينة تصميم (ج)",
            title = "اليوم",
            subtitle = "بيانات تجريبية — مش الرئيسية",
            nextLabel = "الصلاة القادمة",
            nextName = "العصر",
            nextTime = "٣:٤٢",
            nextRemaining = "بعد ١ س ٢٠ د",
            prayers = listOf(
                "الفجر" to "٥:١٢", "الشروق" to "٦:٣٨", "الظهر" to "١١:٥٦",
                "العصر" to "٣:٤٢", "المغرب" to "٥:٥٠", "العشاء" to "٧:١٤",
            ),
            prayersTitle = "مواقيت اليوم",
            continueTitle = "متابعة القراءة",
            continueBook = "سورة البقرة · الآية ١٦",
            continueMeta = "ورد أمس: ٤ صفحات · ١٨٠ آية",
            azkarTitle = "أذكار",
            azkar = listOf(
                "أذكار الصباح" to "١٢ ذكر · ٣ دقائق",
                "أذكار المساء" to "١٢ ذكر · ٣ دقائق",
                "الرقية الشرعية" to "٧ أذكار · ٢ دقائق",
            ),
            wirdTitle = "ورد اليوم",
            wirdDone = 3,
            wirdTotal = 10,
            dockLabels = SKIN_C_DOCK_LABELS,
            dockIcons = SKIN_C_DOCK_ICONS,
            dockActive = 0,
        )
    },
    SkinCPreview("skinCLibrary", "معاينة (ج) — المكتبة", {
        val n = Oi.load(Assets.oi)?.books?.size ?: 0
        previewNeed("كتب الفهرس", n)
    }) {
        val dark = Theme22Material.active().mode == "dark"
        val fonts = rememberSkinCFonts()
        val lib = remember { Oi.load(Assets.oi) }
        SkinC.SkinCLibrary(
            dark = dark,
            fonts = fonts,
            title = "المكتبة",
            countLabel = ar(lib?.books?.size ?: 0) + " كتابًا · " + ar(lib?.cats?.size ?: 0) + " قسمًا",
            searchHint = "ابحث في المكتبة",
            chips = (lib?.cats ?: emptyList()).take(4).map { it.first },
            chipActive = 0,
            listTitle = "كل الكتب",
            books = (lib?.books ?: emptyList()).take(7).map { Triple(it.name, it.note, ar(it.n) + " ص") },
            dockLabels = SKIN_C_DOCK_LABELS,
            dockIcons = SKIN_C_DOCK_ICONS,
            dockActive = 3,
        )
    },
    SkinCPreview("skinCSettings", "معاينة (ج) — الإعدادات", { "معاينة تصميم (ج) · الإعدادات" }) {
        val dark = Theme22Material.active().mode == "dark"
        val fonts = rememberSkinCFonts()
        SkinC.SkinCSettings(
            dark = dark,
            fonts = fonts,
            title = "الإعدادات",
            caption = "معاينة تصميم (ج)",
            readingTitle = "القراءة",
            sample = "نموذج نص للقراءة — الحجم ده هو اللي هيقعد عليه القارئ",
            explain = "المعاينة عرض شكل بس؛ الإعدادات الحقيقية في شاشة الإعدادات.",
            modes = listOf(
                "مزدوج" to SkinC.Preview.DUAL,
                "سمة" to SkinC.Preview.THEME,
                "حجم" to SkinC.Preview.SIZE,
            ),
            groups = listOf(
                Triple("القراءة", "حجم الخط والمصحف", VIcon.READING),
                Triple("الصلاة", "الأذان والتنبيه", VIcon.BELL),
                Triple("البيانات", "نسخ احتياطي", VIcon.DATA),
            ),
            dockLabels = SKIN_C_DOCK_LABELS,
            dockIcons = SKIN_C_DOCK_ICONS,
            dockActive = 4,
        )
    },
    SkinCPreview("skinCMushaf", "معاينة (ج) — المصحف", { "1. " + previewQuranFirst() }) {
        val dark = Theme22Material.active().mode == "dark"
        val fonts = rememberSkinCFonts()
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val source = rememberMushafSource { openMushafPack(ctx) }
        // صفحة مطبوعة حقيقية من باك المصحف لو متسطّب؛ وإلا الكروم لوحده.
        val page = remember(source) {
            source?.let { decodeMushafPage(it, 1)?.asImageBitmap() }
        }
        SkinC.SkinCMushafImage(
            dark = dark,
            fonts = fonts,
            surahName = previewQuranFirst(),
            juzLabel = "الجزء ١",
            pageNo = 1,
            page = page,
            progress = 1f / 604f,
        )
    },
)

/**
 * معرض المعاينات. أول سطر بيقول للمالك الحقيقة قبل أي ضغطة: دي أشكال مقترحة للتصميم،
 * مش شاشات شغّالة. الضغط بيفتح المعاينة جوه المعرض، فمفيش مسارات تنقّل جديدة.
 */
@Composable
fun SkinCPreviewsGallery() {
    var open by remember { mutableStateOf<String?>(null) }
    val cur = SkinCPreviews.firstOrNull { it.id == open }
    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(4))).testTag("skin_previews_gallery")) {
        Text(
            "أربع معاينات لتصميم (ج). دي أشكال مقترحة للتصميم — مش شاشات شغّالة، ومش بتقرأ بياناتك.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (cur == null) {
            SkinCPreviews.forEach { pr ->
                Text(
                    pr.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth()
                        .testTag("preview_" + pr.id)
                        .testTag("skinPreviews_open").zadClickable { open = pr.id }
                        .padding(vertical = dpx(ZadIdentity.space(3))),
                )
            }
        } else {
            Text(
                "رجوع للمعرض",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth()
                    .testTag("preview_back")
                    .testTag("skinPreviews_back").zadClickable { open = null }
                    .padding(vertical = dpx(ZadIdentity.space(3))),
            )
            Box(Modifier.fillMaxSize().testTag("preview_body_" + cur.id)) { cur.content() }
        }
    }
}
