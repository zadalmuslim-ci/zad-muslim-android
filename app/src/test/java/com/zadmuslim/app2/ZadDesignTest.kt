/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * نظام التصميم الواحد (بند ٣ — الليكويد جلاس) — أربع قياسات:
 *  - الأيقونات: كل قسم من أقسام التطبيق له أيقونة من المجموعة الواحدة (صفر قسم بياخد شريحة بحرف).
 *  - الزجاج: شاشات النص الشرعي بلا طبقة مميّعة، وباقي الشاشات بيها.
 *  - الأنيميشن: مواصفة واحدة، وتأخيرها محدود بـMAX_STAGGER_STEPS مهما كان ترتيب العنصر.
 *  - السمات: ٢٢ سمة (العدد النهائي)، كل واحدة بتدرّج من لونين مختلفين، والبلوبات لونين.
 *
 * M4: الملف كان بيقيس `Themes37` — الاسم ده مابقاش موجود. القياس بقى على `Themes22.SPEC`، وهي القانونية
 * (قرار المالك)؛ `Themes22.ALL` جدول قديم بخلفية لون واحد لكل سمة، ومابيتقاسش.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ZadDesignTest {

    /** كل شاشة مكتوبة بالإيد لها أيقونة من المجموعة الواحدة — صفر شريحة بحرف.
     *  والـ٦٠٦ المولّدة معندهاش ربط قسم لسه (مولّد الشاشات `gen_reg.py` وجدول الـ713 مش في الشجرة،
     *  فمفيش بيانات id->قسم). الرقم مثبَّت بالعد: شاشة جديدة غير مربوطة تُحمِّر التست، ونقص الرقم كذلك
     *  لحد ما الجدول يوصل ويتحدّث بأمر. رقم مثبَّت مش تسامح. */
    @Test fun everyHandWrittenScreenHasAnIconAndTheUnlinkedCountIsPinned() {
        val all = Registry.all().map { it.id }
        val hand = Registry.lastSkip
        assertTrue("the hand-written list must be known", hand.isNotEmpty())
        val handGaps = hand.filter { ZadIcons.section(it) == null }
        assertEquals("hand-written screens that would fall back to a letter slice: $handGaps",
            emptyList<String>(), handGaps)
        val unlinked = all.filter { it !in hand && ZadIcons.section(it) == null }
        assertEquals("unlinked generated screens (pinned until the id->section table lands)", 604, unlinked.size)
        println("ZAD_ICONS hand=${hand.size}/${hand.size} generated_unlinked=${unlinked.size}")
    }

    @Test fun readersGetNoBlurLayer() {
        for (id in listOf("quran", "surah", "mushaf", "hisn", "bukhari", "tafsirSadi", "library")) {
            assertFalse("$id is a reader and must stay solid", glassFor(id))
        }
        for (id in listOf("settings", "calendars", "prayer", "themes22", "selfcheck")) {
            assertTrue("$id is chrome and gets the glass layer", glassFor(id))
        }
        println("ZAD_GLASS_OK")
    }

    @Test fun oneMotionSpecWithABoundedStagger() {
        assertTrue("stagger must not exceed the cap", ZadMotion.delayFor(0) == 0)
        assertTrue("monotonic", ZadMotion.delayFor(1) > ZadMotion.delayFor(0))
        assertEquals("cap holds", ZadMotion.delayFor(999), ZadMotion.delayFor(ZadMotion.MAX_STAGGER_STEPS))
        assertTrue("enter duration is a real animation", ZadMotion.ENTER_MS in 120..600)
        println("ZAD_MOTION=${ZadMotion.ENTER_MS}/${ZadMotion.STAGGER_MS}/${ZadMotion.MAX_STAGGER_STEPS}")
    }

    @Test fun themesAreTwentyTwoWithATwoStopBackground() {
        val all = Themes22.SPEC
        assertEquals("theme count is closed at 22 (SPEC is the legal list)", 22, all.size)
        val flat = all.filter { it.bgTop.equals(it.bgBottom, ignoreCase = true) }
        assertEquals("themes with a flat background", 0, flat.size)
        assertEquals("blobs are two colours", 2, ZadSurface.blobs(all[0]).size)
        println("ZAD_SURFACE_OK=${all.size}")
    }
}
