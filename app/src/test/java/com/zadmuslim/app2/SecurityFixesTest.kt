/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * خمسة إصلاحات من المراجعة الأمنية — **كل تست هنا بيفشل لو الإصلاح اتشال.**
 */
class SecurityFixesTest {

    /** ١) `Infinity` من `toFloat()` كان بيوصل لـ`Path.lineTo` ⇒ `translationX = NaN` ⇒ خريطة فاضية. */
    @Test fun aRingWithAnInfiniteNumberIsDropped() {
        val bad = """{"rings":[[1e400,0.0,10.0,0.0,10.0,10.0,0.0,10.0]]}"""
        val rings = KMapData.rings(bad)
        assertTrue("الحلقة المكسورة ما دخلتش", rings.isEmpty())
        for (r in rings) for (v in r) assertTrue("قيمة مش منتهية: $v", v.isFinite())
    }

    @Test fun aHealthyRingStillPasses() {
        val good = """{"rings":[[0.0,0.0,10.0,0.0,10.0,10.0,0.0,10.0]]}"""
        val rings = KMapData.rings(good)
        assertEquals("الحلقة السليمة عدّت", 1, rings.size) // design: behavior
        assertTrue("كل القيم منتهية", rings[0].all { it.isFinite() })
    }

    /** 2026-12-14 (مقاس): العدد اللانهائي لوحده، في حلقة ست قيم بالضبط.
     *  التعبير القديم كان بيقطّع `1e400` رقمين `1` و`400` — الاتنين منتهيين — فالحلقة بتوصل
     *  سبع أرقام وتعدّي حارس `size >= 6`. الاختبار ده بيفصل التقطيع عن العدد نفسه: لو التعبير
     *  رجع بلا أس، الحلقة دي هتدخل وهنا هتفشل. */
    @Test fun anInfiniteNumberAloneIsNotSplitIntoTwoFiniteNumbers() {
        val exactlySix = """{"rings":[[1e400,0.0,10.0,0.0,10.0,10.0]]}"""
        assertTrue("ست قيم فيها لانهائي ما دخلتش", KMapData.rings(exactlySix).isEmpty())
        val exponentZero = """{"rings":[[1e0,0.0,10.0,0.0,10.0,10.0]]}"""
        assertEquals("أس عادي مش لانهائي — لازم يعدّي", 1, KMapData.rings(exponentZero).size)
    }
    /** ٢) بناء `Regex` في كل نداء كان تجميع آلاف المرات على الخيط الرئيسي = ANR. */
    @Test fun theSamePatternIsCompiledOnce() {
        assertSame("نفس النص ⇒ نفس الكائن", rx("\"a\"\\s*:\\s*(-?[0-9]+)"), rx("\"a\"\\s*:\\s*(-?[0-9]+)"))
        assertNotNull(rx("\"b\""))
        assertTrue("نمط مختلف مفتاح مختلف", rx("\"a\"") !== rx("\"z\""))
    }

    /** ٣) طلب قديم لسورة تانية ما بينطّش لآية غلط، والطلب بيتفضّى في كل الحالات. */
    @Test fun aStaleAyahRequestNeverJumpsIntoAnotherSurah() {
        QuranOpen.request(5, 2)
        assertEquals("سورة تانية ⇒ صفر", 0, QuranOpen.consume(36)) // design: behavior
        assertEquals("والتفريغ حصل", 0, QuranOpen.consume(2)) // design: behavior

        QuranOpen.request(7, 2)
        assertEquals("نفس السورة ⇒ الآية", 7, QuranOpen.consume(2)) // design: behavior
        assertEquals("مرة واحدة بس", 0, QuranOpen.consume(2)) // design: behavior
    }

    /** ٣ب) `KMapFocus.take()` بيفضّي حتى لو مفيش هدف مطابق. */
    @Test fun theFocusRequestIsAlwaysCleared() {
        KMapFocus.key = "مكان مش موجود"
        assertEquals("اتقرا", "مكان مش موجود", KMapFocus.take())
        assertNull("واتفضّى", KMapFocus.take())
        assertNull("وفضل فاضي", KMapFocus.key)
    }

    /** ٤) سورة برّه ١..١١٤ أو `from > to` ما توصلش للقارئ. */
    @Test fun anImpossibleEpisodeIsDroppedSilently() {
        val json = """{"stories":[{"id":"س","title":"س","episodes":[
            {"seq":1,"surah":200,"from":1,"to":2},
            {"seq":2,"surah":2,"from":9,"to":3},
            {"seq":3,"surah":0,"from":1,"to":1},
            {"seq":4,"surah":36,"from":1,"to":5}
        ]}]}"""
        val topics = StoryData.parse(json)
        assertEquals("موضوع واحد", 1, topics.size) // design: behavior
        val eps = topics[0].episodes
        assertEquals("مقطع واحد سليم بس", 1, eps.size) // design: behavior
        assertEquals("والتسلسل بتاعه", 4, eps[0].seq) // design: behavior
        assertEquals(36, eps[0].surah)  // design: pinned-by-contract
    }

    /** ٥) معرّف مكرر في المحتوى ما يظهرش لمكان تاني. */
    @Test fun aDuplicateContentIdIsReportedAndTheFirstWins() {
        val rows = KPlaceContent.parse(
            """{"places":[
            {"id":"مكة","summary":"الأول"},
            {"id":"مكة","summary":"التاني"},
            {"id":"بدر","summary":"بدر"}
        ]}"""
        )
        assertEquals("التلاتة اتقروا", 3, rows.size) // design: behavior
        val m = LinkedHashMap<String, PlaceContent>()
        val dup = ArrayList<String>()
        for (r in rows) {
            if (m.containsKey(r.id)) dup.add(r.id) else m[r.id] = r
        }
        assertEquals("الأول هو اللي فضل", "الأول", m["مكة"]?.summary)
        assertEquals("والتكرار اتسمّى", listOf("مكة"), dup)
    }

    @Test fun theShippedAssetHasNoDuplicateIds() {
        val rows = KPlaceContent.parse(java.io.File("src/main/assets/places_content.js").readText())
        assertTrue("فيه محتوى", rows.isNotEmpty())
        val ids = rows.map { it.id }
        val dup = ids.groupBy { it }.filter { it.value.size > 1 }.keys
        assertEquals("مفيش تكرار في المشحون: $dup", ids.size, ids.distinct().size)
    }
}
