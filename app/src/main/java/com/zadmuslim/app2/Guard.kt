/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import android.content.Context
import java.io.File
import java.security.MessageDigest

fun sha256Hex(b: ByteArray): String = hexOf(MessageDigest.getInstance("SHA-256").digest(b))

/** سقف قراءة أصل من assets — من غير سقف، الملف اللي على القرص هو اللي بيحدد حجم الذاكرة.
 *  مقاسات مقيسة على 441959a: facts.json 30,461 · onthisday.json 220,887 · emergency_v3.json 144,005 ·
 *  oem_autostart.json 11,513 · oi_books.json 302,621 · MISSING_BOOKS.txt 1,929. أكبرهم ٣٠٢ ك.ب، والسقف ٨ ميجا. */
const val MAX_ASSET_BYTES = 8 shl 20
/** سقف قراءة ملف ختم صغير (ختم الكوربس): أسطر نصية قصيرة، والسقف ميجا. */
const val MAX_STAMP_BYTES = 1 shl 20

/** قراءة الأستريم كله بسقف صريح. تعدّي السقف بيرمي IOException بدل ما يكمّل قراءة. */
fun readCapped(ins: java.io.InputStream, max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(minOf(max, 64 * 1024))
    val chunk = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val n = ins.read(chunk)
        if (n < 0) break
        total += n
        if (total > max) throw java.io.IOException("read over cap: " + max + " bytes")
        out.write(chunk, 0, n)
    }
    return out.toByteArray()
}

private val HEX_DIGITS = "0123456789abcdef".toCharArray()

/** Lowercase hex of a byte array, without String.format: `"%02x".format` was measured at 70 us per 32-byte digest
 *  against 1.7 us for this loop, and it runs on every restored file and every pack entry. */
fun hexOf(b: ByteArray): String {
    val c = CharArray(b.size * 2)
    var i = 0
    for (x in b) { val v = x.toInt() and 0xff; c[i++] = HEX_DIGITS[v ushr 4]; c[i++] = HEX_DIGITS[v and 0xf] }
    return String(c)
}

/** On-device error log: a plain file in app-private storage. No network, no permission. Capped at 256 KB (keeps the last 128 KB). */
object ErrLog {
    var file: File? = null
    val memory = ArrayList<String>()
    /** A copy of the log, taken under the same lock the writer uses. Iterating the live list from another thread
     *  throws ConcurrentModificationException: the writer appends while a reader walks it. */
    fun snapshot(): List<String> = synchronized(memory) { ArrayList(memory) }

    const val MAX_BYTES = 256 * 1024
    const val KEEP_BYTES = 128 * 1024

    /**
     * إلحاق بدل قراءة الملف كله وإعادة كتابته (قرار البطارية 2026-12-10).
     * قبل كده كل سطر كان: قراءة حتى ٢٥٦ ك.ب + تشفير/كتابة ملف جديد + **fsync** + rename. أي دفعة أخطاء
     * (خمسين سطرًا مثلًا) كانت ٥٠ قراءة و٥٠ fsync — وده بيحصل جوه مستقبل الأذان والجهاز صاحى للتو.
     * الآن: إلحاق خام بلا fsync، وفحص الطول بـstat فقط (بدون قراءة)، وقَصّ الذيل مرة واحدة عند تجاوز السقف.
     * لا شيء يعتمد على شكل الملف: القراءة للعرض من [snapshot] في الذاكرة.
     */
    /** آخر [keep] بايت من UTF-8، مقطوعة على حدّ محرف: البايتات الاستمرارية (10xxxxxx) في الأول بتتخطى. */
    fun utf8Tail(b: ByteArray, keep: Long): ByteArray {
        // 2026-12-14: الحد بالظبط كان بيفلت من المحاذاة. القارئ بياخد آخر `keep` بايت بالحرف، فـ`b.size == keep`
        // (الحالة العادية عند كل قَصّ) كانت بتخرج من الباب البدري وترجّع الذيل زي ما هو — يعني أول بايت
        // استمراري (10xxxxxx) بيدخل، و`String(bytes, UTF_8)` بيطلّع U+FFFD في أول السطر المقصوص.
        // المحاذاة بقت بتتنفّذ على أي مصفوفة بتبدأ بمحرف مكسور، مهما كان حجمها.
        if (b.isEmpty()) return b
        if (b.size < keep && (b[0].toInt() and 0xC0) != 0x80) return b
        var i = (b.size - keep).toInt().coerceAtLeast(0)
        while (i < b.size && (b[i].toInt() and 0xC0) == 0x80) i++
        return b.copyOfRange(i, b.size)
    }

    fun log(tag: String, msg: String) {
        // 2026-12-11 (F15): السطر بيتنقّح قبل ما يتكتب — المسار الكامل والتوكنات الطويلة ما بيدخلوش السجل.
        val line = "${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} $tag " + LogRedact.clean(msg)
        synchronized(memory) { memory.add(line); if (memory.size > 500) memory.removeAt(0) }
        try { val f = file ?: return
            if (f.isFile && f.length() > MAX_BYTES) {
                // 2026-12-11 (V122): السقف بالبايتات. `takeLast` على String بيمسك حروف، والعربي حرفين للبايت،
                // فالسقف الحقيقي كان ممكن يبقى ضعف المطلوب. والقطع على بايت بيكسر محرف في نصه، فبنعدّي أول
                // بايت استمراري (10xxxxxx) لحد أول محرف سليم.
                // 2026-12-11: بنقرا الذيل بس. القراءة الكاملة عشان نحتفظ بآخره كانت بتخلي حجم الملف هو سقف الذاكرة.
                val keep = KEEP_BYTES.toLong()
                val tail = java.io.RandomAccessFile(f, "r").use { raf ->
                    val len = raf.length()
                    val start = (len - keep).coerceAtLeast(0L)
                    raf.seek(start)
                    ByteArray((len - start).toInt()).also { raf.readFully(it) }
                }
                AtomicIo.write(f, utf8Tail(tail, keep))
            }
            java.io.FileOutputStream(f, true).use { it.write((line + "\n").toByteArray(Charsets.UTF_8)); it.flush() }
        } catch (t: Throwable) { synchronized(memory) { memory.add("LOG-FAIL " + t.javaClass.simpleName) } }
    }
}

/**
 * آخر خط دفاع (2026-12-07): أي استثناء غير ملتقط — في رسم شاشة أو في خيط خلفي — بيتسجل ويتبلع،
 * فالتطبيق ما يقفلش. الحاجز على الـprobe بيمنع أغلب الفشل قبل الرسم (الـprobe بيلمس نفس بيانات الشاشة)،
 * وده بيمسك اللي بيفلت منه. Compose بيرفض try/catch حوالين استدعاء @Composable، فده المسار الوحيد المتاح.
 */
object CrashGuard {
    // 2026-12-12: اتشالوا في تنظيف «تعريفات بلا مستهلك» وطلعوا مستخدمين فعلاً
    // (Guard.kt:110 و SelfHeal.kt:61 بيكتبوا lastCrash) — رجعوا لأن الكومبايل هو الحكم.
    @Volatile var lastCrash: String? = null
    @Volatile private var installed = false
    fun isInstalled(): Boolean = installed

    /**
     * 2026-12-11 (V116): المعالج بيسجّل وبيسلّم للّي قبله. قبل كده كان بيستبدل معالج النظام ويبَلَّع الاستثناء:
     * العملية تفضل عايشة بعد عطل قاتل وخيطها الرئيسي ميت، فالمستخدم يشوف تطبيق معلّق بدل ما يشوفه بيفتح تاني.
     * التسليم هو اللي بيخلّي «الإصلاح عند الإقلاع» يحصل فعلًا: النظام يقتل العملية، واللي بعده يقرا الأثر.
     */
    fun install(): Thread.UncaughtExceptionHandler {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        lateinit var h: Thread.UncaughtExceptionHandler
        h = Thread.UncaughtExceptionHandler { t, e ->
            val line = (t?.name ?: "?") + " " + e.javaClass.simpleName + ": " + (e.message ?: "").take(160)
            lastCrash = line
            ErrLog.log("CRASH", line)
            // نفس المعالج تاني (نداء مكرر) ما يستدعيش نفسه؛ ومعالج النظام (null) معناها إن الخيط يموت عادي.
            if (prev != null && prev !== h) prev.uncaughtException(t, e)
        }
        Thread.setDefaultUncaughtExceptionHandler(h)
        installed = true
        return h
    }
}

/**
 * أصول بتتقرا **من الـAPK مباشرة**، فمش بتتنسخ لـ`filesDir` — نفس مبدأ الباكات في `DataStore.init`.
 *
 * 2026-12-21: قاموس OCR (`ocr/ara.traineddata`، ١٢٬٦٠٣٬٧٢٤ بايت) قارئه `OcrEngine.ensure`
 * بيفتحه من `ctx.assets` ويكتب نسخته في `filesDir/ocr/tessdata/` بنفسه، فالنسخة اللي كان
 * `DataStore.init` بيعملها كانت **١٢٫٦ ميجا تخزين مكرر على موبايل المستخدم من غير أي مستهلك**.
 *
 * **للي بيشوف فشل في تست الإصلاح:** عدد الملفات المنسوخة نقص ١. لو تست ثابت على رقم،
 * الرقم الصحيح هو القديم ناقص واحد — اتصلح هنا، مش تدوّر على عيب.
 */
