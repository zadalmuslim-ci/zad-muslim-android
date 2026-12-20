/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11: فهرس المساجد الأوفلاين — الملف المشحون نفسه، مش نسخة في التست.
 * الملف: ٢٬٤٢٧ مسجدًا من مستخرج OSM لمصر (٢٠٢٦-١٢-١٠)، ٢٦٬٧٠٧ بايت مضغوط، مبصوم بـSHA-256 في الكود.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MosqueIndexTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() { MosqueIndex.forget() }

    /** العدد مقيس على الملف: أي تغيير في الأصل لازم يغيّر الرقم ده مع البصمة. */
    @Test fun theShippedFileCarriesEveryMosqueOfTheExtract() {
        assertEquals("عدد المساجد في الملف", 2427, MosqueIndex.count(ctx()))
    }

    /** فاقوس: أقرب مسجد لازم يكون جوّه المدينة (أقل من ٣ كم)، والمسافات مرتبة. */
    @Test fun nearestToFaqusIsInsideTheTownAndSorted() {
        val near = MosqueIndex.nearest(ctx(), 30.729, 31.793, 10)
        assertEquals(10, near.size)
        assertTrue("أقرب مسجد لفاقوس على " + near[0].second + " كم", near[0].second < 3.0)
        for (i in 1 until near.size) assertTrue("الترتيب بالمسافة", near[i].second >= near[i - 1].second)
    }

    /** البحث بالاسم العربي بيرجّع المسجد نفسه (اسم موجود في الملف من OSM). */
    @Test fun searchByNameFindsAnArabicMosque() {
        val hits = MosqueIndex.search(ctx(), "المحطة", 30.729, 31.793, 5)
        assertTrue("مفيش نتيجة لاسم موجود في الملف", hits.isNotEmpty())
        assertTrue("الاسم لازم يحتوي البحث: " + hits[0].first.name, hits[0].first.name.contains("المحطة"))
    }

    @Test fun aOneLetterQueryReturnsNothing() {
        assertTrue(MosqueIndex.search(ctx(), "م", 30.729, 31.793, 5).isEmpty())
    }

    /** المسافة: نقطتان معروفتان — القاهرة/الإسكندرية ~١٨٠ كم (تحقق من الصيغة نفسها). */
    @Test fun distanceMatchesAKnownPair() {
        val d = MosqueIndex.distanceKm(30.0444, 31.2357, 31.2001, 29.9187)
        assertTrue("القاهرة–الإسكندرية = $d كم", d > 170 && d < 190)
    }

    /** بصمة الملف جزء من العقد: تغيير بايت واحد لازم يرفض الفهرس كله (fail closed). */
    @Test fun thePinnedHashAndSizeAreTheOnesInTheApk() {
        val bytes = ctx().assets.open(MosqueIndex.ASSET).use { it.readBytes() }
        assertEquals("الحجم المشحون", MosqueIndex.BYTES, bytes.size)
        val h = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals("البصمة المشحونة", MosqueIndex.SHA256, h)
    }
}
