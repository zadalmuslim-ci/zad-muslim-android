/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * وضع التلقين: الضغطة الواحدة، التكرار، التنقّل، نهاية السورة، وتكبير الخط.
 * الأرقام كلها محسوبة من الكود مش محفوظة، عشان لو حد غيّر السلّم أو الهدف التستات تقول.
 */
class TalqeenTest {

    private fun s(surah: Int = 67, ayahs: Int = 3, repeat: Int = 3) = Talqeen.start(surah, ayahs, repeat)

    @Test fun aSessionStartsOnTheFirstAyahWithNothingRepeated() {
        val st = s()
        assertEquals(1, st.ayah)
        assertEquals(0, st.repeats)
        assertEquals(0, st.rounds)
        assertFalse(st.finished)
        assertEquals("آية ١ من ٣", Talqeen.counterLabel(st))
        assertEquals("تكرار ٠ من ٣", Talqeen.repeatLabel(st))
        assertEquals("كرّر", Talqeen.buttonLabel(st))
    }

    @Test fun oneButtonRepeatsThenMovesOnByItself() {
        var st = s(ayahs = 3, repeat = 3)
        st = Talqeen.tap(st)
        assertEquals("ضغطة أولى = تكرار واحد", 1, st.repeats)
        assertEquals("لسه على نفس الآية", 1, st.ayah)
        st = Talqeen.tap(st)
        assertEquals(2, st.repeats)
        assertEquals("الزرار بيقول إن الجاية هي اللي بعدها", "الآية اللي بعدها", Talqeen.buttonLabel(st))
        st = Talqeen.tap(st)
        assertEquals("بعد التالتة الآية بتتغيّر لوحدها", 2, st.ayah)
        assertEquals("العدّاد بيبدأ من صفر", 0, st.repeats)
        assertEquals("آية خلصت", 1, st.rounds)
    }

    @Test fun theLastAyahClosesTheSurah() {
        var st = s(ayahs = 2, repeat = 1)
        st = Talqeen.tap(st)
        assertEquals(2, st.ayah)
        assertFalse(st.finished)
        st = Talqeen.tap(st)
        assertTrue("آخر آية بتقفل السورة", st.finished)
        assertEquals(2, st.rounds)
        assertEquals("خلصت السورة", Talqeen.repeatLabel(st))
        assertEquals("من الأول", Talqeen.buttonLabel(st))
        assertEquals("الضغط بعد النهاية ما بيحركش", st, Talqeen.tap(st))
    }

    @Test fun skipMovesOnWithoutCountingTheRepeats() {
        var st = s(ayahs = 3, repeat = 3)
        st = Talqeen.tap(st)
        st = Talqeen.skip(st)
        assertEquals(2, st.ayah)
        assertEquals("التخطّي بيصفّر العدّاد", 0, st.repeats)
        assertEquals(1, st.rounds)
        val last = Talqeen.skip(s(ayahs = 1, repeat = 3))
        assertTrue("التخطّي من آخر آية بيقفل السورة", last.finished)
    }

    @Test fun backGoesOneAyahAndClearsTheCounter() {
        var st = s(ayahs = 3, repeat = 3)
        st = Talqeen.tap(Talqeen.tap(st))
        st = Talqeen.skip(st)
        assertEquals(2, st.ayah)
        st = Talqeen.tap(st)
        st = Talqeen.back(st)
        assertEquals(1, st.ayah)
        assertEquals(0, st.repeats)
        assertEquals("الرجوع من الأول بيفضل على الأولى", 1, Talqeen.back(s()).ayah)
        val wasFinished = Talqeen.tap(s(ayahs = 1, repeat = 1))
        assertTrue(wasFinished.finished)
        assertFalse("الرجوع بيفتح السورة تاني", Talqeen.back(wasFinished).finished)
    }

    @Test fun restartKeepsTheSurahAndTheRepeatTarget() {
        var st = s(surah = 36, ayahs = 5, repeat = 4)
        st = Talqeen.tap(st)
        st = Talqeen.skip(st)
        val again = Talqeen.restart(st)
        assertEquals(36, again.surah)
        assertEquals(4, again.repeatTarget)
        assertEquals(5, again.ayahCount)
        assertEquals(1, again.ayah)
        assertEquals(0, again.repeats)
        assertEquals(0, again.rounds)
        assertFalse(again.finished)
    }

    @Test fun theSurahAndTheRepeatTargetAreClampedNotThrown() {
        assertEquals(Talqeen.MIN_SURAH, Talqeen.start(0, 7).surah)
        assertEquals(Talqeen.MAX_SURAH, Talqeen.start(500, 7).surah)
        assertEquals("هدف تكرار صفر = واحد", 1, Talqeen.start(1, 7, 0).repeatTarget)
        assertEquals("هدف كبير بيتقص", Talqeen.MAX_REPEAT, Talqeen.start(1, 7, 99).repeatTarget)
        assertEquals("سورة بصفر آية بتتعامل كآية واحدة", 1, Talqeen.start(1, 0).ayahCount)
    }

