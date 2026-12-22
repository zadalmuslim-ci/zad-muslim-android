package com.zadmuslim.app2

import zadcore.ReadFail

import com.zadmuslim.app2.ui.Pad

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import zadcore.DataAll
import zadcore.DataJs
import zadcore.Hijri
import zadcore.Json
import zadcore.Wisdom
import zadcore.PrayerCalc
import zadcore.Quran
import zadcore.Surah
import java.util.Calendar
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow

/** One asset text file. A read that fails is reported to the reader; it is never dropped silently.
 *  The caller passes the logical name; the three path variants are tried here in the order [AssetPaths] gives
 *  them (the path itself, "vol/<path>", "data/" stripped), so a caller never has to know where the file ships. preferVol keeps the old assetLoader contract: a book pack that ships under vol/ still wins there. */
fun assetText(ctx: android.content.Context, p: String, preferVol: Boolean = false): String? {
    val variants = AssetPaths.variants(p, preferVol)
    val tag0 = if (variants[0].startsWith("vol/")) "assets.vol" else "assets.root"
    var err: Exception? = null
    for (v in variants) {
        val tag = if (v.startsWith("vol/")) "assets.vol" else "assets.root"
        try {
            when (val r = SafeRead.bytes(AssetIo.open(ctx, v), SafeRead.MAX_CONTENT)) {
                is Res.Ok -> {
                    // V43: VolIntegrity had 238 pins and zero callers, so a replaced volume shipped unnoticed.
                    // The read path now refuses a pinned volume whose bytes do not match, and says so on screen.
                    val ok = VolIntegrity.verify(v, r.v)
                    // V44: fail closed for volumes. verify() returns null when the path carries no pin, and the
                    // old check rejected `false` only — so a volume shipped without a pin was read and shown
                    // unchecked. Scope is `vol/`: paths outside it are pinned by Integrity.ASSETS, not here.
                    // Every vol file on disk is pinned (149/149), so no legitimate read hits this.
                    if (ok == false || (ok == null && v.startsWith("vol/"))) {
                        ErrLog.log("VOL", v + " has no pin or does not match it")
                        Faults.bad(tag, Faults.MSG_CONTENT, java.io.IOException(v + ": integrity mismatch"))
                        return null
                    }
                    return r.v.toString(Charsets.UTF_8)
                }
                is Res.Bad -> err = java.io.IOException("$v: " + r.reason)
            }
        } catch (e: Exception) { err = e }
    }
    // A missing file is reported once, not once per variant: the count on screen is files, not attempts.
    Faults.bad(tag0, Faults.MSG_CONTENT, err ?: java.io.IOException("$p: not found in any asset variant"))
    return null
}

/** نفس `assetText` بالحرف بس للبايتات: نفس ترتيب المتغيرات، نفس سقف `MAX_CONTENT`، نفس رفض
 *  الملف اللي بصمته ما بتطابقش. الملفات المضغوطة (`lzma`) مش نص، فمحتاجة المسار ده. */
fun assetBytes(ctx: android.content.Context, p: String, preferVol: Boolean = false, cap: Long = SafeRead.MAX_CONTENT): ByteArray? {
    val variants = AssetPaths.variants(p, preferVol)
    val tag0 = if (variants[0].startsWith("vol/")) "assets.vol" else "assets.root"
    var err: Exception? = null
    for (v in variants) {
        val tag = if (v.startsWith("vol/")) "assets.vol" else "assets.root"
        try {
            when (val r = SafeRead.bytes(AssetIo.open(ctx, v), cap)) {
                is Res.Ok -> {
                    val ok = VolIntegrity.verify(v, r.v)
                    // V44: fail closed for volumes. verify() returns null when the path carries no pin, and the
                    // old check rejected `false` only — so a volume shipped without a pin was read and shown
                    // unchecked. Scope is `vol/`: paths outside it are pinned by Integrity.ASSETS, not here.
                    // Every vol file on disk is pinned (149/149), so no legitimate read hits this.
                    if (ok == false || (ok == null && v.startsWith("vol/"))) {
                        ErrLog.log("VOL", v + " has no pin or does not match it")
                        Faults.bad(tag, Faults.MSG_CONTENT, java.io.IOException(v + ": integrity mismatch"))
                        return null
                    }
                    return r.v
                }
                is Res.Bad -> err = java.io.IOException("$v: " + r.reason)
            }
        } catch (e: Exception) { err = e }
    }
    Faults.bad(tag0, Faults.MSG_CONTENT, err ?: java.io.IOException("$p: not found in any asset variant"))
    return null
}

/** تحميل شغّال دلوقتي — بيمنع تحميلين متوازيين لما الـApplication والـActivity ينادوا في نفس اللحظة. */
@Volatile private var running = false

/**
 * الإنعاش التلقائي بعد وقوع: بيتحدد في [loadAll] (لما الإقلاع يلاقي أثر عطل) وبيتنفّذ في [startLoad]
 * بعد ما المحتوى يبقى جاهز — خطوة «المحتوى» في Revive بتتحقق من الحالة القايمة.
 */
@Volatile private var reviveAfterCrash = false

/*
 * المحتوى بيتحمّل على مستوى **العملية**، مش الشاشة.
 *
 * الدالتين دول كانوا أعضاء في `MainActivity`: التحميل كان بيبدأ لما الشاشة تفتح بس، فأي مستهلك تاني
 * لـ`Data` (تست، أو أي مكوّن بيتشغّل قبل الـActivity) بيشوف الحقول فاضية، وكل تدوير للشاشة كان
 * بيعيد تحميل كل المحتوى من الأول. بقوا دوال على مستوى الملف: `ZadApp.onCreate` بينادي [startLoad]
 * مرة لكل عملية، والـActivity بتنادي نفس النداء فبيرجع على طول. `force` لإعادة المحاولة من شاشة الفشل.
 * الخيط والحراسة والترتيب زي ما كانوا بالحرف.
 */
