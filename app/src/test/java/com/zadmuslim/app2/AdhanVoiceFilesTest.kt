/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (عيب مقيس · أمر المالك): قايمة أصوات الأذان كانت مكتوبة بالإيد
 * (`makkah · madinah · egypt · alaqsa`) ومفيش ملف واحد منها في `res/raw` — فكل صوت في الشاشة كان بلا ملف،
 * والمعاينة بترجّع «فشل: مفيش ملف صوت»، والعيب كان بيعدي من غير ما حد يشوفه.
 *
 * التست بيمنع رجوعه من الاتجاهين: كل مفتاح في القايمة له ملف صوت حقيقي بيشتغل، وكل ملف في `res/raw`
 * ظاهر في القايمة. أي ملف جديد بلا مدخل في `adhan/muezzins.json` أو أي مفتاح بلا ملف = أحمر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AdhanVoiceFilesTest {

    private fun ctx(): Context = RuntimeEnvironment.getApplication()

    @Test
    fun `القايمة مش فاضية والافتراضي جواها`() {
        assertFalse("قايمة الأصوات فاضية", AdhanPrefs.VOICES.isEmpty())
        assertTrue("الافتراضي مش في القايمة", AdhanPrefs.DEFAULT_VOICE in AdhanPrefs.VOICES)
    }

    @Test
    fun `كل مفتاح في القايمة له ملف صوت مقروء`() {
        for (v in AdhanPrefs.VOICES) {
            val id = ctx().resources.getIdentifier("azan_$v", "raw", ctx().packageName)
            assertTrue("مفيش ملف res/raw/azan_$v.ogg", id != 0)
            val head = ctx().resources.openRawResource(id).use { s ->
                val b = ByteArray(4)
                if (s.read(b) != 4) b.fill(0)
                b
            }
            assertEquals("azan_$v مش Ogg", "OggS", String(head, Charsets.US_ASCII))
            assertNotNull("soundUri رجّع null لـ$v", PrayerAlarms.soundUri(ctx(), v))
        }
    }

    @Test
    fun `كل ملف صوت في res-raw ظاهر في القايمة`() {
        for (k in Muezzins.rawKeys()) {
            assertTrue("الملف azan_$k.ogg مش في القايمة", k in AdhanPrefs.VOICES)
        }
    }

    @Test
    fun `كل مفتاح في القايمة له اسم من muezzins-json`() {
        val names = Muezzins.list(ctx()).associate { it.key to it.name }
        for (v in AdhanPrefs.VOICES) {
            val n = names[v]
            assertNotNull("مفيش مدخل في adhan/muezzins.json للمفتاح $v", n)
            assertFalse("اسم فاضي للمفتاح $v", n.isNullOrBlank())
            assertFalse("الاسم المعروض لسه المفتاح نفسه: $v", n == v)
        }
    }
}
