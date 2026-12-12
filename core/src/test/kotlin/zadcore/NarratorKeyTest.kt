/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** مفتاح الراوي: نفس الشخص مفتاح واحد، وأي اختلاف حقيقي يفضل مختلف. */
class NarratorKeyTest {

    @Test fun theThreeCasesOfAbuAreOneKey() {
        val a = NarratorKey.of("أبو هريرة")
        assertEquals(a, NarratorKey.of("أبي هريرة"))
        assertEquals(a, NarratorKey.of("أبا هريرة"))
    }

    @Test fun aJoinedAbdullahIsTheSameAsTheSpacedOne() {
        assertEquals(NarratorKey.of("عبد الله بن عمر"), NarratorKey.of("عبدالله بن عمر"))
        assertEquals(NarratorKey.of("عبد الرحمن"), NarratorKey.of("عبدالرحمن"))
    }

    @Test fun differentPeopleStayDifferent() {
        assertNotEquals(NarratorKey.of("عبد الله بن عمر"), NarratorKey.of("عبد الله بن عمرو"))
        assertNotEquals(NarratorKey.of("مالك بن أنس"), NarratorKey.of("مالك بن مغول"))
    }

    @Test fun diacriticsAndHamzaDoNotSplitAKey() {
        assertEquals(NarratorKey.of("مُحَمَّد بن إِسْحَاق"), NarratorKey.of("محمد بن اسحاق"))
    }
}