internal fun loadAll(ctx: android.content.Context): Int {
    // 2026-12-11 (طلب المالك: «الفحص المتأخر مش فحص»): التوقيع أول سطر في الدالة — قبل OpLedger،
    // وقبل SelfHeal.boot، وقبل App.boot. مفيش إقلاع ولا تحميل محتوى قبل ما الفحص يجاوب، وأي شهادة
    // غلط بترجّع من هنا على طول. (النداء التاني تحت مقصود: بيثبت النتيجة في تقرير الإقلاع.)
    if (!SignatureGuard.verify(ctx)) return 0
    // 2026-12-10: المهمة دي مسجّلة قبل ما تبدأ — لو العملية اتقتلت في نصها، الإقلاع اللي بعده بيقول كده.
    val opLoad = OpLedger.begin(ctx, "loadAll")
    // 2026-12-10: أول حاجة — تقرير الإقلاع: عطل سابق؟ شاشة تت عزل؟ كل خطوة إصلاح بعد كده بتتعدّ في نفس التقرير.
    SelfHeal.boot(ctx)
    // 2026-12-10: مسح المهام اللي بدأت في عملية سابقة ومخلصتش — قبل أي تحميل، عشان الأرقام تبقى من الإقلاع ده.
    OpLedger.sweep(ctx)
    App.boot(ctx)
    // كل خطوة في مظروفها المقيس: الفشل بيتسجل باسمه وبيرجّع البديل، والتقرير بيعدّه.
    SelfHeal.step("sig-verify", Unit) { SignatureGuard.verify(ctx) }
    // الشهادة مش مطابقة ⇒ مفيش تحميل محتوى خالص. المستخدم يشوف شاشة واحدة، مش شاشة فاضية.
    if (SignatureGuard.blocked) return 0
    SelfHeal.step("antitamper", Unit) { AntiTamper.check(ctx) }
    SelfHeal.step("safe-sync", Unit) { SafeMode.sync() }
    SelfHeal.step("nodyn", Unit) { NoDynamicCode.purge(ctx) }
    // 2026-12-11 (V119): إصلاح الصلاحيات وملفات الكود كان مكتوبًا في SecurityAudit.repair وبلا مُنادٍ واحد،
    // يعني مسار «إصلاح» كامل مكانش بيشتغل. بقى خطوة مقيسة في نفس مظروف الإقلاع، وعددها بيتسجل.
    SelfHeal.step("secfix", Unit) {
        val ph = SecurityAudit.repair(ctx)
        if (ph.found > 0 || ph.remaining.isNotEmpty()) ErrLog.log("SECFIX", "found=" + ph.found + " fixed=" + ph.fixed + " remaining=" + ph.remaining.size)
    }
    DataStore.init(ctx)
    // V53: قراءة إعدادات المواقيت (ملف + فك تشفير بمفتاح Keystore) كانت بتحصل أول مرة جوّه @Composable
    // على الخيط الرئيسى. بنحمّلها هنا على خيط التحميل، فالنداء من الشاشة بعد كده بيرجّع المحفوظ.
    PrayerSettings.load(ctx)
    // 2026-12-11: أيقونة التطبيق المختارة. القراءة هنا (مش في الشاشة) عشان التقرير/الشاشة يلاقوا
    // الاختيار جاهز، ولو الملف ضاع أو الرقم مش في الكتالوج بيرجع للأصلية.
    SelfHeal.step("appicons", Unit) { AppIcons.load(ctx) }
    fun raw(n: String) = DataStore.read(n)
    var bad = 0
    // One guard per file: a single corrupt file used to fail the whole load, and the app then sat on the loading
    // screen forever because nothing read the failure (V71/V72).
    fun <T> file(name: String, def: T, f: () -> T): T {
        var v = def
        if (!Guard.safe("file:$name", false) { v = f(); true }) { bad++; ErrLog.log("LOAD", "content file failed: " + name) }
        return v
    }
    // A read that throws outside these guards took the whole load down; every read below is either txtG or inside a file() guard (V80).
    // Every read goes through DataStore.txtG (no throw) or sits inside a file() guard; there is no bare read left.
    /* One parse per file per boot (fix 1). The shape check inside DataStore.read already parsed this text, so the
       loader asks the same cache for that object instead of parsing the file a second time. Measured on the files
       this loop reads: quran.js 1.4 MB, riyad.js 1.5 MB, bzn_index.js 1.5 MB, and oi_index.js where the duplicate
       parse alone was 420 ms and 69 MB of heap. */
    fun <T> parsed(name: String, def: T, f: (String) -> T): T =
        file(name, def) {
            val t = raw(name)
            // 2026-12-14 (تشخيص main): القيمة الافتراضية `def` بتخبّي الفشل — قراءة فاشلة لملف واحد
            // بتتحوّل قائمة فاضية، و`Data.ready` بيفضل false، والرئيسية تفضل «بتحمّل» بلا سبب مكتوب.
            // السطر ده بيطبع الطول اللي رجع فعلًا قبل أي تحليل.
            ErrLog.log("LOAD", "read " + name + " chars=" + t.length)
            zadcore.ParseCache.get(name, t) { f(t) }
        }
    fun txtG(n: String): String { val v = DataStore.txtG(n); if (v == null) bad++; return v ?: "" }
    // رندر كاش للشاشات المولّدة، مش محتوى: غيابه طبيعي ومايسلّحش الإصلاح. عدّ الملف الغايب
    // عطل هنا كان بيخلي التطبيق «يصلّح» ملفًا مش موجود في الأصل.
    fun txtOpt(n: String): String = DataStore.txtG(n) ?: ""
    val quran = parsed("quran.js", emptyList<Surah>()) { Quran.parse(it) }
    ErrLog.log("LOAD", "quran.js surahs=" + quran.size + " bad=" + bad)
    val asma = parsed("asma.js", emptyList<Any?>()) { DataJs.parse(it, "asma") as List<*> }
    val azkar = parsed("azkar.js", emptyMap<Any?, Any?>()) { DataJs.parse(it, "azkar") as Map<*, *> }
    val dua = parsed("dua_jami107.js", emptyMap<Any?, Any?>()) { DataJs.parse(it, "duaJami") as Map<*, *> }
    // Hijri.Table has no empty constructor: a failed calendar file is skipped and logged, never faked.
    val hij = Guard.safe("file:hijri.js", null as Hijri.Table?) { Hijri.table(parsed("hijri.js", null as Any?) { DataJs.parse(it, "umalqura") }) }
    if (hij == null) { bad++; ErrLog.log("LOAD", "content file failed: hijri.js") } else Data.hij = hij
    val wsrc = txtG("wisdom.js"); Data.ws = file("wisdom.js", emptyList<zadcore.WsEntry>()) { Wisdom.list(zadcore.ParseCache.get("wisdom.js", wsrc) { DataJs.parse(wsrc, "wisdomQ") }, DataJs.parse(wsrc, "wisdomH"), DataJs.parse(wsrc, "wisdomR")) }; Data.quran = quran
    val content = LinkedHashMap<String, Any?>(); for (f in listOf("content1.js", "content2.js", "content3.js")) file(f, Unit) { DataAll.parse(raw(f), content) }
    Data.content = file("content", emptyMap<Any?, Any?>()) { content["content"] as Map<*, *> }
    // 2026-12-14: `content3.js` جذوره (`guides` · `recoveryFull` · `healthyFull`) كانت بتتحلّل هنا وتترمي —
    // `Data.content` بياخد `content["content"]` بس، وشاشة «الأدلة خطوة بخطوة» كانت بتعيد قراءة نفس الملف من
    // `DataStore` عند الفتح (قراءة وبارس تانيين لملف اتقرا في الإقلاع). الخريطة اللي في الإيد بتتنشر كما هي: صفر نسخ.
    Data.contentRoots = content
    // cities.js and riyad.js cache the whole DataAll map, the same value the shape check caches for them; the
    // key they are stored under is the file name, so the two callers must ask for the same object.
    Data.cities = file("cities.js", emptyList<Any?>()) { val t = raw("cities.js"); zadcore.ParseCache.get("cities.js", t) { DataAll.parse(t) }["cities"] as List<*> }
    Data.riyad = file("riyad.js", emptyMap<Any?, Any?>()) { val t = raw("riyad.js"); zadcore.ParseCache.get("riyad.js", t) { DataAll.parse(t) }["riyad"] as Map<*, *> }
    val pj = parsed("pages.js", emptyMap<Any?, Any?>()) { DataAll.parse(it) }
    Data.pages = file("pages.js/pages", emptyList<IntArray>()) { zadcore.QTools.table(pj["pages"]) }
    Data.juz = file("pages.js/juz", emptyList<IntArray>()) { zadcore.QTools.table(pj["juz"]) }
    Data.asma = asma; Data.azkar = azkar; Data.dua = dua
    Snaps.raw = txtOpt("screens_snap.json")
    Basmala.text = txtG("basmala.txt")
    Assets.asd = txtG("asd_index.js"); Assets.bz = txtG("bz_index.js"); Assets.bzd = txtG("bzd_index.js"); Assets.bzj = txtG("bzj_index.js"); Assets.bzn = txtG("bzn_index.js"); Assets.oi = txtG("oi_books.json")
    // 2026-12-11 (fix 5): oi_index.js is 19 MB of text (about 25 MB of heap held as a String) and it is only read
    // when the library screen opens. It used to be read and validated on every boot for a screen most launches
    // never reach; it is now read on first use, once, from Assets.oiIndex.
    Assets.hijri = txtG("hijri.js"); Assets.events = txtG("events.js"); Assets.guide = txtG("guide.js")
    Assets.holidays = txtG("holidays_declared.js")
    // 2026-12-12: **الخريطة كانت ميتة** — `Assets.kmap` ما كانش بيتحمّل في أي مكان، فـ`KMapData.parse("")`
    // بترجّع فاضي و`KBankScreen` بتعرض «محتاجة ملف» بدل الخريطة. الأصل موجود في الشجرة (١٦٧٬٧٤٩ ب) وما كانش مربوط.
    Assets.kmap = txtG("world_map.js")
    Assets.places = txtG("places_all.js")
    // 2026-12-13: طبقات خريطة العالم (z0-3 · z4-6 · z7-9) — نفس بلوك تسجيل الأصول، وقراءة كسولة للتفصيلية.
    Assets.worldZ03 = txtG("world_z0_3.js"); Assets.worldZ46 = txtG("world_z4_6.js"); Assets.worldZ79 = txtG("world_z7_9.js")
    Assets.stories = txtG("story_timeline_42.js")
    Assets.placeContent = txtG("places_content.js")
    Assets.feelings = txtG("feelings_states.js")
    Assets.placeHist = txtG("places_hist.js")
    BookPack.assetLoader = { p -> assetText(ctx, p, preferVol = true) }
    // 2026-12-13 (`DEC-2033`): أصل بطاقة الكلمة — مقروء عند أول ضغطة على كلمة، ومتحقَّق من بصمته.
    // البصمة من `Integrity` (مولّدة بـtools/sync_pins.py)، فالأصل الغلط بيترفض مش بيتعرض.
    MaqamWords.loader = {
        assetBytes(ctx, MaqamWords.ASSET)?.let { b ->
            when (val r = LazyData.load("maqam_words", b, Integrity.FILES[MaqamWords.ASSET]?.first)) {
                is LazyData.Result.Ok -> b
                is LazyData.Result.Bad -> { ErrLog.log("ERR", "maqam-asset " + r.reason); null }
            }
        }
    }
    // 2026-12-12: الفهرس له سقفه (MAX_INDEX) مش سقف المحتوى: ملف مضغوط بحجم معروف، وسقف المحتوى
    // بيخنقه (المضغوط 6,288,606 والمتاح 8 ميجا) فأي نمو بسيط بيخلّي كل قراءة تترفض.
    BookPack.assetBytesLoader = { p ->
        assetBytes(ctx, p, preferVol = true,
            // 2026-12-13: بالبادئة — الاسم المشحون بقى `oi_search.idx.xz` و`ZsiIndex.ASSET` لسه `.gz`،
            // فمطابقة الاسم الكامل كانت هتدي سقف المحتوى (8 ميجا) للفهرس (24,561,159 مفكوك).
            cap = indexCapFor(p))
    }
    BookPack.rootLoader = { p -> assetText(ctx, p) }
    // 2026-12-14: فشل القراءة من المحرك (`zadcore`) بيتكتب في سجل الأخطاء من مكان واحد،
    // والعدّاد نفسه بيتعرض في الإعدادات وتقرير الفحص.
    ReadFail.onFault = { line -> ErrLog.log("READ_FAIL", line) }
    // Each step in its own guard: one failure must not skip the import screen (a missing corpus would then be silent).
    Thread {
        // كل واحدة مسجّلة في سجل المهام: لو العملية اتقتلت في نصها، الإقلاع اللي بعده بيقول أي واحدة ما خلصتش.
        OpLedger.tracked(ctx, "packs") { Guard.safe("packs", Unit) { Packs.init(ctx) } }
        OpLedger.tracked(ctx, "muezzins") { Guard.safe("muezzins", Unit) { Muezzins.cached = Muezzins.list(ctx) } }
        OpLedger.tracked(ctx, "corpus") { Guard.safe("corpus", Unit) { CorpusImport.check(ctx) } }
        // 2026-12-11 (V127): سطر «المحتوى: X من Y مقروء» اتشال من الإقلاع. عدّه بالاسم (`where`) كان
        // بيرجع رقم أعلى من الحقيقة، وعدّه بالقراءة بيفكّ 2814 ملف في الخلفية عند كل فتح للتطبيق. رقم صح
        // وبطيء عند الإقلاع أسوأ من رقم عند الطلب، فالحساب بقى في شاشة الفحص الشامل (SelfCheckScreen،
        // زرار «ابدأ الفحص») والرقم ما بقاش بيظهر قبل كده.
        // 2026-12-11 (fix 12): the mushaf's 604-page map is parsed here, off the main thread, instead of inside the
        // first composition of the mushaf screen, which parsed a 156 KB JSON and built the page index while the
        // frame was being drawn.
        OpLedger.tracked(ctx, "mushafmap") { Guard.safe("mushafmap", Unit) { MushafMap.preload(ctx) } }
    }.start()
    SelfHeal.step("store", Unit) { Store.init(ctx) }
    if (SelfHeal.step("derived-ensure", false) { OpLedger.tracked(ctx, "derived-ensure") { Derived.ensure(DataStore.dir) } }) { /* rebuilt, logged */ }
    val gen = ++StatusReport.generation; StatusReport.startup = null
    if (Startup.auto) Thread {
        // 2026-12-11 (V115): الفحص الخفيف بيثق في الحجم ووقت التعديل من كاش موقّع، فملف تلف بنفس الحجم
        // ونفس الوقت بيعدّي. إعادة البصمة الكاملة غالية على البطارية، فبتتنفّذ بس لما العملية اللي فاتت
        // ما قفلتش نضيف (عطل أو مهمة اتقتلت في نصها) — وده الوقت اللي التلف ده بيحصل فيه. غير كده الفحص
        // الشامل بيصلّح أي ملف يشوف بصمته غلط (DataStore.repairOne).
        val abandoned = OpLedger.lastSweep?.abandoned?.size ?: 0
        if (CrashRevive.shouldReviveAfter(SelfHeal.last?.crashSeen, abandoned)) {
            ErrLog.log("HEAL", "unclean last shutdown (crash=" + (SelfHeal.last?.crashSeen != null) + ", abandoned=" + abandoned + "): full re-hash")
            Guard.safe("deep-repair", Unit) { DataStore.deepRepair(ctx) }
            // 2026-12-12: الإصلاح العميق بيعيد البصمة بس. الإنعاش (سبع خطوات) بيتنفّذ بعد ما المحتوى
            // يبقى جاهز، من غير ما المستخدم يعمل حاجة — مش من جوّه معالج الاستثناء، العملية ساعتها ميتة.
            reviveAfterCrash = true
        }
        /* DataStore.init already ran in loadAll: a second concurrent init re-read and re-wrote data.sums while the
         first one was still writing, which is how a half-written HMAC made every file look damaged (V56). */
        val res = Guard.safe("startcheck", null) { SelfCheck.run(1, ctx) }; if (gen == StatusReport.generation) StatusReport.startup = res; res?.let { if (it.failed > 0) ErrLog.log("CHECK", "startup check found ${it.failed} problems: ${it.firstFailures}") } }.start()
    OpLedger.end(ctx, opLoad, bad >= 0)
    return bad
}

