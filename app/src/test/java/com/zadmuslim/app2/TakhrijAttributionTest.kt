/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Takhrij
import zadcore.TakhrijDoc

/**
 * 2026-12-11: الشاشة بتعرض `h.book + " · " + h.kit + " · " + h.bab` و`"حديث رقم " + ar(h.num)` حرفيًا
 * (`TakhrijScreen.kt` — التاجات `takhrij_hit_src_$i` و`takhrij_hit_num_$i`)، فالتست هنا بيقيس نفس الحاجة
 * اللي المستخدم بيقراها: **إن الكتاب اللي بيظهر هو اللي فيه النص فعلًا، ورقمه من صفّ الكتاب مش محسوب**.
 *
 * المحرك (`zadcore.Takhrij.find`) نقي وبياخد المستندات من بره، فالتست بيبني مكتبة صغيرة معروفة بدل ما
 * يعتمد على أصول مشحونة — كل تأكيد هنا حتمي ومش بيتأثر بغياب ملف.
 */
class TakhrijAttributionTest {

    /** متن مشهور (٢٠ كلمة) — أطول من حد المقطع القصير، فالمطابقة عليه دليل. */
    private val matn =
        "إنما الأعمال بالنيات وإنما لكل امرئ ما نوى فمن كانت هجرته إلى الله ورسوله فهجرته إلى الله ورسوله " +
        "ومن كانت هجرته لدنيا يصيبها أو امرأة ينكحها فهجرته إلى ما هاجر إليه"

    private fun doc(book: String, kit: String, bab: String, num: Int, text: String) =
        TakhrijDoc(book, kit, bab, num, text, text)

    /** كتاب فيه النص كامل. */
    private fun carrier(num: Int = 1) = doc(
        "صحيح البخاري", "كتاب بدء الوحي", "باب كيف كان بدء الوحي", num,
        "عن عمر بن الخطاب رضي الله عنه قال سمعت رسول الله ﷺ يقول $matn"
    )

    /** كتاب تاني متنه مختلف، لكن بابُه فيه كلمات من السؤال — ده اللي كان ممكن يتنسب غلط. */
    private fun neighbour() = doc(
        "سنن أبي داود", "كتاب الطهارة", "باب الأعمال بالنيات في الوضوء", 245,
        "عن أبي هريرة قال قال رسول الله ﷺ لا يقبل الله صلاة أحدكم إذا أحدث حتى يتوضأ"
    )

    @Test fun theSourceShownIsTheBookThatCarriesTheText() {
        val r = Takhrij.find(matn, listOf(carrier(), neighbour()))
        assertTrue("لازم يلاقي مطابقة موثوقة: " + r.reason, r.reliable)
        assertEquals(
            "المصدر لازم يكون الكتاب اللي فيه النص بس",
            setOf("صحيح البخاري"), r.hits.map { it.book }.toSet()
        )
        val h = r.hits.first()
        assertEquals("الحديث رقم ١ في البخاري", 1, h.num)
        assertEquals("كتاب بدء الوحي", h.kit)
        assertEquals("باب كيف كان بدء الوحي", h.bab)
        assertTrue("المطابقة على المتن مش على عنوان الباب", h.onMatn)
        assertFalse("الكتاب اللي فيه الكلمات في بابه مش مصدر", r.hits.any { it.book == "سنن أبي داود" })
    }

    @Test fun eachBookKeepsItsOwnNumber() {
        val muslim = doc(
            "صحيح مسلم", "كتاب الإمارة", "باب قوله إنما الأعمال بالنيات", 1907,
            "عن عمر بن الخطاب قال قال رسول الله ﷺ $matn"
        )
        val r = Takhrij.find(matn, listOf(carrier(1), muslim))
        val byBook = r.hits.associate { it.book to it.num }
        assertEquals("الرقم من صف البخاري", 1, byBook["صحيح البخاري"])
        assertEquals("الرقم من صف مسلم — مش نفس الرقم ولا محسوب", 1907, byBook["صحيح مسلم"])
        assertEquals("كتابين اتنين، مش كتاب واحد مكرر", 2, r.bookCount)
    }

    @Test fun aBookThatOnlySharesWordsIsNotAHit() {
        val r = Takhrij.find(matn, listOf(neighbour()))
        assertFalse("كلمات متفرقة مش دليل: " + r.hits.map { it.book }, r.reliable)
        assertTrue("لازم يقول السبب", r.reason.isNotBlank())
    }

    @Test fun noMatchSaysSoInsteadOfShowingTheNearestThing() {
        val r = Takhrij.find(matn, listOf(
            doc("سنن الترمذي", "كتاب المناقب", "باب في فضل العلم", 2683, "عن أنس قال قال رسول الله ﷺ طلب العلم فريضة")
        ))
        assertTrue("مفيش نتايج لما مفيش تطابق", r.hits.isEmpty())
        assertEquals("مفيش تطابق موثوق", r.reason)
        assertFalse("مفيش تخمين", r.reliable)
    }
}