val IN_PLACE_FROM_APK: Set<String> = setOf("ocr/ara.traineddata")

object Guard {
    /** Runs f; on any exception logs it and returns the fallback, so the app keeps running. */
    fun <T> safe(tag: String, fallback: T, f: () -> T): T = try { f() } catch (e: Throwable) { ErrLog.log("ERR", "$tag ${e.javaClass.simpleName}: ${(e.message ?: "").take(160)}"); fallback }

    /**
     * 2026-12-12: نفس [safe]، بس بتقول إذا كان الافتراضي هو اللي رجع.
     *
     * القاعدة اللي بتحكم كل تقارير الإصلاح: **الافتراضي مش نجاح.** مسار بيرجّع رقمًا للمستخدم
     * لازم يميّز «اشتغلت ورجّعت قيمة» من «مسكت استثناء ورجّعت البديل». قبل كده الفرق ده كان بيضيع،
     * فأربع خطوات إنعاش كانت بتتكتب «نجحت» وهي شغالة على البديل.
     */
    class Attempt<T>(val value: T, val ok: Boolean)

    fun <T> attempt(tag: String, fallback: T, f: () -> T): Attempt<T> =
        try { Attempt(f(), true) } catch (e: Throwable) {
            ErrLog.log("ERR", "$tag ${e.javaClass.simpleName}: ${(e.message ?: "").take(160)}")
            Attempt(fallback, false)
        }
}

/** Performance guard: times screen opens and searches, logs the slow ones. */
object Perf {
    /** عتبة السجل **على القرص**: فوق الرقم ده بيتكتب سطر في سجل الأخطاء. الكتابة من الـmain
     *  ممنوعة، فالعتبة دي أعلى من ميزانية الإطار بكتير: ٣٠٠ مللي = تجميد محسوس يستحق سطر.
     *  رقم صريح عن قصد — بوابة G40 بتقراه من الكود (`const val SLOW_MS = <رقم>`). */
    const val SLOW_MS = 300L
    /** ميزانية الإطار للعدّاد في الذاكرة: من `tools/perf_limits.json` وقت البناء (افتراضي ١٦ مللي).
     *  اللي بينها وبين SLOW_MS بيتجمع في [slow] ويطلع بتقرير عند الطلب — مش بكتابة ملف لكل حدث. */
    val SOFT_MS: Long = BuildConfig.SLOW_OP_MS
    val last = LinkedHashMap<String, Long>()
    private val slow = HashMap<String, Int>()
    fun record(name: String, ms: Long) {
        last[name] = ms
        if (ms > SOFT_MS) synchronized(slow) { slow[name] = (slow[name] ?: 0) + 1 }
        if (ms > SLOW_MS) ErrLog.log("SLOW", "$name ${ms}ms")
    }
    /** كل عملية عدّت ميزانية الإطار، بعدد مراتها — للجدول اللي بيتكتب عند الطلب. */
    fun rows(): List<String> = synchronized(slow) {
        slow.entries.sortedByDescending { it.value }.map { it.key + "\t" + it.value }
    }
    inline fun <T> timed(name: String, f: () -> T): T { val t = System.nanoTime(); val r = f(); record(name, (System.nanoTime() - t) / 1_000_000); return r }
}

/** Data files live in filesDir/data. At start every file is checked against the embedded sha256 list; a bad, missing, replaced copy is restored from the APK original.
 *  A light start trusts files whose size and modification time match an HMAC-protected cache; `force` (the background check) re-hashes everything.
 *  Files that are not in the list are isolated and removed (name and sha logged). If the copy cannot be written the file is served from the APK original;
 *  if even the original does not match, the file is reported as unrecoverable. */
