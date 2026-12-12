/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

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

    /** اسم الأصل المضغوط جوه الـAPK. */
    const val ASSET = "oi_search.idx.gz"

    /** اسم الملف المفكوك في `filesDir`. */
    const val NAME = "oi_search.idx"

    /** حجم الفهرس المفكوك بالبايت (مثبّت: ١٠٣٬٩٩٦ قسمًا × بناء حتمي). أي رقم تاني = فك ضغط ناقص. */
    const val BYTES = 8_929_742L

    /** آخر فتح: حجم الملف، وزمّنه، وهل جه من فك ضغط جديد. */
    class Open(val index: SearchIndex, val bytes: Long, val ms: Long, val inflated: Boolean)

    /** عدّاد الفتح: لازم يفضل ١ طول عمر التطبيق — ده إثبات إن البحث ما بيفتحش الفهرس كل مرة. */
    @Volatile var opens: Int = 0
        private set

    /** مسار الملف المفكوك — بيتعرض في شاشة الفحص. */
    fun path(): File? = try { File(DataStore.dir.parentFile, NAME) } catch (e: Throwable) { null }

    /**
     * يفتح الفهرس المشحون، أو `null` لو مش مشحون في الـAPK ده.
     * بيفك الضغط مرة واحدة بس (وبيتحقق من الحجم بعد الفك)، وبعدها بيفتح الملف.
     */
    fun open(): Open? {
        val t0 = System.nanoTime()
        val dir = try { DataStore.dir.parentFile } catch (e: Throwable) {
            ErrLog.log("zsi", "filesDir مش جاهز: " + e.javaClass.simpleName)
            return null
        }
        val out = File(dir, NAME)
        var inflated = false
        if (!out.isFile || out.length() != BYTES) {
            val loader = BookPack.assetBytesLoader ?: run {
                ErrLog.log("zsi", "asset loader مش جاهز")
                return null
            }
            val gz = try { loader(ASSET) } catch (e: Throwable) {
                ErrLog.log("zsi", "قراءة " + ASSET + " فشلت: " + e.javaClass.simpleName)
                null
            } ?: return null
            val tmp = File(dir, NAME + ".tmp")
            try {
                GZIPInputStream(ByteArrayInputStream(gz)).use { ins ->
                    FileOutputStream(tmp).use { fos -> ins.copyTo(fos, 1 shl 16) }
                }
            } catch (e: Throwable) {
                ErrLog.log("zsi", "فك الضغط فشل: " + e.javaClass.simpleName)
                tmp.delete()
                return null
            }
            if (tmp.length() != BYTES) {
                ErrLog.log("zsi", "حجم المفكوك " + tmp.length() + " مش " + BYTES)
                tmp.delete()
                return null
            }
            if (out.exists() && !out.delete()) { tmp.delete(); return null }
            if (!tmp.renameTo(out)) { tmp.delete(); return null }
            inflated = true
        }
        val ix = try { SearchIndex.open(out) } catch (e: Throwable) {
            ErrLog.log("zsi", "فتح الفهرس فشل: " + e.javaClass.simpleName + " " + (e.message ?: ""))
            return null
        }
        opens++
        val ms = (System.nanoTime() - t0) / 1_000_000
        return Open(ix, out.length(), ms, inflated)
    }
}
