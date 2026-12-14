/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import zadcore.ReadFail


import android.content.Context
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import androidx.compose.runtime.snapshots.Snapshot

/** جدول السداسي عشر اللي كاتب `keys.enc` بيقرا منه — حرف صغير، زي ما كان. */
private val HEX: CharArray = "0123456789abcdef".toCharArray()

/** Safe mode: read-only (nothing is written) plus one line for the user. The app keeps running. */
object SafeMode {
    var on = false; val reasons = ArrayList<String>()
    /** مرآة لـ[on] للواجهة: `on` متغيّر عادى مش Compose state، فالشريط ما كانش هيعيد الرسم لوحده. */
    private val ui = androidx.compose.runtime.mutableStateOf(false)
    /** وضع القراءة فقط كما هو للحظة الرسم. */
    val uiOn: Boolean get() = ui.value
    /** ملف الحالة: نص عادى بقصد — الحالة دى بتتولد لما المفتاح نفسه مش موثوق، فمفيش مفتاح نشفّر بيه. */
    private var file: java.io.File? = null
    /** الأسباب اللى اتلقطت فى التشغيل ده وحده — هى اللى بتقرر الحالة تفضل ولا تتشال. */
    private val fresh = ArrayList<String>()

    fun enter(why: String) {
        on = true; ui.value = true
        if (why !in reasons) reasons.add(why)
        if (why !in fresh) fresh.add(why)
        ErrLog.log("SAFEMODE", why)
        persist()
    }

    /**
     * أول الإقلاع: بنقرا الحالة اللى اتسابت من التشغيل اللى فات، وبنثبّت مكان الملف.
     * ما بنمسحش `fresh` هنا: لو فحص اشتغل قبل `attach` فى نفس العملية، سببه لازم يفضل معروف،
     * وإلا `sync()` كان هيشيل وضع أمان اتلقط فعلًا.
     */
    fun attach(f: java.io.File) { file = f; restore() }

    fun restore() {
        val f = file ?: return
        if (reasons.isNotEmpty()) return   // فيه سبب اتلقط قبل الاسترجاع — ما نمسحوش
        val kept = SafeState.decode(Guard.safe("safemode-read", null as String?) { if (f.isFile) String(SafeRead.bytesOrNull(f.inputStream(), SafeRead.MAX_BYTES) ?: ByteArray(0), Charsets.UTF_8) else null })
        if (kept.isNotEmpty()) { on = true; ui.value = true; reasons.clear(); reasons.addAll(kept) }
    }

    /**
     * بعد فحوص الإقلاع: الحالة بتفضل لو نفس السبب لسه بيتلقط، وبتتشال لو مفيش سبب جديد.
     * بيرجّع true لو الوضع الآمن لسه شغال.
     */
    fun sync(): Boolean {
        val now = fresh.toList()
        if (!SafeState.keeps(now)) { reset(); return false }
        reasons.clear(); reasons.addAll(now); on = true; ui.value = true; persist(); return true
    }

    fun reset() { on = false; ui.value = false; reasons.clear(); fresh.clear(); wipe() }

    fun line() = "الوضع الآمن: التطبيق يعمل للقراءة فقط (${reasons.joinToString("، ")})."

    /**
     * 2026-12-12 (المحور ٣): الوضع الآمن اتفتح بسبب حلقة إقلاعات — هنا بس يظهر
     * زرار «حاول التشغيل الكامل». لو السبب حاجة تانية (نص أساسى مش متحقق مثلًا)
     * الزرار مش هينفع، فما بيظهرش.
     */
    val bootLoop: Boolean get() = reasons.any { it.startsWith("BOOT_LOOP") }

    private fun persist(): Boolean {
        val f = file ?: return false
        if (Guard.safe("safemode-write", false) { AtomicIo.writeText(f, SafeState.encode(reasons)); true }) return true
        WriteFaults.fail("safemode")
        return false
    }

    private fun wipe() {
        val f = file ?: return
        Guard.safe("safemode-wipe", Unit) { if (f.isFile) f.delete() }
    }

    /** للاختبارات: بنمسح الذاكرة وبنسيب الملف — زى عملية جديدة بتبدأ. */
    internal fun forgetForTest() { on = false; ui.value = false; reasons.clear(); fresh.clear() }
}

/** Level: SignatureGuard. The expected signing certificate SHA-256 is embedded; a mismatch on a non-debuggable build means safe mode, not a crash. */
object SignatureGuard {
    /**
     * الشهادة مش مطابقة ⇒ التطبيق بيقف: صفر تحميل محتوى، وشاشة واحدة بس (`sig_blocked`).
     * Compose state عشان الشاشة تتغيّر أول ما الفحص يفشل على خيط الخلفية.
     */
    private val blockedState = androidx.compose.runtime.mutableStateOf(false)
    val blocked: Boolean get() = blockedState.value
    /** للتست فقط: بتحاكي شهادة غلط من غير ما تعيد توقيع الـAPK. */
    internal fun blockForTest(on: Boolean) { blockedState.value = on }

    /**
     * «مش متقاس»: الفحص ما اشتغلش أصلًا (مفيش شهادة تُقرأ). **مش نجاح ومش رفض**، وبيتسجل باسمه في اللوج.
     * 2026-12-12: قبل كده غياب الشهادة كان بيتقري «مرفوض» على مضيف اختبار، فـ`blockedState` و`SafeMode`
     * و`loadAll` بترجع ٠ ⇒ ٦٨٥ حالة في `UiTest` لوحدها فشلت بـ«content load failed».
     */
    @Volatile var notMeasured: Boolean = false; private set
    internal fun forgetNotMeasuredForTest() { notMeasured = false }

    /**
     * هل إحنا على JVM (مضيف اختبار) مش على أندرويد؟ على ART اسم الـVM `Dalvik`، وعلى Robolectric اسمه OpenJDK
     * و`Build` بيقول `robolectric`. **الفحص ده مش بيفتح باب على جهاز**: بيستخدم بس لتفرقة «مفيش شهادة أصلًا»
     * من «شهادة غلط» — والتفرقة بتتحسب مع `actualSha == null`، وده على جهاز معناه شهادة غلط.
     * ⚠️ ممنوع `Class.forName` هنا: `AtomicIoTest` بيمنع الانعكاس في المصدر الأساسي.
     */
    internal fun onJvmHost(): Boolean {
        val vm = System.getProperty("java.vm.name") ?: ""
        if (!vm.contains("Dalvik", ignoreCase = true)) return true
        val marks = listOf(android.os.Build.FINGERPRINT, android.os.Build.PRODUCT, android.os.Build.MODEL)
        return marks.any { (it ?: "").contains("robolectric", ignoreCase = true) }
    }

    /** The pinned certificate lives in CertPolicy, which has no Android in it, so a plain JVM test can hold it. */
    const val EXPECTED_CERT_SHA256 = CertPolicy.EXPECTED_CERT_SHA256
    fun actual(ctx: Context): String? = Guard.safe("signature", null as String?) {
        @Suppress("DEPRECATION") val pi = ctx.packageManager.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        // Fail closed on every shape this app never ships: no signing info, no signers, more than one signer,
        // an empty or absurdly large certificate. A null here means "not our build", never "trust it".
        val info = pi.signingInfo ?: run { ErrLog.log("SIGNATURE", "no signingInfo on this build"); return@safe null }
        val signers = info.apkContentsSigners ?: run { ErrLog.log("SIGNATURE", "no apkContentsSigners"); return@safe null }
        certOf(signers.map { it.toByteArray() }) }

    /** هل المنصة سلّمت شهادات فعلًا (موجودة، وممكن تكون مرفوضة)؟ بيفرّق «مفيش قياس» من «رفض». */
    fun signersPresent(ctx: Context): Boolean = Guard.safe("signers", false) {
        @Suppress("DEPRECATION") val pi = ctx.packageManager.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        pi.signingInfo?.apkContentsSigners?.isNotEmpty() == true
    }

    /** The decision on a signer set. The rule is [CertPolicy] (no Android, testable on a plain JVM); the log line is here.
     *  Null means "not our build", never "trust it": one signer only, so a second one is refused even when the
     *  first certificate is the right one. */
    fun certOf(signers: List<ByteArray>): String? {
        val v = CertPolicy.judge(signers)
        if (!v.accepted) { ErrLog.log("SIGNATURE", v.line()); return null }
        return v.sha256
    }
    /** The decision alone: right certificate, or a debug build (logged, never blocked). No side effects. */
    fun decide(debuggable: Boolean, actualSha: String?, expected: String = EXPECTED_CERT_SHA256): Boolean {
        if (actualSha != null && sameSha(actualSha, expected)) return true
        // 2026-12-11 (قرار المالك): التجاوز وقت التشغيل اتشال. الاستثناء الوحيد علامة وقت البناء
        // (`ALLOW_DEBUG_CERT`، افتراضيًا false، والـCI ما بيولّدوش) — مش `debuggable` نفسه.
        if (debuggable && BuildConfig.ALLOW_DEBUG_CERT) {
            ErrLog.log("SIGNATURE", "debug build with ALLOW_DEBUG_CERT: certificate differs from the release certificate")
            return true
        }
        return false
    }

    /** مقارنة بصمة شهادة بزمن ثابت. `==` على String بيقف عند أول بايت مختلف. */
    private fun sameSha(a: String, b: String): Boolean =
        java.security.MessageDigest.isEqual(a.lowercase().toByteArray(Charsets.US_ASCII), b.lowercase().toByteArray(Charsets.US_ASCII))
    /** true when OK (or when running a debuggable build, which is logged and never put in safe mode). */
    /**
     * 2026-12-11: `actual(ctx)` نداء IPC لـPackageManager + هاش شهادة، وكان بيتدفع في **كل** بناء ودجت
     * (`ZadWidget.views`). التوقيع ما بيتغيّرش والتطبيق ما بيتحدّثش وهو شغال، فالحكم الموجب بيتخزّن للعملية.
     * الحكم السالب ما بيتخزّنش: `blockedState`/`SafeMode` هي اللي بتثبّته، وإحنا مش بنخفّفها.
     */
    @Volatile private var verifiedOk: Boolean = false

    fun verify(ctx: Context): Boolean {
        if (verifiedOk) return true
        val ok = verify(ctx, actual(ctx), EXPECTED_CERT_SHA256)
        if (ok) verifiedOk = true
        return ok
    }

