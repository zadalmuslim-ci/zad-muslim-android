/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import java.io.File
import android.system.Os

/**
 * Content packs. The APK carries two packs (no permissions needed):
 *  - oi_new6.pack       the six OpenITI books kept out of the corpus,
 *  - fatawa_plain.pack  data/bz, data/bzn, data/bzd and data/bzj (the fatawa volumes, rebuilt from licensed sources).
 * The legacy packs (zadlib_apk, zadlib_vol2, gap252) are retired: their content is served by the OpenITI corpus
 * (one file, ~318 MB of pre-compressed text, which the user imports into the app's own folder so the APK stays
 * small and no storage permission is required) and by the loose assets. Keeping them in the open list made
 * `ready` false on every build that did not carry them, which shut the whole content gate.
 * Readers are opened lazily, once, off the main thread. A pack is read in place from the APK assets when the platform
 * allows random access there (mode="assets"), and otherwise extracted once into filesDir/data, verified against the
 * pin in Integrity, and read from there (mode="extracted"). This comment used to say filesDir/packs, which no longer
 * exists since V89 moved the extracted pack onto the single data path; that stale path is what a test then opened.
 */
object Packs {

    /** The one marker the manifest gate reads, so rewording a message cannot silently disarm the gate. */
    const val PACK_REFUSED_MARKER = "pack refused"

    /** The one place the manifest name is derived from the pack name: extract, open and the tests all use it. */
    internal fun extractedManifestName(name: String): String = name.replace(".pack", ".manifest")
    const val CORPUS = "zad_corpus.pack"

    /** مجلد المجلدات المشحونة جوّه الأصول — نفس المسار اللي `BookPack.assetBytesLoader` بيقرا منه. */
    private const val ASSET_VOLUMES = "vol/data/oi_lz"

    /** الحزم اللي البناء بيشحنها، بالترتيب. **المصدر الوحيد لعددها** — كان مكتوب ٢ بالإيد في تلات مواضع،
     *  وأي حزمة جديدة كانت بتخلّي `mode` غلط وتخلّي تنظيف نسخ filesDir ما يشتغلش. */
    private val SHIPPED_PACKS = listOf("oi_new6.pack", "fatawa_plain.pack")
    // 2026-12-12: zad_core.pack اتشال. كان بيحمل ٥٤ كتاب، ٣٥ منهم بنسخة قديمة من نص في الشجرة
    // و١٩ ملهمش مصدر في الشجرة خالص. الكتب بقت في `assets/vol/data/oi_lz` (٣٩١ ملف) ببصمات
    // مثبتة في Integrity، والشجرة هي المصدر الوحيد. مفيش نسختين لنفس الكتاب.
    /** Decoded-chunk budget for every reader. 32 MB holds four 8 MB chunks and nothing more, so a long reading
     *  session cannot grow the heap without limit; the oldest chunk is dropped first. */
    const val CACHE_BUDGET = 32L shl 20
    /** Extracted packs carry the container version in their name, so an app update never reuses an old plaintext copy. */
    private const val FORMAT = PackNames.FORMAT
    /** Where the packs were opened from: "assets" (read in place, install = APK size) or "extracted" (copied to
     *  filesDir first, install = APK + extracted bytes). Never guess this at runtime; it is measured per pack. */
    @Volatile var mode = "unknown"; private set
    /** The last init step reached. A blocked first run must be nameable instead of a silent 60 s wait. */
    @Volatile var step = "none"; private set
    /** Stored in [PackNames] so the repair layer can read it without importing this file (the two used to import
     *  each other). The getter/setter keep the same API for every existing reader. */
    var ready: Boolean
        get() = PackNames.ready
        set(value) { PackNames.publish(value) }
    @Volatile var corpusReady = false
    @Volatile var error: String? = null

    fun corpusFile(ctx: Context) = File(ctx.filesDir, CORPUS)

    /** فشل الباك بيتفرز بنوعه: السجل بيسمّي النوع، والشاشة بتاخد سطر [PackFault]، ومفيش بلاغ «بحث بنك». */
    private fun <T> packTry(f: () -> T?): T? = try { f() } catch (e: Exception) {
        val line = PackFault.of(e)
        if (line == null) ErrLog.log("PACKS", "unexpected: " + e.javaClass.simpleName + ": " + e.message) else {
            val keys = if (e is zpk.ZpkNoKeyException) " (keys: " + KeyRing.state + ")" else ""
            ErrLog.log("PACKS", PackFault.tag(e) + ": " + e.message + keys)
            error = line
        }
        null
    }