object DataStore {
    class Report(val checked: Int, val restored: List<String>, val servedFromOriginal: List<String>, val unrecoverable: List<String>, val pinMismatch: List<String>, val sourceMissing: List<String>, val essentialBad: List<String>, val isolated: List<String> = emptyList(), val hashed: Int = 0, val packHash: Map<String, String> = emptyMap(), val deferred: List<String> = emptyList(), /** Read in place from the APK, never copied into filesDir: the packs (2026-12-11). */ val inApk: List<String> = emptyList(), val skippedDirs: List<String> = emptyList())
    lateinit var dir: File
    /** lateinit `isInitialized` can only be read inside the declaring object, so expose it as a function (V89 compile fix). */
    fun isReady(): Boolean = this::dir.isInitialized
    private var assetsRef: android.content.res.AssetManager? = null
    /** نصوص محقونة من الشجرة: على JVM مفيش `Context`، فـ`dir` و`assetsRef` مش موجودين وكل قراءة بترجع فاضي —
     *  وكل شاشة محتواها من الشجرة بتبان فاضية. اللي بيحقن نفس الملفات المشحونة بياخد نفس النص اللي التطبيق بياخده
     *  بالحرف. على الجهاز تفضل `null`، فمسار القراءة الحقيقي ما بيتغيّرش ولا بيتقرا الملف مرتين. */
    @Volatile private var injected: Map<String, String>? = null
    fun injectTexts(m: Map<String, String>) { injected = m }
    fun injectedTexts(): Int = injected?.size ?: 0
    fun resetInjected() { injected = null }
    var report = Report(0, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    private val keep = setOf("derived_pages.idx", "data.sums", "quarantine") + PackNames.manifestKeepNames()
    /** True once a full pass finished. Two overlapping passes wrote data.sums with different exclusion sets and the
     *  result depended on which finished last (V56). Since 2026-12-12 the overlap can only come from a forced retry:
     *  `startLoad` returns early while a load is running or once the content is ready, so rotation no longer reloads. */
    private var inited = false
    @Synchronized
    fun init(ctx: Context, files: Map<String, Pair<String, Long>> = Integrity.FILES, force: Boolean = false): Report {
        // V89b: مكانش فيه إعادة فحص بعد التلف داخل نفس التشغيل — العلم inited كان بيرجّع تقرير قديم، فأي تلف
        // بيحصل بعد الإقلاع مكانش بيتصلح لحد ما العملية تبدأ من جديد. القفل @Synchronized بيمنع التداخل،
        // والمسار الخفيف (data.sums الموقّع بـHMAC) بيخلي الفحص التاني رخيص، فبنفحص كل مرة.
        dir = File(ctx.filesDir, "data").also { it.mkdirs() }
        verifiedNow.clear()   // كل تمريرة إصلاح تعيد التحقق من أول وجديد
        ErrLog.file = File(ctx.filesDir, "errors.log"); assetsRef = ctx.assets
        val restored = ArrayList<String>(); val served = ArrayList<String>(); val bad = ArrayList<String>(); val isolated = ArrayList<String>(); var hashed = 0
        val pinMismatch = ArrayList<String>(); val sourceMissing = ArrayList<String>(); val essentialBad = ArrayList<String>()
        val inApk = ArrayList<String>()
        val packHash = LinkedHashMap<String, String>(); val t0 = System.nanoTime()
        for (f in dir.listFiles() ?: emptyArray()) if (f.name.endsWith(".pack") && f.name !in files) { val legacy = f.delete(); ErrLog.log("V89", "legacy pack copy ${f.name} removed=$legacy") }
        // V92: أسماء المجلدات اللي جوّه البصمات (زي data/oi_lz/…) كانت بتتحسب ملفات غريبة، فمجلد `data` نفسه
        // كان بيتنقل لـquarantine كل إقلاع (~٤٠ ميجا نسخ) ويطلع للمستخدم «تعذّر إصلاح N ملف». المجلد المعروف مش غريب.
        val knownTops = files.keys.map { it.substringBefore('/') }.toSet()
        // 2026-12-11 (V124): النزول على كل مجلد مثبّت كل إقلاع بيكلّف وقت بطارية، فالمسح على المستوى الأول بس
        // (قرار الوكيل). لكن السكوت مش مقبول: عدد المجلدات اللي اتخطّت بيتسجّل في التقرير زي أي رقم تاني.
        val skippedDirs = (dir.listFiles() ?: emptyArray()).filter { it.isDirectory && it.name !in keep && it.name in knownTops }.map { it.name }.sorted()
        for (f in dir.listFiles() ?: emptyArray()) if (f.name !in files && f.name !in keep && !(f.isDirectory && f.name in knownTops)) {
            val sha = Guard.safe("stray", "?") { if (f.isFile) SafeRead.sha256(f) else "dir" }
            // مفيش ملف بيتشال من غير قرار: الغريب بيتنقل لـquarantine/ ويتسجل، ويتشال من مسار البيانات بس.
            val q = File(dir, "quarantine").apply { mkdirs() }
            val dest = File(q, f.name + "." + System.currentTimeMillis())
            val moved = Guard.safe("quarantine", false) { f.renameTo(dest) }
            if (moved) { isolated.add(f.name); ErrLog.log("ISOLATED", "unknown file ${f.name} sha=$sha quarantined to quarantine/") }
            else ErrLog.log("ISOLATED", "unknown file ${f.name} sha=$sha could not be quarantined")
        }
        val cache = HmacManifest.load(File(dir, "data.sums"))
        // V90: a pin whose file this tree does not ship is not damage. Skip it here and everywhere the report is
        // built, so startup stays clean and the six sealed names do not show up as unrecoverable on every launch.
        // 2026-12-21: `NOT_IN_APK` برّه الإصلاح كمان — بصمة لأصل مش جوّه الـAPK مالهاش مصدر تالت.
        val shipped = files.filterKeys { it !in Integrity.EXPECTED_MISSING && it !in Integrity.NOT_IN_APK }
        // 2026-12-06 (قرار الوكيل): المؤجل = مبصوم ومش متشحن. اللوب بيلف على `shipped` اللي V90 شاله منهم،
        // فالفرع بتاع DEFERRED جوه اللوب مش بيوصلهم أبدًا؛ القايمة بتتحسب من `files` مباشرة.
        val deferred = Integrity.EXPECTED_MISSING.filter { it in files }.toList()
        /* 2026-12-11 (fix 4): a .pack is never copied into filesDir any more. Packs.openAsset reads it in place from
           the APK through openFd (mode="assets"); when the platform refuses that, Packs.extract copies it itself and
           checks it against this same pin. The copy made here was up to 95.9 MB of the user's storage and 167 ms of
           the first boot for a file nothing then read from disk. Integrity is not weakened: the container crc and the
           per-entry sha256 manifest are checked where the pack is actually read, on top of the APK signature. */
        val inPlace = shipped.keys.filterTo(HashSet()) { it.endsWith(".pack") || it in IN_PLACE_FROM_APK }
        for ((name, exp) in shipped) {
            if (name in inPlace) { inApk.add(name); packHash[name] = exp.first; continue }
            // V89: الباكات بقت على مسار واحد مع القارئ — filesDir/data (Packs.extract بقى يقرا من هنا).
            // النسخة المُتحقَّقة هي المرجع، وبنمسح أي نسخة قديمة من المسار القديم filesDir/packs مرة واحدة.
            val f = File(dir, name)
            val c = cache[name]
            val light = !force && c != null && c.sha == exp.first && f.isFile && f.length() == c.size && f.lastModified() == c.mtime
            val ok = light || (f.isFile && Guard.safe("check:$name", false) { hashed++; f.length() == exp.second && SafeRead.sha256(f) == exp.first })
            if (ok) { if (name.endsWith(".pack")) packHash[name] = exp.first; continue }
            /* One streaming pass from the asset to the data file (fix 3): hashed while it is copied, so the file is
               never held in memory. 0 = written, 1 = the asset is not there, 2 = the asset does not match the pin,
               3 = the write failed. */
            val res = Guard.safe("write:$name", 3) { restoreStreaming(name, exp.first, exp.second) }
            when (res) {
                0 -> { restored.add(name); ErrLog.log("REPAIR", "restored $name from the original") }
                1, 2 -> {
                    // 2026-12-06: بصمة على ملف بييجي في حزمة المحتوى مش في الشجرة = «مؤجل»، مش «تالف».
                    // V90 بيستثنيهم من `shipped` أصلًا؛ الفرع ده شبكة أمان لو اسم اتضاف للـDEFERRED قبل V90.
                    if (name in ContentBundle.DEFERRED) { ErrLog.log("DEFERRED", "$name ships in the content bundle (" + ContentBundle.DEFERRED.joinToString() + ")") }
                    else if (name in ESSENTIAL) {
                        essentialBad.add(name)
                        SafeMode.enter("ESSENTIAL_PIN_MISMATCH " + name)
                        ErrLog.log("PIN_MISMATCH", "$name: أصل أساسي مخالف لبصمة النسخة — وضع آمن، مفيش قراءة")
                    } else if (res == 2) {
                        served.add(name); pinMismatch.add(name)
                        ErrLog.log("PIN_MISMATCH", "$name: بصمة الأصل مخالفة — يُقرأ من الأصل، والميزة تبان ناقصة")
                    } else {
                        // 2026-12-12 (عدد مقيس مش ثابت): الأصل مش موجود في الـAPK، والنسخة على القرص
                        // هي سبب المحاولة أصلًا (ما طابقتش البصمة) ⇒ مفيش مصدر تالت. ده «غير قابل للإصلاح»
                        // الحقيقي، وبيتعدّ بدل ما الحقل يفضل صفر على طول.
                        sourceMissing.add(name); bad.add(name)
                        ErrLog.log("SOURCE_MISSING", "$name: الأصل مش موجود في الـAPK والنسخة على القرص تالفة — مفيش مصدر تالت")
                    }
                }
                else -> { served.add(name); ErrLog.log("REPAIR", "could not write $name, serving it from the original") }
            }
        }
        // المحور ١: تكافؤ الشرائح للمحتوى الأساسي — على الخلفية، مرة واحدة لكل ملف،
        // ومش على مسار الإقلاع (الملفات بتتكتب في thread daemon بعد ما الإقلاع يخلص).
        val needParity = shipped.keys.filter { it in ESSENTIAL && !Parity.has(dir, it) && File(dir, it).isFile }
        if (needParity.isNotEmpty()) Guard.safe("parity", Unit) {
            Thread {
                for (n in needParity) Guard.safe("parity:$n", Unit) { Parity.write(dir, n, File(dir, n)) }
            }.apply { isDaemon = true }.start()
        }
        Guard.safe("sums", Unit) { HmacManifest.save(File(dir, "data.sums"), shipped.keys.filter { it !in bad && (it !in served || (File(dir, it).isFile && File(dir, it).length() == Integrity.FILES[it]?.second)) }.associateWith { n -> val f = File(dir, n); HmacManifest.Entry(f.length(), f.lastModified(), (shipped[n]?.first ?: "")) }) }
        for ((n, h) in packHash) ErrLog.log("PACKS", "verified $n sha=${h.take(12)} in ${(System.nanoTime() - t0) / 1_000_000}ms")
        report = Report(shipped.size, restored, served, bad, pinMismatch, sourceMissing, essentialBad, isolated, hashed, packHash, deferred, inApk, skippedDirs); inited = true; return report
    }
    /**
     * 2026-12-11 (V115): الفحص العميق له مُنادٍ مسمّى. الفحص الخفيف بيثق في الحجم والوقت من كاش موقّع بـHMAC،
     * فملف اتغيّر بنفس الحجم ونفس وقت التعديل بيعدّي، والفحص الشامل كان بيشوفه ويقوله رقم فاشل **من غير ما يصلّح**.
     * `force` كان موجود في الكود بلا أي نداء، يعني مسار الإصلاح الوحيد مكانش بيشتغل.
     */
    fun deepRepair(ctx: Context, files: Map<String, Pair<String, Long>> = Integrity.FILES): Report = init(ctx, files, force = true)

    /**
     * 2026-12-11 (V115b): الإصلاح عند الكشف — نفس خطوات الإقلاع لملف واحد، وبإثبات: البايتات بتيجي من الأصل،
     * والملف اللي على القرص بيتقرا تاني ويتقارن بالبصمة قبل ما نقول «اتصلح». بينده الفحص الشامل لما يشوف بصمة
     * غلط، فالمسار اللي بيكتشف العيب هو اللي بيصلّحه بدل ما يسجّل رقم فاشل ويسيبه.
     */
    /**
     * الحزم بس: بتتقري من الـAPK في مكانها ومينفعش تتنسخ لـfilesDir.
     * دالة نقية عشان البوابة تتقاس في تست من غير أصول ولا قرص.
     */
    fun refusesToRepair(name: String): Boolean = name.endsWith(".pack")

    fun repairOne(name: String, exp: Pair<String, Long>): Boolean {
        // بوابة صلبة (2026-12-12): أي نداء إصلاح على حزمة بيرجع false قبل ما يلمس أصل أو قرص — صفر بايت مكتوب.
        // الحزمة بتتحقق في مكانها، ونسخها لمساحة المستخدم (~٥٣.٥ ميجا للحزم التلاتة) عيب مش إصلاح.
        if (refusesToRepair(name)) {
            ErrLog.log("REPAIR", "refused to copy a pack into filesDir: " + name)
            return false
        }
        // 2026-12-11: بيمشي على نفس مسار الإقلاع (restoreStreaming) — الأصل بيتقرا ويتحقق منه وهو بيتكتب،
        // فمفيش الملف كله في الرام، والبصمة بتتطابق قبل ما الملف يتحلّ مكان اللي على القرص.
        return when (val rc = restoreStreaming(name, exp.first, exp.second)) {
            0 -> { ErrLog.log("REPAIR", "restored $name from the original (self check)"); true }
            1 -> { ErrLog.log("REPAIR", "could not repair $name: the original asset is not there"); false }
            2 -> { ErrLog.log("REPAIR", "could not repair $name: the original asset does not match the pin"); false }
            else -> { ErrLog.log("REPAIR", "could not write $name from the self check"); false }
        }
    }

    /**
     * إعادة البصمة الكاملة بتحسب كل الملفات: غالية على البطارية. بتستحق بس لما العملية اللي فاتت ما قفلتش نضيف
     * (عطل · مهمة اتقتلت في نصها) — وده بالظبط الوقت اللي ممكن ملف يفضل فيه بنفس الحجم ونفس الوقت.
     * الإقلاع النضيف بيمشي على الفحص الخفيف، والفحص الشامل بيصلّح أي حاجة يشوفها (repairOne).
     */
    fun deepPassNeeded(crashSeen: Boolean, abandonedTasks: Int): Boolean = crashSeen || abandonedTasks > 0

    /**
     * The three asset path variants the tree actually ships, in the same order AssetSource uses:
     * the path itself, "vol/<path>", and "data/" stripped. Pins are keyed by the logical name
     * ("data/asbab.js") while the APK stores it under "vol/data/", so a raw assets.open(name)
     * could never restore those files and reported them as damaged on every launch.
     */
    // 2026-12-11 (قرار الوكيل): vol أولا - نفس ترتيب مسار القراءة الحقيقي.
    private fun assetVariants(name: String): List<String> = AssetPaths.variants(name, preferVol = true)

    /** Open the first variant that exists, or null. Never throws: a missing asset is a fact, not a crash. */
    private fun assetOpen(name: String): java.io.InputStream? {
        val am = assetsRef ?: return null
        for (v in assetVariants(name)) {
            // 2026-12-13: النصوص بتتشحن `.xz` بس (ignoreAssetsPattern في app/build.gradle.kts)،
            // فـ`am.open(v)` بيرجّع «مش موجود» لكل ملف مثبّت ⇒ الاستعادة بتفشل ⇒ تحميل المحتوى بيفشل.
            // AssetIo بيفك الـ`.xz` ويرجّع نفس البايتات اللي البصمات اتحسبت عليها.
            val s = Guard.safe<java.io.InputStream?>("asset:open:$v", null) { AssetIo.open(am, v) }
            if (s != null) return s
        }
        return null
    }

    /**
     * 2026-12-11 (V126): `size` هو المقاس المتوقّع بالظبط، والزيادة بواحد بتخلّي `total != size` دايمًا صحيح،
     * فـ`repairOne` و`verifyServed` كانوا بيرجّعوا «الأصل مش مطابق» لكل ملف تالف — مساري إصلاح بيدّعوا الفشل.
     *
     * Writes the shipped original of a pin into the data folder, streaming it from the asset and hashing as it goes,
     * so the whole file is never in memory. Returns 0 when it was written, 1 when the asset is not there, 2 when the
     * asset does not match the pin, 3 when the write failed.
     *
     * Before (measured on a 36.6 MiB file, the size of the largest asset this tree ships): assetBytes() read the
     * asset into a ByteArray (95.9 MB peak at the largest pin), AtomicIo.write() wrote it, then SafeRead.sha256()
     * read the file back to prove it - 167 ms and a 95.9 MB allocation. This path: 50 ms, no whole-file allocation,
     * one 64 KB buffer. The temp file keeps the atomic publish and the fsync, so a killed process cannot leave a
     * half-written data file behind.
     */
    /**
     * 2026-12-12 (قرار main ٤ + تقسيم المحتوى): أي ملف أصله جوه الـAPK ممنوع يوصّل شاشة «أعد
     * تثبيت التطبيق» — إعادة التثبيت بتجيب نفس الأصل الغلط.
     *
     * التقسيم: المحتوى **الأساسي** لا يُقرأ غير متحقَّق. المستخدم مش هيقدر يفرّق بين نص صحيح
     * ونص متغيّر بحرف، وفي تطبيق قرآن حرف واحد غلط أخطر من التطبيق واقف. غير الأساسي يشتغل
     * من الأصل مع سطر هادي، والميزة المتأثرة تبان ناقصة.
     *
     * القاعدة: لو المستخدم مش هيقدر يكتشف الغلط بنفسه ⇒ ما تشغّلوش. لو هيقدر ⇒ اشتغل وقول.
     */
    /**
     * ملف أساسي = أي ملف نصه بيوصل للمستخدم كلامًا شرعيًا (قرآن · تفسير · حديث · أسماء ·
     * أذكار · أدعية). القاعدة: **لو المستخدم مش هيقدر يكتشف الغلط بنفسه، ما يتشغّلش.**
     * ملفات التنقّل والفهرسة والأصوات والإعدادات مش أساسية لأن الغلط فيها بيبان.
     */
    val ESSENTIAL: Set<String> = setOf(
        // قرآن ومصحف
        "quran.js", "pages.js", "quran_pages.json", "mushaf_pages.pack",
        // حديث
        "had_arbaeen.js", "riyad.js", "HADITH_CODE_MAP.tsv",
        // تفسير وكتب (المتن + الكتالوج اللي بيربط الآية بتفسيرها)
        "oi_new6.pack", "fatawa_plain.pack", "oi_books.json",
        // أسماء وأذكار وأدعية
        "asma.js", "azkar.js", "adhkar_hisn61.json", "dua_jami107.js", "basmala.txt",
        // قصص الأنبياء وحقائق إسلامية بمصادرها
        "content1.js", "content2.js", "content3.js", "facts.json"
    )

    /**
     * 2026-12-12 (سلسلة الإصلاح الرباعية): الأصل جوّه الـAPK نفسه تالف ⇒ التكافؤ الجوّه
     * الـAPK بيعيد بناء الأصل فى الذاكرة، والناتج بيتكتب على القرص ويتحقق بالبصمة الكاملة.
     * `healStream` بيرجّع true بس لو sha256 الكاتب كله == البصمة — مش «الشريحة اتصلحت».
     */
    private fun healFromApkParity(name: String, want: String, size: Long): Boolean {
        val p = assetOpen(Parity.apkParityPath(name)) ?: return false
        val f = File(dir, name)
        val parent = f.parentFile ?: run { p.close(); return false }
        parent.mkdirs()
        val prefix = (if (f.name.length >= 2) f.name else f.name + "_") + "."
        val tmp = try { File.createTempFile(prefix, ".heal", parent) } catch (e: Throwable) { p.close(); return false }
        val ok = try {
            java.io.FileOutputStream(tmp).use { out ->
                Parity.healStream({ assetOpen(name) ?: throw java.io.IOException("no asset") }, p, want, out)
            }
        } catch (e: Throwable) {
            ErrLog.log("ERR", "apk-parity " + name + " " + e.javaClass.simpleName); false
        } finally { p.close() }
        if (!ok) { tmp.delete(); return false }
        return try {
            java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            ErrLog.log("HEAL", "HEALED_FROM=apk_parity " + name)
            true
        } catch (e: Throwable) { tmp.delete(); false }
    }

    private fun restoreStreaming(name: String, want: String, size: Long): Int {
        val s = assetOpen(name) ?: run {
            if (Parity.heal(dir, name, File(dir, name), want, size)) { ErrLog.log("HEAL", "HEALED_FROM=disk_parity " + name); return 0 }
            return 1
        }
        val f = File(dir, name)
        val parent = f.parentFile ?: return 3
        parent.mkdirs()
        if (f.isDirectory) f.deleteRecursively()
        val prefix = (if (f.name.length >= 2) f.name else f.name + "_") + "."
        // 2026-12-11 (V126): إنشاء المؤقت برّه الـtry الكبير كان بيرمي استثناء من `repairOne` (اللي عقدها
        // ترجّع Boolean) لما المجلد مش قابل للكتابة، بدل ما ترجّع «مقدرتش أكتب». بقى له مسار فشل صريح.
        val tmp = try { File.createTempFile(prefix, ".restore", parent) } catch (e: Throwable) {
            ErrLog.log("ERR", "restore " + name + " " + e.javaClass.simpleName); return 3
        }
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            java.io.FileOutputStream(tmp).use { out ->
                s.use { ins ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n); out.write(buf, 0, n); total += n
                        // Longer than the pin cannot match it: stop reading instead of copying an unbounded asset.
                        if (total > size) break
                    }
                }
                out.flush(); out.fd.sync()
            }
            if (total != size) {
                tmp.delete()
                // المحور ١ + ٢: الأصل غلط ⇒ تكافؤ الـAPK يعيد بناء الأصل، وبعده تكافؤ القرص.
                if (healFromApkParity(name, want, size)) return 0
                if (Parity.heal(dir, name, f, want, size)) { ErrLog.log("HEAL", "HEALED_FROM=disk_parity " + name); return 0 }
                return 2
            }
            if (hexOf(md.digest()) != want) {
                tmp.delete()
                if (healFromApkParity(name, want, size)) return 0
                if (Parity.heal(dir, name, f, want, size)) { ErrLog.log("HEAL", "HEALED_FROM=disk_parity " + name); return 0 }
                return 2
            }
            java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            ErrLog.log("HEAL", "HEALED_FROM=apk_original " + name)
            return 0
        } catch (e: Throwable) { tmp.delete(); ErrLog.log("ERR", "restore " + name + " " + e.javaClass.simpleName); return 3 }
    }

    /** A data file is read only when its size is known to be sane: the check runs on the length, before the read,
     *  so a file that grew or was replaced by something huge cannot be pulled into memory first. */
    const val MAX_DATA_BYTES = 32L * 1024 * 1024
    private fun checkedText(f: File): String {
        val n = f.length()
        if (n > MAX_DATA_BYTES) throw java.io.IOException("${f.name} is $n bytes, over the $MAX_DATA_BYTES limit")
        return checkedText(f.reader())
    }

    /** Same limit for a stream that has no length: it stops reading the moment the budget is gone. */
    private fun checkedText(r: java.io.Reader): String = r.use { rd ->
        val sb = StringBuilder(); val buf = CharArray(1 shl 16); var total = 0L
        while (true) {
            val n = rd.read(buf); if (n < 0) break
            total += n
            if (total > MAX_DATA_BYTES) throw java.io.IOException("data file over the $MAX_DATA_BYTES byte limit")
            sb.append(buf, 0, n)
        }
        sb.toString()
    }

    private val verifiedNow: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun verifyServed(name: String) {
        if (name in verifiedNow) return
        // 2026-12-14: كان بيسأل FILES بس، فالـ١٬٠٤٣ ملف المثبتين في HADITH_FILES/VOL_FILES كانوا بيتخدموا
        // ويتصلحوا من غير أي فحص. المقيس: ١٩٨ ⇒ ١٬٢٤١ ملف بيوصلهم المسار ده.
        val exp = Integrity.pin(name) ?: return          // غير مثبّت: مفيش بصمة نقارن بيها
        val f = File(dir, name)
        if (f.isFile && Guard.safe("serve:$name", false) { SafeRead.sha256(f) == exp.first }) { verifiedNow.add(name); return }
        val rc = restoreStreaming(name, exp.first, exp.second)
        if (rc != 0) {
            ErrLog.log("FATAL", "$name: served copy is not the original and the original cannot be restored (rc=$rc)")
            throw java.io.IOException("$name failed verification and cannot be restored")
        }
        verifiedNow.add(name)
        ErrLog.log("REPAIR", "$name did not match its pin when read — restored from the original")
    }

    fun read(name: String): String {
        // 2026-12-14: المحقون الأول — نفس الملف المشحون، بلا `dir` وبلا AssetManager (قياس JVM بلا `Context`).
        injected?.let { m -> m[name]?.let { return it } }
        val t = if (name in report.servedFromOriginal) checkedText((assetOpen(name) ?: error("assets unavailable for $name")).bufferedReader()) else { verifyServed(name); checkedText(File(dir, name)) }
        // No schema is not the same as corrupt: a file outside the schema list is read as it is, once logged by name.
        if (SchemaGuard.policy(name) == SchemaGuard.Policy.PASS_UNVALIDATED) {
            if (SchemaGuard.unvalidated.add(name)) ErrLog.log("SCHEMA", "no schema for '$name' — read without validation")
            return t
        }
        if (SchemaGuard.validate(name, t)) return t
        ErrLog.log("SCHEMA", "$name does not match its schema, restoring"); val o = SafeRead.text((assetOpen(name) ?: error("assets unavailable for $name")).bufferedReader())
        if (!SchemaGuard.validate(name, o)) error("original of $name does not match its schema")
        // 2026-12-13: الكتابة دي هي الإصلاح نفسه — لو فشلت، الملف التالف بيرجع في الفتح الجاي بلا أثر.
        if (!Guard.safe("schema-write", false) { AtomicIo.writeText(File(dir, name), o); true }) WriteFaults.fail("schema-restore:" + name)
        return o
    }
    /** read() that returns null instead of throwing, so one damaged file cannot take the whole load down.
     *  The reason is logged here and the caller counts the failure (V80). */
    fun txtG(name: String): String? = try { read(name) } catch (e: Throwable) {
        ErrLog.log("LOAD", "content file failed: " + name + " " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120)); null
    }

    /** One simple line for the user, or null when everything is fine or was repaired silently. */
    /** سطر الحزمة المؤجلة: الإعدادات بس، مش الرئيسية (قرار 2026-12-07 00:36). */
    fun deferredLine(): String? = if (report.deferred.isEmpty()) null
        else "${report.deferred.size} ملفات محتوى كبيرة بتتحمّل مع حزمة المحتوى — النسخة دي تعمل من غيرها."

    fun userLine(): String? = when {
        SafeMode.on -> SafeMode.line()
        report.essentialBad.isNotEmpty() -> "محتوى أساسي مش مطابق لبصمة النسخة (${ar(report.essentialBad.size)}): التطبيق فتح بوضع آمن، ومفيش قراءة منه"
        report.pinMismatch.isNotEmpty() || report.sourceMissing.isNotEmpty() -> "${ar(report.pinMismatch.size + report.sourceMissing.size)} ملف مش مطابق لبصمة النسخة — التطبيق شغال، والميزة المتأثرة ناقصة. شوف فحص شامل"
        report.unrecoverable.isNotEmpty() -> "تعذّر إصلاح ${ar(report.unrecoverable.size)} ملف بيانات، وسيعمل التطبيق بباقي الملفات. أعد تثبيت التطبيق."
        report.restored.isNotEmpty() -> "أُصلح ${ar(report.restored.size)} ملف بيانات تلقائيًا من النسخة الأصلية."
        report.servedFromOriginal.isNotEmpty() -> "تعذّر الكتابة في مساحة التطبيق، تُقرأ ${ar(report.servedFromOriginal.size)} ملفات من النسخة الأصلية."
        // V86: الإعدادات المحفوظة للمواقيت موجودة ومقروءتش — المستخدم لازم يعرف إن الشاشة والمنبه على القاهرة،
        // وده كان بيحصل في صمت. السطر بيظهر في الرئيسية وفي الفحص الذاتي (نفس مسار userLine الموجود).
        PrayerSettings.damaged -> "إعدادات المواقيت المحفوظة تالفة، والتطبيق شغّال بمواقيت القاهرة. اضبط مدينتك من إعدادات الأذان."
        else -> null }
}

