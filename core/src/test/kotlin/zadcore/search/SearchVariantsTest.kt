/* © زاد المسلم · 2026 */
package zadcore.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * أشكال الكلمات في المصدر: اللي بيكتب الشكل القياسي لازم يوصل الشكل اللي المصدر كتبه.
 *
 * الأزواج هنا مش أمثلة مخترعة — دي صفوف من جرد `tools/defects/spell-variants-42563.tsv`
 * (مسح الكوربس: ٤٢٬٥٣٤ موضع). القاعدة: **الفهرس والنص ما بيتغيّروش**، اللي بيتغيّر إن الاستعلام
 * بيتوسّع. عشان كده التستات بتقارن مفاتيح الاستعلام بمفتاح الفهرس، مش بتقارن نصوص.
 */
class SearchVariantsTest {

    /** مفتاح الفهرس لكلمة في المصدر — نفس اللي CorpusIndex بيدخّله: مطبَّعة، وبـ# لو فيها سابق. */
    private fun indexKeys(word: String): Set<String> {
        val n = ArabicNorm.normalize(word)
        if (n.isEmpty() || n.contains(' ')) return emptySet()
        val skip = ArabicNorm.prefixSkip(n, 0, n.length)
        return setOf(if (skip > 0) "#" + n.substring(skip) else n)
    }

    /** هل اللي بيكتب [standard] بيوصل [source] اللي مكتوبة في المصدر؟ */
    private fun reaches(source: String, standard: String): Boolean =
        ArabicNorm.keys(ArabicNorm.normalize(standard)).toSet().any { it in indexKeys(source) }

    @Test fun sourceSpellingsReachTheStandardQuery() {
        val pairs = listOf(
            "هاذا" to "هذا",
            "ذالك" to "ذلك",
            "شئ" to "شيء",
            "المسئول" to "المسؤول",
            "هاذه" to "هذه",
            "مسئول" to "مسؤول",
            "الشئ" to "الشيء",
            "ولاكن" to "ولكن",
            "المسئلة" to "المسألة",
            "هاذين" to "هذين",
            "شيئ" to "شيء",
            "بطئ" to "بطء",
            "مسائلة" to "مسألة",
        )
        for ((source, standard) in pairs) {
            assertTrue("«" + standard + "» مش بتوصل «" + source + "»", reaches(source, standard))
        }
    }

    @Test fun prefixedFormsReachToo() {
        val pairs = listOf(
            "بهاذا" to "بهذا", "وهاذا" to "وهذا", "لهاذا" to "لهذا",
            "بذالك" to "بذلك", "كذالك" to "كذلك", "فذالك" to "فذلك",
            "بالشئ" to "بالشيء", "للشئ" to "للشيء", "والشئ" to "والشيء",
            "للمسئول" to "للمسؤول", "بالمسئلة" to "بالمسألة", "كمسئلة" to "كمسألة",
            "ولاكنه" to "ولكنه", "بهاذه" to "بهذه",
        )
        for ((source, standard) in pairs) {
            assertTrue("«" + standard + "» مش بتوصل «" + source + "»", reaches(source, standard))
        }
    }

    @Test fun theOldCoverageStillWorks() {
        for ((source, standard) in listOf(
            "الذى" to "الذي", "فى" to "في", "التى" to "التي", "اذا" to "إذا",
            "الى" to "إلى", "انا" to "أنا", "الإسم" to "الاسم", "اولئك" to "أولئك",
        )) {
            assertTrue("«" + standard + "» مش بتوصل «" + source + "»", reaches(source, standard))
        }
    }

    @Test fun differentWordsStayApart() {
        val apart = listOf(
            "هذا" to "هذه", "الذي" to "التي", "شيء" to "شيخ",
            "بطء" to "بطيخ", "علم" to "عمل", "بيت" to "بنت",
        )
        for ((a, b) in apart) {
            assertFalse("«" + a + "» و«" + b + "» اتلخبطوا", reaches(a, b))
            assertFalse("«" + b + "» و«" + a + "» اتلخبطوا", reaches(b, a))
        }
    }

    @Test fun keysKeepTheOldContract() {
        assertEquals(listOf("مسجد", "#مسجد"), ArabicNorm.keys("مسجد"))
        val defined = ArabicNorm.keys("المسجد")
        assertTrue(defined.contains("مسجد"))
        assertTrue(defined.contains("#مسجد"))
    }

    @Test fun keysAreDeduped() {
        for (w in listOf("هاذا", "بهاذا", "مسائلة", "الشئ", "ولاكنه", "بطئ", "كتاب")) {
            val keys = ArabicNorm.keys(w)
            assertEquals("مفاتيح مكررة في «" + w + "»", keys.size, keys.toSet().size)
        }
    }

    @Test fun normalizeItselfDidNotChange() {
        assertEquals("هاذا", ArabicNorm.normalize("هاذا"))
        assertEquals("ذالك", ArabicNorm.normalize("ذالك"))
        assertEquals("مسيول", ArabicNorm.normalize("مسئول"))
        assertEquals("شي", ArabicNorm.normalize("شئ"))
    }

    @Test fun emptyTermHasNoKeys() {
        assertEquals(emptyList<String>(), ArabicNorm.keys(""))
    }

    @Test fun variantTableDoesNotPointAtItself() {
        for ((word, alts) in ArabicVariants.WORD_ALTS) {
            for (alt in alts) {
                assertTrue("«" + word + "» بتشاور على نفسها", alt != word)
            }
        }
        for (pair in ArabicVariants.SUBST) {
            assertTrue("زوج فاضي", pair.size == 2 && pair[0] != pair[1])
        }
    }
}