    fun verify(ctx: Context, actualSha: String? = actual(ctx), expected: String = EXPECTED_CERT_SHA256): Boolean {
        if (decide(isDebuggable(ctx), actualSha, expected)) return true
        // ciTest فقط: نسخة القياس على المحاكي موقّعة بمفتاح مؤقت اتولد جوّه الـjob، وبصمته محقونة في BuildConfig
        // وقت البناء. القيمة فاضية في كل نسخة تانية، فمسار الإصدار ما اتغيّرش ولا بايت.
        if (actualSha != null && BuildConfig.CI_CERT_SHA.isNotEmpty() && actualSha == BuildConfig.CI_CERT_SHA) {
            ErrLog.log("SIGNATURE", "ciTest build, certificate matches the CI pin injected at build time"); return true
        }
        // 2026-12-12 (مقيس): على مضيف اختبار مفيش signingInfo، فـ`actual` بترجع null. غياب الشهادة **مش دليل
        // تلاعب** — ده «مش متقاس». الشرط على (actualSha == null) و(onJvmHost) معًا: أي جهاز حقيقي بيرجّع null
        // يفضل مرفوض زي ما هو، والفرع ده مش بيتنفّذ على جهاز. صفر تغيير في مسار الإصدار.
        // 2026-12-14: الشرط زاد `!signersPresent`. `certOf` بترجّع null للغياب **وللرفض** مع بعض، فالفرع ده
        // كان بيحوّل «شهادة موجودة ومرفوضة» لـ«مش متقاس» ويعدّيها — رفض أمني بيتحوّل لقبول بجملة لوج.
        // الرفض حكم (بيوصل تحت للسطر اللي بيدخل الوضع الآمن)، والنقص الحقيقي هو إن المنصة ما سلّمتش شهادات.
        if (actualSha == null && onJvmHost() && !signersPresent(ctx)) {
            notMeasured = true
            ErrLog.log("SIGNATURE", "not measured: no signingInfo on a JVM host (vm=" + (System.getProperty("java.vm.name") ?: "?") + ", fp=" + android.os.Build.FINGERPRINT + ") — neither accepted nor refused")
            return true
        }
        blockedState.value = true
        SafeMode.enter("توقيع التطبيق غير مطابق"); return false
    }
    /** A debug build cannot carry the release certificate. This is a fact about the build, never a switch a caller sets. */
    fun isDebuggable(ctx: Context): Boolean =
        (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
}

/** Level: basic anti-debug / anti-hook detection. Logs and switches to safe mode; never crashes. */
object AntiTamper {
    class Probe(val debugger: Boolean, val hooks: Boolean, val indeterminate: Boolean = false)
    fun probe(): Probe {
        var unknown = false
        val tracer = Guard.safe("tracer", null as Boolean?) {
            File("/proc/self/status").readLines().firstOrNull { it.startsWith("TracerPid:") }
                ?.substringAfter(":")?.trim()?.let { it != "0" && it.isNotEmpty() }
        }
        if (tracer == null) { unknown = true; ErrLog.log("TAMPER", "probe unreadable: /proc/self/status — not counted as clean") }
        val maps = Guard.safe("maps", null as String?) { SafeRead.text(File("/proc/self/maps").bufferedReader()).lowercase() }
        if (maps == null) { unknown = true; ErrLog.log("TAMPER", "probe unreadable: /proc/self/maps — not counted as clean") }
        val hook = listOf("frida", "xposed", "substrate").any { it in (maps ?: "") } || Guard.safe("xposed", false) { Throwable().stackTrace.any { e -> e.className.startsWith("de.robv.android.xposed") } }
        return Probe(android.os.Debug.isDebuggerConnected() || (tracer == true), hook, unknown)
    }
    fun check(ctx: Context, p: Probe = probe()): Boolean {
        val debuggable = (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val why = TamperPolicy.reasons(p.debugger, p.hooks, p.indeterminate, debuggable)
        for (w in why) SafeMode.enter(w)
        return why.isEmpty()
    }
}

/** Level: no dynamic code. Removes any code file that appears in app storage. (A static test also scans the sources and the manifest.) */
object NoDynamicCode {
    private val bad = setOf("dex", "jar", "so", "apk", "odex", "vdex", "oat")
    fun purge(ctx: Context): List<String> {
        val removed = ArrayList<String>()
        ctx.filesDir.walkTopDown().filter { it.isFile && it.extension.lowercase() in bad }.toList().forEach { f ->
            val sha = Guard.safe("dyn", "?") { SafeRead.sha256(f) }; if (f.delete()) { removed.add(f.name); ErrLog.log("NODYNCODE", "removed ${f.name} sha=$sha") } }
        return removed
    }
}

/** Level: SchemaGuard. Every data file is checked against its expected shape before use. */
object SchemaGuard {
    /** Files that have a real schema. A file outside this set is read without validation and counted, never refused:
     *  refusing it made DataStore.read throw on a healthy install and the app never finished loading (V80). */
    private val schemas = setOf(
        "quran.js", "emergency_v3.json", "screens_snap.json", "pages.js", "riyad.js", "cities.js", "asma.js", "basmala.txt",
        "azkar.js", "dua_jami107.js", "hijri.js", "wisdom.js", "content1.js", "content2.js", "content3.js", "bid_index.js",
        "asd_index.js", "bz_index.js", "bzd_index.js", "bzj_index.js", "bzn_index.js", "oi_index.js", "oi_books.json",
        "events.js", "guide.js", "holidays_declared.js", "world_map.js",
        "places_all.js", "places_content.js", "story_timeline_42.js",
        "feelings_states.js", "places_hist.js")
    fun known(name: String): Boolean = name in schemas
    /** What the reader must do with a file. There are two outcomes and no third: a file with a schema is validated,
     *  a file without one is read and reported. "Refuse" is what hung the app and it no longer exists (V80). */
    enum class Policy { VALIDATE, PASS_UNVALIDATED }
    fun policy(name: String): Policy = if (known(name)) Policy.VALIDATE else Policy.PASS_UNVALIDATED
    /** Names read without a schema; reported, never silent. */
    val unvalidated = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * One parse per file per boot (fix 1). A data file used to be parsed twice: once here to prove its shape, once
     * by the loader that wanted it. These three helpers put the parse under [zadcore.ParseCache], which the loaders
     * ask for by the same file name, so the second caller gets the object instead of parsing the text again.
     */
    private fun js(name: String, text: String, key: String): Any? = zadcore.ParseCache.get(name, text) { zadcore.DataJs.parse(text, key) }
    private fun all(name: String, text: String): Map<String, Any?> = zadcore.ParseCache.get(name, text) { zadcore.DataAll.parse(text) }
    private fun json(name: String, text: String): Any? = zadcore.ParseCache.get(name, text) { zadcore.Json(text).parse() }

    fun validate(name: String, text: String): Boolean {
        val ok = Guard.safe("schema:$name", false) { check(name, text) }
        // A text that failed its shape check must not leave its parse behind: the caller restores the original and
        // validates that copy next, and the cache is keyed by length and hash, so only a stale entry could ever be
        // read back here.
        if (!ok) zadcore.ParseCache.drop(name)
        return ok
    }