/** Derived file: page index built from the source data. Stored with its own checksum line; if damaged it is rebuilt from the source. */
object Derived {
    fun build(): String { val sb = StringBuilder(); for (p in 1..604) { val g = zadcore.Mushaf.page(Data.quran, Data.pages, Data.juz, p); sb.append("${g.p},${g.i0},${g.i1},${g.jz},${g.js}\n") }; return sb.toString() }
    fun wrap(body: String) = sha256Hex(body.toByteArray()) + "\n" + body
    fun valid(txt: String): Boolean { val i = txt.indexOf('\n'); if (i < 0) return false; val body = txt.substring(i + 1); return txt.substring(0, i) == sha256Hex(body.toByteArray()) && body.lines().count { it.isNotEmpty() } == 604 }
    /**
     * المجلد الشارد مكان الملف: الاسترجاع ساب **مجلدًا** باسم `derived_pages.idx` (SelfRepairTest: `deleteRecursively()`
     * بعدها `mkdirs()`)، و`AtomicIo.write` بترفض الهدف اللي مجلد — فالملف عمره ما اتبنى تاني والشاشة تفضل ناقصة.
     *
     * مش `deleteRecursively`: بيتشال **بس** لو مجلد فاضي أو فيه مؤقتات الكتابة الذرّية (`io.*.tmp`) بس — دول
     * بقايا كتابة اتقطعت، مش بيانات. أي ملف تاني جوّه = المجلد مش شارد، والباب يتقفل باسمه بدل ما يتمسح.
     */
    private fun clearStrayDir(f: File): Boolean {
        if (!f.isDirectory) return true
        val left = f.listFiles() ?: return false
        val strays = left.filter { it.isFile && it.name.startsWith("io.") && it.name.endsWith(".tmp") }
        if (strays.size != left.size) return false
        for (s in strays) s.delete()
        return f.delete()
    }