/** Starts the load once per process. `force` re-runs it (the retry button); rotation does not. */
internal fun startLoad(ctx: android.content.Context, force: Boolean = false) {
    if (!force && (running || Data.ready.value)) return
    running = true
    val app: android.content.Context = ctx.applicationContext
    snap { Data.ready.value = false; Data.loadFailed.value = false }
    Thread {
        // 2026-12-13: معجم الجذور المشحون (`ar-stems.tsv`) بيتحمّل هنا على خيط الخلفية مع المحتوى،
        // قبل أي بحث جذري. قبل كده الملف كان مشحونًا بلا قارئ والجذر بيشتغل بقواعد بس (٧٠٫٨٪ ⇒ ٧٧٫٠٪).
        Stems.warm()
        // ready means "the content is loaded", not "the loader was started": a load that threw used to leave
        // ready=true with empty data, and every screen then read empty lists behind a probe that could not fail (V69).
        val bad = Guard.safe("load", -1) { loadAll(app) }
        when {
            bad < 0 || Data.quran.isEmpty() -> {
                ErrLog.log("LOAD", "content load failed (bad=" + bad + ") — showing the retry screen")
                snap { Data.loadFailed.value = true }
            }
            else -> { snap { Data.failedFiles.value = bad; Data.ready.value = true }
                if (bad > 0) ErrLog.log("LOAD", bad.toString() + " content files failed and were skipped") }
        }
        // الإنعاش التلقائي بعد وقوع: بعد ما الحالة بقت معروفة وقابلة للقراءة.
        if (reviveAfterCrash) {
            reviveAfterCrash = false
            // 2026-12-12 (إصلاح تنفيذ مزدوج): كان هنا **نداءان** — `CrashRevive.run` (وجوّاه `Revive.run`
            // بقائمة `RepairUi.userStateFiles`)، وبعده `Revive.run` تاني بقائمة مبنية من `DataStore.dir`،
            // وكانت بتدخّل `data.sums` (مانيفست HMAC) و`derived_pages.idx` كأنها بيانات مستخدم، وبصمة
            // «قبل/بعد» بتتاخد بعد ما النداء الأول خلص فمابقتش تقيس حاجة. المسار الواحد دلوقتي:
            // `CrashRevive.run`، وملفات المستخدم من `RepairUi.userStateFiles` (enc/ + state.seq).
            Guard.safe("crash-revive-run", Unit) { CrashRevive.run(app) }
        }
        running = false
    }.start()
}