    private fun check(name: String, text: String): Boolean {
        if (!known(name)) return true
        return when (name) {
            "quran.js" -> { val q = zadcore.ParseCache.get("quran.js", text) { zadcore.Quran.parse(text) }; q.size == 114 && q.all { it.verses.isNotEmpty() && it.verses.size == it.total } }
            // بنية v3 (2026-12-12): `sections[]` كل قسم فيه `rows[]`، وكل صف فيه `number` و`entity`.
            // الأرقام مثبّتة لأن الملف مبصوم: أي قطع في المحتوى لازم يفشل هنا مش جوّه الشاشة.
            "emergency_v3.json" -> {
                val secs = Casts.list(Casts.map(json("emergency_v3.json", text))["sections"])
                val rows = secs.flatMap { Casts.list(Casts.map(it)["rows"]) }
                secs.size == 22 && rows.size == 143 && rows.all { val m = Casts.map(it); "${m["number"]}".isNotBlank() && "${m["entity"]}".isNotBlank() }
            }
            "screens_snap.json" -> { val m = Casts.map(json("screens_snap.json", text)); m.isNotEmpty() && m.values.all { Casts.map(it)["l"] is List<*> } }
            "pages.js" -> { val m = all("pages.js", text); Casts.list(m["pages"]).size == 604 && Casts.list(m["juz"]).size == 30 }
            "riyad.js" -> { val r = Casts.map(all("riyad.js", text)["riyad"]); Casts.list(r["chapters"]).size == 471 && Casts.list(r["hadiths"]).size == 1896 }
            "cities.js" -> Casts.list(all("cities.js", text)["cities"]).size == 58
            "asma.js" -> Casts.list(js("asma.js", text, "asma")).size == 99
            "basmala.txt" -> text.isNotBlank() && text.length < 200
            // The eight files loadAll reads that had no schema at all. Each check is the parse the loader itself does,
            // so a truncated or half-written file fails here instead of throwing inside the loader.
            "azkar.js" -> Casts.list(Casts.map(js("azkar.js", text, "azkar"))["order"]).isNotEmpty()
            "dua_jami107.js" -> Casts.map(js("dua_jami107.js", text, "duaJami")).isNotEmpty()
            // The shipped file is a flat run of month lengths (540 months, 1437–1481 AH), each 29 or 30.
            "hijri.js" -> { val m = Casts.map(js("hijri.js", text, "umalqura"))
                val u = Casts.mapOr(m["umalqura"]) ?: m
                val mo = Casts.listOr(u["months"])
                mo != null && mo.size == 540 && mo.all { Casts.numOr(it)?.toInt().let { d -> d == 29 || d == 30 } } && text.trimEnd().endsWith("};") }
            "wisdom.js" -> Casts.list(js("wisdom.js", text, "wisdomQ")).isNotEmpty() && text.trimEnd().endsWith("];")
            "world_map.js" -> {
                // خريطة العالم: ملف JS مش JSON نضيف (`DB.worldMap={…};`) فبيتحلّل بالـDataJs زي باقي الأصول،
                // والشرط: ١٧٧ دولة كل واحدة بمفتاح k وحلقات حدود غير فاضية. ملف فاضي = الميزة مش متاحة، مش تالف.
                if (text.isBlank()) true else {
                    val m = Casts.map(js("world_map.js", text, "worldMap"))
                    val cs = Casts.list(m["countries"])
                    cs.isNotEmpty() && cs.all { c ->
                        val o = Casts.map(c)
                        Casts.numOr(o["k"]) != null && Casts.list(o["g"]).isNotEmpty()
                    }
                }
            }
            // العطلات المعلنة: نفس تحليل Calendars.declared. أى سنة معلنة لازم أيامها [شهر، يوم، اسم] صحيحة،
            // وأى انحراف في الشكل بيرمي ClassCastException جوه Guard.safe ويرجّع false (ملف تالف يتكشف).
            "holidays_declared.js" -> {
                val r = Casts.map(js("holidays_declared.js", text, "holidaysDeclared"))
                val ys = Casts.map(r["years"])
                ys.isNotEmpty() && ys.values.all { v ->
                    val m = Casts.map(v)
                    val days = Casts.list(m["days"])
                    m["announced"] is String && days.isNotEmpty() && days.all { row ->
                        val c = Casts.list(row)
                        c.size == 3 && Casts.num(c[0]).toInt() in 1..12 && Casts.num(c[1]).toInt() in 1..31 && Casts.str(c[2]).isNotBlank()
                    }
                }
            }
            // content1/2 carry "content"; content3 is the same shape under "guides" (measured from the shipped files).
            "content1.js", "content2.js" -> all(name, text).containsKey("content")
            "content3.js" -> all(name, text).let { it.containsKey("content") || it.containsKey("guides") }
            "bid_index.js" -> (js("bid_index.js", text, "bidIdx") as List<*>).isNotEmpty()
            "bz_index.js" -> (js("bz_index.js", text, "bzIndex") as List<*>).isNotEmpty()
            "bzd_index.js" -> (js("bzd_index.js", text, "bzdIndex") as List<*>).isNotEmpty()
            "bzj_index.js" -> (js("bzj_index.js", text, "bzjIndex") as List<*>).isNotEmpty()
            "bzn_index.js" -> (js("bzn_index.js", text, "bznIndex") as List<*>).isNotEmpty()
            // Both shipped files are objects, not lists (measured: oi_index.js -> {oir:[...], oiPair:...},
            // events.js -> {read, src, g:[...], seasons:[...]}) and both loaders read them as maps (OiLib.kt:113,
            // Calendars.kt:59). The old rule cast to List, so it threw on the good file and reported the two files
            // as damaged on every cycle. The rule now runs the loaders' own parse and their own keys.
            // 2026-12-11 (fix 1): this rule used to parse the whole 19 MB file to ask one question - is it a
            // non-empty object - and then the loader parsed it again. A full parse measured 410-445 ms and 68.7 MB of
            // heap, twice per boot. The structural scan proves the same thing (present, well formed, has members)
            // and cannot pass a truncated or half-written file; nothing is built, so nothing is retained.
            "oi_index.js" -> zadcore.Struct.assignmentsOk(text, "oiIdx", 1)
            // 2026-12-12: الأصول الخمسة دخلت `schemas` بلا فرع في `check`، فـG17 كانت تعدّها «بلا schema».
            // كل فرع بينادي **نفس القارئ اللي التطبيق بينادي**، مش بيتحقق من نص: ملف بيمرّ من هنا هو ملف
            // هيتقرا فعلًا. لو القارئ رجّع قائمة فاضية، الملف تالف أو فاضي — والاتنين عيب.
            "feelings_states.js" -> FeelingStates.parse(text).isNotEmpty()
            "places_all.js" -> KPlacesData.parse(text).isNotEmpty()
            "places_content.js" -> KPlaceContent.parse(text).isNotEmpty()
            "places_hist.js" -> KPlaceHist.parse(text).isNotEmpty()
            "story_timeline_42.js" -> StoryData.parse(text).isNotEmpty()
            "events.js" -> { val m = js("events.js", Calendars.stripComments(text), "events") as? Map<*, *>
                (m?.get("g") as? List<*>)?.isNotEmpty() == true && (m?.get("seasons") as? List<*>)?.isNotEmpty() == true }
            "guide.js" -> (js("guide.js", text, "guide") as List<*>).isNotEmpty()
            "oi_books.json" -> ((json("oi_books.json", text) as Map<*, *>)["cats"] as Map<*, *>).isNotEmpty()
            // Unreachable by construction: read() asks policy() first and only calls validate for a name in schemas.
            // A name added to that set without a rule here is a programming error and says so, instead of silently
            // refusing a healthy file the way the old default did (V80).
            else -> throw IllegalStateException("schema listed for '$name' but no rule exists")
        }
    }
}

/** Keys: Android Keystore (StrongBox when present) on the device. If the Keystore is not available (JVM tests) a software key is used and that is logged. */
/**
 * نتيجة فكّ بلوب — **الفرق محفوظ في النوع، مش في نصّ رسالة** (طلب main، 2026-12-14).
 *
 * ليه: `decrypt` كانت بترجّع `null` لكل فشل، فـ«مفتاح الجهاز اتلغى» و«الملف اتلاعب فيه» بقوا نفس
 * النتيجة. والخطوة مختلفة تمامًا: مفتاح ملغي ⇒ **تصريح جديد**؛ ملف متلاعب فيه ⇒ **بلاغ ومراجعة،
 * ومفيش حاجة تتصدّق**. رسالة واحدة للاتنين = قرار غلط وارد عند المستخدم.
 */
sealed class Decrypt {
    class Ok(val plain: ByteArray) : Decrypt()
    /** مفتاح الجهاز نفسه مش متاح (الكيستور فشل) — التفضيلات للقراءة بس ومفيش كتابة. */
    object NoKey : Decrypt()
    /** مفتاح الكيستور اتولّد من جديد (الكيستور اتمسح أو الجهاز اتغيّر): ده **مش** مفتاح البلوب.
     *  الدليل علامة الجيل في [KeyGen]، والخطوة إعادة دخول/تصريح — مش بلاغ عن تلاعب. */
    object KeyChanged : Decrypt()
    /** البلوب مش بيفكّ بمفتاح سليم: اتغيّر أو جه من مكان/جهاز تاني. */
    object Tampered : Decrypt()
    /** بلوب مبتور: تلف نقل، مش بالضرورة تلاعب. */
    object Truncated : Decrypt()

    val plainOrNull: ByteArray? get() = (this as? Ok)?.plain

    /** الكود اللي بيتسجّل وبيتحط في معرّف العطل. */
    val code: String get() = when (this) {
        is Ok -> "OK"
        NoKey -> "NO_KEY"
        KeyChanged -> "KEY_CHANGED"
        Tampered -> "TAMPERED"
        Truncated -> "TRUNCATED"
    }

    /** النص اللي الشاشة بتعرضه: اللي حصل **و** الخطوة اللي بعدها — مختلف لكل حالة. */
    fun step(): String = when (this) {
        is Ok -> ""
        NoKey -> "مفتاح الجهاز مش متاح، فالتفضيلات للقراءة بس. الخطوة: اقفل التطبيق وافتحه تاني؛ ولو فضل كده افتح «الفحص الشامل» وابعت التقرير."
        KeyChanged -> "مفتاح التشفير على الجهاز اتولّد من جديد (الكيستور اتمسح أو الجهاز اتغيّر)، فالملفات القديمة مش بتفتح بيه. الخطوة: إعادة دخول/تصريح جديد — «إعادة تهيئة» من شاشة الفحص الشامل بتحفظ الملفات القديمة في مجلد جانبى ومش بتمسحها."
        Tampered -> "ملف محفوظ مش بيفكّ بمفتاح سليم — اتغيّر أو جه من جهاز تاني، فمفيش حاجة تتصدّق منه. الخطوة: متغيّرش إعداداتك، وابعت «تقرير الفحص» من الإعدادات؛ الملف بيتحفظ في مجلد جانبى للمراجعة."
        Truncated -> "ملف محفوظ ناقص (اتقطع في النص). الخطوة: اقفل التطبيق وافتحه تاني؛ ولو فضل كده ابعت «تقرير الفحص»."
    }
}

interface Keys {
    val kind: String
    fun encrypt(plain: ByteArray, aad: String): ByteArray
    fun decrypt(blob: ByteArray, aad: String): ByteArray?
    fun hmac(data: ByteArray): ByteArray
    /** زي [decrypt] بس بيرجّع النوع. الافتراضي بيحافظ على العقد القديم؛ التنفيذات بتفرّق الحالات. */
    fun open(blob: ByteArray, aad: String): Decrypt =
        when (val b = decrypt(blob, aad)) {
            null -> Decrypt.Tampered
            else -> Decrypt.Ok(b)
        }
    /** No AAD. For tests and for a payload that has no name. */
    fun encrypt(plain: ByteArray): ByteArray = encrypt(plain, "")
    fun decrypt(blob: ByteArray): ByteArray? = decrypt(blob, "")
}

class SoftKeys : Keys {
    override val kind = "software"
    /** In memory only. A key written to a plain file is a key anyone with the file can use, so there is no file. */
    private val raw: ByteArray = ByteArray(64).also { java.security.SecureRandom().nextBytes(it) }
    private val aes: SecretKey = SecretKeySpec(raw.copyOf(32), "AES"); private val mac: SecretKey = SecretKeySpec(raw.copyOfRange(32, 64), "HmacSHA256")
    override fun encrypt(plain: ByteArray, aad: String): ByteArray { val iv = ByteArray(Seal.IV).also { java.security.SecureRandom().nextBytes(it) }; return Seal.encrypt(aes, plain, aad, iv) }
    override fun decrypt(blob: ByteArray, aad: String): ByteArray? {
        val r = Seal.open(aes, blob, aad)
        if (!r.ok) {
            ErrLog.log("SEAL", "open " + aad + ": " + r.fault + " " + r.why)
            // 2026-12-14: نفس العيب بتاع الكيستور: `null` بلا سبب معناه «مفيش بيانات». السبب بقى مسمّى.
            CryptoFault.note(aad.take(60) + ": " + r.fault)
        }
        return r.plain
    }