    /** Returns true when the file had to be rebuilt. */
    fun ensure(dir: File): Boolean {
        val f = File(dir, "derived_pages.idx")
        val ok = f.isFile && Guard.safe("derived", false) { valid(SafeRead.text(f)) }
        if (ok) return false
        if (!clearStrayDir(f)) throw IllegalStateException("derived_pages.idx مجلد فيه ملفات — مش شارد، مش هلمسه")
        AtomicIo.writeText(f, wrap(build())); StatusReport.derivedRebuilt++; ErrLog.log("REPAIR", "rebuilt derived_pages.idx from the source"); return true
    }
}

/** The full self-check: 30 cycles of data, pages, search and prayer checks with a numeric result. */
object SelfCheck {
    /** The newest full-check result, so the copy and share buttons always hand out the same report. */
    /** Compose state so a screen showing the last result repaints when a newer check finishes elsewhere. */
    private val lastState = androidx.compose.runtime.mutableStateOf<Result?>(null)
    /** Same rule as the load path: a Compose state written from a plain thread needs its own snapshot,
     *  otherwise the write throws and the reader invalidates forever (the full-check screen never settles). */
    private fun snapSet(block: () -> Unit) {
        try { androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { block() } } catch (t: Throwable) { block() }
    }

    var last: Result?
        get() = lastState.value
        set(v) { snapSet { lastState.value = v } }
    class Result(val cycles: Int, val passedCycles: Int, val checks: Int, val failed: Int, val ms: Long, val firstFailures: List<String>, val byName: Map<String, Int> = emptyMap(), val failedByName: Map<String, Int> = emptyMap(), val contentFailed: Int = failed, val envChecks: Int = 0, val selfChecks: Int = 0, val repaired: Int = 0,
        /** عدد الحزم اللي بتتحقق في مكانها في الـAPK — من غير نسخ على جهاز المستخدم. */ val packs: Int = 0,
        val cancelled: Boolean = false,
        val done: Int = cycles,
        /** فحوص القرص اللي ماقدرتش تشتغل لأن `DataStore.dir` لسه ما اتظبطش — «لم تُقس»، مش «فشلت». */
        val unmeasured: List<String> = emptyList()) {
        /** The reader's score: the environment checks and the seeded self-test states are shown on their own line
         *  and never subtracted here. A check that feeds the checker a broken input to prove it refuses it measures
         *  the checker, not the app: counted in the score it was 60 free passes in a 30-cycle run (V117). */
        val contentChecks: Int get() = checks - envChecks - selfChecks
        val score: Double get() = if (contentChecks <= 0) 0.0 else (contentChecks - contentFailed) * 100.0 / contentChecks
    }

