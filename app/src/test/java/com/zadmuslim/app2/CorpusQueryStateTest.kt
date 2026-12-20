/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 2026-12-11: «قايمة فاضية» كانت بتتعرض للمستخدم كـ«مفيش نتايج»، فحكم مش موجود في الكتب كان بيبان كأنه مش موجود
 * في الشرع. الفرق بين «دورت ومفيش» و«البحث وقع» بقى حالة منفصلة ([CorpusSearchIndex.QueryState])، والتست ده بيثبت
 * إن التلات حالات مبيتساووش وإن الفشل بيغلب أي عدّاد نتايج.
 */
class CorpusQueryStateTest {

    @Test fun faultWinsOverZeroResults() {
        assertEquals(
            "فشل الاستعلام + صفر نتايج لازم يطلع BROKEN، مش EMPTY",
            CorpusSearchIndex.QueryState.BROKEN,
            CorpusSearchIndex.queryState("IllegalStateException: index closed", 0),
        )
        assertEquals(
            "فشل الاستعلام + نتايج موجودة برضه BROKEN — مش هينفع نعرض جزء من نتيجة استعلام وقع",
            CorpusSearchIndex.QueryState.BROKEN,
            CorpusSearchIndex.queryState("OutOfMemoryError", 12),
        )
    }

    @Test fun threeStatesAreDistinct() {
        val hits = CorpusSearchIndex.queryState(null, 7)
        val empty = CorpusSearchIndex.queryState(null, 0)
        val broken = CorpusSearchIndex.queryState("TimeoutException", 0)
        val idle = CorpusSearchIndex.queryState(null, null)
        assertEquals(CorpusSearchIndex.QueryState.HITS, hits)
        assertEquals(CorpusSearchIndex.QueryState.EMPTY, empty)
        assertEquals(CorpusSearchIndex.QueryState.BROKEN, broken)
        assertEquals(CorpusSearchIndex.QueryState.IDLE, idle)
        assertNotEquals("«مفيش نتايج» و«البحث مش شغال» مش نفس الحالة", empty, broken)
        assertNotEquals("«لقيت» و«مفيش نتايج» مش نفس الحالة", hits, empty)
        assertNotEquals("«الفهرس لسه ما اتبناش» و«البحث مش شغال» مش نفس الحالة", idle, broken)
        println("QUERY_STATES hits=$hits empty=$empty broken=$broken idle=$idle")
    }

    @Test fun cleanSearchClearsTheFault() {
        // آخر استعلام وقع، وبعده استعلام نضيف: الحالة لازم ترجع HITS/EMPTY وميفضلش فشل قديم معلّق.
        assertEquals(CorpusSearchIndex.QueryState.BROKEN, CorpusSearchIndex.queryState("old fault", 0))
        assertEquals(CorpusSearchIndex.QueryState.EMPTY, CorpusSearchIndex.queryState(null, 0))
    }
}