    /** التصنيف من `Seal.Fault` نفسه: مبتور ≠ متلاعب فيه، والاتنين مش «مفيش بيانات». */
    override fun open(blob: ByteArray, aad: String): Decrypt {
        val r = Seal.open(aes, blob, aad)
        if (r.ok) return Decrypt.Ok(r.plain!!)
        val d = when (r.fault) {
            Seal.Fault.TOO_SHORT -> Decrypt.Truncated
            Seal.Fault.TAG_MISMATCH -> Decrypt.Tampered
            Seal.Fault.UNAVAILABLE -> Decrypt.Tampered
            Seal.Fault.NONE -> Decrypt.Tampered
        }
        ErrLog.log("SEAL", "open " + aad + ": " + r.fault + " " + r.why)
        CryptoFault.mark(d, aad)
        return d
    }
    override fun hmac(data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").also { it.init(mac) }.doFinal(data)
}

/** AES-256-GCM and HMAC-SHA256 with non-exportable Keystore keys. Written for the device; not exercised on the JVM (untested on a real device). */
class KeystoreKeys : Keys {
    override val kind = "keystore"
    private val ks = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
    private fun aesKey(): SecretKey {
        (ks.getKey("zad_aes", null) as? SecretKey)?.let { return it }
        // 2026-12-14: الوصول لهنا معناه إن الكيستور مالوش مفتاح — يعني اللي جاي مفتاح **جديد**.
        // العلامة بتتحرّك هنا، فالبلوبات القديمة بتتعرف كـ«مفتاح تاني» مش كتلاعب.
        KeyGen.rotate()
        fun gen(strong: Boolean) { val g = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val b = android.security.keystore.KeyGenParameterSpec.Builder("zad_aes", android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).setRandomizedEncryptionRequired(true)
            if (strong && android.os.Build.VERSION.SDK_INT >= 28) b.setIsStrongBoxBacked(true); g.init(b.build()); g.generateKey() }
        try { gen(true) } catch (t: Throwable) { ErrLog.log("keystore.strongbox", "strongbox keygen failed, falling back: " + t.javaClass.simpleName); gen(false) }
        return ks.getKey("zad_aes", null) as SecretKey
    }
    private fun macKey(): SecretKey {
        (ks.getKey("zad_hmac", null) as? SecretKey)?.let { return it }
        val g = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
        g.init(android.security.keystore.KeyGenParameterSpec.Builder("zad_hmac", android.security.keystore.KeyProperties.PURPOSE_SIGN).build()); g.generateKey()
        return ks.getKey("zad_hmac", null) as SecretKey
    }
    override fun encrypt(plain: ByteArray, aad: String): ByteArray { val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, aesKey()); c.updateAAD(aad.toByteArray(Charsets.UTF_8)); return c.iv + c.doFinal(plain) }
    override fun decrypt(blob: ByteArray, aad: String): ByteArray? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, aesKey(), GCMParameterSpec(128, blob.copyOf(12)))
        c.updateAAD(aad.toByteArray(Charsets.UTF_8)); c.doFinal(blob.copyOfRange(12, blob.size))
    } catch (e: Throwable) {
        // المفتاح في الكيستور مش بيطلع بره، فالتشخيص هنا هو اسم الاستثناء بس — ومن غيره كان `null` بلا سبب.
        // 2026-12-14: السبب بقى مسمّى ومتعدّد، و`NO_KEY` بتفرّق «مفتاح الجهاز مش موجود» عن «الملف اتغيّر».
        CryptoFault.note((if (KeyHolder.readOnly) "NO_KEY " else "") + aad.take(60) + ": " + e.javaClass.simpleName)
        null
    }
    override fun hmac(data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").also { it.init(macKey()) }.doFinal(data)

    /**
     * 2026-12-14 (طلب main): «مفتاح ملغي» و«ملف متلاعب فيه» كانوا بيرجّعوا نفس `null`.
     * أندرويد بيدي استثناء مختلف لكل حالة، والتصنيف هنا هو الفرق بين «اعمل تصريح جديد» و«بلّغ».
     */
    override fun open(blob: ByteArray, aad: String): Decrypt {
        if (KeyHolder.readOnly) {
            val d = Decrypt.NoKey
            CryptoFault.mark(d, aad)
            return d
        }
        if (blob.size < 12 + 16) {
            val d = Decrypt.Truncated
            CryptoFault.mark(d, aad)
            return d
        }
        // المقارنة **قبل** الفك: مفتاح اتولّد في التشغيل ده مش مفتاح البلوب، ومحاولة الفك هترمي
        // نفس استثناء التلاعب بالحرف — فالعلامة هي اللي بتفرّق، مش الاستثناء.
        if (KeyGen.rotatedInThisRun) {
            val d = Decrypt.KeyChanged
            CryptoFault.mark(d, aad)
            return d
        }
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, aesKey(), GCMParameterSpec(128, blob.copyOf(12)))
            c.updateAAD(aad.toByteArray(Charsets.UTF_8)); Decrypt.Ok(c.doFinal(blob.copyOfRange(12, blob.size)))
        } catch (e: java.security.UnrecoverableKeyException) {
            // المفتاح اختفى من الكيستور في النص: اللي جاي مفتاح جديد = مسار إعادة الدخول.
            CryptoFault.mark(Decrypt.KeyChanged, aad); Decrypt.KeyChanged
        } catch (e: javax.crypto.AEADBadTagException) {
            CryptoFault.mark(Decrypt.Tampered, aad); Decrypt.Tampered
        } catch (e: Throwable) {
            // فشل aesKey()/المزوّد: مفيش مفتاح نشتغل بيه أصلًا — حالة تالتة، مش تلاعب.
            val d = if (e is java.security.GeneralSecurityException) Decrypt.Tampered else Decrypt.NoKey
            CryptoFault.mark(d, aad); d
        }
    }
}

/**
 * سبب فشل الفكّ الأخير. قبل 2026-12-14 كان `decrypt` بيرجّع `null` لمّا يفشل،
 * و`null` نفسه معناه «مفيش بيانات» عند كل مستدعي: تفضيل مشفّر بيرجع لافتراضي
 * بلا رسالة، والفرق بين «مفتاح غلط» و«الملف اتغيّر» كان ضايع.
 * السبب بقى مسمّى هنا، و`CryptoStore.read` بيعدّه في [ReadFail] باسم الملف المنطقي.
 */
/**
 * علامة جيل مفتاح الكيستور (2026-12-14، تشخيص main).
 *
 * العيب الحقيقي مكانش `catch` واسع: `aesKey()` لما `ks.getKey("zad_aes")` يرجّع `null` (كيستور متمسوح،
 * أو جهاز اتغيّر) **بيولّد مفتاح جديد ويكمّل بصمت**. بعدها كل بلوب قديم بيرمي `AEADBadTagException` —
 * نفس الاستثناء اللي التلاعب بيرميه بالحرف. فالفرق بين «المفتاح اتغيّر» و«الملف اتلعب فيه» كان بيضيع
 * في **توليد مفتاح بلا علامة**، مش في الـ`catch`.
 *
 * الحل: علامة عشوائية بتتكتب أول مرة، وبتتغيّر **كل مرة** المفتاح بيتولّد من جديد. `open` بيقارنها
 * **قبل** الفك: علامة اتغيّرت في نفس تشغيل التطبيق ⇒ المفتاح ده مش مفتاح البلوب ⇒ [Decrypt.KeyChanged]
 * (مسار إعادة دخول)، مش [Decrypt.Tampered] (مسار بلاغ).
 *
 * حد مقيس: العلامة بتتكشف التوليد **في نفس التشغيل**. لو المفتاح اتولّد في تشغيل سابق، البلوب بيترمي
 * `AEADBadTag` زي التلاعب بالحرف — الفصل الكامل بينهم محتاج العلامة تتحفظ جوّه البلوب نفسه، وده
 * تغيير صيغة بيتكتب في بند لوحده.
 */
object KeyGen {
    private const val NAME = "keygen.id"
    @Volatile private var file: java.io.File? = null
    @Volatile var id: String? = null
        private set
    /** اتغيّرت العلامة في التشغيل ده؟ (يعني المفتاح اللي في اليد اتولّد دلوقتي). */
    @Volatile var rotatedInThisRun: Boolean = false
        private set

    /** بيتنادى من `KeyHolder.init`: بيقرا العلامة. ملف مش موجود = تثبيت جديد أو ترقية من نسخة قبل العلامة. */
    fun attach(dir: java.io.File) {
        val f = java.io.File(dir, NAME)
        file = f
        rotatedInThisRun = false
        id = try { if (f.isFile) f.readText().trim().ifEmpty { null } else null } catch (e: Throwable) {
            ErrLog.log("KEYGEN", "marker unreadable: " + e.javaClass.simpleName)
            null
        }
    }

    /** مفتاح جديد = جيل جديد. بتتنادى من `aesKey()` وقت التوليد بس. */
    fun rotate() {
        val v = java.util.UUID.randomUUID().toString()
        id = v
        rotatedInThisRun = true
        ErrLog.log("KEYGEN", "keystore key regenerated; marker rotated")
        try { file?.writeText(v) } catch (e: Throwable) { ErrLog.log("KEYGEN", "marker write failed: " + e.javaClass.simpleName) }
    }

    fun resetForTest() { id = null; rotatedInThisRun = false; file = null }
}

object CryptoFault {
    @Volatile var last: String? = null
    @Volatile var count: Int = 0
    /** نوع آخر فشل — الفرق اللي المستخدم بيعتمد عليه في الخطوة الجاية. */
    @Volatile var kind: Decrypt? = null
    fun note(why: String) { last = why; count++; ErrLog.log("KEYSTORE", "decrypt failed: " + why) }
    fun mark(d: Decrypt, aad: String) {
        kind = d
        note(aad.take(60) + ": " + d.code)
    }
    fun resetForTest() { last = null; count = 0; kind = null }
}

object KeyHolder {
    var keys: Keys = SoftKeys()
    /** true when the device Keystore failed: the stored preferences cannot be read and nothing new is written.
     *  Default is true: nothing is written before [init] has proved it has a real device key. */
    var readOnly = true; private set
    /** true only when [keys] outlives the process (the Android Keystore). A key in memory must never seal a file on disk. */
    var persistent = false; private set
    var why = ""; private set

    fun init(ctx: Context) {
        val k = Guard.safe("keystore", null as Keys?) { val k = KeystoreKeys(); check((k.decrypt(k.encrypt(byteArrayOf(1, 2, 3))) ?: ByteArray(0)).contentEquals(byteArrayOf(1, 2, 3))); k }
        KeyGen.attach(ctx.filesDir)
        if (k != null) { keys = k; readOnly = false; persistent = true; why = ""; return }
        // A JVM test runtime has no Android Keystore. The key stays in memory and there is no earlier state to lose.
        if (android.os.Build.FINGERPRINT.startsWith("robolectric")) {
            keys = SoftKeys(); readOnly = false; persistent = false; why = ""; ErrLog.log("KEYS", "test runtime: in-memory key, nothing written to disk"); return
        }
        // No key file, ever: read-only with a reason the user can see, never a silent weak key.
        keys = SoftKeys(); readOnly = true; persistent = false; why = "المفتاح مش موجود — التفضيلات للقراءة بس"
        ErrLog.log("KEYS", "Android Keystore failed: preferences are read-only, no key file is written")
    }

    /** The state a device reaches when the Keystore fails. Tests only. */
    internal fun simulateKeystoreFailure() { keys = SoftKeys(); readOnly = true; persistent = false; why = "المفتاح مش موجود — التفضيلات للقراءة بس" }
    internal fun resetAfterTest() { keys = SoftKeys(); readOnly = false; persistent = false; why = "" }
    /** A key that pretends to survive a restart, so the keys.enc path can be measured on the JVM. Tests only. */
    internal fun persistentForTest() = keysForTest(SoftKeys(), true)
    /** Same, with a key you hand back yourself: one instance can then play two launches of the app. Tests only. */
    internal fun keysForTest(k: Keys, persistent: Boolean) { keys = k; readOnly = false; this.persistent = persistent; why = "" }
}