class MainActivity : ComponentActivity() {
    /** Everything that reads files or parses data. Runs on a background thread, never on the main thread. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 2026-12-12 (المحور ٣): عدّاد الإقلاعات أول سطر بعد super — قبل أى تحميل وقبل
        // أى شغل ممكن يرمى. لو التطبيق مات بعد الزيادة وقبل رسم الرئيسية، العدّاد
        // بيفضل مزوّد، وإقلاعين ورا بعض بيفتحوا وضع الأمان. التالف = صفر (ما نقفلش غلط).
        Guard.safe("boot-count", Unit) {
            BootCounter.attach(filesDir)
            PeriodicCheck.attach(filesDir)
            if (BootCounter.begin()) ErrLog.log("BOOTCNT", "safe mode: boot loop")
        }
        // 2026-12-07: حاجز عام — استثناء غير ملتقط بيتسجل ويتبلع، فالتطبيق ما يقفلش من شاشة واحدة.
        // 2026-12-10: بقى معالج واحد بس في `SelfHeal` — بيسجّل، بيكتب أثر على القرص، وبيسلّم لـ`CrashGuard`.
        // قبل كده كان فيه اتنين متسلسلين (واحد هنا وواحد تحت)، فكل عطل كان بيتسجل مرتين وماكانش بيسيب أثر.
        SelfHeal.install(this)
        // عدّاد التقطيع: بيشوف كل إطار على كل شاشة، مش بس اللي عدّى ٣٠٠ مللي.
        PerfJank.attach(this)
        // A fresh activity starts at home: a navigation target left in the process-wide Nav must not reopen a screen
        // from a previous session (the tests caught it as a home that would not scroll). Rotation keeps its target.
        if (savedInstanceState == null) Nav.target = null
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(android.os.StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            android.os.StrictMode.setVmPolicy(android.os.StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build())
        }
        // المحتوى بيتحمّل من الـApplication (ZadApp) — الشاشة بتستهلك، مش بتملّي.
        startLoad(this)
        SecureScreen.apply(this, BiometricLock.enabled())
        CorpusImport.warmUp()
        // 2026-12-11 (قرار الوكيل): إعادة تسليح المنبّهات عند كل فتح للتطبيق.
        // قبل كده armAll كان بيتنادى من شاشة الأذان ومستقبل المنبّه ومستقبل الإقلاع بس. أي force-stop
        // (أو منظّف رامات على شاومي/هواوي) بيلغي منبّهات التطبيق، وماكانش فيه حاجة بترجّعها — يعني الأذان
        // واقف بصمت لحد إعادة تشغيل الجهاز أو فتح شاشة الأذان بالذات. خيط منفصل عن قصد: التسليح بيقرا
        // المخزن المشفّر ويحسب مواقيت يومين، وممنوع على الـmain.
        Thread {
            OpLedger.tracked(applicationContext, "rearm-open") {
                Guard.safe("rearm-open", Unit) { PrayerAlarms.armAll(applicationContext) }
                Guard.safe("rearm-open-friday", Unit) { FridayScheduler.armNext(applicationContext) }
                // 2026-12-11: الودجت يتحدّث أول ما التطبيق يفتح. الخيط ده شغال أصلًا، فالتكلفة الإضافية صفر.
                Guard.safe("widget-open", Unit) { ZadWidget.refresh(applicationContext) }
                Guard.safe("widget-open-ramadan", Unit) { RamadanWidget.refresh(applicationContext) }
                Guard.safe("widget-open-adhkar", Unit) { AdhkarWidget.refresh(applicationContext) }
                // 2026-12-12: فهرس البحث كان بيتحمّل أول ما المستخدم يفتح «بحث شامل» جوّه الشاشة
                // (UnifiedSearchScreen.kt:73)، فأول استعلام كان بيدفع ١٩٠ م.ث على JVM دافي.
                // هنا بنحمّله في الخلفية مع باقي شغل الإقلاع، وبنعمل استعلام تسخيني واحد —
                // المقيس على 1a16918: أول استعلام للمستخدم بعد التسخين ٣٧–٣٨ م.ث في ٣ جولات
                // (كان ١٩٠–٢١٦). النداء في الشاشة بيفضل زي ما هو شبكة أمان لو الخيط ده فشل.
                Guard.safe("search-warm", Unit) {
                    // 2026-12-13: كان هنا انتظار ١٥ ثانية لنص فهرس المكتبة. الفهرس خرج من الـAPK (مفيش
                    // قارئ بيحلله)، فالانتظار بقى انتظار لحاجة مش جاية.
                    Answers.ensure(Oi.load(Assets.oi), Assets.oiIndexOrStart())
                    // الاستعلام ده مش للمستخدم: بيسخّن مسار البحث (JIT + أول قراءة صفحات من الفهرس).
                    // الشاشة بتستعلم من جديد لما المستخدم يكتب، فالنتيجة دي بتتبدّل.
                    Answers.rows("صلاة", 1)
                }
            }
        }.start()
        // 2026-12-11 (targetSdk 36، طلب محمد: استفادة من أندرويد ١٧/١٨ بدون مشاكل): من أندرويد ١٥ التطبيق بيمتد
        // لحواف الشاشة، ومن أندرويد ١٦ مفيش opt-out أصلًا. enableEdgeToEdge + بطانة safeDrawing على الجذر بيدّوا
        // نفس هندسة الشكل القديمة بالظبط (المحتوى جوه الشرائط) على كل الإصدارات، والفرق إن الزجاج بقى بيمتد وراها.
        // البطانة على الجذر مرة واحدة: مفيش شاشة في الشجرة بتاخد insets بنفسها (G77 بيتحقق).
        // الألوان: أيقونات غامقة على شريطين شفافين — نفس مظهر ثيم التطبيق الفاتح (Material.Light) النهارده.
        // auto كان بيختار الأيقونات من وضع ليل الجهاز، فجهاز في الوضع الليلي كان ممكن يرسم أيقونات فاتحة على خلفية فاتحة.
        // على ٢٤–٢٥ (ما بيدعموش أيقونات شريط تنقّل غامقة) بيتحط ستارة غامقة، فالزرار ما يختفيش.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(0x80, 0, 0, 0))
        )
        setContent {
            // 2026-12-13: سياسة الحركة بتتقرا مرة وتتوزّع على الشجرة كلها — كل موديفاير حركة
            // بياخدها من `MotionSpec.LocalReduceMotion` بدل ما يقرا الإعداد بنفسه (أو ينساه).
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                // 2026-12-22: قراءة إعدادات كل recomposition لجذر التطبيق = نداء نظام كل frame.
                MotionSpec.LocalReduceMotion provides MotionSpec.rememberReduceMotion(),
            ) {
                // السمة المختارة بتتقرا من state، فتغييرها بيعيد الرسم فورًا (V46: صفر سمة مطبقة قبل كده).
                // 2026-12-12: تعريف الخط الواحد. قبل كده مكانش فيه `typography =` خالص، فـ٢٣٢ موضع
                // `MaterialTheme.typography` كانوا بيرسموا بمقاسات Material الافتراضية.
                MaterialTheme(
                    colorScheme = Theme22Material.scheme(Theme22Material.active()),
                    typography = zadTypography(),
                ) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTagsAsResourceIds()) {
                    // The corpus is a separate file the user imports once. When it is missing the import screen is
                    // shown first — it always carries a working skip button, so it is an offer and never a wall.
                    // الأولوية القصوى: شهادة غلط ⇒ الشاشة دي بس، قبل أي تحميل وقبل أي شاشة تانية.
                    if (SignatureGuard.blocked) SigBlockedScreen(onExit = { finish() })
                    else Column(Modifier.fillMaxSize()) {
                        // وضع القراءة فقط: شريط واضح فوق كل الشاشات وسببه من SafeMode.line().
                        // 2026-12-12: الإقلاع اكتمل لما الشاشة الرئيسية تتركّب فعلًا — مش لما
                        // التحميل يخلص. الدالة دى اللى بتصفّر عدّاد الإقلاعات.
                        LaunchedEffect(Data.ready.value, Data.loadFailed.value) {
                            if (Data.ready.value && !Data.loadFailed.value) {
                                BootCounter.done()
                                // 2026-12-12 (المحور ٢): فحص دورى مخنوق ٢٤ ساعة على خيط خلفى.
                                // مفيش مؤقت ومفيش WorkManager — الحدث هو فتح التطبيق ووصول الرئيسية.
                                Thread {
                                    Guard.safe("periodic", Unit) { PeriodicCheck.runIfDue(applicationContext) }
                                }.start()
                            }
                        }
                        // زرار الخروج من الوضع الآمن بيظهر بس لما السبب يكون حلقة إقلاعات.
                        if (SafeMode.uiOn) SafeModeBar(
                            onRetry = if (SafeMode.bootLoop) ({ BootCounter.retry(); recreate() }) else null,
                        )
                        Box(Modifier.weight(1f)) {
                            if (Data.loadFailed.value) LoadFailedScreen(onRetry = { startLoad(this@MainActivity, force = true) })
                            else if (!Data.ready.value) androidx.compose.material3.Text("جارٍ التحميل…", Modifier.testTag("loading"))
                            else if (CorpusImport.needed && !CorpusImport.skipped) CorpusImportScreen()
                            else App(Data.quran)
                        }
                    }
                    }
                }
            }
        }
    }
}

/** Shown when the content could not be loaded at all. It names the problem and offers a retry that really reloads:
 *  before this, a failed load left the reader on "جارٍ التحميل…" with no way out (V71). */
@Composable
fun LoadFailedScreen(onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(Pad.s16), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Text("تعذّر تحميل بيانات التطبيق", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("load_failed"))
        Text("الملفات المشحونة مع التطبيق لم تُقرأ. إعادة المحاولة تعيد القراءة من جديد.", style = MaterialTheme.typography.bodyMedium)
        ZadFilledButton(onClick = onRetry, modifier = Modifier.padding(top = Pad.s16).testTag("load_retry")) { Text("إعادة المحاولة") }
    }
}

