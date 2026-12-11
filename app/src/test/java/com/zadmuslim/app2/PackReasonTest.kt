package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * سبب فشل فتح الحزمة لازم يفرّق بين «المفتاح مش محمّل» و«الحزمة تالفة» و«الختم مش بيتفتح».
 * قبل كده كان كله بيوصل المستخدم كـ«الحزمة مقفولة» بلا سبب، والمحتوى في الحقيقة سليم.
 */
class PackReasonTest {

    @Test fun no_key_says_the_content_is_fine() {
        val r = Packs.reasonOf(zpk.ZpkNoKeyException("no key for pack oi_new6"))
        assertTrue("السبب لازم يقول إن المحتوى سليم: $r", r.contains("المفتاح"))
        assertTrue(r.contains("سليم"))
    }

    @Test fun seal_failure_names_both_causes() {
        val r = Packs.reasonOf(zpk.ZpkSealException("chunk 0 will not open: AEADBadTagException"))
        assertTrue("الختم مش بيتفتح: $r", r.contains("الختم"))
        assertTrue("لازم تذكر المفتاح الغلط: $r", r.contains("مفتاح"))
    }

    @Test fun corrupt_pack_is_named_corrupt() {
        assertEquals("الحزمة تالفة", Packs.reasonOf(zpk.ZpkCorruptException("bad magic")))
    }

    @Test fun an_unknown_failure_still_carries_its_type() {
        val r = Packs.reasonOf(IOException("disk gone"))
        assertTrue("لازم يبان نوع الاستثناء: $r", r.contains("IOException"))
    }

    @Test fun the_three_pack_failures_are_distinguishable() {
        val a = Packs.reasonOf(zpk.ZpkNoKeyException("x"))
        val b = Packs.reasonOf(zpk.ZpkSealException("x"))
        val c = Packs.reasonOf(zpk.ZpkCorruptException("x"))
        assertEquals("التلاتة لازم يكونوا نصوص مختلفة", 3, setOf(a, b, c).size)
    }
}