/** Level: CryptoStore. All user state is written encrypted (AES-256-GCM). A tampered or unreadable file is dropped, logged, and the app starts with empty state. */
object CryptoStore {
    lateinit var dir: File
    /** المخزن اتهيّأ؟ (باكينج فيلد `lateinit` مش بيتقرأ من بره الملف، فده المدخل الرسمي). */
    val ready: Boolean get() = this::dir.isInitialized
    /** `filesDir` نفسه: كوبي اللوحة المختوم بيتعيش جنب `keys.enc`، مش جوّه `enc/` مع الحالة. */
    private lateinit var home: File
    fun init(ctx: Context) { home = ctx.filesDir; dir = File(ctx.filesDir, "enc").also { it.mkdirs() } }
    /** V47 عيلة: الشاشات بتغيّر الحالة في الذاكرة فورًا، والقرص بياخد دوره على خيط واحد منفصل. */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "crypto-writer").apply { isDaemon = true }
    }
    fun writeAsync(name: String, plain: ByteArray) { writer.execute { write(name, plain) } }
    /** زي `writeAsync` بس بترجّع النتيجة: المستدعي محتاج يعرف نجحت ولا لأ. التشفير والقرص على
     *  `crypto-writer`، والمستدعي واقف مستني النتيجة — مش بيكتب هو (G22). */
    fun writeWait(name: String, plain: ByteArray): Boolean =
        try { writer.submit<Boolean> { write(name, plain) }.get() } catch (e: Exception) { ErrLog.log("STATE", "enc-write-wait: " + (e.message ?: e.javaClass.simpleName)); false }

    /** 2026-12-11 (F4): عدّاد لكل اسم + ملف `.seq` موقّع بـHMAC بمفتاح الجهاز. إرجاع بلوب أقدم بيترفض. */
    private val seqs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** 2026-12-11 (F11): بلوبات مش بتتفك (مفتاح الجهاز اتغيّر، أو رجوع للخلف) — بتتحفظ في `enc/stale/`، مش بتتمسح. */
    val stale: MutableList<String> = java.util.Collections.synchronizedList(ArrayList<String>())
    /* 2026-12-11 (red team، الناقص التاني): اللوحة كانت `enc/.seq` موقّعة بـHMAC. غيابها كان بيخلّي
       `seen=0`، فمسحها + إرجاع بلوب قديم كان بيرجّع المحتوى القديم: العدّاد الوحيد الدائم كان جوّه البلوب،
       فالرجوع بيتبع البلوب نفسه.
       بقى فيه **كوبيين مستقلين**: كوبي مختوم بمفتاح الـKeystore في `filesDir/state.seq`، وكوبي موقّع HMAC
       جوّه `enc/.seq` (نفس القديم، وبيغطي الترقية من نسخة قبل التغيير ده). غياب **الاتنين** مع وجود بلوبات
       سليمة = عبث، مش تثبيت جديد: الحالة بتتقفل ولا بتتخدم. غياب واحد منهم مش قاتل، والتانى بيحمل العدّادات. */
    private fun ledgerFile(): File = File(home, "state.seq")
    private fun legacyLedgerFile(): File = File(dir, ".seq")
    private const val LEDGER_AAD = "zad.state.seq"
    /** true لما مفيش أي كوبي لوحة سليم والقرص فيه بلوبات: مفيش خدمة ولا كتابة، والبلوبات بتفضل مكانها. */
    var locked = false; private set
    /** نوع آخر بلوب مش بيفكّ — الشاشة بتعرض [Decrypt.step] بتاعه، فكل حالة ليها خطوتها. */
    @Volatile var lastOpen: Decrypt? = null
        private set

    /** العدّاد بيكبر بس، فبعد أي قتل أقصى قيمة بين الكوبيين هي الصح. */
    private fun mergeCounters(body: String) {
        for (l in body.lines()) if (l.isNotEmpty()) {
            val q = l.split('|')
            if (q.size == 2) q[1].toLongOrNull()?.let { v -> if (v > (seqs[q[0]] ?: 0L)) seqs[q[0]] = v }
        }
    }
    private fun ledgerLoad() {
        if (seqs.isNotEmpty()) return
        Guard.safe("seq-load", Unit) {
            var copies = 0
            val sealed = ledgerFile()
            if (sealed.isFile) {
                val body = SafeRead.bytesOrNull(sealed, SafeRead.MAX_PACK)?.let { b -> KeyHolder.keys.decrypt(b, LEDGER_AAD) }
                if (body != null) { mergeCounters(String(body, Charsets.UTF_8)); copies++ }
            }
            val legacy = legacyLedgerFile()
            if (legacy.isFile) {
                val t = SafeRead.text(legacy); val i = t.indexOf('\n')
                if (i >= 0) {
                    val body = t.substring(i + 1)
                    if (t.substring(0, i) == KeyHolder.keys.hmac(body.toByteArray()).joinToString("") { "%02x".format(it) }) { mergeCounters(body); copies++ }
                }
            }
            if (copies == 0) {
                val n = reseedFromBlobs()
                if (n > 0 && KeyHolder.persistent) {
                    locked = true
                    ErrLog.log("SEQ", "no authentic counter ledger while " + n + " sealed blobs exist; state locked, not reseeded")
                } else ErrLog.log("SEQ", "no counter ledger; counters read from " + n + " blobs")
            }
        }
    }

    /** أقصى عدّاد في كل بلوب على القرص. بيتنادى مرة واحدة بس، ولما اللوحة تضيع. بيرجّع عدد البلوبات المقروءة. */
    private fun reseedFromBlobs(): Int {
        val files = Guard.safe("seq-reseed-list", emptyArray<File>()) { dir.listFiles() ?: emptyArray<File>() }
        var n = 0
        for (f in files) {
            if (!f.isFile || f.name == legacyLedgerFile().name) continue
            val name = logicalName(f.name)
            if (!nameOk(name)) continue
            val c = Guard.safe("seq-reseed", null as Long?) {
                SafeRead.bytesOrNull(f, SafeRead.MAX_PACK)?.let { b -> KeyHolder.keys.decrypt(b, name)?.let { raw -> Seq.unframe(raw).first } }
            }
            if (c != null) { if (c > (seqs[f.name] ?: 0L)) seqs[f.name] = c; n++ }
        }
        return n
    }

    private fun ledgerSave(): Boolean {
        if (SafeMode.on || KeyHolder.readOnly) return false
        val body = seqs.entries.sortedBy { it.key }.joinToString("\n") { it.key + "|" + it.value }
        // المختوم الأول: مفتاح في الذاكرة ما بيختمش ملف على القرص (نفس قاعدة `keys.enc`).
        // 2026-12-13: السجل ده بيحمي من إعادة التشغيل (replay). لو الحفظ فشل بلا أثر، الحماية بتضعف
        // في السكوت — فالفشل بيتعدّ في WriteFaults ويظهر في تقرير الفحص.
        var ok = true
        if (KeyHolder.persistent) {
            if (!Guard.safe("seq-save", false) {
                    AtomicIo.write(ledgerFile(), KeyHolder.keys.encrypt(body.toByteArray(Charsets.UTF_8), LEDGER_AAD)); true
                }) { WriteFaults.fail("seq-ledger"); ok = false }
        }
        if (!Guard.safe("seq-save-legacy", false) {
                AtomicIo.writeText(legacyLedgerFile(), KeyHolder.keys.hmac(body.toByteArray()).joinToString("") { "%02x".format(it) } + "\n" + body); true
            }) { WriteFaults.fail("seq-ledger-legacy"); ok = false }
        return ok
    }

    /* 2026-12-11 (red team، عيب عالي): `nextSeq` كان بيفلّش اللوحة على القرص **قبل** ما البلوب يتكتب. قتل
       العملية بين الاتنين بيخلّي اللوحة تقول n والبلوب السليم على القرص عدّاده n-1، فالقراءة بعد كده بترفضه
       وتنقله `stale/` — فقدان آخر قيمة سليمة من مجرد إغلاق التطبيق. الحجز بقى في الذاكرة بس، والفلش بعد
       البلوب في commit. */
    private fun nextSeq(name: String): Long { ledgerLoad(); val n = (seqs[name] ?: 0L) + 1; seqs[name] = n; return n }

    /** خيط الرسم (writeNow) وخيط `crypto-writer` (write) بيكتبوا نفس الاسم في نفس اللحظة. */
    private val seqLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private fun seqLock(name: String): Any = seqLocks.computeIfAbsent(name) { Any() }

    /** للتست فقط: الذاكرة تضيع والقرص يفضل — زي إعادة تشغيل العملية. */
    internal fun forgetSeqsForTest() { seqs.clear(); locked = false }

    /**
     * 2026-12-11 (red team، 2c): الخروج من القفل بفعل صريح من المستخدم، مش تلقائي.
     * الملفات **ما بتتمسحش**: بتتنقل لمجلد جانبى باسم فيه الوقت، واللوحتين بيتشالوا، والعدّادات بتتفضى،
     * والقفل بيفتح. أول كتابة بعدها بتكتب اللوحة من جديد (مسار التثبيت الجديد فى commit)، فالنظام بيرجع
     * لحالة شغالة كاملة مش نصّها. بيرجّع السطر اللي الشاشة بتقوله — مش بيسكت.
     */
    fun reinitLocked(): String {
        if (!locked) return "الحالة مش مقفولة"
        val aside = File(File(dir, "stale").apply { mkdirs() }, "locked-" + System.currentTimeMillis()).apply { mkdirs() }
        var moved = 0
        for (f in dir.listFiles() ?: emptyArray<File>()) {
            if (!f.isFile || f.name == legacyLedgerFile().name) continue
            if (f.renameTo(File(aside, f.name))) moved++
        }
        ledgerFile().delete(); legacyLedgerFile().delete()
        seqs.clear(); locked = false
        ErrLog.log("SEQ", "state reinitialised by the user; " + moved + " blobs kept at stale/" + aside.name)
        return "تمت إعادة التهيئة: " + moved + " ملف قديم اتحفظ في " + aside.name + "، والتطبيق بقى نضيف."
    }
    /* 2026-12-11 (هجوم أحمر، المصرف التالت): الاسم الخام كان بيتحط في مسار `stale/`، فاسم فيه `../`
       بينقل الملف بره المجلد — قراءة واحدة كانت كفاية تودّي الكوربس. الاسم المتخزن بقى مشتق:
       كل محرف مش [A-Za-z0-9._-] بيتحوّل لـ`_`، والنقاط البادئة بتتشال، والطول مسقوف. */
    private fun staleName(name: String): String {
        val cleaned = name.replace(Regex("[^A-Za-z0-9._-]"), "_").trimStart('.')
        val safe = if (cleaned.isEmpty()) "state" else cleaned.take(80)
        return safe + "." + System.currentTimeMillis()
    }
    private fun keepStale(name: String, f: File, why: String) {
        val d = File(dir, "stale").apply { mkdirs() }
        val dest = File(d, staleName(name))
        val moved = Guard.safe("stale", false) { f.renameTo(dest) }
        if (moved) { stale.add(name + " (" + why + ")"); ErrLog.log("STATE", name + " could not be opened (" + why + "); kept at stale/" + dest.name) }
        else ErrLog.log("STATE", name + " could not be opened (" + why + "); could not be moved aside")
    }

    /**
     * 2026-12-11 (red team، عيب عالي): الاسم كان بيتحوّل مسارًا كاملًا في `File(dir, name)`، ومفتاح
     * `readers` في ملف نسخة احتياطية بيوصل هنا كما هو. `../zad_corpus.pack` كان بيستبدل الكوربس المستورد،
     * و`../data` كان بيمسح مجلد البيانات كله (AtomicIo.write بيمسح أي target مجلد قبل الكتابة).
     * الحراسة هنا في المخزن نفسه، فكل مستدعٍ (Notes · BackupIo · أي مسار جديد) محمي بالبناء.
     */
    fun nameOk(name: String): Boolean {
        if (name.isEmpty()) return false
        if (name.startsWith(".")) return false
        if (name.contains('\\')) return false
        if (name.contains("..")) return false
        // 2026-12-14 (BEHAVIOR_CHANGE): اسم بشكل مسار نسبي (`a/b`) كان بيعدّي هنا ويتحوّل base64url على
        // القرص — القرص آمن، بس المخزن كان بيقبل **مسار** جاي من إدخال (ملف نسخة احتياطية مثلًا) ويخزّنه
        // كأنه مفتاح. الأسماء الشرعية اللي فيها `/` كلها مؤهّلة بعائلة (`note:data/asd/asd01.js:screen`)،
        // فالقاعدة: `/` مسموح بس مع مؤهّل عائلة (`:`)، وغير كده مرفوض.
        if (name.contains('/') && !name.contains(':')) return false
        // `x-` reserved for the derived name.
        if (name.startsWith("x-")) return false
        // محارف التحكّم بتكسر اللوحة (سطر جديد = مدخل وهمى باسم تانى) وبتخلى الاسم غير قابل للتسجيل.
        for (c in name) if (c.code < 0x20 || c.code == 0x7f) return false
        // السقف بالبايت مش بالحرف: حد اسم الملف على أندرويد ٢٥٥ بايت، و١٢٠ حرف عربى = ٢٤٠ بايت.
        // الاسم اللي فيه `/` بيتحوّل base64url (٤/٣ من الحجم)، فسقفه أوطى عشان المشتق يفضل تحت ٢٥٥.
        val bytes = name.toByteArray(Charsets.UTF_8).size
        return bytes <= (if (name.contains('/')) 180 else 240)
    }

    /* 2026-12-11 (red team، مراجعة باتش ١): الاسم المنطقي بقى حاجة، واسم الملف حاجة تانية. الاسم اللي فيه `/`
       (زي `note:data/asd/asd01.js:screen`) بيتحوّل `x-` + base64url، فالمسار على القرص مش من إدخال أبدًا:
       العبور بيموت بالبناء مش بالفحص. باقي الأسماء بتفضل زي ما هي (العربى والقنطرة آمنين كاسم ملف)،
       فالنسخ القديمة ما بتحتاجش ترحيل. */
    /** اسم الملف على القرص: خالى من `/` دايمًا، وطوله ≤ ٢٥٥ بايت. */
    fun diskName(name: String): String =
        if (!name.contains('/')) name
        else "x-" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(name.toByteArray(Charsets.UTF_8))

    /** الاسم المنطقي من اسم الملف (للنسخة الاحتياطية وسرد العائلات). */
    fun logicalName(disk: String): String {
        if (!disk.startsWith("x-")) return disk
        val decoded = Guard.safe("enc-logical", "") { String(java.util.Base64.getUrlDecoder().decode(disk.substring(2)), Charsets.UTF_8) }
        // الاسم المنطقى ممنوع يبدأ بـ`x-`، فالمشتق هو الوحيد.
        return if (decoded.isNotEmpty() && diskName(decoded) == disk) decoded else disk
    }

    /** الملف اسمه المشتق الصح (مش نسخة قديمة بالاسم الخام). */
    fun isCanonical(disk: String): Boolean = diskName(logicalName(disk)) == disk

    /** ملف قديم بالاسم المنطقي كما هو، أو في مجلد متداخل (قبل الترميز). مقصور على ما جوّه `enc/`. */
    private fun legacyFile(name: String): File? = Guard.safe("enc-legacy", null as File?) {
        val f = File(dir, name)
        if (!f.isFile) return@safe null
        val root = dir.canonicalPath + File.separator
        if (f.canonicalPath.startsWith(root)) f else null
    }

    /** كتابة متزامنة: بترجع بعد ما البايتات تتفلش على القرص. false = الاسم اترفض، أو الحفظ مقفول، أو الكتابة فشلت. */
    fun writeNow(name: String, plain: ByteArray): Boolean = commit(name, plain, "enc-write-now")

    fun write(name: String, plain: ByteArray): Boolean = commit(name, plain, "enc-write")

    /**
     * 2026-12-13: نقطة واحدة بتعدّ **كل** كتابة فاشلة ([WriteFaults]) قبل ما النتيجة ترجع.
     *
     * العيب اللي اتقاس: `commit` كانت بترجّع `false` واللي فوقها بيرمي القيمة — ١٢ مسار كتابة في
     * الشجرة كانوا بيفشلوا في السكوت، وأخطرهم `UserData.put` (ورد · ذكر · ملاحظة: الشاشة بتعرض
     * العنصر وبعد إعادة التشغيل بيروح). العدّ هنا بيغطي كمان المسارات اللي بتكتب على خيط في الخلفية
     * (`writeAsync`) واللي معندهاش مستدعي يقرا النتيجة أصلًا، فمفيش كتابة تفشل من غير رقم. **النتيجة
     * نفسها ما اتغيّرتش**: اللي بيقرا القيمة لسه بيشوف `false`.
     */
    private fun commit(name: String, plain: ByteArray, tag: String): Boolean {
        val ok = commitInner(name, plain, tag)
        if (!ok) WriteFaults.fail(name)
        return ok
    }

    /** خطّاف تست: كل كتابة تفشل كأن القرص رفض — لإثبات إن الشاشة بتقول للمستخدم بدل ما تعرض «اتحفظ». */
    internal var failWritesForTest = false

    private fun commitInner(name: String, plain: ByteArray, tag: String): Boolean {
        if (failWritesForTest) { ErrLog.log("STATE", tag + ": injected write failure (test) — " + LogRedact.clean(name).take(80)); return false }
        // 2026-12-13: كان بيرجّع false في السكوت، و٢٤ موضع في التطبيق بينادوا `writeNow` جوه `Guard.safe`
        // وبيرموا النتيجة (PaperTone.set واحد منهم). يعني المستخدم يغيّر اختيار والشاشة تتغيّر والاختيار
        // ما يتكتبش ومحدش يعرف. السطر ده مش بيغيّر السلوك: بيخلّي الصمت مقروء في اللوج باسم المفتاح.
        if (!ready) {
            ErrLog.log("STATE", tag + ": refused, the store is not initialised — " + LogRedact.clean(name).take(80) + " was NOT written")
            return false
        }
        if (!nameOk(name)) { ErrLog.log("STATE", tag + ": refused name " + LogRedact.clean(name).take(80)); return false }
        if (SafeMode.on || KeyHolder.readOnly) return false
        val key = diskName(name)
        synchronized(seqLock(key)) {
            ledgerLoad()
            if (locked) { ErrLog.log("STATE", tag + ": refused, state is locked"); return false }
            // التثبيت الجديد: اللوحة بتتوجد **قبل** أول بلوب. لو الكتابة فشلت البلوب ما بيتكتبش، عشان
            // «بلوبات موجودة + لوحة غايبة» ما تحصلش أبدًا من مسار سليم — تبقى دليل عبث بس.
            if (!ledgerFile().isFile && !legacyLedgerFile().isFile) {
                ledgerSave()
                if (!ledgerFile().isFile && !legacyLedgerFile().isFile) { ErrLog.log("SEQ", tag + ": no counter ledger and it could not be written"); return false }
            }
            val prev = seqs[key] ?: 0L
            val n = nextSeq(key)
            val ok = Guard.safe(tag, false) {
                AtomicIo.write(File(dir, key), KeyHolder.keys.encrypt(Seq.frame(n, plain), name), dir); true
            }
            // البلوب (temp + fsync + rename) قبل اللوحة، واللوحة قبل ما نعلن النجاح. ولو البلوب ما وصلش
            // الحجز بيرجع مكانه، عشان اللوحة ما تسبقش القرص من الناحية التانية.
            if (ok) ledgerSave() else if ((seqs[key] ?: 0L) == n) seqs[key] = prev
            return ok
        }
    }
    /** 2026-12-11: الـAAD هو اسم الملف (F4)، والعدّاد جوّه البلوب (F4)، والفشل بيتحفظ وبيتسجل (F11). */
    fun read(name: String): ByteArray? {
        // 2026-12-11 (red team): `dir` هو lateinit؛ أي نداء قبل init كان بيرمي
        // UninitializedPropertyAccessException بدل ما يرجّع «مفيش حالة».
        if (!ready) return null
        /* 2026-12-11 (red team، المصرف التالت، كان مفتوح لحد هنا): الحراسة كانت على `commit` بس. `read`
           كانت لسه بتحوّل الاسم مسارًا: `read("../zad_corpus.pack")` بيفتح ملف بره المجلد، والاسم المتخزن
           في `stale/` محمي، لكن **المصدر** مش محمي — ولما الفك يفشل `keepStale` بينقل الملف من مكانه.
           يعني قراءة واحدة باسم فيه `../` بتشيل الكوربس. التحقق هنا قبل أي `File(dir, name)` وقبل `keepStale`. */
        if (!nameOk(name)) {
            ErrLog.log("STATE", "enc-read: refused name " + LogRedact.clean(name).take(80))
            // 2026-12-14: اسم مرفوض مش «مفيش بيانات» — طلب خراب ولازم يتعدّ.
            ReadFail.fail("crypto.name", LogRedact.clean(name).take(80), "BAD_NAME")
            return null
        }
        val stored = File(dir, diskName(name))
        // ملف قديم بالاسم المنطقي (أو في مجلد متداخل من قبل الترميز) بيتقري مرة، وبيتنقل لاسمه المشتق.
        ledgerLoad()
        if (locked) {
            ErrLog.log("CRYPTO", name + " not served: state is locked, no counter ledger survived")
            // 2026-12-14: الحالة المقفولة كانت بترجّع `null` لكل مفتاح — أي تفضيل يبان كأنه مش محفوظ.
            ReadFail.fail("crypto.locked", name, "STATE_LOCKED")
            return null
        }
        val oldPath: File? = if (stored.isFile) null else legacyFile(name)
        val f = if (stored.isFile) stored else (oldPath ?: return null)
        var legacy = false
        val opened = Guard.safe("enc-read", null as Decrypt?) { SafeRead.bytesOrNull(f, SafeRead.MAX_PACK)?.let { b ->
            val first = KeyHolder.keys.open(b, name)
            if (first is Decrypt.Ok) first else KeyHolder.keys.open(b, "").also { if (it is Decrypt.Ok) legacy = true } } }
        val raw = opened?.plainOrNull
        if (raw == null) {
            // 2026-12-14 (فقدان بيانات، وطلب main): الحالة محفوظة في النوع في [lastOpen]، مش في نصّ.
            // مفتاح ملغي ⇒ تصريح جديد · ملف متلاعب فيه ⇒ بلاغ. الاتنين كانوا `null` واحد.
            val kind = opened ?: Decrypt.NoKey
            lastOpen = kind
            if (StatePolicy.outcome(existed = true, opened = false) == StatePolicy.Outcome.LOST) keepStale(name, f, "will not authenticate")
            ErrLog.log("CRYPTO", name + " failed authentication and was ignored: " + kind.code)
            ReadFail.fail("crypto." + kind.code.lowercase(), name, kind.code + " " + (CryptoFault.last ?: ""))
            return null
        }
        if (oldPath != null && oldPath.name != stored.name) Guard.safe("enc-migrate", Unit) { if (oldPath.renameTo(stored)) ErrLog.log("STATE", name + " moved to its derived file name") }
        val (n, plain) = Seq.unframe(raw)
        if (n == null) legacy = true
        if (n != null) {
            val key = diskName(name)
            ledgerLoad(); val seen = seqs[key] ?: 0L
            if (!Seq.verdict(seen, n)) {
                keepStale(name, f, "counter " + n + " older than " + seen)
                ErrLog.log("ROLLBACK", name + ": counter " + n + " is older than " + seen + " — refused")
                ReadFail.fail("crypto.rollback", name, "counter " + n + " < " + seen)
                return null
            }
            if (n > seen) { seqs[key] = n; ledgerSave() }
        }
        if (legacy) { ErrLog.log("CRYPTO", name + " was written without a name binding; re-written with one"); writeNow(name, plain) }
        return plain }
}