/** شاشة عزلت بعد عطل: بتتعرض بدل ما تتفتح وتوقع تاني. المستخدم بيفكّ العزل بنفسه بعد ما يشوف السبب. */
@Composable
fun ScreenQuarantined(id: String, onClear: () -> Boolean) {
    // 2026-12-12: فك العزل بقى بيرجّع نتيجة. زرار بيفشل بصمت أسوأ من زرار بيقول «مقدرتش».
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(Pad.s16), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Text("الشاشة دي قفلت التطبيق آخر مرة", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("screen_quarantined"))
        Text("اتعزلت مؤقتًا لحد ما تتأكد إن المشكلة اتصلحت. العطل مسجّل في سجل الأخطاء بالاسم.", style = MaterialTheme.typography.bodyMedium)
        ZadFilledButton(onClick = { failed = !onClear() }, modifier = Modifier.padding(top = Pad.s16).testTag("screen_unquarantine")) { Text(if (failed) "مقدرتش أفكّ العزل — جرّب تاني" else "افتحها تاني") }
        if (failed) Text("ملف العزل مش قابل للكتابة، فالشاشة فضلت معزولة. السبب مسجّل في سجل الأخطاء.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s8).testTag("screen_unquarantine_failed"))
    }
}

@Composable
fun App(quran: List<Surah>) {
    // 2026-12-14 (main): المفتاح كان `Registry.extra.size` بس — يعني لو الرئيسية اترسمت قبل ما المحتوى يخلص،
    // `Registry.all()` بيرجع سجل ناقص و`remember` بيثبّته للأبد: المستخدم يشوف رئيسية من غير بلاطات وما ترجعش
    // لوحدها. `Data.ready` بيتقرا هنا (snapshot) فالسجل بيتحسب تاني أول ما المحتوى يخلص.
    val defs = remember(Registry.extra.size, Data.ready.value) { Registry.all() + Registry.extra.toList() }
    // شكل التنقّل من السمة الشغالة: ٨ أشكال معلنة في حقل `layout`، و`NavShape.ofTheme` بيحوّلها.
    // الدوك القديم بقى الشكل ١ منها، فمفيش سمة اتغيّر شكلها من غير ما الشكل يبقى منفّذ.
    val navShape = NavShape.ofTheme(Theme22Material.active())
    var open by remember { mutableStateOf<ScreenDef?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // 2026-12-12 (قاعدة آبل ٦): الإذن مش بيتطلب عند الإقلاع. كان هنا `LaunchedEffect(Unit)` بيطلب
    // POST_NOTIFICATIONS أول ما التطبيق يفتح — قبل أي حاجة يخصها الإذن، ومن غير سبب مكتوب على الشاشة.
    // الطلب بقى في مكانين بس، الاتنين لحظة حاجة حقيقية: كارت الأذان في الرئيسية (تحت حالة «مقفول»
    // والسبب مكتوب جنبها) وشاشة إعدادات الأذان عند أول صلاة يفعّلها المستخدم.
    val nt = Nav.target
    if (nt != null && open?.id != nt) {
        val hit = defs.firstOrNull { it.id == nt }
        // 2026-12-14 (G202): هدف مش في defs كان بيسيب المستخدم على الرئيسية بلا أي أثر — زرار بيضغط ومفيش
        // حاجة بتحصل. النداء بيتسجّل باسمه بدل ما يختفي.
        // 2026-12-22 (تصحيح — وكيل التستات): السطر اللي كان هنا بيقول إن الخمسة
        // (program · tracker · b3Prio · goals · health) «في GEN_ENTRIES ومش متسجلين» — **ده غلط**.
        // هم مسجّلين فعلًا: `UDSpec` في `UserData.kt` ⇒ `UserDataSpecs.defs()` ⇒ `Registry.all()`
        // (`Screens.kt:119`)، والضغط عليهم بيفتح شاشتهم. البوابة اللي قالت «ميتين» كانت بتحلّ في
        // ٣ طبقات بس وناقصة طبقة `UserData` — اتصلحت في `NavTargetsTest`، وفيه تست دوس حقيقى
        // (`HomeTilesOpenTest`). **اللي بيحلّ أهداف التنقّل لازم يمر على الطبقات الأربعة:**
        // ScreenDef · SpecRegistry · LegacyRoutes · UserData(UDSpec).
        if (hit == null) ErrLog.log("NAV_DEAD", "target '" + nt + "' has no screen in defs — the press does nothing")
        open = hit
    }
    // 2026-12-11: كبير وواضح — مفتاح محفوظ ⇒ التطبيق يفتح على الشاشة الكبيرة زي ما المستخدم سابه.
    // 2026-12-12: القيمة بقت من state ([BigClearPrefs])، والتطبيق بيحصل **أول ما المستخدم يرجع للرئيسية**
    // مش في التشغيل الجاي بس. ولما يتقفل والمستخدم واقف على الشاشة الكبيرة، الشاشة بتخرج لوحدها.
    val bigClearOn = BigClearPrefs.isOn()
    LaunchedEffect(bigClearOn, open?.id, Nav.target) {
        if (bigClearOn && open == null && Nav.target == null) open = defs.firstOrNull { it.id == "bigclear" }
        if (!bigClearOn && open?.id == "bigclear") open = null
    }
    val o = open
    // بند M4 (الحركة): انتقال واحد لكل الشاشات — cross-fade بمدة ZadMotion.SWITCH_MS بين الرئيسية وأى شاشة
    // وبين شاشة وشاشة، وجوّاه صعود/تكبير المحتوى الداخل بمواصفة ZadMotion. مفيش شاشة بتظهر فجأة،
    // والشاشة الخارجة بتفضل موجودة لحد ما التلاشى يخلص.
    // V93: زر رجوع الهاتف. مكانش فيه BackHandler في الشجرة كلها، فالرجوع من أي شاشة كان بيقفل التطبيق.
    // دلوقتي: رجوع من شاشة ⇒ الرئيسية. رجوع من الرئيسية ⇒ سلوك النظام (خروج)، وده المتوقع.
    // 2026-12-12: الرجوع من «كبير وواضح» = خروج منه. من غير كده الشاشة كانت هترجع تفتح نفسها
    // (المفتاح لسه على «مفتوح»)، والمستخدم يبقى محبوس في وضع مفيهوش زرار رجوع غير الخروج.
    BackHandler(enabled = o != null) {
        if (o?.id == "bigclear") BigClearPrefs.set(false)
        open = null; Nav.target = null
    }
    ZadScreenSwitch(o, Modifier.fillMaxSize()) { target ->
        when (target) {
            // 2026-12-21 (قرار main): `GlassSurface` اتشال من الشجرة والرئيسية بقت على `ZadGlassPage`.
            // المرجع القديم كان بيكسر الترجمة (Unresolved reference 'GlassSurface'). `pageInset = false`
            // زي ما الـdoc بيقول للرئيسية: لوحها بيغطي الشاشة، فالدوك والشريط على الحرف.
            null -> ZadGlassPage(id = "home", pageInset = false) {
                // قرار الوكيل: نظام زجاج واحد. HomeScreen بيرسم الـbackdrop المموّه،
                // وZadGlassPage بيحط فوقه الصبغة والإطار واللمعة. طبقة تمويه واحدة، مش اتنين.
                Box(Modifier.fillMaxSize()) {
                    // الشريط الجانبي بيحجز عرضه من المحتوى؛ باقي الأشكال بتحجز تحت أو بتطفو.
                    val endPad = if (navShape.endRail) Modifier.padding(end = navRailReserve()) else Modifier
                    Column(Modifier.fillMaxSize().then(endPad)) {
                        ZadNavTop(navShape, null, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.target = null })
                        LaunchedEffect(Unit) { PerfJank.screen("home"); withFrameNanos { }; NavPerf.firstFrame() }
                        FaultLine()
                        ContentNotReadyLine { Nav.target = "selfcheck" }
                        // بند M4: الرئيسية بقت شاشة مستقلة (HomeScreen.kt) بنفس خلفية السمة وزجاجها وأيقوناتها،
                        // بدل قائمة أسماء سادة. التاجات home_line وhome_<id> محفوظة زى ما التستات متوقعة.
                        HomeScreen(Registry.homeEntries(defs), Modifier.weight(1f)) { open = it; Nav.target = null }
                        // التنقّل السفلى: الشكل اللي السمة بتعلنه (الدوك القديم = الشكل ١).
                        if (navShape.bottomBar) {
                            ZadNav(navShape, null, defs, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.target = null })
                        }
                        DedicationFooter()
                    }
                    if (navShape.endRail || navShape == NavShape.DRAWER_FAB) {
                        ZadNav(
                            navShape, null, defs,
                            onPick = { Nav.go(it, 1) },
                            onHome = { open = null; Nav.target = null },
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
            else -> Box(Modifier.fillMaxSize()) {
                val endPad = if (navShape.endRail) Modifier.padding(end = navRailReserve()) else Modifier
                Column(Modifier.fillMaxSize().then(endPad)) {
                ZadNavTop(navShape, target.id, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.target = null })
                // الشريط العلوى الزجاجى من ZadChrome بدل النسخة المكتوبة بالإيد هنا: تعريف واحد للشكل،
                // ونفس قاعدة G33 (القارئات بتاخده بـblurDp = 0)، والتاج back_home محفوظ زى ما التستات بتدوّر عليه.
                ZadGlassTopBar(target.id, target.title, onBack = { open = null; Nav.target = null })
                FaultLine()
                val ok = remember(target) { ScreenBarrier.open(target.id) { target.probe() } }
                // 2026-12-10: الشاشة اللي قفلت التطبيق قبل كده بتتعرض كشاشة معزولة بدل ما تتفتح وتوقع تاني.
                val quarantined = remember(target) { SelfHeal.isPoisoned(target.id) }
                val t0 = remember(target) { System.nanoTime() }
                // قياس التنقّل: نفس اللحظة اللي الشاشة بقت فيها على الشاشة، فالفرق من اللمس بيتسجّل باسم الشكل.
                LaunchedEffect(target) {
                    withFrameNanos { }
                    Perf.record("open:" + target.id, (System.nanoTime() - t0) / 1_000_000)
                    PerfJank.screen(target.id)
                    NavPerf.firstFrame()
                }
                // كل شاشة مفتوحة بتترسم جوه الـhost الموحّد: خلفية السمة + طبقة الزجاج (بلا blur في القارئات) + حركة الدخول.
                ZadScreenHost(target.id, Modifier.weight(1f)) {
                    if (quarantined) ScreenQuarantined(target.id) {
                        // المستخدم بيفضل على شاشة العزل لو الفك فشل — الشاشة بتقول له السبب.
                        val cleared = SelfHeal.clearPoison(target.id)
                        if (cleared) { open = null; Nav.target = null }
                        cleared
                    }
                    else if (ok) target.content() else Text("تعذّر فتح هذه الشاشة. ارجع للرئيسية.", Modifier.testTag("screen_fallback"))
                }
                // التنقّل: نفس شكل السمة اللي في الرئيسية، فالشكل واحد في كل التطبيق.
                if (navShape.bottomBar) {
                    ZadNav(navShape, target.id, defs, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.target = null })
                }
                DedicationFooter()
                }
                if (navShape.endRail || navShape == NavShape.DRAWER_FAB) {
                    ZadNav(
                        navShape, target.id, defs,
                        onPick = { Nav.go(it, 1) },
                        onHome = { open = null; Nav.target = null },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
    }
}

/** The newest read failure as one line the reader can dismiss. Nothing is shown when the last read worked. */
/** V18: a sealed pack or a missing data key is stated on home, with a way to the full check. Never an empty app. */
@Composable
fun ContentNotReadyLine(onCheck: () -> Unit) {
    val msg = ContentGate.message(KeyRing.count, KeyRing.state, Packs.ready, Packs.error)
    if (msg == null) return
    CardGlass(Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))).testTag("content_not_ready")) {
        Column(Modifier.padding(dpx(ZadIdentity.space(4)))) {
            Text(msg, Modifier.testTag("content_not_ready_text"))
            Text(ContentGate.reason(KeyRing.count, KeyRing.state, Packs.ready, Packs.error), Modifier.testTag("content_not_ready_reason"))
            ZadFilledButton(onClick = onCheck, modifier = Modifier.testTag("content_not_ready_check")) { Text("فحص شامل") }
        }
    }
}

@Composable
fun FaultLine() {
    // 2026-12-11 (V127): كان إشعار واحد بيختفي بعد ٦ ثواني، وكان بيعرض `msg` بس. عطل بيختفي قبل ما المستخدم
    // يقراه = مفيش بلاغ، والسبب الحقيقي (اسم الملف + ليه) كان بيفضل في errors.log لوحده. بقى:
    //  · بيعرض نوع العطل بالعربي (`Faults.arabic`) فوق، و`msg` تحته زي ما كان. السبب الخام في ErrLog بس.
    //  · بيختفي بلمسة المستخدم بس، مش بمؤقت.
    //  · بيشيل لحد ٣ إعطالات مع بعض (Faults.recent)، لأن الخانة الواحدة كانت بتخلي آخر عطل هو اللي بيتشاف،
    //    والسبب الأول — اللي هو العطل الحقيقي — عمره ما بيتقري.
    //  · التاج fault_line فضل على نص `msg` بتاع الأحدث، لأن FaultLineTest.kt:58 بيقيس نصه بالحرف.
    val target = Nav.target
    // 2026-12-14: القراءة برّه التركيب. `Faults.recent` كانت بتتقرا في جسم الكومبوزيبل، و`Faults.bad` بيكتبها
    // من التركيب كمان (Calendars.hijriLabel جوّه remember) ⇒ قراءة وكتابة لنفس الحالة في نفس التركيب = الشجرة
    // ما بتسكنش (AppNotIdle) وبتطلع IllegalStateException: state created after the snapshot.
    // snapshotFlow بيقرا برّه التركيب، والكتابة في `shown` من الكوروتين مش من التركيب.
    var shown by remember { mutableStateOf<List<Faults.Notice>>(emptyList()) }
    LaunchedEffect(target) {
        snapshotFlow { Faults.recent.filter { it.where == target }.take(Faults.KEPT) }
            .collect { shown = it }
    }
    if (shown.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        for ((i, n) in shown.withIndex()) {
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = Pad.s12, vertical = Pad.s4)
                    .clip(RoundedCornerShape(Pad.s12))
                    .background(zadPalette().ink.copy(alpha = 0.06f))
                    .zadClickable { Faults.clear() }
                    .padding(horizontal = Pad.s12, vertical = Pad.s6)
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .testTag(if (i == 0) "fault_notice" else "fault_notice_$i"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(ZadIcons.INFO),
                    contentDescription = "تنبيه",
                    modifier = Modifier.size(dpx(DesignTokens.ICON_INLINE_DP)),
                )
                Column(Modifier.weight(1f).padding(horizontal = Pad.s8)) {
                    // V127: النوع المعروف بالعربي بس. السبب الخام الإنجليزي بيفضل في ErrLog، ومش بيتعرض
                    // للمستخدم. لو النوع مش في جدول `Faults.arabic`، السطر ده ما بيطلعش وسطر الرسالة العربي
                    // لوحده هو اللي بيقول اللي حصل.
                    Faults.arabic(n.tag, n.reason)?.let { why ->
                        Text(
                            why,
                            style = MaterialTheme.typography.bodySmall,
                            color = zadPalette().ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag(if (i == 0) "fault_reason" else "fault_reason_$i"),
                        )
                    }
                    Text(
                        n.msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = zadPalette().ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag(if (i == 0) "fault_line" else "fault_line_$i"),
                    )
                }
            }
        }
    }
}

