/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-12-13: سقف قراءة الفهرس.
 *
 * العيب المقيس: `MainActivity` كان بيختار السقف بـ`p == ZsiIndex.ASSET`، و`ZsiIndex.ASSET` =
 * `"oi_search.idx.gz"`، والاسم المشحون بقى `"oi_search.idx.xz"`. `ZsiIndex` بيجرّب
 * `CANDIDATES` بالترتيب — `.xz` الأول — فالاسم اللي بيوصل للسقف مش `ASSET`، والسقف بيرجع
 * `MAX_CONTENT` (8 ميجا) والفهرس المفكوك 24,561,159 بايت ⇒ ما يفتحش.
 *
 * التست ده بيقفل العيب: كل اسم في `CANDIDATES` لازم ياخد `MAX_INDEX`.
 */
class XzIndexCapTest {

    /** نسخة حرفية من `ZsiIndex.CANDIDATES` — لو اتغيّرت هناك، التست ده بيتغيّر معاها. */
    private val candidates = listOf(
        "oi_search.idx.xz", "oi_search.idx.gz", "oi_search.idx.gz.gz", "oi_search.idx",
    )

    @Test
    fun everyCandidateGetsTheIndexCap() {
        for (c in candidates) {
            assertEquals("cap for $c", SafeRead.MAX_INDEX, indexCapFor(c))
        }
    }

    @Test
    fun ordinaryAssetsKeepTheContentCap() {
        for (p in listOf("data/had_arbaeen.js", "vol/js/tafsir.js", "assets/keys.bin")) {
            assertEquals("cap for $p", SafeRead.MAX_CONTENT, indexCapFor(p))
        }
    }

    /** الكاناري: الشرط القديم (مطابقة الاسم الكامل) كان بيفشل على `.xz` — لو ده بقى أخضر يبقى العيب رجع. */
    @Test
    fun theOldFullNameComparisonWouldHaveFailed() {
        val shipped = "oi_search.idx.xz"
        val oldWouldPickIndexCap = shipped == ZsiIndex.ASSET
        assertEquals("الشرط القديم لازم يبقى غلط على الاسم المشحون", false, oldWouldPickIndexCap)
        assertEquals("والجديد لازم يبقى صح", SafeRead.MAX_INDEX, indexCapFor(shipped))
    }
}
