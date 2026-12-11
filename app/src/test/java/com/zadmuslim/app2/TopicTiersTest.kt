/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * شرط إقفال بند الطبقات (قرار المالك 2026-12-11):
 * ١) **صفر موضع بـ`tier = 0`** على الملف الحقيقي — كل درجة فيه لازم تقع في طبقة.
 * ٢) **عدّاد «ط٣ مخفي» = عدد المواضع اللي هتظهر فعلًا لو اتفتح «وسّع البحث»** — مش أكتر.
 *    والآيات مستثناة من العدّاد لأنها بتتعرض دايمًا بترتيب مصحفي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class TopicTiersTest {

    private fun assetText(): String =
        RuntimeEnvironment.getApplication().assets.open(TopicIndex.ASSET).bufferedReader().use { it.readText() }

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
    }

    @Test
    fun noPostingIsLeftWithoutATier() {
        assertTrue("الأصل مش متحمّل: " + (TopicIndex.fault() ?: ""), TopicIndex.load { assetText() })
        val hist = TopicIndex.scoreHistogram()
        var inFile = 0
        var untiered = 0
        for (score in hist.indices) {
            val n = hist[score]
            if (n == 0) continue
            inFile += n
            val tier = TopicIndex.tierOf(score)
            if (tier !in 1..3) untiered += n
        }
        assertTrue("توزيع الدرجات فاضي — القياس أعمى", inFile > 0)
        assertEquals("المواضع في التوزيع لازم تساوي postings()", TopicIndex.postings(), inFile)
        assertEquals("مواضع بلا طبقة (tier = 0)", 0, untiered)
        val cuts = TopicIndex.tierCutoffs()
        println("TIER_CUTS=" + cuts.joinToString(",") + " POSTINGS=$inFile TIER0=$untiered")
    }

    @Test
    fun hiddenCounterEqualsWhatWideningWouldShow() {
        assertTrue(TopicIndex.load { assetText() })
        for (q in listOf("الصبر", "الحج", "الرزق", "الام")) {
            val r = TopicIndex.search(q)
            if (r.empty) continue
            // العدّاد الكلي مش المعروض، فالمقارنة بس لما مفيش قص على السقف.
            if (r.abwabCount > TopicIndex.MAX_SHOWN || r.ahadithCount > TopicIndex.MAX_SHOWN) continue
            val thirdShown = r.abwab.count { it.tier == 3 } + r.ahadith.count { it.tier == 3 }
            val thirdHiddenCounted = r.hiddenThirdTier(0) + r.hiddenThirdTier(1)
            assertEquals("«$q»: عدّاد المخفي لازم يساوي مواضع ط٣ في الأبواب والأحاديث", thirdShown, thirdHiddenCounted)
        }
        // «الام» فيها آيات ط٣ بتتعرض دايمًا — لازم تكون بره العدّاد.
        val r = TopicIndex.search("الام")
        assertTrue("«الام» لازم يكون فيها آيات طبقة ٣", r.hiddenThirdTier(2) > 0)
    }
}
