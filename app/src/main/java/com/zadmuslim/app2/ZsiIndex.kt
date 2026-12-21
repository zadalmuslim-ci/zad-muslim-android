/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import zadcore.SearchIndex
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

/**
 * فهرس البحث المشحون داخل الـAPK (`assets/oi_search.idx.gz`).
 *
 * **مرة واحدة، وبعد كده ملف مفتوح:** الضغط بيتفك إلى `filesDir/oi_search.idx` أول تشغيل (لو مش موجود أو
 * حجمه مختلف)، وبعدها [SearchIndex.open] بيتنادى **مرة واحدة** وبيفضل مفتوح على القرص. البحث نفسه
 * ما بيفكش ضغط ولا بيفتح ملف — [opens] بيعدّ الفتحات عشان الرقم ده يبان في السجل بدليل مش بوعد.
 *
 * لو الأصل مش موجود (بناء من غير الفهرس) الدالة بترجّع `null` — والمسار البديل هو اللي بيشتغل،
 * و[zadcore.LibFastRoute] هو اللي بيقرر، مش الشاشة.
 */
object ZsiIndex {

    /** اسم الأصل المضغوط جوه الـAPK — الاسم المنطقي المفضّل. */
    const val ASSET = "oi_search.idx.gz"

    /**
     * 2026-12-13 (عيب مقيس): الكود كان بيفتح اسم واحد (`oi_search.idx.gz`) والشجرة بتشحن
     * `oi_search.idx.gz.gz` (10,164,314 بايت) — فالفهرس ما كانش بيتفتح أصلًا.
     * AGP بيفك `*.gz` وقت التعبئة، والبناء ممكن يضغط مرتين، فالاسم اللي بيوصل للـAPK مش مضمون.
     * الحل: بنجرّب الأسماء المحتملة بالترتيب، وبنفكّ **حسب الامتداد اللي لقيناه**.
     */
    val CANDIDATES: List<String> = listOf(
        "oi_search.idx.xz", "oi_search.idx.gz", "oi_search.idx",
    )

    /** اسم الملف المفكوك في `filesDir`. */
    const val NAME = "oi_search.idx"

    /**
     * 2026-12-13 (محقق مستقل): بصمة البايتات المفكوكة، مكتوبة وقت الفك.
     * 2026-12-14 (أمر main): بقت **تشخيص**، مش أساس قبول. القبول بقى على بصمة الأصل المشحون
     * (`Integrity.pin`) — بصمة التطبيق كتبها بنفسه عمرها ما تبقى إثبات إن الأصل سليم.
     */
    const val SHA_NAME = "oi_search.idx.sha"

    /** بصمة الأصل المشحون: يكتبها البناء في `assets/oi_search.stamp` (md5 ملف الـ`.gz`). مفيش رقم بالإيد. */
    const val STAMP_ASSET = "oi_search.stamp"

    /** آخر فتح: حجم الملف، وزمّنه، وهل جه من فك ضغط جديد. */
    class Open(val index: SearchIndex, val bytes: Long, val ms: Long, val inflated: Boolean)

    /** عدّاد الفتح: لازم يفضل ١ طول عمر التطبيق — ده إثبات إن البحث ما بيفتحش الفهرس كل مرة. */
    @Volatile var opens: Int = 0
        private set

    /** سبب آخر فشل في فتح الفهرس المشحون، أو `null` لو الفتح نجح.
     *  2026-12-14: كل مسار فشل كان بيرجّع `null` بس، فاللي برّا كان بيقول
     *  «no-shipped-index» وهو مايعرفش إذا كان الأصل مش موجود، ولا الفكّ فشل، ولا الملف مش فهرس. */
    @Volatile var lastFault: String? = null
        private set

    /** مسار الملف المفكوك — بيتعرض في شاشة الفحص. */
    fun path(): File? = try { File(DataStore.dir.parentFile, NAME) } catch (e: Throwable) { null }

    /**
     * يفتح الفهرس المشحون، أو `null` لو مش مشحون في الـAPK ده.
     * بيفك الضغط مرة واحدة بس (وبيتحقق من الحجم بعد الفك)، وبعدها بيفتح الملف.
     */
    /** بصمة الملف المفكوك، أو null لو مش مقروء (null = مش متحقق، مش «سليم»). */
    /** أول ٤ بايت بالهيكس — للتشخيص لما الأصل يبقى بنوع مش متوقع. */
    private fun hex4(b: ByteArray): String {
        val n = minOf(4, b.size)
        val sb = StringBuilder()
        for (i in 0 until n) sb.append(String.format("%02x", b[i]))
        return sb.toString()
    }

    /** هل البايتات فهرس ZSI1 خام؟ (5a 53 49 31) */
    private fun isZsi1(b: ByteArray): Boolean =
        b.size >= 4 && b[0] == 0x5a.toByte() && b[1] == 0x53.toByte() &&
            b[2] == 0x49.toByte() && b[3] == 0x31.toByte()

