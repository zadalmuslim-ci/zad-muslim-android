/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * الكلمة اللي تحت الصباع — منطق نقي على JVM.
 *
 * اللي بيتقاس:
 *  ١. حرف في وسط كلمة ⇒ الكلمة كاملة بحركاتها.
 *  ٢. ضغط على مسافة ⇒ أقرب كلمة على اليمين (ترتيب ثابت، مش عشوائي).
 *  ٣. علامة مصحف (۝) أو رقم آية ⇒ null، فالشاشة ما بتفتحش نافذة على الفراغ.
 *  ٤. حدود النص: موضع برّه النص بيتقصّ لآخر حرف بدل ما يرمي.
 */
class WordTapTest {

    private val basmala = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"

    @Test fun aLetterInsideAWordReturnsTheWholeWord() {
        val at = basmala.indexOf("اللَّهِ") + 2
        assertEquals("اللَّهِ", AyahWords.at(basmala, at))
    }

    @Test fun theFirstWordIsFoundFromItsSecondLetter() {
        assertEquals("بِسْمِ", AyahWords.at(basmala, 1))
    }

    @Test fun aTapOnASpaceFallsToTheNeighbouringWord() {
        val space = basmala.indexOf(' ')
        val w = AyahWords.at(basmala, space)
        assertNotNull("a space must resolve to a neighbour, not to nothing", w)
        assertEquals("بِسْمِ", w)
    }

    @Test fun anOrnamentOrANumberIsNotAWord() {
        val s = "الْحَمْدُ لِلَّهِ ۝١"
        val mark = s.indexOf('۝')
        assertNull(AyahWords.at(s, mark))
        assertNull(AyahWords.at(s, s.length - 1))
    }

    @Test fun anEmptyTextHasNoWord() {
        assertNull(AyahWords.at("", 0))
    }

    @Test fun anOffsetPastTheEndIsClampedNotCrashing() {
        assertEquals("الرَّحِيمِ", AyahWords.at(basmala, basmala.length + 50))
    }

    @Test fun cleanDropsMarksAtBothEndsAndKeepsTheWord() {
        assertEquals("الْحَمْدُ", AyahWords.clean("۞الْحَمْدُ۞"))
        assertEquals("", AyahWords.clean("۝"))
    }

    @Test fun latinOrDigitsAloneAreNotAWord() {
        assertNull(AyahWords.at("12345", 2))
        assertNull(AyahWords.at("abc def", 1))
    }
}
