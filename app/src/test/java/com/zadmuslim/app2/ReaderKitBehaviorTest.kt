/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * دليل السلوك لأدوات القارئ: كل تست بينفّذ الدالة ويقارن نتيجتها برقم محسوب، مش يدوّر على اسم في ملف.
 *
 * `ReaderWiringTest` بيثبت إن الاسم مكتوب في `ContentScreen.kt`. الملف ده بيثبت إن الحساب نفسه صح:
 * القسمة والنسبة والقص والتقسيم والحدود. الدوال كلها نقية (بلا جهاز وبلا Compose)، فبتتشغّل على الـJVM.
 */
class ReaderKitBehaviorTest {

    // ───── ١ · القراءة المزدوجة ─────
    @Test fun dualPaneSplitsAndClampsTheRatio() {
        assertEquals(500 to 500, DualPane.widths(1000, 0.5f))
        assertEquals(320 to 680, DualPane.widths(1000, 0.10f))   // أقل من الحد → ٠٫٣٢
        assertEquals(680 to 320, DualPane.widths(1000, 0.90f))   // أكبر من الحد → ٠٫٦٨
        assertEquals(0.60f, DualPane.drag(0.5f, 100f, 1000), 0.0001f)
        assertEquals(DualPane.MAX_RATIO, DualPane.drag(0.5f, 1000f, 1000), 0.0001f)
        assertEquals(DualPane.MIN_RATIO, DualPane.drag(0.5f, -800f, 1000), 0.0001f)
        assertEquals(0.5f, DualPane.drag(0.5f, 100f, 0), 0.0001f)  // عرض صفر ما بيكسرش النسبة
    }

    // ───── ٢ · بطاقة الاقتباس ─────
    @Test fun quoteCardCutsOnAWordAndCountsItsLines() {
        assertEquals("hello world", QuoteCard.fit("  hello   world  "))
        val long = (1..200).joinToString(" ") { "word" + it }
        val fit = QuoteCard.fit(long)
        assertTrue("القص بيتعدى السقف: ${fit.length}", fit.length <= QuoteCard.MAX_CHARS + 1)
        assertTrue("القص لازم يبان إنه قص", fit.endsWith("…"))
        assertEquals("سطر واحد للنص القصير", 1, QuoteCard.lines("", 38))
        // عشرة كلمات كل واحدة ٥ حروف: ٦ بيدخلوا في ٣٨ حرف، والتاسعة بتبدأ سطر جديد.
        assertEquals(2, QuoteCard.lines("aaaaa aaaaa aaaaa aaaaa aaaaa aaaaa aaaaa aaaaa aaaaa aaaaa", 38))
    }

    // ───── ٣ · خريطة الكتاب ─────
    @Test fun bookMapSharesCellsAndProgress() {
        val s = BookMap.shares(listOf(100, 300))
        assertEquals(0.25f, s[0], 0.0001f)
        assertEquals(0.75f, s[1], 0.0001f)
        assertEquals("النسب لازم تجمع ١", 1f, s.sum(), 0.0001f)
        assertEquals(listOf(1, 1, 40), BookMap.cells(listOf(0, 400, 30_000)))  // حد أدنى ١ وأقصى ٤٠
        assertEquals(42, BookMap.totalCells(listOf(0, 400, 30_000)))
        assertEquals(0.5f, BookMap.progress(5, 10), 0.0001f)
        assertEquals(1f, BookMap.progress(20, 10), 0.0001f)      // مثبّت عند ١
        assertEquals(0f, BookMap.progress(5, 0), 0.0001f)        // قسمة على صفر بترجع صفر
    }