    private fun shaOf(f: File): String? = try {
        if (f.isFile) SafeRead.sha256(f) else null
    } catch (e: Throwable) {
        ErrLog.log("zsi", "حساب بصمة المفكوك فشل: " + e.javaClass.simpleName)
        // بصمة مش محسوبة = «مش متحقّق»، وده مش «سليم».
        ReadFail.fail("zsi.sha", f.name, e.javaClass.simpleName)
        null
    }

    /** بصمة أي أصل مشحون بالـsha نفسه — تلاقي البصمة حتى لو الاسم المشحون اتغير. null = مفيش بصمة. */
    private fun pinByContent(sha: String): String? =
        (Integrity.FILES.values.asSequence() + Integrity.VOL_FILES.values.asSequence() +
            Integrity.HADITH_FILES.values.asSequence()).firstOrNull { it.first == sha }?.first

    fun open(): Open? {
        val t0 = System.nanoTime()
        lastFault = null
        val dir = try { DataStore.dir.parentFile } catch (e: Throwable) {
            ErrLog.log("zsi", "filesDir مش جاهز: " + e.javaClass.simpleName)
            lastFault = ReadFail.fail("zsi.open", "filesDir", e.javaClass.simpleName)
            return null
        }
        val out = File(dir, NAME)
        val stamp = File(dir, STAMP_ASSET)
        val shaFile = File(dir, NAME + ".sha")
        var inflated = false
        // 2026-12-12: الفهرس اللي في filesDir كان بيتفتح لو بيفتح، والأصل المشحون ما بيتقريش تاني.
        // يعني أي نسخة جديدة من oi_search.idx.gz (تغطية أوسع) مكانت هتوصل لجهاز فتح التطبيق قبل كده.
        // البصمة بقت من البناء (oi_search.stamp = md5 الـ.gz): مختلفة ⇒ المفكوك القديم بيتشال ويتفك من جديد.
        val assetStamp = try { BookPack.rootLoader?.invoke(STAMP_ASSET)?.trim() ?: "" } catch (e: Throwable) {
            // 2026-12-14: الختم المشحون لو مش مقروء، مقارنته بتتخطّى والنسخة القديمة
            // من الفهرس بتفضل مستخدمة بعد تحديث الأصل — وده مش «مفيش ختم».
            ReadFail.fail("zsi.stamp", STAMP_ASSET, e.javaClass.simpleName)
            ""
        }
        val localStamp = try { if (stamp.isFile) stamp.readText().trim() else "" } catch (e: Throwable) { "" }
        // 2026-12-14 (سلسلة المصدر): اللي المفكوك بيتقبل عليه هو بصمة **الأصل المشحون** من `Integrity`،
        // مش `oi_search.idx.sha` اللي التطبيق كتبه بنفسه. الاسم المشحون مش مضمون (CANDIDATES)، فالبصمة
        // بتتاخد بالاسم الأول؛ ولو الاسم مش في الخرايط بتتاخد بالمحتوى بعد تحميل البايتات.
        val expected: String? = CANDIDATES.asSequence().mapNotNull { c -> Integrity.pin(c)?.first }.firstOrNull()
        if (assetStamp.isNotEmpty() && assetStamp != localStamp) {
            out.delete()
            stamp.delete()
        }
        // 2026-12-12 (الأب): كان فيه `BYTES` مكتوب بالإيد (8,929,742) بيتقارن بحجم المفكوك، والفهرس
        // الحقيقي 6,407,665 بايت — يعني كل APK كان بيرمي المفكوك ويفضل على «الفهرس لسه ما اتبناش».
        // رقم مكتوب بالإيد بيتقارن بأصل متغيّر = فشل مضمون. الرقم اتشال، والصلاحية بقت **الملف بيفتح
        // فعلًا**: `SearchIndex.open` هو اللي بيتحقق من السلامة (رأس الفهرس وأطواله)، مش عدد في الكود.
        // 2026-12-13 (محقق مستقل): كان الفهرس المفكوك بيتقبل لو «بيفتح» بنيويًا، والختم الوحيد
        // المقارَن هو md5 الأصل المشحون — يعني اللي بيقدر يكتب في filesDir يكتب الختم معاه.
        // دلوقتي البايتات نفسها ليها بصمة: مش مطابقة أو مش موجودة ⇒ حذف وإعادة فك من الأصل المشحون.
        var ix: SearchIndex? = if (out.isFile && expected != null && shaOf(out) == expected) {
            try { SearchIndex.open(out) } catch (e: Throwable) {
                ErrLog.log("zsi", "النسخة المفكوكة القديمة مش مقروءة، هتفك من الأصل: " + e.javaClass.simpleName)
                out.delete()
                null
            }
        } else null
        if (ix == null) {
            val loader = BookPack.assetBytesLoader ?: run {
                ErrLog.log("zsi", "asset loader مش جاهز")
                lastFault = ReadFail.fail("zsi.open", "assetBytesLoader", "مش موصّل")
                return null
            }
            var picked = ""
            var gz: ByteArray? = null
            for (cand in CANDIDATES) {
                val b = try { loader(cand) } catch (e: Throwable) { null }
                if (b != null && b.isNotEmpty()) { picked = cand; gz = b; break }
            }
            if (gz == null) {
                ErrLog.log("zsi", "مفيش أصل فهرس تحت أي اسم من: " + CANDIDATES.joinToString(" · "))
                lastFault = ReadFail.fail("zsi.open", CANDIDATES.joinToString("|"), "مفيش أصل مشحون")
                return null
            }
            // 2026-12-14 (أمر main): البايتات تتقارن بالبصمة **قبل** الفك. مفيش بصمة ⇒ رفض بالاسم،
            // مش «الشكل سليم يبقى ماشي». الرفض بيتكتب بالاسم والمتوقع والموجود.
            val got = sha256Hex(gz)
            val want = expected ?: pinByContent(got)
            if (want == null) {
                ErrLog.log("zsi", "«" + picked + "»: مفيش بصمة في Integrity لأي اسم من " + CANDIDATES.joinToString(" · ") +
                    " ولا بصمة مطابقة للمحتوى (" + got.take(12) + "…) — مش هيتفك")
                return null
            }
            if (want != got) {
                ErrLog.log("zsi", "«" + picked + "»: البصمة مش مطابقة — متوقع " + want + "، موجود " + got)
                return null
            }
            // 2026-12-13 (عيب مقيس): الامتداد بيكدب. الشحنة `oi_search.idx.gz` والـFIRST4 = 5a534931
            // (ZSI1 خام) — AGP فكّ الـgzip الخارجي وقت التعبئة. فأي فك «حسب الاسم» بيفشل هنا:
            // GZIPInputStream على ZSI1 بيرمي استثناء. الفك بقى **حسب البايتات**:
            //   1f 8b ⇒ gzip (طبقة أو أكتر)
            //   5a 53 49 31 ⇒ ZSI1 خام، يتكتب زي ما هو
            //   غير كده ⇒ ErrLog بالاسم وأول ٤ بايت، وnull صريح — مش سقوط صامت
            ErrLog.log("zsi", "فهرس البحث: الأصل المشحون = " + picked + " (" + gz.size + " بايت) first4=" + hex4(gz))
            val tmp = File(dir, NAME + ".tmp")
            try {
                var cur: ByteArray = gz
                var layers = 0
                while (layers < 4 && cur.size >= 2 &&
                    cur[0] == 0x1f.toByte() && cur[1] == 0x8b.toByte()) {
                    cur = GZIPInputStream(ByteArrayInputStream(cur)).use { it.readBytes() }
                    layers++
                }
                if (!isZsi1(cur)) {
                    ErrLog.log("zsi", "الأصل المشحون مش gzip ومش ZSI1: asset=" + picked +
                        " first4=" + hex4(cur) + " gzipLayers=" + layers)
                    lastFault = ReadFail.fail("zsi.open", picked, "الأصل مش ZSI1: first4=" + hex4(cur))
                    tmp.delete()
                    return null
                }
                FileOutputStream(tmp).use { fos -> fos.write(cur) }
            } catch (e: Throwable) {
                ErrLog.log("zsi", "فك الضغط فشل: " + e.javaClass.simpleName)
                lastFault = ReadFail.fail("zsi.open", picked, "فك الضغط فشل: " + e.javaClass.simpleName)
                tmp.delete()
                return null
            }
            if (out.exists() && !out.delete()) {
                lastFault = ReadFail.fail("zsi.open", NAME, "مقدرتش أشيل المفكوك القديم")
                tmp.delete(); return null
            }
            if (!tmp.renameTo(out)) {
                lastFault = ReadFail.fail("zsi.open", NAME, "نقل المفكوك فشل (rename)")
                tmp.delete(); return null
            }
            ix = try { SearchIndex.open(out) } catch (e: Throwable) {
                ErrLog.log("zsi", "المفكوك مش فهرس صالح: " + e.javaClass.simpleName + " " + (e.message ?: ""))
                lastFault = ReadFail.fail("zsi.open", NAME, "مش فهرس صالح: " + e.javaClass.simpleName)
                out.delete()
                return null
            }
            inflated = true
            if (assetStamp.isNotEmpty()) {
                try { AtomicIo.write(stamp, assetStamp.toByteArray(Charsets.UTF_8)) } catch (e: Throwable) {
                    ErrLog.log("zsi", "كتابة بصمة الفهرس فشلت: " + e.javaClass.simpleName)
                }
            }
            // المفكوك لازم يطابق الأصل المشحون اللي اتفحص فوق، مش بس يفتح بنيويًا.
            try {
                val h = shaOf(out)
                if (h == null || h != got) {
                    ErrLog.log("zsi", "المفكوك مش مطابق للأصل المشحون — متوقع " + got + "، موجود " + (h ?: "مفيش"))
                    out.delete()
                    return null
                }
                AtomicIo.write(shaFile, h.toByteArray(Charsets.UTF_8))
            } catch (e: Throwable) {
                ErrLog.log("zsi", "كتابة بصمة المفكوك فشلت: " + e.javaClass.simpleName)
            }
        }
        opens++
        val ms = (System.nanoTime() - t0) / 1_000_000
        return Open(ix, out.length(), ms, inflated)
    }
}