    /** Checks that ask the platform, not the content. A debug JVM cannot pass them and a signed release device must,
     *  so they are reported on their own line ("not measured here") and never counted against the reader's score. */
    val ENV_CHECKS = setOf("signature", "sec_signature_scheme", "sec_keys_sealed", "pack_key", "sec_debuggable",
        "sec_exported", "sec_allow_backup", "perm_declared", "sec_storage_clean", "speed_open_small", "keys_readonly")

    /** Checks that feed the checker a broken state to prove it refuses it. They must pass, and they must not be
     *  counted as the app's own checks: they measure the checker, not the shipped tree (V117). */
    val SELF_CHECKS = setOf("pack_key_seed_no_key", "pack_key_seed_no_pack")

    /** The eight axes the report is grouped by (AXES below has 8). Derived from the check name, never typed twice. */
    val AXES = listOf("محتوى", "تشفير", "سلامة", "سرعة", "صلاحيات", "توقيع", "أمان", "بطارية")
    fun axisOf(name: String): String = when {
        name.startsWith("bat_") -> "بطارية"
        name.startsWith("perm_") -> "صلاحيات"
        name.startsWith("signature") -> "توقيع"
        name.startsWith("sec_") -> "أمان"
        name.startsWith("speed_") -> "سرعة"
        name.startsWith("crypto") || name.startsWith("pack_") -> "تشفير"
        name.startsWith("sha:") || name.startsWith("schema:") || name == "not_safe_mode" -> "سلامة"
        else -> "محتوى"
    }

    /** القارئ المسؤول عن حزمة معيّنة، أو null لو الحزمة غير معروفة أو غير مفتوحة. */
    private fun packReader(name: String): Any? = when (name) {
        "oi_new6.pack" -> BookPack.newReader
        "fatawa_plain.pack" -> BookPack.fatawaReader
        // zad_corpus.pack no longer shipped (2026-12-21)
        "zad_corpus.pack" -> BookPack.corpusReader
        else -> null
    }

    /**
     * خطّافات للمحرّكات اللى بتشغّل الفحص: تقدّم كل دورة · إصلاح · فشل · إيقاف.
     * 2026-12-12 (المحور ٢ + زر «الإصلاح المعزّز»): `RepairPass` محتاج يعرف الدورة والملف
     * اللى اتصلح والإيقاف — من غير ما يكرر أى فحص موجود هنا.
     */
    class Hooks(
        val onCycle: ((Int) -> Unit)? = null,
        val onRepair: ((String, Int) -> Unit)? = null,
        val onIssue: ((String, Int) -> Unit)? = null,
        val stop: (() -> Boolean)? = null,
        val onCheck: ((String, Boolean) -> Unit)? = null,
    )

