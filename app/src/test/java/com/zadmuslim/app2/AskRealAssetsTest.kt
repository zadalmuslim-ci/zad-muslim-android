/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.AskBook
import zadcore.AskData
import zadcore.QAsk
import zadcore.Reader

/**
 * 2026-12-12: بنك الأسئلة كان بيقرا صفر جزء من الكتالوج و`AskIndex.sources` بيقول «ناقص ٠»، و`QAskTest`
 * أخضر على كتاب مزروع (`data/oi/z90001.js`). التست ده بيقيس **الأصول المشحونة نفسها**: كل مسار في
 * [ZadAskReader.paths] (٤ أصول + ٢١ جزءًا) لازم يتقرا، وفك ضغط lzma بيمشي على [LazyData] الحقيقي.
 * لو جزء واحد ناقص أو اتشال من الشجرة، التست بيفشل ويقول اسمه.
 */
class AskRealAssetsTest {

    @Test fun everyRequiredSourceIsReadableOnTheShippedAssets() {
        val root = assetsRoot()
        val r = DiskAskReader(root)
        val paths = r.paths()
        assertEquals("٤ أصول + ٢١ جزءًا", 25, paths.size)
        val missing = paths.filter { r.text(it) == null }
        assertEquals("مسارات مطلوبة ومش مقروءة: " + missing, 0, missing.size)

        val idx = AskData.build(r)
        assertEquals("مصادر مسجّلة ناقصة: " + idx.sources, 0, idx.sources.count { it.startsWith("ناقص") })
        assertEquals(6236, idx.ayahs.size)
        assertEquals(114, idx.surahs.size)
        // المقاس 2026-12-12: ١٩٣٨ حديثًا من `had_arbaeen.js` + `riyad.js` (باقي المجموعات على قارئ المكتبة).
        assertTrue("الأحاديث صفر", idx.hadiths.size > 0)

        // نطاق «كتاب معيّن»: ٢١ جزءًا · ٣٨٧٠ قسمًا. قبل التوصيل كان بيرد «مش قادر أحسب ده».
        val book = QAsk.ask(idx, "كم فصل في البداية والنهاية")
        assertTrue("نطاق الكتاب لسه مش بيرد: " + book.note, book.understood && book.number > 0)
    }
}

/** جذر الأصول: من `user.dir` لفوق — تشغيل Gradle بيبدأ من مجلد الموديول أو من الجذر. */
private fun assetsRoot(): File {
    var d: File? = File(System.getProperty("user.dir")).absoluteFile
    while (d != null) {
        val a = File(d, "app/src/main/assets"); if (a.isDirectory) return a
        val b = File(d, "src/main/assets"); if (b.isDirectory) return b
        d = d.parentFile
    }
    throw IllegalStateException("مجلد الأصول مش موجود من " + System.getProperty("user.dir"))
}

/** الأصول بتتشحن تحت `vol/` وبعض الملفات في الجذر — نفس اللي `BookPack.volumeJs` بيجرّبه. */
private fun diskFile(root: File, path: String): File? =
    listOf(File(root, path), File(root, "vol/" + path)).firstOrNull { it.isFile }

/** نفس مسارات [ZadAskReader] وكتالوجه بالحرف؛ القراءة من القرص بدل أصول أندرويد. */
private class DiskAskReader(private val root: File) : Reader {
    override fun paths(): List<String> = ZadAskReader.paths()
    override fun catalog(): List<AskBook> = ZadAskReader.catalog()
    override fun readable(path: String): Boolean = diskFile(root, path) != null
    override fun text(path: String): String? {
        val f = diskFile(root, path) ?: return null
        if (!path.endsWith(".lzma")) return f.readText()
        val r = LazyData.decode(f.readBytes())
        return if (r is LazyData.Result.Ok) String(r.bytes, Charsets.UTF_8) else null
    }
}
