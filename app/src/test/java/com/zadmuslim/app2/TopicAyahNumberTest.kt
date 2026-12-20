/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
 * 2026-12-11: الترميز في `topic_v11.js` هو **سورة ٠-based × ١٠٠٠ + آية ٠-based**. الواجهة بتعرض ١-based،
 * فالنقص كان بيطلّع رقم آية غلط بواحد (٢:٤٢ كانت تتعرض «٤١») — عيب في تطبيق قرآن، مش تنسيق.
 * القياس اللي أثبته: بفرضية ١-based بيطلع ٤١٣ مرجع مستحيل، وبـ٠-based صفر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class TopicAyahNumberTest {

    private fun assetText(): String =
        RuntimeEnvironment.getApplication().assets.open(TopicIndex.ASSET).bufferedReader().use { it.readText() }

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
    }

    /** مرجع معروف: البقرة (سورة ١ بـ٠-based) آية ٤٢ ⇒ ١×١٠٠٠ + ٤١ = 1041 ⇒ المعروض ٤٢. */
    @Test
    fun aKnownReferenceTwoColonFortyTwoShowsFortyTwo() {
        assertEquals("٢:٤٢ لازم تتعرض ٤٢", 42, TopicIndex.ayahNumber(1041))
        // وأول آية في البقرة (آية ١) لازم تتعرض ١، مش ٠.
        assertEquals("٢:١ لازم تتعرض ١", 1, TopicIndex.ayahNumber(1000))
    }

    @Test
    fun noShippedHitCarriesAyahZero() {
        assertTrue("الفهرس لازم يتحمّل", TopicIndex.loadFrom(assetText()))
        var ayat = 0
        var min = Int.MAX_VALUE
        var max = 0
        for (q in listOf("الصبر", "الصلاة", "الجنة", "الزكاة", "النار")) {
            for (h in TopicIndex.search(q).ayat) {
                ayat++
                if (h.index < min) min = h.index
                if (h.index > max) max = h.index
            }
        }
        assertTrue("مفيش مواضع آيات في العيّنة — التست أعمى", ayat > 0)
        assertTrue("رقم آية صفر ظهر — الترميز ٠-based والعرض لازم يزوّد ١ (أقل رقم طلع $min)", min >= 1)
        assertTrue("رقم آية فوق ٢٨٦؟ أطول سورة ٢٨٦ آية (أكبر رقم طلع $max)", max <= 286)
    }
}
