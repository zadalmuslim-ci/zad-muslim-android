/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الانتقال لآية والبحث جوه السورة — المحرّك، على الـJVM، بلا جهاز وبلا Compose.
 *
 * **أهم تست هنا هو الأول:** الزرار بيمر على `QuranOpen.request` و`Nav.go("surah", …)` الموجودين
 * (نفس مسار الخريطة وشاشة الأماكن) — مش على رقم مركّب ولا دالة تحويل جديدة. لو حد شال الوصلة دي
 * أو رجّع اختراعًا موازيًا، التست بيفشل.
 */
class AyahNavTest {

    private val verses = listOf(
        "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
        "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ",
        "الرَّحْمَٰنِ الرَّحِيمِ",
        "مَالِكِ يَوْمِ الدِّينِ"
    )

    @Test fun theJumpButtonGoesThroughQuranOpenAndNav() {
        QuranOpen.consume() // نظّف أي طلب قديم
        Nav.target = null
        assertTrue(AyahNav.goTo(255, 2))
        assertEquals("الطلب لازم يوصل لـQuranOpen", 255, QuranOpen.consume())
        assertEquals("والانتقال لشاشة السورة", "surah", Nav.target)
        assertEquals(2, Nav.arg)
        assertEquals("الطلب بيتفضّى بعد القراءة", 0, QuranOpen.consume())
    }

    @Test fun theJumpIndexIsTheOneTheScreenUses() {
        // الشاشة بتفتح على initialAyahIndex(startAyah, verseCount) — نفس الدالة، مش نسخة تانية.
        assertEquals(255, initialAyahIndex(255, 286))
        assertEquals("برّه السورة بيتقصّ على آخر آية", 286, initialAyahIndex(999, 286))
        assertEquals(0, initialAyahIndex(0, 286))
    }

    @Test fun arabicIndicAndPersianAndAsciiDigitsAllParse() {
        assertEquals("5", AyahNav.digits("٥"))
        assertEquals("5", AyahNav.digits("۵"))
        assertEquals("5", AyahNav.digits("5"))
        assertEquals("12", AyahNav.digits(" ١٢ "))
        assertEquals("3", AyahNav.digits("آية ٣"))
        assertEquals("", AyahNav.digits("abc"))
    }

    @Test fun ayahNumberInsideTheSurahIsAccepted() {
        assertEquals(1, AyahNav.parseAyah("1", verses.size))
        assertEquals(4, AyahNav.parseAyah("٤", verses.size))
        assertEquals(3, AyahNav.parseAyah("آية ٣", verses.size))
    }

    @Test fun ayahNumberOutsideTheSurahIsRejectedNotRedirected() {
        assertNull(AyahNav.parseAyah("٥", verses.size))
        assertNull(AyahNav.parseAyah("٩٩", verses.size))
        assertNull(AyahNav.parseAyah("0", verses.size))
        assertNull(AyahNav.parseAyah("abc", verses.size))
        assertNull(AyahNav.parseAyah("1", 0))
    }

    @Test fun goToRefusesNumbersThatMakeNoSense() {
        assertFalse(AyahNav.goTo(0, 2))
        assertFalse(AyahNav.goTo(1, 0))
        assertFalse(AyahNav.goTo(1, 115))
    }

    @Test fun searchStaysInsideThisSurah() {
        assertEquals(listOf(0, 2), AyahNav.search(verses, "الرحمن"))
        assertEquals(listOf(1), AyahNav.search(verses, "الحمد لله"))
        assertEquals(listOf(3), AyahNav.search(verses, "مالك"))
        assertTrue(AyahNav.search(verses, "زززز").isEmpty())
        assertTrue("البحث الفاضي مش بيرجّع السورة كلها", AyahNav.search(verses, "").isEmpty())
    }

    @Test fun searchIgnoresTashkeelBothWays() {
        assertEquals(AyahNav.search(verses, "الرحمن"), AyahNav.search(verses, "الرَّحْمَٰنِ"))
        assertEquals(AyahNav.search(verses, "الحمد"), AyahNav.search(verses, "الْحَمْدُ"))
        assertEquals(2, AyahNav.search(verses, "الرحيم").size)
    }
}