@Composable
fun QuranHost(q: List<Surah>) {
    var open by remember { mutableStateOf<Surah?>(null) }
    val s = open
    // التنقل جوه المصحف (قائمة السور ↔ القارئ) بنفس انتقال الشاشات، مش قطع فجائى.
    ZadScreenSwitch(s?.n, Modifier.fillMaxSize()) { n ->
        if (n == null) SurahList(q) { open = it } else {
            val surah = q.firstOrNull { it.n == n } ?: s
            if (surah != null) Reader(surah) { open = null } else SurahList(q) { open = it }
        }
    }
}

@Composable fun HijriHost() = HijriScreen()
@Composable fun PrayerHost() = Prayer()

@Composable
fun SurahList(q: List<Surah>, onOpen: (Surah) -> Unit) {
    // مساحة سفلية بقدر الدوك: آخر سورة كانت بتتقطع عند حد الدوك بالظبط (لقطة قائمة السور).
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = dockReserve())) {
        items(q, key = { it.n }) { s -> ListItem(headlineContent = { Text("${s.n}. ${s.name}") }, supportingContent = { Text("${s.type} - ${s.total} آية") }, modifier = Modifier.zadClickable { onOpen(s) }) }
    }
}

@Composable
fun Reader(s: Surah, back: () -> Unit) {
    // 2026-12-14: نتيجة `setResume` كانت بتتبلع — موضع القراءة ممكن يفشل في الحفظ والشاشة ساكتة.
    var saveNote by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ZadTextButton(onClick = back) { Text("رجوع") }
        saveNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("reader_save_note")) }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = Pad.s16)) {
            items(s.verses.size, key = { it }) { i -> Text("${s.verses[i]} (${i + 1})", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = Pad.s6).zadClickable { saveNote = Store.setResume(s.n, i + 1) }.heightIn(min = dpx(ZadIdentity.space(10))).testTag("verse_${i + 1}")) }
        }
    }
}