/** Level: HmacManifest. The cache of file fingerprints is protected by an HMAC key that never leaves the Keystore, so a changed file cannot be matched with a rewritten fingerprint. */
object HmacManifest {
    class Entry(val size: Long, val mtime: Long, val sha: String)
    private fun body(m: Map<String, Entry>) = m.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}|${it.value.size}|${it.value.mtime}|${it.value.sha}" }
    fun save(f: File, m: Map<String, Entry>): Boolean {
        // 2026-12-13: بصمة الملفات (HMAC) — لو ما اتكتبتش، التطبيق بيعيد حساب كل حاجة بلا ما يقول؛
        // والنتيجة كانت بتتبلع في سطر واحد.
        if (SafeMode.on || KeyHolder.readOnly) return false
        val b = body(m)
        val ok = Guard.safe("manifest-write", false) {
            AtomicIo.writeText(f, KeyHolder.keys.hmac(b.toByteArray()).joinToString("") { "%02x".format(it) } + "\n" + b); true
        }
        if (!ok) WriteFaults.fail("manifest")
        return ok
    }
    /** Empty map when the file is missing, forged or damaged (everything is then re-hashed). */
    fun load(f: File): Map<String, Entry> = Guard.safe("sums-load", emptyMap()) {
        if (!f.isFile) return@safe emptyMap<String, Entry>()
        val t = SafeRead.text(f); val i = t.indexOf('\n'); val b = t.substring(i + 1)
        if (t.substring(0, i) != KeyHolder.keys.hmac(b.toByteArray()).joinToString("") { "%02x".format(it) }) { ErrLog.log("HMAC", "fingerprint cache failed its HMAC check, re-hashing everything"); return@safe emptyMap<String, Entry>() }
        b.lines().filter { it.isNotEmpty() }.let { rows ->
            // 2026-12-14: كان `associate { val p = l.split("|"); Entry(p[1], p[2], p[3]) }` — سطر مش مطابق
            // للصيغة (أو ناقص) كان بيفهرس بره الحدود فيوقع الشاشة. والأخطر: التخطّي الصامت كان بيحوّل
            // ملف حالة متلاعب بيه لملف سليم. القرار هنا **fail-closed**: أي سطر مش مطابق ⇒ الحالة كلها
            // INVALID بسبب مكتوب، و`emptyMap` (يعني كل البصمات تتعاد) — صفر تخطّي وصفر كريش.
            val out = LinkedHashMap<String, Entry>()
            val bad = ArrayList<String>()
            for ((n, l) in rows.withIndex()) {
                val p = l.split("|")
                if (p.size != 4) { bad.add("سطر " + (n + 1)); continue }
                val a = p[1].toLongOrNull(); val b2 = p[2].toLongOrNull()
                if (a == null || b2 == null) { bad.add("سطر " + (n + 1)); continue }
                out[p[0]] = Entry(a, b2, p[3])
            }
            if (bad.isNotEmpty()) {
                ErrLog.log("HMAC", "state INVALID: " + bad.size + " سطر مش مطابق للصيغة (" + bad.first() +
                    " من " + rows.size + ") — الحالة اتقفلت وكل البصمات هتتعاد")
                return@safe emptyMap<String, Entry>()
            }
            out
        } }
}