    private fun extract(ctx: Context, name: String): File? = packTry {
        // V89: مسار واحد مع DataStore — النسخة المُتحقَّقة في filesDir/data هي المرجع، ومفيش نسخة تانية في filesDir/packs.
        if (!DataStore.isReady()) DataStore.init(ctx)
        val dir = DataStore.dir.also { it.mkdirs() }
        val f = File(dir, name)
        val man = File(dir, "$name.$FORMAT.manifest")
        // "bigger than zero bytes" is not a check: a truncated copy stays forever and the pack is then closed for good.
        // The extracted file must match the sha256 this build pins; a mismatch is deleted and extracted again (V76).
        val want = Integrity.FILES[name]?.first
        // 2026-12-11 (F13): «مفيش بصمة» بقت عمرها ما تبقى «موثوق». البصمة من البناء، ولو البناء مش مثبّت
        // بيقوم مقامها الـsidecar اللى بيتكتب جنب الملف أول استخراج (PackPin.sidecar). القرار في PackPin.verdict.
        val pinFile = PackPin.sidecar(dir, name)
        fun sidecarSha(): String? = try {
            pinFile.takeIf { it.isFile }?.readText(Charsets.US_ASCII)
        } catch (e: Throwable) {
            // sidecar مش مقروء = مفيش بصمة جانبية ⇒ القرار بيرجع لبصمة البناء، والسبب مسجّل.
            ErrLog.log("PACKS", "sidecar unreadable for " + name + ": " + e.javaClass.simpleName)
            null
        }
        val matches = f.isFile && f.length() > 0 && Guard.safe("sha:$name", false) {
            PackPin.verdict(want, sidecarSha(), SafeRead.sha256(f)) == PackPin.Verdict.ACCEPT
        }
        if (matches && man.isFile) return@packTry f
        if (f.isFile && !matches) { ErrLog.log("PACKS", "extracted $name does not match its pin — extracting again"); f.delete() }
        dir.listFiles()?.forEach { old -> if (old.name.startsWith(name) && old.name != f.name && old.name != man.name && old.name != pinFile.name) old.delete() }
        AssetIo.open(ctx, name).use { i -> f.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
        // النسخة اللى لسه مستخرجة تتقاس دلوقتي: مقيسة سليمة ومطابقة، أو تتكتب بصمتها مرة واحدة، أو تترفض وتتمسح.
        val measured = Guard.safe("sha-new:$name", null as String?) { SafeRead.sha256(f) }
        when (PackPin.verdict(want, sidecarSha(), measured)) {
            PackPin.Verdict.ACCEPT -> { }
            PackPin.Verdict.RECORD -> {
                val m = PackPin.normalise(measured)
                if (m == null || !runCatching { AtomicIo.writeText(pinFile, m) }.isSuccess) {
                    ErrLog.log("PACKS", "no pin and no recorded sha for $name — " + PACK_REFUSED_MARKER); error = PackFault.MANIFEST; f.delete(); return@packTry null
                }
                ErrLog.log("PACKS", "no build pin for $name — measured sha recorded beside it")
            }
            PackPin.Verdict.REFUSE -> {
                ErrLog.log("PACKS", "extracted $name does not match its pin after copy — " + PACK_REFUSED_MARKER)
                error = PackFault.MANIFEST; f.delete(); return@packTry null
            }
        }
        val manOk = Guard.safe("man:$name", false) {
            AssetIo.open(ctx, extractedManifestName(name)).use { i -> man.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }; true
        }
        // A manifest that could not be copied used to be swallowed: the pack then opened with no verification at all (V78).
        if (!manOk || !man.isFile) { ErrLog.log("PACKS", "manifest missing for $name — " + PACK_REFUSED_MARKER + ", it will not open unverified"); error = PackFault.MANIFEST; return@packTry null }
        f
    }

    private fun open(f: File?, id: String): zpk.ZpkReader? = if (f == null || !f.isFile) null else packTry {
        val r = zpk.ZpkReader.open(f, CACHE_BUDGET, id, KeyRing.dek(id))
        val m = File(f.parentFile, extractedManifestName(f.name))
        // Fail closed: no manifest, or one that does not parse, means the pack is not verified, and an unverified pack
        // of religious text must not open. The reason is logged and shown, never swallowed into "opened anyway" (V78).
        val parsed = if (m.isFile) Guard.safe("manifest:" + id, null as Map<String, String>?) {
            SafeRead.bytesOrNull(m, SafeRead.MAX_MANIFEST)?.let { zpk.ZpkReader.parseManifest(it.toString(Charsets.US_ASCII)) }
        } else null
        if (parsed == null) { ErrLog.log("PACKS", "no usable manifest for $id — pack not opened"); error = PackFault.MANIFEST; runCatching { r.close() }; return@packTry null }
        r.setManifest(parsed)
        r
    }

    /** Opens every pack. Safe to call more than once; heavy work stays off the main thread. */

    /** سبب عربي واضح لفشل فتح حزمة — «المفتاح مش محمّل» غير «الحزمة تالفة» غير «الختم مش بيتفتح». */
    fun reasonOf(e: Throwable): String = when (e) {
        is zpk.ZpkNoKeyException -> "المفتاح مش محمّل — المحتوى سليم"
        is zpk.ZpkTooLargeException -> "الحزمة فيها كتاب أكبر من ذاكرة الجهاز"
        is zpk.ZpkSealException -> "الختم مش بيتفتح — مفتاح غلط أو حزمة اتغيّرت"
        is zpk.ZpkCorruptException -> "الحزمة تالفة"
        // 2026-12-11: الفرع ده كان بيوري المستخدم **اسم كلاس جافا بالإنجليزي** تحت «الحزمة: ».
        // اسم الكلاس بيتسجل في ErrLog فوق (سطر catch)، فالسطر اللي بيشوفه المستخدم يبقى عربي وبخطوة.
        else -> "مش قادرة تتفتح — اقفل التطبيق وافتحه تاني"
    }

    fun init(ctx: Context) {
        step = "entered"
        if (ready) { step = "already-open"; return }
        synchronized(this) {
            if (ready) return
            val t0 = System.nanoTime()
            fun ms() = (System.nanoTime() - t0) / 1_000_000
            step = "keystore"
            KeyRing.load(ctx)
            ErrLog.log("PACK", "init: keystore ${ms()} ms count=" + KeyRing.count)
            var fromAssets = 0
            fun one(name: String, id: String, set: (zpk.ZpkReader?) -> Unit) {
                step = "open:$name"
                // حزمة واحدة بتفشل ما لازمش تخبّي التانية ولا تسيب السبب مجهول: كل فشل بيتسمّى بنوعه.
                try {
                    val a = openAsset(ctx, name, id)
                    if (a != null) { fromAssets++; set(a) } else set(open(extract(ctx, name), id))
                    // One line per pack: where it came from and how long it took. A slow or blocked step must be nameable.
                    ErrLog.log("PACK", "init: $name ${ms()} ms source=" + (if (a != null) "assets" else "extracted") + " opened=" + (a != null))
                    step = "done:$name"
                } catch (e: Throwable) {
                    error = reasonOf(e)
                    ErrLog.log("PACK", "open failed $name: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120))
                    step = "failed:$name"
                }
            }
            one("oi_new6.pack", "oi_new6") { BookPack.newReader = it }
            one("fatawa_plain.pack", "fatawa_plain") { BookPack.fatawaReader = it }
            // 2026-12-11: العدد كان ٢ مكتوب بالإيد في تلات مواضع. أي حزمة جديدة كانت بتخلّي mode غلط
            // وتخلّي تنظيف نسخ filesDir ما يشتغلش. القايمة دي هي المصدر الوحيد للعدد.
            mode = if (fromAssets == SHIPPED_PACKS.size) "assets" else "extracted:$fromAssets/${SHIPPED_PACKS.size}"
            ErrLog.log("PACK", "pack open mode=" + mode)
            /* 2026-12-11 (fix 4): earlier builds copied each pack into filesDir before reading it. When both packs open
               in place from the APK, that copy is dead weight on the user's storage (up to 95.9 MB), so it goes now.
               It is rebuilt from the APK at any time, and only when the in-place path is what actually opened them. */
            if (fromAssets == SHIPPED_PACKS.size && DataStore.isReady()) {
                for (n in SHIPPED_PACKS) {
                    val f = File(DataStore.dir, n)
                    if (f.isFile) { val kb = f.length() / 1024; val gone = f.delete(); ErrLog.log("PACKS", "stale filesDir copy of $n ($kb KB) removed=$gone") }
                }
            }
            // One place decides where a path comes from; every other reader asks Content instead of opening a pack.
            ContentSources.install(ctx)
            corpusReady = openCorpus(ctx)
            // Only the packs this build ships decide readiness. The retired legacy packs stay null and are never
            // counted: a null reader there used to hold the whole gate shut on every build.
            // 2026-12-12: coreReader مش جزء من الشرط — الباك اللي كان بيغذّيه اتشال، والكتب بتتقرا من
            // الشجرة عبر assetBytesLoader (Books.kt volumeBytes) فالشرط ما يعلّقش التطبيق على حزمة مش موجودة.
            ready = BookPack.newReader != null && BookPack.fatawaReader != null
            // 2026-12-11 (V5): أطول مدخل فى كل حزمة و سقف الجهاز، قبل أى حجز. الفهرس معروف من الفتح،
            // فالسطر ده بيقول للمستخدم مقدّمًا إن فيه كتاب مش هيتفتح على الجهاز ده — بدل OOM عند الضغط.
            var tooLarge = false
            for ((n, r) in listOf("oi_new6.pack" to BookPack.newReader, "fatawa_plain.pack" to BookPack.fatawaReader,
                                  "corpus" to BookPack.corpusReader)) {
                val rr = r ?: continue
                val over = rr.largestEntry > rr.entryLimitBytes()
                if (over) tooLarge = true
                ErrLog.log("PACK", "entry sizes $n largest=" + rr.largestEntry + " limit=" + rr.entryLimitBytes() + " over=" + over)
            }
            if (tooLarge) error = PackFault.TOO_LARGE
            ErrLog.log("PACK", "init: done ${ms()} ms ready=$ready corpus=$corpusReady new=" + (BookPack.newReader != null) + " fatawa=" + (BookPack.fatawaReader != null))
            step = "finished"
            if (!ready) error = "pack open failed"
        }
    }

    /** Opens the imported corpus if the user has already put it in place. */
    /** الختم اللي بيتكتب بعد استيراد ناجح: بصمة الملف وطوله موقّعين بمفتاح الجهاز. غيابه = ملف مستورد مش متحقق منه. */
    fun corpusStamp(ctx: Context) = File(ctx.filesDir, "zad_corpus.verified")

    /** pin المصحف المستورد. داخلى عشان تست التوصيل يقدر يحطه على بصمة ملف صغير. */
    internal var corpusPin: String = CorpusImport.EXPECTED_SHA

    /** نتيجة آخر فحص للكوربس فى العملية دى، مربوطة بـ(الطول، وقت التعديل) عشان ما نعيدش هاش ٣٣٩ ميجا كل نداء. */
    private var corpusVerdictCache: Triple<String?, Long, Long>? = null

    internal fun forgetCorpusVerdict() { corpusVerdictCache = null }

    /**
     * V93: الباك المستورد (zad_corpus.pack) ماكانش بيفتح خالص. open() بيطلب مانيفست جانبي من البناء
     * (zad_corpus.manifest)، والمستخدم بيدخل ملف واحد بس — فالنتيجة كانت «تم النسخ لكن تعذّر فتح الملف»،
     * وCorpusImport.check بعدها بيشوف الملف موجود فما بيعرضش الاستيراد تاني، فتختفي المكتبة كلها بصمت.
     * الحل: الباك المستورد بيتفتح بالبصمة الكاملة للملف (EXPECTED_SHA) اللي اتأكدت وقت الاستيراد ومكتوبة في ختم.
     * من غير ختم، أو لو الطول اتغيّر، الباك مقفول.
     */
    private fun openImportedCorpus(ctx: Context, f: File): zpk.ZpkReader? = orNull {
        val why = corpusVerdict(ctx, f)
        if (why != null) {
            ErrLog.log("PACKS", "imported corpus refused: " + why + " — " + PACK_REFUSED_MARKER)
            error = "corpus unverified: " + why
            return@orNull null
        }
        val r = zpk.ZpkReader.open(f, CACHE_BUDGET, "corpus", KeyRing.dek("corpus"))
        ErrLog.log("PACKS", "imported corpus opened: full-file sha256 equals the pin and the stamp HMAC verifies")
        r
    }

    /**
     * 2026-12-11 (V1/V2): الفتح كان بيقارن ختمًا نصيًا بالطول بس — أى ملف بنفس الطول بيفتح «متحقَّق منه»،
     * والختم نفسه ما كانش موقّع. دلوقتى: التوقيع بيتحقق، وبصمة الملف **كامل** بتتحسب وتتقارن باللى فى الختم
     * وبالـpin. مفيش مسار بيقبل على الطول لوحده.
     * null = الملف مطابق. أى حاجة تانية = سبب الرفض.
     */
    internal fun corpusVerdict(ctx: Context, f: File): String? {
        val c = corpusVerdictCache
        if (c != null && c.second == f.length() && c.third == f.lastModified()) return c.first
        val v = corpusVerdictUncached(ctx, f)
        corpusVerdictCache = Triple(v, f.length(), f.lastModified())
        return v
    }

    /**
     * 2026-12-11: الثقة بالختم الموقّع بدل هاش ٣٣٩ ميجا في كل إقلاع.
     *
     * الختم (`CorpusStamp`) موقّع بـHMAC بمفتاح الجهاز، وفيه بصمة الملف وطوله. لو الملف ما اتغيّرش بعده
     * (`ctime` ≤ وقت كتابة الختم) والختم شايل **بصمة البناء** (`corpusPin` = `CorpusImport.EXPECTED_SHA`)
     * فالثقة بيه بتحفظ نفس الربط اللي الهاش الكامل بيعمله، من غير قراءة الملف كله.
     *
     * الحدود: الثقة دي مشوبة. بتمنع العبث العادي (ملف مستبدل، sidecar مستبدل، ملف أحدث من الختم)،
     * **مش مهاجم بصلاحيات root** — اللي يقدر يكتب في مجلد التطبيق ويعدّل `ctime` يقدر على أي حاجة.
     * مفيش فحص في التطبيق بيمنع ده، والكود ده مش بيدّعي عكسه.
     *
     * أي حالة مش واضحة (ختم غايب، `Os.stat` بيرمي، طول مختلف، بصمة الختم ≠ بصمة البناء) ⇒ **هاش كامل**.
     * الافتراضي الآمن هو الهاش، مش الثقة.
     */
    private fun corpusVerdictUncached(ctx: Context, f: File): String? {
        val stamp = corpusStamp(ctx)
        val text = Guard.safe("corpus-stamp-read", null as String?) { if (stamp.isFile) String(stamp.inputStream().use { readCapped(it, MAX_STAMP_BYTES) }, Charsets.UTF_8) else null }
            ?: return "no stamp"
        val signed = CorpusStamp.authentic(text, KeyHolder.keys::hmac)
        val bound = if (signed) CorpusStamp.binding(text) else null
        if (signed) {
            bound ?: return "stamp unreadable"
            if (bound.second != f.length()) return "length does not match the stamp"
            // st_ctime بالثواني **بلا كسور**: android.system.StructStat مفيهوش st_ctime_nsec (المرجع مش
            // موجود في الـSDK، وأول نسخة من الكود ده استخدمته وكسرت البناء). الدقة الأقل بتتعوّض بهامش
            // ثانية في CorpusFastPath.verdict، مش هنا.
            val ctimeMs = Guard.safe("corpus-ctime", 0L) { Os.stat(f.path).st_ctime * 1000L } ?: 0L
            if (CorpusFastPath.verdict(bound.first, bound.second, stamp.lastModified(), f.length(), ctimeMs, corpusPin)
                == CorpusFastPath.Verdict.TRUST_STAMP) {
                ErrLog.log("PACKS", "corpus accepted on the signed stamp: unchanged since verification, no full hash")
                return null
            }
        }
        val t0 = System.nanoTime()
        val sha = Guard.safe("corpus-sha", null as String?) { SafeRead.sha256(f) } ?: return "corpus unreadable"
        ErrLog.log("PACKS", "corpus hash measured in " + ((System.nanoTime() - t0) / 1_000_000) + " ms")
        if (!signed) {
            // ترقية مرة واحدة: ختم النسخة القديمة (بلا توقيع) بيتقبل **بس** لو بصمة الملف كامل مطابقة للـpin،
            // وبعدها بيتكتب موقّع. من غير ده كل من استورد قبل التحديث كانت مكتبته هتختفى.
            val legacy = CorpusStamp.legacyBinding(text) ?: return "stamp not signed by this device"
            if (!legacy.first.equals(sha, true) || legacy.second != f.length() || !sha.equals(corpusPin, true)) {
                return "stamp not signed by this device"
            }
            if (KeyHolder.persistent) {
                // 2026-12-11 (بوابة AtomicIoTest): عبر AtomicIo، مش كتابة مباشرة — الختم بيتكتب مرة واحدة وهيتقرى كل إقلاع.
                // 2026-12-13: الختم لو ما اتكتبش، الترقية هتتعاد كل إقلاع بلا أثر — الفشل بيتعدّ.
                val upgraded = Guard.safe("corpus-stamp-upgrade", false) {
                    AtomicIo.writeText(stamp, CorpusStamp.seal(sha, f.length(), KeyHolder.keys::hmac)); true
                }
                if (!upgraded) WriteFaults.fail("corpus-stamp")
                else ErrLog.log("PACKS", "legacy corpus stamp upgraded after a full-file hash match")
            }
            return null
        }
        val b = bound ?: return "stamp unreadable"
        if (!b.first.equals(sha, true)) return "hash does not match the stamp"
        if (!sha.equals(corpusPin, true)) return "hash does not match the build pin"
        return null
    }

    /**
     * 2026-12-13 (أمر main): عدد مجلدات المحتوى اللي التطبيق شايفها من غير أي استيراد.
     *
     * الرقم من مصدرين، وبيتاخد الأكبر لأن كل واحد منهم دليل وجود:
     *  · `Integrity.VOL_FILES` — إعلان البناء عن اللي اتشحن (مولّد، مش مكتوب بالإيد).
     *  · سرد `assets/vol/data/oi_lz` فعليًا — دليل إن الملفات موجودة في النسخة اللي في الإيد.
     * فشل السرد بيرجّع -1 («مش عارف»)، مش صفر («مفيش») — والاتنين بيتغطّوا بإعلان البناء.
     */
    @Volatile private var contentVolumes = -1

    internal fun forgetContentVolumes() { contentVolumes = -1 }

    fun contentVolumeCount(ctx: Context): Int {
        val cached = contentVolumes
        if (cached >= 0) return cached
        val declared = Integrity.VOL_FILES.keys.count { it.endsWith(".lzma") && !it.endsWith("_idx.lzma") }
        val listed = Guard.safe("corpus-assets", -1) {
            (ctx.assets.list(ASSET_VOLUMES) ?: emptyArray<String>())
                .count { it.endsWith(".lzma") && !it.endsWith("_idx.lzma") }
        }
        val n = maxOf(declared, listed)
        if (n > 0) contentVolumes = n
        return n
    }

    fun openCorpus(ctx: Context): Boolean {
        val f = corpusFile(ctx)
        val r = (if (f.isFile) (open(f, "corpus") ?: openImportedCorpus(ctx, f)) else null)
            ?: openAsset(ctx, CORPUS, "corpus") ?: return false
        BookPack.corpusReader = r
        return true
    }

    /** A pack that the build stores uncompressed (noCompress "pack") is read straight out of the APK: openFd hands
     *  back a real descriptor into the package, so nothing is ever copied into filesDir and the install size stays
     *  the APK size. Falls back to extraction when a pack is not uncompressed. */
    private fun openAsset(ctx: Context, name: String, id: String): zpk.ZpkReader? = packTry {
        val afd = ctx.assets.openFd(name)
        try {
            val ch = android.os.ParcelFileDescriptor.AutoCloseInputStream(
                android.os.ParcelFileDescriptor.dup(afd.fileDescriptor)
            ).channel
            val r = zpk.ZpkReader(ch, afd.declaredLength, CACHE_BUDGET, afd.startOffset)
            try {
                val key = KeyRing.dek(id)
                if (r.encrypted && key == null) throw zpk.ZpkNoKeyException("no key for pack " + id)
                if (key != null) r.setKey(id, key)
                val manifest = AssetIo.open(ctx, extractedManifestName(name)).use { i ->
                    SafeRead.bytesOrNull(i, SafeRead.MAX_MANIFEST)
                        ?: throw zpk.ZpkManifestException("manifest unreadable: " + id)
                }
                r.setManifest(zpk.ZpkReader.parseManifest(manifest.toString(Charsets.US_ASCII)))
                r
            } catch (e: Throwable) { r.close(); throw e }
        } finally { afd.close() }
    }
}