    fun run(cycles: Int = 30, ctx: android.content.Context? = null, hooks: Hooks? = null): Result {
        val t0 = System.nanoTime(); var checks = 0; var failed = 0; var passed = 0; var contentFails = 0; var envChecks = 0; var selfChecks = 0; var repairedNow = 0
        val fails = ArrayList<String>()
        val byName = HashMap<String, Int>(); val failedByName = HashMap<String, Int>()
        /* أسماء الفحوص اللي محتاجة قرص وما اتنفذتش — بتتسجل «لم تُقس» بدل ما تختفى من غير أثر. */
        val unmeasured = ArrayList<String>()
        fun chk(name: String, ok: Boolean) { checks++; byName[name] = (byName[name] ?: 0) + 1
            hooks?.onCheck?.invoke(name, ok)
            if (name in ENV_CHECKS) envChecks++
            if (name in SELF_CHECKS) selfChecks++
            if (!ok) { failed++; failedByName[name] = (failedByName[name] ?: 0) + 1; if (name !in ENV_CHECKS) contentFails++; if (fails.size < 5) fails.add(name) } }
        // The self check measures what this tree ships: the sealed names are pinned but absent here, and counting
        // them would report 12 permanent failures on every run.
        val shipped = Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING && it !in Integrity.NOT_IN_APK }
        // 2026-12-12 (عيب مقيس): الحزم (*.pack) بتتقرا من مكانها في الـAPK ومابينسخهاش على الجهاز
        // (قرار 2026-12-11 في DataStore.init، توفير 95.9 ميجا). الفحص كان بيبصمها من filesDir وهي مش
        // موجودة هناك، فتفشل كلها في أول فحص، وبعدها repairOne ينسخ ~56 ميجا في مساحة المستخدم. بقت برّه
        // حلقة القرص: بتتحقق في مكانها (pack_open + مانيفست الحزمة) وبتتعدّ في سطرها في التقرير.
        val packNames = shipped.keys.filter { it.endsWith(".pack") }
        val diskNames = shipped.keys.filter { !it.endsWith(".pack") }
        // 2026-12-12: اللى اتصلح بيتعاد بصمته كل دورة (الشريحة الدوّارة ممكن ما تشملهوش)،
        // واللى فشل إصلاحه بيتشال من الدورات الجاية — فشل واحد ما يتكررش ١٥٠ مرة.
        val repairedNames = LinkedHashSet<String>()
        val deadNames = HashSet<String>()
        var stoppedEarly = false
        var doneCycles = 0
        for (c in 0 until cycles) {
            if (hooks?.stop?.invoke() == true) { stoppedEarly = true; break }
            doneCycles = c + 1
            val before = contentFails
            // One full hash on the first cycle, then a rotating slice each cycle: the same coverage over 30 cycles at
            // ~1/15 of the cost. 37 files x 30 cycles = 1,110 full hashes was the biggest battery cost on a real phone.
            val allNames = diskNames
            val slice = ((allNames.size + cycles - 1) / cycles).coerceAtLeast(1)
            val live = allNames.filter { it !in deadNames }
            val names = ArrayList<String>()
            if (live.isNotEmpty()) {
                if (c == 0) names.addAll(live)
                else for (i in 0 until slice) names.add(live[(c * slice + i) % live.size])
            }
            for (r in repairedNames) if (r !in names) names.add(r)
            /* 2026-12-22: `SelfCheck.run(ctx = null)` بيوصل لـ`DataStore.dir` قبل `init`، و`dir` lateinit
               فبيرمى `UninitializedPropertyAccessException` بدل ما يفحص. الفحوص دي محتاجة قرص فعلي،
               فلما القرص مش متظبط بتتسجّل «لم تُقس» باسمها — مش بتفشل ومش بترمى. */
            if (!DataStore.isReady()) for (name in names) unmeasured.add("sha:$name")
            else for (name in names) { val exp = shipped.getValue(name); val f = java.io.File(DataStore.dir, name)
                val ok = Guard.safe("sc:sha:$name", false) { SafeRead.sha256(f) == exp.first }
                chk("sha:$name", ok)
                // 2026-12-11 (V115b): العيب اللي الفحص بيشوفه بيتصلّح هنا. قبل كده كان بيسجّل «فاشل» ويسيبه
                // على القرص لحد إعادة التثبيت، والرقم على الشاشة يقول للمستخدم إن فيه عطل وما فيش حاجة بتعمله.
                if (!ok) {
                    val fixed = Guard.safe("sc:fix:$name", false) { DataStore.repairOne(name, exp) }
                    if (fixed) { repairedNow++; repairedNames.add(name); hooks?.onRepair?.invoke(name, c) }
                    else { deadNames.add(name); hooks?.onIssue?.invoke(name, c) }
                }
            }
            chk("crypto_roundtrip", Guard.safe("sc:crypto_roundtrip", false) { val p = "check$c".toByteArray(); (KeyHolder.keys.decrypt(KeyHolder.keys.encrypt(p)) ?: ByteArray(0)).contentEquals(p) })
            chk("keys_readonly", !KeyHolder.readOnly)
            chk("not_safe_mode", !SafeMode.on)
            chk("pin_mismatch", DataStore.report.pinMismatch.isEmpty() && DataStore.report.sourceMissing.isEmpty() && DataStore.report.essentialBad.isEmpty())
            // المحور ١: كل ملف أساسي لازم يكون عنده تكافؤ. الناقص بند أحمر، مش سطر مخفي.
            if (DataStore.isReady()) chk("parity_ok", Parity.covered(DataStore.dir).size == DataStore.ESSENTIAL.size)
            else unmeasured.add("parity_ok")
            /* الحزم ملفات ثنائية: قراءتها كنص JSON تفشل دايمًا (schema:zadlib_apk.pack). تُفحص بأنها مفتوحة
               وبصمتها مطابقة (sha:$name فوق)، والـJSON يُفحص للملفات النصية وحده. */
            if (c == 0) for ((name, _) in shipped) {
                if (name.endsWith(".pack")) chk("pack_open:$name", Guard.safe("sc:pack_open:$name", false) { packReader(name) != null })
                else if (DataStore.isReady()) chk("schema:$name", Guard.safe("sc:schema:$name", false) { SchemaGuard.validate(name, SafeRead.text(java.io.File(DataStore.dir, name))) })
                else unmeasured.add("schema:$name")
            }
            // Every one of these reads Data, which throws when a data file failed to load: guarded one by one so a
            // single unloaded file fails one item instead of aborting the whole check.
            chk("quran114", Guard.safe("sc:quran114", false) { Data.quran.size == 114 })
            chk("ayat6236", Guard.safe("sc:ayat6236", false) { Data.quran.sumOf { it.verses.size } == 6236 })
            chk("riyad", Guard.safe("sc:riyad", false) { (Data.riyad["chapters"] as List<*>).size == 471 && (Data.riyad["hadiths"] as List<*>).size == 1896 })
            chk("cities58", Guard.safe("sc:cities58", false) { Data.cities.size == 58 }); chk("content10", Guard.safe("sc:content10", false) { Data.content.size == 10 }); chk("asma99", Guard.safe("sc:asma99", false) { Data.asma.size == 99 })
            var cover = 0; var prevEnd = 0; var contiguous = true
            val pagesOk = Guard.safe("sc:run", false) {
                for (p in 1..604) { val g = zadcore.Mushaf.page(Data.quran, Data.pages, Data.juz, p); if (g.i0 != prevEnd) contiguous = false; cover += g.i1 - g.i0; prevEnd = g.i1 }
                true
            }
            chk("pages_contiguous", pagesOk && contiguous); chk("pages_cover6236", pagesOk && cover == 6236)
            chk("search_all", Guard.safe("sc:search_all", false) { zadcore.QTools.filter(Data.quran, "").size == 114 }); chk("search_al95", Guard.safe("sc:search_al95", false) { zadcore.QTools.filter(Data.quran, "\u0627\u0644").size == 95 })
            chk("search_num", Guard.safe("sc:search_num", false) { zadcore.QTools.filter(Data.quran, "2") == listOf(2) })
            val cal = java.util.Calendar.getInstance(); cal.add(java.util.Calendar.DAY_OF_YEAR, c * 12)
            val t = zadcore.PrayerCalc.computeTimes(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH), 30.0444, 31.2357, 2.0, "egypt")
            val ks = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha"); val vs = ks.map { t[it] ?: 0.0 }
            chk("prayer_order", vs.zipWithNext().all { (a, b) -> a < b } && vs.all { it.isFinite() })
            if (ctx != null) {
                chk("signature", Guard.safe("sc:signature", false) {
                    val a = SignatureGuard.actual(ctx)
                    a != null && java.security.MessageDigest.isEqual(
                        a.lowercase().toByteArray(Charsets.US_ASCII),
                        SignatureGuard.EXPECTED_CERT_SHA256.lowercase().toByteArray(Charsets.US_ASCII))
                })
                chk("perm_declared", Guard.safe("sc:perm_declared", false) {
                    @Suppress("DEPRECATION") val pi = ctx.packageManager.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
                    val got = (pi.requestedPermissions ?: emptyArray()).map { it.substringAfterLast('.') }.toSet()
                    // 2026-12-11 (قرار الوكيل): المقارنة بقت على المصدر الواحد AppPermissions — كانت مجموعة
                    // مكتوبة بالإيد هنا (٣) والمانيفست بقى ٤ لما USE_EXACT_ALARM اتضافت، فالفحص كان بيفشل
                    // على صلاحية صحيحة. الشرطين دول ما بيوكدّبوش لو النظام شال صلاحية بـmaxSdkVersion
                    // (SCHEDULE_EXACT_ALARM على ١٣+): «مفيش حاجة غير معلنة» + «المهم موجود».
                    val undeclared = got - AppPermissions.names.toSet()
                    val required = setOf("POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED").all { it in got }
                    undeclared.isEmpty() && required })
                // Structural, not a fixed number: every sealed pack must have a key, and every key must belong to an
                // open sealed pack. Adding or dropping a pack never needs this line edited (V-pack_key).
                val packsById = linkedMapOf(
                    "oi_new6" to BookPack.newReader, "fatawa_plain" to BookPack.fatawaReader,
                    "corpus" to BookPack.corpusReader)
                val openIds = packsById.filter { it.value != null }.keys.toSet()
                val sealedIds = packsById.filter { it.value?.encrypted == true }.keys.toSet()
                val keyIds = KeyRing.ids()
                chk("pack_key", packKeyOk(sealedIds, openIds, keyIds))
                // Seeded states must fail, otherwise the check proves nothing.
                chk("pack_key_seed_no_key", !packKeyOk(sealedIds + "seed_pack", openIds + "seed_pack", keyIds))
                chk("pack_key_seed_no_pack", !packKeyOk(sealedIds, openIds, keyIds + "seed_orphan"))
                // A build that opened its own packs must have them sealed. A test that assigns plaintext readers by hand is
                // not a shipped build, so PackNames.ready is the discriminator, not the reader being non-null.
                chk("pack_encrypted", !PackNames.ready || listOf(BookPack.newReader, BookPack.fatawaReader).all { it == null || it.encrypted })
                val t0 = System.nanoTime()
                val one = Guard.safe<ByteArray?>("sc", null) { (BookPack.newReader ?: BookPack.fatawaReader)?.let { r -> r.paths.minByOrNull { r.length(it) }?.let { r.readAll(it) } } }
                val openMs = (System.nanoTime() - t0) / 1_000_000
                chk("speed_open_small", one != null && openMs < 1500)
                for (i in SecurityAudit.run(ctx)) chk(i.name, i.ok)
                for (i in BatteryAudit.run(ctx)) chk(i.name, i.ok)
            }
            hooks?.onCycle?.invoke(c)
            if (contentFails == before) passed++
        }
        val out = Result(cycles, passed, checks, failed, (System.nanoTime() - t0) / 1_000_000, fails, byName, failedByName, contentFails, envChecks, selfChecks, repairedNow, packNames.size, stoppedEarly, doneCycles, unmeasured)
        // V112: run() بيتنادى من خيط IO (زرار «فحص شامل») ومن Thread (فحص الإقلاع)، و`last` حالة Compose.
        // الكتابة العارية من خيط تانى هى نفس عيلة V111 ⇒ القارئ بيلاقى حالة اتعملت بعد لقطته.
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { last = out }
        return out
    }
}

/** True when the key set and the open packs agree: sealed packs all have a key, and no key is orphaned.
 *  Pure so the two seeded states can be proven to fail without touching a real pack. */
fun packKeyOk(sealed: Set<String>, open: Set<String>, keys: Set<String>): Boolean =
    sealed.all { it in keys } && keys.all { it in open && it in sealed }

fun packKeyState(): Triple<Set<String>, Set<String>, Set<String>> {
    val byId = linkedMapOf(
        "oi_new6" to BookPack.newReader, "fatawa_plain" to BookPack.fatawaReader,
        "corpus" to BookPack.corpusReader)
    val open = byId.filter { it.value != null }.keys
    val sealed = byId.filter { it.value?.encrypted == true }.keys
    return Triple(sealed, open, KeyRing.ids())
}

/** Level 2: counts the screens that were replaced by the safe fallback. */
object Startup {
    /** 2026-12-11 (fix 6): the 30-cycle self-check no longer runs on every boot. It is a proof the user can ask for
     *  (the self-check screen runs it with SelfCheck.run(SELF_CHECK_CYCLES, ctx) = دورة واحدة); running it at every launch spent that cost on every
     *  user to produce a number nothing blocks on, and it competed with the content load for the same thread pool.
     *  A build that wants the old behaviour sets this back to true. */
    var auto = false
}

/** The content count the app itself reports (filled once packs are open; the number is derived, never typed). */
object ContentCount {
    @Volatile var line: String? = null
    fun refresh(ctx: android.content.Context) { Guard.safe("content-count", Unit) { line = ContentCheck.line(ContentCheck.count(ctx)) } }
}
object ScreenGuard {
    var protectedCount = 0
    var opens = 0
    /** شاشات وقع جسمها على السطر البديل بدل ما التطبيق يقفل (2026-12-07). */
    var bodiesProtected = 0
    val fallen: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())
}