    // ───── ٤ · القراءة الصوتية: التقسيم ─────
    @Test fun readAloudKeepsEveryLetterAndTheChunkCap() {
        assertTrue("النص الفاضى مفيش فيه حاجة تتقرا", ReadAloud.chunks("").isEmpty())
        assertEquals(listOf("أ ب ج"), ReadAloud.chunks("أ. ب. ج"))
        val one = "ا".repeat(800)
        val c = ReadAloud.chunks(one)
        assertEquals(3, c.size)
        assertTrue("جزء أطول من السقف: ${c.map { it.length }}", c.all { it.length <= ReadAloud.MAX_CHUNK })
        assertEquals("حرف ضاع أو زاد في التقسيم", 800, c.joinToString("") { it }.length)
    }

    // ───── ٥ · الملاحظات ─────
    @Test fun notesKeyIsStableAndTextIsCapped() {
        assertEquals("note:book:1:2", Notes.key(" book ", " 1:2 "))
        assertEquals("x", Notes.sanitize("  x  "))
        assertEquals(Notes.MAX_CHARS, Notes.sanitize("ا".repeat(Notes.MAX_CHARS + 50)).length)
        assertEquals(2000, Notes.MAX_CHARS)
    }

    // ───── ٦ · القفل ─────
    @Test fun theLockIsOffByDefaultAndAsksForStrongOrDeviceCredential() {
        assertFalse("القفل لازم يبقى مقفول افتراضيًا", BiometricLock.DEFAULT_ON)
        assertEquals(0x12, BiometricLock.authenticators())   // BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    }

    // ───── ٧ · عارض الصفحات ─────
    @Test fun pageViewerCachesOnePageAndClampsTheZoom() {
        assertEquals(3_499_200L, PageViewer.pageBytes())                 // ١٠٨٠×١٦٢٠×٢ بايت
        assertEquals(PageViewer.pageBytes(), PageViewer.cacheBytes())     // صفحة واحدة في الذاكرة
        assertEquals(1f, PageViewer.clampScale(0.2f), 0.0001f)
        assertEquals(4f, PageViewer.clampScale(9f), 0.0001f)
        assertEquals(1160f, PageViewer.maxOffsetPx(1000, 2f), 0.0001f)
        assertEquals(0f, PageViewer.maxOffsetPx(5000, 1f), 0.0001f)      // صورة أصغر من الشاشة ما بتتسحبش
    }

    // ───── ٨ · المسطرة ─────
    @Test fun theRulerBandIsOnePointSixLinesAndStaysOnScreen() {
        assertEquals(160f, Ruler.band(100f), 0.0001f)
        assertEquals(0f, Ruler.top(-50f, 1000f, 100f), 0.0001f)
        assertEquals(840f, Ruler.top(900f, 1000f, 100f), 0.0001f)   // ١٠٠٠ − ١٦٠
        assertEquals(500f, Ruler.top(500f, 1000f, 100f), 0.0001f)
    }

    // ───── ٩ · وضعا الورق والحبر ─────
    @Test fun readerModesMeetTheContrastFloor() {
        val ink = ReaderModes.contrast(ReaderModes.INK.ink, ReaderModes.INK.bg)
        val paper = ReaderModes.contrast(ReaderModes.PAPER.ink, ReaderModes.PAPER.bg)
        assertEquals("أسود على أبيض = ٢١:١", 21f, ink, 0.05f)
        assertTrue("الورق تحت حد AA (٤٫٥:١): $paper", paper >= 4.5f)
        assertTrue("الحبر لازم يبقى أعلى تباين من الورق", ink > paper)
    }

    // ───── ١٠ · تبويبات المكتبة ─────
    @Test fun libTabsKeepTheChoiceInsideTheThreeTabs() {
        assertEquals(3, LibTabs.COUNT)
        assertEquals(3, LibTabs.LABELS.size)
        assertEquals("التصنيفات", LibTabs.LABELS[0])
        assertEquals("بحث النص", LibTabs.LABELS[2])
        assertEquals("li_tab", LibTabs.KEY)
        assertEquals(0, LibTabs.clamp(-7))
        assertEquals(0, LibTabs.clamp(0))
        assertEquals(2, LibTabs.clamp(2))
        assertEquals(2, LibTabs.clamp(99))
    }
}
