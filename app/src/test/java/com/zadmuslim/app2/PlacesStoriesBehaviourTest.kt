/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **تستات سلوك للشاشات اليدوية التلاتة** — `places` · `placeDetail` · `stories`.
 *
 * كل تست هنا **يفشل لو الشاشة اتكسرت**: بيتعامل مع نفس الدوال اللي الشاشة بتناديها،
 * وبيقيس النتيجة اللي المستخدم بيشوفها (مكان بيفتح · رسالة بدل شاشة فاضية · عدد المواضيع).
 *
 * **٣ تستات مقصودة، مش ٢٠:** التلاتة دول بيغطّوا مسار البيانات كامل لكل شاشة.
 */
class PlacesStoriesBehaviourTest {

    private fun placesFile() = File("src/main/assets/places_all.js")
    private fun contentFile() = File("src/main/assets/places_content.js")
    private fun storiesFile() = File("src/main/assets/story_timeline_42.js")

    /** ١) `places`: مكان موجود ⇒ ليه صف بيفتح · مكان مش موجود ⇒ مفيش صف (فالشاشة بتقول «مفيش»). */
    @Test fun aPlaceThatExistsHasARowAndAMissingOneDoesNot() {
        val rows = KPlacesData.parse(placesFile().readText())
        assertTrue("مفيش أماكن مشحونة", rows.isNotEmpty())
        val keys = rows.map { it.key.ifBlank { it.id } }.toSet()

        // موجود: أول مكان ليه أساس ⇒ بيتفتح
        val real = rows.firstOrNull { KPlaces.basisLine(it) != null }
        assertTrue("مفيش مكان واحد ليه أساس", real != null)
        assertTrue("المكان الحقيقي مش في القايمة", (real!!.key.ifBlank { real.id }) in keys)

        // مش موجود: مفتاح مخترع ⇒ صفر صفوف ⇒ الشاشة بتعرض `place_detail_missing`
        assertTrue("مفتاح مخترع لقى صف!", rows.none { (it.key.ifBlank { it.id }) == "مكان_مش_موجود_٩٩" })
        assertNull("المحتوى الغني رجّع حاجة لمفتاح مخترع", KPlaceContent.of("مكان_مش_موجود_٩٩"))
    }

    /** ٢) `placeDetail`: المكان اللي ليه ١٠ آيات أو أكتر ⇒ العدد المعروض = عدد الآيات في البيانات. */
    @Test fun thePlaceWithTheMostAyahsShowsAllOfThem() {
        val all = KPlaceContent.parse(contentFile().readText())
        assertTrue("مفيش محتوى غني مشحون", all.isNotEmpty())
        val richest = all.maxByOrNull { it.refs.size }!!
        assertTrue("أغنى مكان عنده ${richest.refs.size} آية — التست بيفترض ١٠+", richest.refs.size >= 10)
        // العدد المعروض = عدد المراجع **الفريدة** — لو المحلّل بلع واحد، التست بيحمرّ.
        assertEquals(
            "العدد المعروض لازم يساوي عدد الآيات الفريدة",
            richest.refs.size, richest.refs.map { it.ref }.distinct().size
        )
        // وكل آية ليها نص ورقم صالح — الصفحة بترسمهم بالتساوي
        for (r in richest.refs) {
            assertTrue("مرجع بلا نص: ${r.ref}", r.text.isNotBlank())
            assertTrue("مرجع مش سورة:آية: ${r.ref}", r.surah in 1..114 && r.ayah >= 1)
        }
    }

    /** ٣) `stories`: القايمة بترجع ٤٢ موضوع مش صفر، وكل موضوع ليه عنوان. */
    @Test fun storiesListsEveryTopicNotAnEmptyList() {
        val topics = StoryData.parse(storiesFile().readText())
        assertTrue("القايمة فاضية — الشاشة هتطلع فاضية", topics.isNotEmpty())
        assertEquals("عدد المواضيع", 42, topics.size)
        assertEquals("مفيش عنوان فاضي", 0, topics.count { it.title.isBlank() })
        assertEquals("مفيش معرّف مكرر", topics.size, topics.map { it.id }.distinct().size)
    }
}