/**
 * الحاجز الوحيد اللي كل شاشة بتعدي عليه (2026-12-07).
 * قبل كده الـprobe كان محمي جوّه MainActivity والجسم ما كانش محمي خالص: شاشة جسمها بيرمي
 * كانت بتقفل العملية، وما كانش فيه مكان واحد يتقاس منه التغطية أو تتحرس منه بوابة.
 */
object ScreenBarrier {
    /** يفتح شاشة: الـprobe جوّه الحاجز. false = الشاشة اتبدلت بالسطر البديل. */
    fun open(id: String, probe: () -> Unit): Boolean {
        val ok = Guard.safe("open:" + id, false) { probe(); true }
        ScreenGuard.opens++
        if (!ok) ScreenGuard.protectedCount++
        return ok
    }

    /** يسجل وقوع جسم شاشة: سطر واحد لكل شاشة، عشان إعادة الرسم ما تغرقش السجل. */
    fun bodyFailed(id: String, t: Throwable) {
        if (ScreenGuard.fallen.add(id)) ErrLog.log("ERR", "render:" + id + " " + t.javaClass.simpleName + ": " + (t.message ?: "").take(160))
        ScreenGuard.bodiesProtected++
    }
}

/** Level 7: one readable status text for Settings. */
object StatusReport {
    /** One plain-text report: the same string the copy and share buttons hand out. Offline, no network. */
    fun fullReport(r: SelfCheck.Result?): String {
        val sb = StringBuilder()
        sb.append("تقرير الفحص الشامل — زاد المسلم\n")
        sb.append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())).append('\n')
        if (r == null) { sb.append("لم يكتمل أي فحص بعد\n") } else {
            sb.append("الدورات: ").append(r.passedCycles).append(" ناجحة من ").append(r.cycles).append('\n')
            sb.append("الفحوص: ").append(r.checks).append(" • فاشلة: ").append(r.failed)
              .append(" • الزمن: ").append(r.ms).append(" مللي ثانية • النتيجة: ")
              .append("%.1f".format(java.util.Locale.US, r.score)).append("%\n")
            for (a in SelfCheck.AXES) {
                val all = r.byName.filterKeys { SelfCheck.axisOf(it) == a }.values.sum()
                val bad = r.failedByName.filterKeys { SelfCheck.axisOf(it) == a }.values.sum()
                sb.append("  ").append(a).append(": ").append(all - bad).append('/').append(all).append(" سليم\n")
            }
            if (r.packs > 0) sb.append("  حزم بتتحقق في مكانها: ").append(r.packs).append(" (من غير نسخ على الجهاز)\n")
            if (r.repaired > 0) sb.append("  أُصلح تلقائيًا أثناء الفحص: ").append(r.repaired).append(" ملف\n")
            // 2026-12-13: عدد الكتابات اللي فشلت في الجلسة دي — الرقم اللي بيقول إن الحفظ مش مضمون.
            sb.append(WriteFaults.line()).append('\n')
            // 2026-12-14: عدّاد القراءات الفاشلة في التقرير المصدّر جنب عدّاد الكتابات.
            sb.append(ReadFail.line()).append('\n')
            if (r.firstFailures.isNotEmpty()) sb.append("أول الفشل: ").append(r.firstFailures.joinToString("، ")).append('\n')
        }
        sb.append("  بطارية: ").append(AlarmPlan.rows.size).append(" منبّه • ")
          .append("%.3f".format(java.util.Locale.US, AlarmPlan.perDay)).append(" منبّه/يوم • السقف ")
          .append("%.0f".format(java.util.Locale.US, AlarmPlan.cap)).append(" • ")
          .append(if (AlarmScheduler.DOZE_SAFE) "Doze-safe" else "غير آمن في الخمول").append('\n')
        sb.append("  استهلاك البطارية الحقيقي: غير مقيس — يحتاج جهازًا. المقياس هنا عدد المنبّهات وقواعد المصدر فقط.\n")
        sb.append("---\n").append(text()).append('\n')
        sb.append("وضع الأمان: ").append(if (SafeMode.on) "مفعّل" else "غير مفعّل")
        sb.append(" • مفاتيح الحزم: ").append(KeyRing.count).append(" (").append(KeyRing.state).append(")\n")
        return sb.toString()
    }

    @Volatile var startup: SelfCheck.Result? = null
    @Volatile var generation = 0
    var derivedRebuilt = 0
    fun text(): String {
        val r = DataStore.report; val s = startup
        // 2026-12-12: رقم «غير قابلة للإصلاح» بقى بيتزوّد فعلًا في init، وقبل أي فحص السطر بيقول إن
        // مفيش أرقام — «٠» قبل القياس كانت بتتقري نتيجة.
        val filesLine = if (!DataStore.isReady()) "الملفات: لسه ما اتفحصتش — مفيش أرقام"
            else "الملفات: ${r.checked} مفحوصة • ${r.restored.size} مُصلَحة • ${r.servedFromOriginal.size} من النسخة الأصلية • ${r.inApk.size} تُقرأ من داخل التطبيق • ${r.unrecoverable.size} غير قابلة للإصلاح • ${r.deferred.size} مؤجلة (حزمة المحتوى)"
        return filesLine + "\n" +
            "المشتقات المُعاد بناؤها: $derivedRebuilt\n" +
            (if (r.skippedDirs.isEmpty()) "" else "مجلدات متخطّاة في مسح الملفات الغريبة: ${r.skippedDirs.size} (${r.skippedDirs.joinToString("، ")}) — الملفات جوّاها مش متفحصة\n") +
            "الشاشات: ${ScreenGuard.opens} فُتحت • ${ScreenGuard.protectedCount} حُميت\n" +
            (ContentCount.line?.let { it + "\n" } ?: "") +
            "فحص التشغيل: " + (if (s == null) "لم يكتمل بعد" else "${s.passedCycles} من ${s.cycles} دورة • ${s.checks} فحصًا • ${s.failed} فاشل • نتيجة الأمان ${"%.1f".format(java.util.Locale.US, s.score)}٪") + "\n" +
            "سجل الأخطاء: ${synchronized(ErrLog.memory) { ErrLog.memory.size }} سطر • البطيء: ${synchronized(ErrLog.memory) { ErrLog.memory.count { it.contains(" SLOW ") } }}"
    }
}

/**
 * 2026-12-11 (V128): بصمات محتوى الحديث — تحقق بلا نسخ وبلا ذاكرة تقيلة.
 *
 * الملفات دي مشحونة في الأصول وبتتقرا من مكانها. التحقق منها بيحصل أول مرة يُفتح المجلد: الستريم بيتقرا في
 * بافر ٦٤ كيلو، البصمة بتتحسب وهو بيتقرا، مفيش `String` ومفيش كتابة على القرص. النتيجة بتتخزّن هنا لعمر
 * العملية، فالتكلفة مرة واحدة لكل مجلد (أكبر مجلد 7,499,780 بايت).
 *
 * ليه أصلًا: توقيع الـAPK بيحمي من التلاعب في الملف المُنزَّل، مش من نسخة اتغيّرت على القرص بعد التثبيت.
 * اللي بيتحقق هنا هو إن البايتات اللي التطبيق بيقراها هي نفسها اللي اتبصمت وقت البناء.
 */
object AssetPins {
    /** OK = مطابق أو غير مثبّت · MISSING = الأصل مش موجود · MISMATCH = موجود ومش مطابق. */
    enum class State { OK, MISSING, MISMATCH }

    private val verified: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    /** ينسى نتيجة ملف واحد، فالتحقق اللي بعده يعيد البصمة من الأول (زرار «أصلح»). */
    fun forget(name: String) { verified.remove(name) }

    fun state(ctx: android.content.Context, name: String, again: Boolean = false): State {
        val exp = Integrity.HADITH_FILES[name] ?: return State.OK   // غير مثبّت: مفيش بصمة نقارن بيها
        if (!again && name in verified) return State.OK
        var opened: java.io.InputStream? = null
        for (v in AssetPaths.variants(name, preferVol = true)) {
            opened = Guard.safe<java.io.InputStream?>("pin:open:$v", null) { AssetIo.open(ctx, v) }
            if (opened != null) break
        }
        val ins = opened ?: return State.MISSING
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            ins.use { s ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = s.read(buf); if (n < 0) break
                    total += n
                    // أطول من البصمة ما يطابقهاش: وقف بدل ما تقرا أصل غير محدود.
                    if (total > exp.second) return State.MISMATCH
                    md.update(buf, 0, n)
                }
            }
        } catch (e: Exception) {
            ErrLog.log("PIN", "read failed: " + name + " " + e.javaClass.simpleName)
            return State.MISMATCH
        }
        if (total != exp.second) return State.MISMATCH
        if (!hexOf(md.digest()).equals(exp.first, ignoreCase = true)) return State.MISMATCH
        verified.add(name)
        return State.OK
    }
}