@Composable
fun Prayer() {
    // V58: the offset is no longer computed here. displayFor reads it at local noon, the rule V44 established;
    // a second offset read at "now" is what made the screen and the alarm disagree on a DST change day.
    // One source of prayer times: the user's own city and method from PrayerSettings, the same object PrayerAlarms
    // arms from. Hard-coded Cairo coordinates here meant the screen and the alarm could name different minutes (V58).
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val s = PrayerSettings.load(ctx)
    /* 2026-12-12 (قرار الوكيل — مش قرار محمد: رسالته ١١ ديسمبر ١٣:٠٥ «هنفضل بدون صلاحيات زي ما احنا»).
       القاعدة: صفر صلاحيات موقع/كاميرا/مايك/تخزين — نهائي. الاستثناء الوحيد POST_NOTIFICATIONS،
       لأن أندرويد ١٣+ بيرفض يوصّل أي إشعار من غيرها، ومن غيرها الأذان مش هيضرب — فبتخدم كلامه مش بتخالفه.
       الإذن بيُطلب **مرة واحدة في أول لحظة ليه معنى** — أول ما المستخدم يفتح
       شاشة المواقيت ويبقى شايف الأوقات، مش عند الإقلاع ومش في الرئيسية. ومرة واحدة بس: [NotificationGate.markAsked]
       بيتسجل قبل الطلب، فلو رفض مش هيتسأل تاني — والسطر في الرئيسية بيفضل وبيتحوّل لطريق إعدادات النظام.
       السبب: مستخدم بيستخدم التطبيق أيام من غير تنبيه واحد = تطبيق صلاة مش بينبّه، حتى لو الكود سليم. */
    val askOnFirstVisit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ErrLog.log("NOTIFY", "prayer-screen request granted=" + granted)
    }
    LaunchedEffect(Unit) {
        if (!PrayerAlarms.canNotify(ctx) && !NotificationGate.askedBefore(ctx)) {
            if (!NotificationGate.markAsked(ctx)) ErrLog.log("STATE", "notify-asked not persisted")
            NotificationGate.onRequestForTest?.invoke(NotificationGate.PERMISSION)
            runCatching { askOnFirstVisit.launch(NotificationGate.PERMISSION) }
                .onFailure { ErrLog.log("NOTIFY", "prayer-screen request failed: " + it.javaClass.simpleName) }
        }
    }
    // ٢٠٢٦-١٢-١٢: الإقامة جنب كل صلاة — من فروق مسجد المستخدم، أو تفضيلاته لو مفيش مسجد.
    // نفس الدالة اللي تنبيه الإقامة بيتسلّح بيها (IqamaRules.at على نفس لحظة الأذان)، فالعرض
    // والتنبيه ما يختلفوش. الرقم تفضيل مستخدم، مش ادعاء عن مواقيت المسجد.
    val masjid = remember { MasjidStore.load(ctx) }
    val iqamaPrefs = remember { IqamaPrefs.load(ctx) }
    val iqamaOffsets = masjid?.offsets ?: iqamaPrefs
    fun iqamaLine(prayer: String, adhan: Long?): String? {
        if (adhan == null) return null
        val at = IqamaRules.at(adhan, prayer, IqamaPrefs.offset(iqamaOffsets, prayer)) ?: return null
        val c = Calendar.getInstance().apply { timeInMillis = at }
        return "إقامة " + ar("%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
    }
    // V58: the screen renders the alarm's own computation, not a second one. displayFor is the function
    // PrayerAlarms.timesFor filters, so the row the reader sees and the minute the alarm fires cannot disagree.
    val dayStart = Calendar.getInstance().apply {
        timeInMillis = AppClock.nowMillis(ctx); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val t = PrayerAlarms.displayFor(dayStart, s)
    val v = V2.forTheme(Theme22Material.active())
    val now = AppClock.nowMillis(ctx)
    val names = listOf("fajr" to "الفجر", "shurouq" to "الشروق", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")
    // الصفوف من نفس أرقام displayFor: مفيش حساب تاني في الشاشة (V58).
    val rows = names.mapNotNull { (k, n) ->
        val inst = t[k] ?: return@mapNotNull null
        val at = Calendar.getInstance().apply { timeInMillis = inst }
        Triple(k, n, ar("%02d:%02d".format(at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE))))
    }
    // الصلاة القادمة = أول وقت لسه ما جاش (عرض بس، مش تسليح).
    val next = rows.firstOrNull { (k, _, _) -> (t[k] ?: Long.MAX_VALUE) > now }?.first ?: rows.firstOrNull()?.first
    val hair = dpx(V2.Shape.HAIRLINE.toFloat())
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = v2space(1)),
    ) {
        V2Type("المواقيت", V2.Role.H1, v.ink, tag = "prayer_title")
        V2Type(
            "الأوقات من إعدادات المدينة · بتتحدّث لوحدها",
            V2.Role.CAPTION, v.ink3,
            modifier = Modifier.padding(top = dpx(V2.Space.S1.toFloat() / 2f)),
        )

        // بطاقة الصلاة القادمة: الاسم بالذهبي والوقت بالحبر الكبير.
        Column(
            Modifier.fillMaxWidth()
                .padding(top = v2space(2))
                .clip(V2.Shape.card())
                .background(v.card)
                .border(hair, v.cardEdge, V2.Shape.card())
                .padding(v2space(3)),
        ) {
            V2Type("الصلاة القادمة", V2.Role.LABEL, v.ink3)
            val nk = next
            if (nk == null) {
                V2Type("مفيش مواقيت محسوبة", V2.Role.BODY, v.ink2, tag = "prayer_empty")
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(top = v2space(1)),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    V2Type(names.first { it.first == nk }.second, V2.Role.H2, v.gold, modifier = Modifier.alignByBaseline())
                    Spacer(Modifier.width(v2space(1)))
                    V2Type(
                        rows.first { it.first == nk }.third,
                        V2.Role.DISPLAY, v.ink,
                        modifier = Modifier.alignByBaseline(),
                        tag = "prayer_next_time",
                    )
                }
            }
        }

        // جدول المواقيت: كارت واحد بفواصل شعرة. الشروق مش صلاة ومالوش أذان، فبيبقى أبهت من الخمسة.
        Column(
            Modifier.fillMaxWidth()
                .padding(top = v2space(2))
                .clip(V2.Shape.card())
                .background(v.card)
                .border(hair, v.cardEdge, V2.Shape.card())
                .padding(v2space(1)),
        ) {
            rows.forEachIndexed { i, row ->
                if (i > 0) {
                    Box(Modifier.fillMaxWidth().height(hair).background(v.ink.copy(alpha = 0.09f)))
                }
                val k = row.first
                val isNext = k == next
                val isSun = k == "shurouq"
                Row(
                    Modifier.fillMaxWidth()
                        .clip(V2.Shape.iconSquare())
                        .background(if (isNext) v.bg2 else Color.Transparent)
                        .padding(horizontal = v2space(2), vertical = v2space(2)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val nameColor = if (isNext) v.ink else if (isSun) v.ink3 else v.ink2
                    V2Type(row.second, V2.Role.LABEL, nameColor)
                    iqamaLine(k, t[k])?.let { line ->
                        Spacer(Modifier.width(v2space(1)))
                        V2Type(line, V2.Role.CAPTION, v.ink3, tag = "prayer_iqama_" + k)
                    }
                    Spacer(Modifier.weight(1f))
                    val timeColor = if (isNext) v.gold else if (isSun) v.ink3 else v.ink
                    V2Type(
                        row.third,
                        if (isNext) V2.Role.H2 else V2.Role.BODY,
                        timeColor,
                        tag = "prayer_" + k,
                    )
                }
            }
        }

        // 2026-12-13 (توصيل — الموجة ١): «متابعة صلوات اليوم» كانت بتخزن ومحدش بيقراها.
        // الشاشة اللي المستخدم بيشوف فيها المواقيت هي نفسها اللي بتقرا سجله، والضغط يفتح السجل.
        val trackedToday = UserDataDigest.today("tracker", ctx)
        Row(
            Modifier.fillMaxWidth()
                .padding(top = v2space(2))
                .clip(V2.Shape.card())
                .background(v.card)
                .border(hair, v.cardEdge, V2.Shape.card())
                .zadClickable { Nav.go("tracker", 1) }
                .padding(horizontal = v2space(2), vertical = v2space(2))
                .testTag("digest_tracker_open"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            V2Type("صلوات النهاردة المسجّلة", V2.Role.LABEL, v.ink3)
            Spacer(Modifier.weight(1f))
            V2Type(ar(trackedToday), V2.Role.H2, v.gold, tag = "digest_tracker")
            Spacer(Modifier.width(v2space(1)))
            V2Type("سجّل", V2.Role.CAPTION, v.ink3)
        }

        // بلوك الأذان: كان تحته فراغ. بيوري الحالة الحقيقية (الصلوات المفعّلة والإشعارات) وبيفتح الإعدادات.
        val notifState = PrayerAlarms.notifyState(ctx, s)
        val notifOk = notifState == PrayerAlarms.NotifyState.OK
        val blockedPrayer = if (notifState == PrayerAlarms.NotifyState.CHANNEL_BLOCKED) {
            PrayerAlarms.blockedPrayer(ctx, s)
        } else null
        Column(
            Modifier.fillMaxWidth()
                .padding(top = v2space(2))
                .clip(V2.Shape.card())
                .background(v.card)
                .border(hair, v.cardEdge, V2.Shape.card())
                .padding(v2space(3)),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                V2Type("الأذان", V2.Role.LABEL, v.ink3)
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(dpx(V2.Space.S1.toFloat() / 2f)).height(dpx(V2.Space.S1.toFloat() / 2f)).background(if (notifOk) v.gold else v.ink3, V2.Shape.pill()))
                Spacer(Modifier.width(dpx(V2.Space.S1.toFloat() / 2f)))
                V2Type(if (notifOk) "مفعّل" else "مقفول", V2.Role.LABEL, if (notifOk) v.gold else v.ink3, tag = "prayer_adhan_state")
            }
            V2Type(
                ar("${s.on.size}") + " من ٥ صلوات · " +
                    PrayerAlarms.notifyStateText(notifState, blockedPrayer),
                V2.Role.CAPTION, v.ink2,
                modifier = Modifier.padding(top = dpx(V2.Space.S1.toFloat() / 2f)),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = v2space(2)),
                horizontalArrangement = Arrangement.spacedBy(dpx(V2.Space.S1.toFloat() / 2f)),
            ) {
                for (p in PrayerAlarms.PRAYERS) {
                    val on = s.isOn(p)
                    Box(
                        Modifier.weight(1f).clip(V2.Shape.iconSquare())
                            .background(if (on) v.bg2 else Color.Transparent)
                            .border(hair, if (on) v.cardEdge else v.ink3.copy(alpha = 0.35f), V2.Shape.iconSquare())
                            .padding(vertical = v2space(1)),
                        contentAlignment = Alignment.Center,
                    ) {
                        V2Type(
                            PrayerAlarms.LABEL[p] ?: p,
                            V2.Role.CAPTION,
                            if (on) v.ink2 else v.ink3,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            tag = "prayer_adhan_" + p,
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = v2space(2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                V2Type("المدينة والطريقة والأصوات", V2.Role.CAPTION, v.ink3)
                Spacer(Modifier.weight(1f))
                // لحظة الحاجة: المستخدم شايف «الإشعارات ممنوعة من النظام» فوق، فالطلب هنا ومعاه سببه.
                if (!notifOk) {
                    val askNow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                        ErrLog.log("ADHAN", "POST_NOTIFICATIONS granted=" + granted)
                    }
                    // 2026-12-12 (زرار ميت): بعد رفض دائم الحوار مش بيظهر، فالزرار يفتح شاشة معلومات التطبيق
                    // بدل ما ينادي طلب مش هيعرض حاجة. الخطوة بتتحسب من النظام مش من عدّاد.
                    val cardStep = NotificationGate.stepNow(ctx)
                    Box(
                        Modifier.clip(V2.Shape.pill())
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .widthIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .border(hair, v.gold, V2.Shape.pill())
                            .zadClickable {
                                when (cardStep) {
                                    NotificationGate.Step.REQUEST -> {
                                        if (!NotificationGate.markAsked(ctx)) ErrLog.log("STATE", "notify-asked not persisted")
                                        NotificationGate.onRequestForTest?.invoke(NotificationGate.PERMISSION)
                                        runCatching { askNow.launch(NotificationGate.PERMISSION) }
                                    }
                                    NotificationGate.Step.SETTINGS -> NotificationGate.openAppDetails(ctx)
                                    NotificationGate.Step.NONE -> Unit
                                }
                            }
                            .padding(horizontal = v2space(2), vertical = v2space(1)),
                    ) {
                        V2Type(
                            if (cardStep == NotificationGate.Step.REQUEST) "اسمح بالإشعارات" else "افتح إعدادات النظام",
                            V2.Role.LABEL, v.gold, tag = "prayer_adhan_allow",
                        )
                    }
                    Spacer(Modifier.width(v2space(1)))
                }
                Box(
                    Modifier.clip(V2.Shape.pill())
                        .border(hair, v.gold.copy(alpha = 0.45f), V2.Shape.pill())
                        .zadClickable { Nav.go("muezzin", 1) }
                        .padding(horizontal = v2space(2), vertical = v2space(1)),
                ) { V2Type("إعدادات الأذان", V2.Role.LABEL, v.gold, tag = "prayer_adhan_settings") }
            }
        }
        Spacer(Modifier.height(v2space(2)))
    }
}

