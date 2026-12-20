/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.IsnadParser
import zadcore.Takhrij

/**
 * القياس الحقيقي على الكوربس المشحون — الأرقام اللي محمد طلبها، مقيسة مش موعودة:
 *
 *  ١ نسبة الأحاديث اللي فيها سند قابل للاستخراج
 *  ٢ متوسط عدد رجال السند
 *  ٣ نسبة الأحاديث اللي متنها موجود في أكتر من كتاب (أدنى قياس: أول ٨ كلمات مطبَّعة من المتن)
 *  ٤ وجود قاعدة رجال في المشحون: كام ملف اتفتح، وكام ترجمة اتقرت، وكام راوٍ من السند ليه ترجمة
 *
 * القاعدة: من غير الحزمة مفيش أرقام. التست بيتسجّل UNMEASURED في build/test-out/unmeasured.txt
 * ومش بيقول PASS — الأخضر الكاذب على قياس محتوى أسوأ من قياس غايب.
 *
 * التشغيل:  ./gradlew :app:testDebugUnitTest --tests '*IsnadCorpusMeasureTest'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IsnadCorpusMeasureTest {

    private fun pct(n: Long, of: Long): String =
        if (of <= 0) "n/a" else String.format(Locale.US, "%.1f", 100.0 * n / of)

    @Test fun measuresIsnadAndTakhrijOverTheShippedCorpus() {
        val pack: File = try { CorpusPath.pack() } catch (e: Throwable) { File("testdata/zad_corpus.pack") }
        if (!Unmeasured.gate("isnad-corpus-measure", pack, "حزمة المحتوى مش موجودة — القياس محتاج zad_corpus.pack")) return
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Packs.init(app)
        val reader = TestPacks.open(pack, "zad_corpus")
        BookPack.corpusReader = reader

        var total = 0
        var withChain = 0
        var narrSum = 0L
        var withGaps = 0
        var longest = 0
        val keys = ArrayList<String>(60000)
        val keyBooks = HashMap<String, MutableSet<String>>(1 shl 15)
        val names = ArrayList<String>(60000)
        val unread = ArrayList<String>()

        for (b in TakhrijIndex.BOOKS) {
            val book = Hadiths.load(b.varName, b.file)
            if (book == null) { unread.add(b.label); continue }
            for (r in book.hadiths) {
                total++
                val p = IsnadParser.parse(r.text)
                if (p.hasChain) {
                    withChain++
                    narrSum += p.narrators.size
                    if (p.narrators.size > longest) longest = p.narrators.size
                    for (n in p.narrators) names.add(n.name)
                }
                if (p.gaps.isNotEmpty()) withGaps++
                val k = Takhrij.matnKey(p.matn)
                keys.add(k)
                if (k.isNotEmpty()) keyBooks.getOrPut(k) { HashSet() }.add(b.label)
            }
        }

        var multi = 0
        for (k in keys) if (k.isNotEmpty() && (keyBooks[k]?.size ?: 0) > 1) multi++

        // قاعدة الرواة: الملفات اللي فتحت فعلًا، والتراجم اللي اتقرت، والرجال اللي ليهم ترجمة.
        val rijalFiles = Rijal.filesShipped()
        val rijalEntries = Rijal.entries()
        var resolved = 0
        for (n in names) if (Rijal.lookup(n) != null) resolved++

        println("MEASURE_BOOKS read=" + (TakhrijIndex.BOOKS.size - unread.size) + " of=" + TakhrijIndex.BOOKS.size + " unread=" + unread)
        println("MEASURE_HADITH total=" + total)
        println("MEASURE_ISNAD with_chain=" + withChain + " pct=" + pct(withChain.toLong(), total.toLong()) +
            " avg_narrators=" + (if (withChain > 0) String.format(Locale.US, "%.2f", narrSum.toDouble() / withChain) else "n/a") +
            " longest=" + longest + " with_gap=" + withGaps + " pct_gap=" + pct(withGaps.toLong(), total.toLong()))
        println("MEASURE_MULTIBOOK in_more_than_one_book=" + multi + " pct=" + pct(multi.toLong(), total.toLong()))
        println("MEASURE_RIJAL files_opened=" + rijalFiles + " entries=" + rijalEntries +
            " narrators_total=" + names.size + " narrators_resolved=" + resolved + " pct=" + pct(resolved.toLong(), names.size.toLong()))
        println("MEASURE_VERDICT rijal_source=" + (if (rijalEntries > 0) "PRESENT" else "ABSENT") +
            " status_line=" + Rijal.NOTICE)

        // مفيش حد أدنى مفترض: التست بيقيس وبيطبع، ومش بيقول «نجح» على رقم مش مقيس.
        assertTrue("مفيش ولا كتاب اتقرا من الحزمة — القياس ماحصلش: " + unread, total > 0)
        assertTrue("المتن في أكتر من كتاب مستحيل يزيد عن الكلي", multi <= total)
        assertTrue("الرجال اللي ليهم ترجمة مستحيل يزيدوا عن الكل", resolved <= names.size)
    }
}