    @Test fun progressRunsFromZeroToOne() {
        var st = s(ayahs = 3, repeat = 4)
        assertEquals(0f, Talqeen.progress(st), 0.0001f)
        st = Talqeen.tap(Talqeen.tap(st))
        assertEquals(0.5f, Talqeen.progress(st), 0.0001f)
        st = Talqeen.tap(Talqeen.tap(st))
        assertEquals("بعد التكرار الرابع الآية بتتغيّر فالنسبة بترجع صفر", 0f, Talqeen.progress(st), 0.0001f)
    }

    @Test fun lettersCountsWhatTheEyeSeesNotTheMarks() {
        assertEquals("الحركات والتطويل مش حروف", 5, Talqeen.letters("الْحَمْدُ"))
        assertEquals("الشدّة حركة", 8, Talqeen.letters("الْحَمْدُ لِلَّهِ"))
        assertEquals("نص لاتيني مش حروف عربية", 0, Talqeen.letters("abc 123"))
        assertEquals(0, Talqeen.letters(""))
        assertEquals("آية الفاتحة التانية ١٨ حرفًا ظاهرًا", 18, Talqeen.letters("الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"))
    }

    @Test fun aShortAyahGetsTheBiggestStep() {
        // 411dp عرض و٥٠٠dp ارتفاع، خط الآية ١٨ مع سطر ٢٨: درجة ٤٫٠ بتشيل ٤٠ حرف، فالـ٥٠ بتنزل لـ٣٫٢.
        assertEquals(3.2f, Talqeen.fitScale(50, 411f, 500f, 18f, 28f), 0.0001f)
        assertEquals("آية قصيرة جدًا بتاخد أكبر درجة", Talqeen.SCALES[0], Talqeen.fitScale(8, 411f, 500f, 18f, 28f), 0.0001f)
        assertEquals("آية الفاتحة التانية على شاشة ٣٧٩×٦٠٠ بتاخد أكبر درجة", Talqeen.SCALES[0],
            Talqeen.fitScale(Talqeen.letters("الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"), 379f, 600f, 18f, 28f), 0.0001f)
    }

    @Test fun aLongAyahStepsDownUntilItFits() {
        assertEquals("٢٠٠ حرف ما تدخلش بدرجة ٢٫١", 1.7f, Talqeen.fitScale(200, 411f, 500f, 18f, 28f), 0.0001f)
        assertEquals(1.35f, Talqeen.fitScale(300, 411f, 500f, 18f, 28f), 0.0001f)
        assertEquals("آية طويلة جدًا بتاخد أصغر درجة والشاشة بتمرّر", 1.0f, Talqeen.fitScale(2000, 411f, 500f, 18f, 28f), 0.0001f)
    }

    @Test fun theScaleNeverGrowsWhenTheTextGetsLonger() {
        var prev = Talqeen.SCALES[0]
        for (n in 1..3000) {
            val sc = Talqeen.fitScale(n, 411f, 500f, 18f, 28f)
            assertTrue("حروف أكتر طلعت خط أكبر عند $n", sc <= prev + 0.0001f)
            prev = sc
        }
    }

    @Test fun sillyScreensStillReturnAUsableStep() {
        assertEquals(1.0f, Talqeen.fitScale(50, 0f, 500f, 18f, 28f), 0.0001f)
        assertEquals(1.0f, Talqeen.fitScale(50, 411f, 0f, 18f, 28f), 0.0001f)
        assertEquals(1.0f, Talqeen.fitScale(50, 411f, 500f, 0f, 28f), 0.0001f)
        assertEquals("نص فاضي = أكبر خط", Talqeen.SCALES[0], Talqeen.fitScale(0, 411f, 500f, 18f, 28f), 0.0001f)
        val narrow = Talqeen.fitScale(50, 20f, 30f, 18f, 28f)
        assertTrue("شاشة ضيقة جدًا بترجع درجة معروفة", Talqeen.SCALES.any { it == narrow })
    }

    @Test fun everyLabelUsesArabicDigitsAndNeverBlames() {
        val states = listOf(s(), s(ayahs = 1, repeat = 1), Talqeen.tap(s(ayahs = 1, repeat = 1)))
        for (st in states) {
            for (t in listOf(Talqeen.counterLabel(st), Talqeen.repeatLabel(st), Talqeen.buttonLabel(st))) {
                assertFalse("رقم لاتيني داخل «$t»", Regex("[0-9]").containsMatchIn(t))
                assertTrue("نص فاضي", t.isNotBlank())
                for (w in listOf("متأخر", "فشل", "غلط", "قصّرت")) assertFalse("لوم داخل «$t»: $w", t.contains(w))
            }
        }
        assertTrue("العدّاد بيعدّ بأرقام عربية", Talqeen.counterLabel(Talqeen.skip(s())).contains("\u0662"))
    }
}