/** Compose state written from a plain thread (or a JVM test) is invalid outside a snapshot: it throws
 *  "Reading a state that was created after the snapshot was taken" and it invalidates forever. One mutable
 *  snapshot per write makes the write legal and lets the invalidation settle (V88 family). */
private fun snap(block: () -> Unit) {
    try { androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { block() } } catch (t: Throwable) { block() }
}
object Data { val ready = androidx.compose.runtime.mutableStateOf(false); val loadFailed = androidx.compose.runtime.mutableStateOf(false); val failedFiles = androidx.compose.runtime.mutableStateOf(0); @Volatile var content: Map<*, *> = emptyMap<Any, Any>(); @Volatile var cities: List<*> = emptyList<Any>(); @Volatile var riyad: Map<*, *> = emptyMap<Any, Any>(); @Volatile var ws: List<zadcore.WsEntry> = emptyList(); @Volatile var quran: List<Surah> = emptyList(); @Volatile var pages: List<IntArray> = emptyList(); @Volatile var juz: List<IntArray> = emptyList(); @Volatile var asma: List<*> = emptyList<Any>(); @Volatile var azkar: Map<*, *> = emptyMap<Any, Any>(); @Volatile var dua: Map<*, *> = emptyMap<Any, Any>(); @Volatile lateinit var hij: Hijri.Table; /** جذور `content1..3` كلها كما حُلّلت في الإقلاع (`content` · `guides` · `recoveryFull` · `healthyFull`) — نفس الخريطة، بلا نسخة تانية وبلا قراءة تانية للملف. */ @Volatile var contentRoots: Map<*, *>? = null
    /** الجدول أو null — `isInitialized` ما بيتقراش من برّه الكائن، فالمدخل الرسمي ده (نفس نمط DataStore.isReady). */
    fun hijOrNull(): Hijri.Table? = if (this::hij.isInitialized) hij else null
}




@Composable
fun HijriScreen() {
    val t = AppClock.hijriToday()
    val line = HijriLabel.of(Data.hijOrNull(), t.year, t.monthValue, t.dayOfMonth)
    Column(Modifier.fillMaxSize().padding(Pad.s16)) { Text(line, style = MaterialTheme.typography.headlineMedium) }
}


