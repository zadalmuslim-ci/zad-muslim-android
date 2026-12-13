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
 * `READER-PAPERTONE-UNWIRED` (2026-12-12): لون الورق كان بيتقرا ومش بيتغيّر — مفيش زرار بيكتبه.
 * التست ده بيثبت إن الضغطة **بتكتب** فعلًا وإن الاختيار بيفضل بعد إعادة القراءة من المخزن.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class PaperToneTest {

    @Test fun pressingChangesTheToneAndItSurvivesAReread() {
        PaperTone.set(PaperTone.Tone.CREAM)
        assertEquals("start", PaperTone.Tone.CREAM, PaperTone.current)

        val all = PaperTone.ALL
        val next = all[(all.indexOf(PaperTone.current) + 1) % all.size]
        PaperTone.set(next)

        assertEquals("current follows the press", next, PaperTone.current)
        assertEquals("and it was written, not only held in memory", next, PaperTone.read())
    }

    @Test fun everyToneIsReachableInOneCycle() {
        val seen = LinkedHashSet<PaperTone.Tone>()
        PaperTone.set(PaperTone.Tone.CREAM)
        repeat(PaperTone.ALL.size) {
            seen.add(PaperTone.current)
            val all = PaperTone.ALL
            PaperTone.set(all[(all.indexOf(PaperTone.current) + 1) % all.size])
        }
        assertEquals("a full cycle visits every tone exactly once", PaperTone.ALL.toSet(), seen)
        assertEquals("and wraps back to the first", PaperTone.Tone.CREAM, PaperTone.current)
    }

    @Test fun theLegacyNightModeMigratesToTheNightTone() {
        // جهاز محفوظ عنده `viewmode=night` من قبل ما «ليلي» يخرج من أوضاع العرض.
        CryptoStore.writeNow("viewmode", "night".toByteArray())
        PaperTone.set(PaperTone.Tone.CREAM)
        val mode = DisplayModes.read()
        assertEquals("the old night mode opens on page", DisplayModes.Mode.Page, mode)
        assertEquals("and lands on the night paper tone", PaperTone.Tone.NIGHT, PaperTone.current)
        assertEquals("with the tone written to disk", PaperTone.Tone.NIGHT, PaperTone.read())
    }

    @Test fun theTonesAreDistinctAndOrdered() {
        assertEquals("three tones", 3, PaperTone.ALL.size)
        assertEquals("distinct", 3, PaperTone.ALL.toSet().size)
        assertTrue("ids are unique", PaperTone.ALL.map { it.id }.toSet().size == 3)
    }

    /**
     * `PAPERTONE-FALSE-SUCCESS` (2026-12-13): لو الكتابة فشلت، الاختيار اللي على الشاشة لازم يرجع
     * للحالة المحفوظة، والنتيجة ترجّع فشل، والسجل يسمّي المفتاح. الشاشة مش بتفضل مبيّنة اختيار مش محفوظ.
     */
    @Test fun aFailedWriteRevertsTheScreenAndReportsIt() {
        PaperTone.set(PaperTone.Tone.CREAM)
        val saved = PaperTone.current
        val ok = PaperTone.set(PaperTone.Tone.NIGHT) { false }

        assertFalse("set reports the failure instead of swallowing it", ok)
        assertEquals("the screen keeps the saved tone", saved, PaperTone.current)
        assertEquals("and nothing was written to the store", saved, PaperTone.read())
        assertTrue(
            "the failure names the key",
            ErrLog.snapshot().any { it.contains("papertone-set") && it.contains("papertone") },
        )
    }

    @Test fun aSuccessfulWriteIsReportedTrueAndKept() {
        val ok = PaperTone.set(PaperTone.Tone.PARCHMENT) { true }
        assertTrue("set reports success", ok)
        assertEquals("and the choice stands", PaperTone.Tone.PARCHMENT, PaperTone.current)
    }
}