/**
 * Level: content keys (layers 1-5 of the security stack).
 *
 * Every pack and every content file gets its own random 256-bit DEK at build time. The DEKs are wrapped by
 * KEK_cert = HKDF-SHA256(signing-certificate pin, fixed salt) and shipped in the `keys.bin` asset. On the first run
 * they are unwrapped, immediately re-wrapped by a non-exportable Android Keystore key (StrongBox when the device
 * has it, TEE otherwise) and stored as `filesDir/keys.enc`; KEK_cert is wiped and never stored.
 *
 * Why this is stronger than a normal key: an APK re-signed with someone else's key derives a different KEK_cert, so
 * no DEK unwraps and every pack stays shut. That is arithmetic, not a check that can be patched out. It does not make
 * the content secret from someone who reads the app's code; it makes repackaging a much more expensive attack.
 *
 * 2026-12-11 (F1، مقيس): اللى معاه الـAPK معاه `keys.bin` والـpin، فبيشتق كل DEK — ده مقيس في
 * `ContentSealingLevelTest` مش مُدّعى. يعنى الطبقة دى تشويش (obfuscation) وليست سرية: بتزوّد تكلفة إعادة
 * التغليف، وما بتمنعش قراءة المحتوى من اللى فكّ الكود. أى كلام للمستخدم بيقول غير كده لازم يتصلّح.
 *
 * 2026-12-13 (سطر واحد للحقيقة): `keys.bin` **مشحون في الـAPK** — التشفير بيمنع الاستخراج العابر،
 * مش الاستخراج المتعمّد. اللى معاه الـAPK والـpin بيشتق الـDEK.
 */
