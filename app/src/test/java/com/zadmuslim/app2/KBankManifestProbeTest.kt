/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-14 — `KBankStreamTest` بيفشل بأربع صور مختلفة (دفعة واحدة · NPE · expected 5 got 0 ·
 * قايمة فاضية)، وكلهم متسقين مع سبب واحد: **`KBank.manifest()` رجّع null** ⇒ `searchStream` بيرجع ٠
 * بلا شارد واحد. التست ده بيقيس الحالة دي **برقم واحد** قبل أي إصلاح.
 *
 * بيطبع: عدد الشاردات في المانيفست · عدد اللي عدّاداتهم معروفة · عدد اللي ملفهم بيتقرا فعلًا.
 * صفر في الأول = الكوربس مش مقروء (بيئة/تركيب)، مش منطق بحث.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class KBankManifestProbeTest {

    @Test
    fun theSearchCorpusIsReadableBeforeAnyStreamTestRuns() {
        val f = CorpusPath.pack()
        assertTrue("pack missing: " + f.path, f.isFile)
        val r = zpk.ZpkReader.open(f)
        val m = CorpusPath.manifest()
        if (m.isFile) r.setManifest(zpk.ZpkReader.parseManifest(m.readText(Charsets.US_ASCII)))
        BookPack.reader = r
        try {
            val man = KBank.manifest()
            val order = man?.order?.size ?: -1
            val counts = man?.counts?.size ?: -1
            // كم شارد من اللي في المانيفست ملفه بيتقرا فعلًا
            var readable = 0
            var shardRows = 0
            if (man != null) {
                for (k in man.order.take(200)) {
                    val rows = KBank.shard(k)
                    if (rows.isNotEmpty()) { readable++; shardRows += rows.size }
                }
            }
            // 2026-12-14: `shardDropped` موجود على فرع `fix/silent-2` (قاعدته مش على الريموت)، ومش
            // موجود على الأساس ده — فالسطر كان بيكسر الكومبايل في ٣ فروع. القياس هنا مبني على
            // `order/counts/readable/shard_rows` بس، وكلهم من API موجود.
            println("KBANK_PROBE order=$order counts=$counts readable=$readable shard_rows=$shardRows")
            assertTrue(
                "مانيفست البحث: order=$order counts=$counts readable=$readable — " +
                    "order=0 يعني الكوربس مش مقروء (بيئة) مش منطق بحث",
                order > 0,
            )
            assertTrue("ولا شارد واحد بيتقرا من $order — المشكلة في القراءة مش في البحث", readable > 0)
        } finally {
            BookPack.reader = null
            r.close()
        }
    }
}
