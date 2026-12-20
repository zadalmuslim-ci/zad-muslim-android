/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * المصلّح الذاتى للأذان: أربعة أعطال مزروعة، وكل عطل يُقاس على مخرجاته.
 *
 * العطل يُزرع فى مدخلات الفحص (`inspectFrom`) لا فى ملفات حقيقية، فالتست لا يعدّل أصولًا
 * ولا يعتمد على ترتيب ملفات. القاعدة الصارمة: التطبيق ما يقفش أبدًا بسبب الأذان.
 *
 * ١) مدخل بلا ملف        ⇒ يُسقَط ويُسجَّل، والباقى يعمل، والتطبيق يفتح.
 * ٢) ملف بلا مدخل        ⇒ يُتجاهَل ويُبلَّغ عنه يتيمًا، بلا انهيار.
 * ٣) ملف تالف            ⇒ يفشل بهدوء وينتقل لغيره، لا انهيار ولا صمت تام.
 * ٤) كل الأصوات تالفة    ⇒ رجوع لنغمة النظام (الصوت الأصلى ⇒ قناة بلا صوت مخصص).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AdhanSelfRepairTest {
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    private fun entry(n: Int, key: String, name: String = "غير معروف") =
        "{\"n\":" + n + ",\"key\":\"" + key + "\",\"name\":\"" + name + "\"}"

    private fun json(vararg entries: String) = "[" + entries.joinToString(",") + "]"

    /** العطل ١: مدخل بلا ملف. */
    @Test fun anEntryWithNoFileIsDroppedAndTheRestStillWorks() {
        val rep = Muezzins.inspectFrom(
            json(entry(1, "a"), entry(2, "ghost")),
            setOf("a"), { it in setOf("a") }, { it in setOf("a") })
        assertEquals(listOf("a"), rep.healthy.map { it.key })
        assertEquals(listOf("بلا ملف: ghost"), rep.dropped)
        assertEquals(emptyList<String>(), rep.orphans)
        assertTrue("القائمة لازم تفضل شغالة", rep.ok)
        assertEquals("الرجوع لأول صوت سليم", "a", Muezzins.pick("ghost", rep.healthy.map { it.key }))
    }

    /** العطل ٢: ملف بلا مدخل. */
    @Test fun aFileWithNoEntryIsReportedAsOrphanAndIgnored() {
        val rep = Muezzins.inspectFrom(
            json(entry(1, "a")),
            setOf("a", "zzz"), { it in setOf("a", "zzz") }, { it in setOf("a", "zzz") })
        assertEquals(listOf("a"), rep.healthy.map { it.key })
        assertEquals(listOf("zzz"), rep.orphans)
        assertEquals(emptyList<String>(), rep.dropped)
        assertFalse("اليتيم ما يدخلش القائمة", rep.healthy.any { it.key == "zzz" })
    }

    /** العطل ٣: ملف تالف — يفشل بهدوء وينتقل لغيره. */
    @Test fun aCorruptFileFailsQuietlyAndTheNextVoiceIsUsed() {
        val rep = Muezzins.inspectFrom(
            json(entry(1, "a"), entry(2, "b")),
            setOf("a", "b"), { it in setOf("a", "b") }, { it in setOf("a") })
        assertEquals(listOf("a"), rep.healthy.map { it.key })
        assertEquals(listOf("b"), rep.broken)
        assertTrue("التالف لازم يظهر فى المسقَط: " + rep.dropped, rep.dropped.contains("ملف تالف: b"))
        assertEquals("ينتقل للصوت السليم", "a", Muezzins.pick("b", rep.healthy.map { it.key }))
        // التشغيل الفعلى لا يرمى: مفتاح غير موجود أو تالف يرجع لاعبًا أو null، وما بينفجرش.
        Muezzins.player(ctx, "b")
        Muezzins.player(ctx, "no_such_key_zzz")
        Muezzins.player(ctx, "")
    }

    /** العطل ٤: كل الأصوات تالفة — لا صمت تام: رجوع لنغمة النظام. */
    @Test fun whenEveryVoiceIsBrokenItFallsBackToTheSystemSound() {
        val rep = Muezzins.inspectFrom(
            json(entry(1, "a"), entry(2, "b")),
            setOf("a", "b"), { it in setOf("a", "b") }, { false })
        assertTrue("لا صوت سليم", rep.healthy.isEmpty())
        assertFalse(rep.ok)
        assertEquals(listOf("a", "b"), rep.broken.sorted())
        assertEquals("الرجوع للصوت الأصلى", Muezzins.ORIGINAL_ID, Muezzins.pick("a", emptyList()))
        assertNull("الصوت الأصلى ⇒ لا صوت مخصص ⇒ نغمة النظام",
            PrayerAlarms.soundUri(ctx, Muezzins.ORIGINAL_ID))
        assertNull("أى مفتاح تالف ⇒ نغمة النظام", PrayerAlarms.soundUri(ctx, "a"))
        // المشغّل لا يرمى وهو لا يجد شيئًا.
        Muezzins.player(ctx, "a")
    }

    /** مفتاح مكرر و JSON غير صالح: يُسقَط ويُسجَّل، ولا استثناء يطلع للمستخدم. */
    @Test fun duplicateKeysAndBrokenJsonAreHandledWithoutThrowing() {
        val dup = Muezzins.inspectFrom(
            json(entry(1, "a"), entry(2, "a")),
            setOf("a"), { it in setOf("a") }, { it in setOf("a") })
        assertEquals(listOf("a"), dup.healthy.map { it.key })
        assertEquals(listOf("مفتاح مكرر: a"), dup.dropped)
        for (bad in listOf("", "not json", "[{\"n\":1}]", "null")) {
            val rep = Muezzins.inspectFrom(bad, setOf("a"), { true }, { true })
            assertTrue("لا صوت سليم من مدخل فاسد: " + bad, rep.healthy.isEmpty())
            assertFalse(rep.ok)
        }
        assertNotNull(Muezzins.pick("", emptyList()))
    }
}