object KeyRing {
    private const val SALT = "zad-muslim-kek-v1"
    private const val INFO = "content-dek"
    private val deks = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    @Volatile var state = "not loaded"; private set

    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, len: Int = 32): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256")); val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256")); mac.update(info); mac.update(1)
        return mac.doFinal().copyOf(len)
    }

    fun kekCert(pin: String): ByteArray =
        hkdf(pin.toByteArray(Charsets.US_ASCII), SALT.toByteArray(Charsets.US_ASCII), INFO.toByteArray(Charsets.US_ASCII))

    fun dek(id: String): ByteArray? = deks[id]
    val count: Int get() = deks.size
    /** Ids that currently hold an unwrapped key. Used by the structural pack/key check, never by a fixed count. */
    fun ids(): Set<String> = deks.keys.toSet()

    /** للاختبارات فقط: يُفرغ الـring كأن العملية بدأت من جديد. */
    internal fun forget() { deks.clear(); state = "not loaded" }

    /** Unwraps the four shares of one DEK. Four separate GCM operations under one key and one nonce would leak the
     *  XOR of the shares, so the shares are wrapped together as a single 128-byte plaintext. */
    private fun open(kek: ByteArray, wrapNonce: ByteArray, blob: ByteArray): ByteArray? = Guard.safe<ByteArray?>("kek-unwrap", null) {
        if (wrapNonce.size != 12 || blob.size != 128 + 16) return@safe null
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(128, wrapNonce))
        c.updateAAD("keys.bin".toByteArray(Charsets.US_ASCII))
        val packed = c.doFinal(blob)
        val out = ByteArray(32)
        for (i in 0 until 32) out[i] = (packed[i].toInt() xor packed[32 + i].toInt() xor packed[64 + i].toInt() xor packed[96 + i].toInt()).toByte()
        java.util.Arrays.fill(packed, 0)
        out
    }

    /** Unwraps every entry of a keys.bin text under [pin] and returns how many DEKs opened. A seam for the tests: no
     *  asset, no device, the same code path load() uses. */
    fun openWith(text: String, pin: String): Int {
        if (!text.startsWith("ZADKEYS1")) return 0
        val kek = kekCert(pin); var ok = 0
        for (line in text.lines().drop(1)) {
            val p = line.trim().split(' '); if (p.size != 3) continue
            val dek = open(kek, hexToBytes(p[1]) ?: continue, hexToBytes(p[2]) ?: continue) ?: continue
            deks[p[0]] = dek; ok++
        }
        java.util.Arrays.fill(kek, 0)                    // KEK_cert never outlives the first run
        return ok
    }

    /** فك مفتاح واحد (DEK) من نص keys.bin بالـpin، من غير ما يلمس الـring المشترك — للاختبارات وأدوات
     *  التشخيص اللي بتفتح حزمة واحدة. الـKEK بيتمسح في finally، والـDEK الراجع مسؤولية المنادي. */
    fun dekFor(text: String, id: String, pin: String): ByteArray? {
        if (!text.startsWith("ZADKEYS1")) return null
        val kek = kekCert(pin)
        try {
            for (line in text.lines().drop(1)) {
                val p = line.trim().split(' ')
                if (p.size != 3 || p[0] != id) continue
                return open(kek, hexToBytes(p[1]) ?: continue, hexToBytes(p[2]) ?: continue)
            }
            return null
        } finally { java.util.Arrays.fill(kek, 0) }
    }

    private fun hexToBytes(s: String): ByteArray? = if (s.length % 2 != 0) null else ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    /** true when at least one DEK is available. Any failure leaves the app running with the packs hidden, never crashed. */
    fun load(ctx: Context, asset: String = "keys.bin", certPin: String? = null): Boolean {
        // The KEK must come from the certificate this APK is ACTUALLY signed with, not from the embedded pin: only then
        // does an APK re-signed with another key derive a different KEK and stay shut. A debug build therefore has to be
        // signed with the release key as well (app/build.gradle.kts does that), otherwise the packs stay closed by design.
        // 2026-12-13: الحكم بقى واحد مع SignatureGuard.verify. على مضيف اختبار مفيش signingInfo، فـ`actual` بترجع null؛
        // `verify()` بيقراها «مش متقاس» (Security.kt:100) والـkeyring كان لسه بيقراها «مفيش شهادة» ⇒ الحزم ما بتفتحش في أي
        // تست JVM ⇒ كل شاشة محتوى بتقع على «تعذّر تحميل محتوى هذه الشاشة» (٦٥ من ٩٨) و`Packs.ready=false`.
        // الحزمة مختومة بالشهادة المتوقّعة، فالمفتاح بيتحسب منها؛ وعلى أي جهاز حقيقي `actual` مش بترجع null فالفرع ما بيتنفّذش.
        val actualPin = certPin ?: SignatureGuard.actual(ctx)
        // 2026-12-14: نفس ثغرة `verify` بالحرف — `actual` بترجّع null للغياب **وللرفض**، فالفرع ده كان بيفتح
        // الـkeyring بالشهادة المتوقّعة لو الشهادة موجودة ومرفوضة. الشرط بقى يشترط **غياب الشهادة فعلًا**.
        val pin = actualPin ?: if (SignatureGuard.onJvmHost() && !SignatureGuard.signersPresent(ctx)) {
            ErrLog.log("KEYRING", "not measured: no signingInfo on a JVM host — opening with the pinned release certificate")
            CertPolicy.EXPECTED_CERT_SHA256
        } else null
        if (pin.isNullOrBlank()) { ErrLog.log("KEYRING", "no signing certificate readable"); Snapshot.withMutableSnapshot { state = "no certificate" }; return false }
        return loadFrom(ctx.filesDir, pin) {
            AssetIo.open(ctx, asset).use { SafeRead.bytesOrNull(it, SafeRead.MAX_CONTENT)?.toString(Charsets.US_ASCII) } ?: ""
        }
    }

    /** نفس المسار بلا Context: مجلد + pin + نص keys.bin. البوابة بتستخدمه من JVM عادى، فالمسار كله مقيس في البناء. */
    internal fun loadFrom(dir: File, pin: String, keysBin: () -> String): Boolean = Guard.safe("keyring", false) {
        val f = File(dir, "keys.enc")
        var rewrap = false
        if (f.isFile) {
            val plain = SafeRead.bytesOrNull(f, SafeRead.MAX_PACK)?.let { b -> KeyHolder.keys.decrypt(b, "keys.enc") ?: KeyHolder.keys.decrypt(b, "") }
            if (plain != null) {
                // 2026-12-11 (F3): جيل أقدم ⇒ إعادة تغليف بالمفتاح الحالى، جيل أحدث ⇒ رفض.
                val (gen, rest) = KeyGen.parse(String(plain, Charsets.UTF_8))
                when (KeyGen.decide(gen)) {
                    KeyGen.Decision.REFUSE -> {
                        ErrLog.log("KEYRING", "keys.enc generation " + gen + " is newer than this build (" + KeyGen.CURRENT + "); refused")
                        Snapshot.withMutableSnapshot { state = "keys.enc from a newer build" }
                        java.util.Arrays.fill(plain, 0); return@safe false
                    }
                    KeyGen.Decision.REWRITE -> {
                        parse(rest.toByteArray(Charsets.UTF_8)).forEach { (k, v) -> deks[k] = v }
                        rewrap = true
                        ErrLog.log("KEYRING", "keys.enc generation " + gen + " -> " + KeyGen.CURRENT + "; re-wrapping under this device key")
                    }
                    KeyGen.Decision.KEEP -> parse(rest.toByteArray(Charsets.UTF_8)).forEach { (k, v) -> deks[k] = v }
                }
                java.util.Arrays.fill(plain, 0)
                if (!rewrap) { Snapshot.withMutableSnapshot { state = keyLabel() + ", " + deks.size + " packs" }; return@safe deks.isNotEmpty() }
            }
            // مش بيتفك بالمفتاح الحالى: مفتاح الجهاز اتغيّر، أو الملف اتكتب بمفتاح مؤقت. بنكمل لـkeys.bin ونعيد التغليف
            // بدل ما الحزم تقفل للأبد والمحتوى موجود في الأصل.
            ErrLog.log("KEYRING", "keys.enc failed authentication and was ignored; re-opening from keys.bin")
        }
        if (rewrap && deks.isNotEmpty()) {
            val rot = KeyGen.compose(KeyGen.CURRENT, String(bodyBytes(), Charsets.UTF_8)).toByteArray(Charsets.UTF_8)
            if (SafeMode.on || KeyHolder.readOnly || !KeyHolder.persistent) ErrLog.log("KEYRING", "keys.enc not re-wrapped: no persistent device key")
            else Guard.safe("keys-enc-rot", Unit) { AtomicIo.write(f, KeyHolder.keys.encrypt(rot, "keys.enc")) }
            java.util.Arrays.fill(rot, 0)
            Snapshot.withMutableSnapshot { state = "generation " + KeyGen.CURRENT + ", " + deks.size + " packs" }
            return@safe deks.isNotEmpty()
        }
        val text = keysBin()
        if (!text.startsWith("ZADKEYS1")) { ErrLog.log("KEYRING", "keys.bin has an unknown header"); Snapshot.withMutableSnapshot { state = "bad keys.bin" }; return@safe false }
        val ok = openWith(text, pin)
        if (ok == 0) {
            ErrLog.log("KEYRING", "no DEK unwrapped: this build was not signed with the certificate the content was sealed for")
            Snapshot.withMutableSnapshot { state = "sealed to another certificate" }; return@safe false
        }
        // V92: الكتابة مسموحة بس لما المفتاح يكون من الـKeystore (بيعيش بعد إعادة التشغيل). مفتاح في الذاكرة
        // بيكتب ملف مستحيل يتفك بعد كده، وسطر الحالة كان بيقول «re-wrapped by the device key» وهو software.
        val body = bodyBytes()
        if (SafeMode.on || KeyHolder.readOnly || !KeyHolder.persistent) {
            val why = when {
                SafeMode.on -> "safe mode"
                KeyHolder.readOnly -> "no device key (read-only)"
                else -> KeyHolder.keys.kind + " key is in memory only"
            }
            ErrLog.log("KEYRING", "keys.enc not written: " + why)
            Snapshot.withMutableSnapshot { state = "first run, " + ok + " packs, nothing written (" + KeyHolder.keys.kind + " key)" }
        } else {
            // 2026-12-13: لو keys.enc ما اتكتبش، المفاتيح هتتولد من جديد في الإقلاع الجاي والمحتوى
            // المشفّر بيهم يبقى غير قابل للفتح. الفشل بيتعدّ ويظهر، مش يتبلع.
            val wrapped = Guard.safe("keys-enc", false) {
                AtomicIo.write(f, KeyHolder.keys.encrypt(KeyGen.compose(KeyGen.CURRENT, String(body, Charsets.UTF_8)).toByteArray(Charsets.UTF_8), "keys.enc")); true
            }
            if (!wrapped) WriteFaults.fail("keys-enc")
            Snapshot.withMutableSnapshot {
                state = "first run, " + ok + " packs re-wrapped by the device key" + (if (wrapped) "" else " — keys.enc NOT written")
            }
        }
        java.util.Arrays.fill(body, 0)
        ok > 0
    }

    /** "id <hexdek>" straight out of [b]: a hex String of a DEK cannot be wiped, a ByteArray can. */
    private fun parse(b: ByteArray): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>(); var i = 0
        while (i < b.size) {
            var j = i; while (j < b.size && b[j] != '\n'.code.toByte()) j++
            var sp = i; while (sp < j && b[sp] != ' '.code.toByte()) sp++
            if (sp > i && sp < j - 1 && (j - sp - 1) % 2 == 0) {
                val k = ByteArray((j - sp - 1) / 2); var good = true
                for (n in k.indices) {
                    val hi = hexVal(b[sp + 1 + n * 2]); val lo = hexVal(b[sp + 2 + n * 2])
                    if (hi < 0 || lo < 0) { good = false; break }
                    k[n] = ((hi shl 4) or lo).toByte()
                }
                if (good) out[String(b, i, sp - i, Charsets.US_ASCII)] = k else java.util.Arrays.fill(k, 0)
            }
            i = j + 1
        }
        return out
    }

    private fun hexVal(c: Byte): Int { val v = c.toInt() and 0xff
        return when { v >= 48 && v <= 57 -> v - 48; v >= 97 && v <= 102 -> v - 87; v >= 65 && v <= 70 -> v - 55; else -> -1 } }

    /** "device key" only when the key outlives the process; a software key says so. */
    private fun keyLabel(): String = if (KeyHolder.persistent) "device key" else KeyHolder.keys.kind + " key (memory only)"

    /** "id <hexdek>" lines as bytes, sized exactly: nothing here is a String, and the caller wipes it. */
    private fun bodyBytes(): ByteArray {
        val entries = deks.entries.sortedBy { it.key }
        var n = 0; for (e in entries) n += e.key.length + 1 + e.value.size * 2 + 1
        val out = ByteArray(n); var p = 0
        for (e in entries) {
            for (c in e.key) out[p++] = c.code.toByte()
            out[p++] = ' '.code.toByte()
            for (b in e.value) { val v = b.toInt() and 0xff; out[p++] = HEX[v ushr 4].code.toByte(); out[p++] = HEX[v and 15].code.toByte() }
            out[p++] = '\n'.code.toByte()
        }
        return out
    }
}
