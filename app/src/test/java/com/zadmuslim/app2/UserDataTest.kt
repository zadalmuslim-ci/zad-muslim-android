/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * شاشات بيانات المستخدم: الشكل والحالة، مش الكومبوز.
 *
 * اللي بيتقاس هنا:
 *  ١. كل معرّف في [UserDataSpecs.ALL] موجود في `GEN_ENTRIES` — مفيش معرّف مخترع.
 *  ٢. مفيش تكرار، والعدد ٦٢ (٦٤ ← ٦٣ بحذف حاسبة الزكاة في 59d6bd74، و٦٣ ← ٦٢ بحذف بند الإحالة b20Mashaeri).
 *  ٣. ترميز الصفوف والمفاتيح بيرجع زي ما دخل (round-trip).
 *  ٤. **العقد الأساسي:** المخزن الفاضي بيرجّع قائمة فاضية، مش null ومش رسالة عطل — الشاشة بتعرض
 *     «مفيش عناصر بعد» وبتفضل شغالة.
 *  ٥. مفتاح كل شاشة داخل عائلة `ud:` المعلنة في `BackupSchema`، وقسمه `userdata` موجود في الأقسام.
 */
class UserDataTest {

    @Test fun everySpecIsAKnownScreen() {
        val known = GEN_ENTRIES.map { it.id }.toSet()
        val stray = UserDataSpecs.ALL.map { it.id }.filter { it !in known }
        assertTrue("معرّفات مش في GEN_ENTRIES: $stray", stray.isEmpty())
    }

    // ٦٢ مش ٦٤ — الصف الرابع والستين كان حاسبة الزكاة، اتشال في الكوميت 59d6bd74 مع حذف الحاسبة.
    // (الأثر: `git log -S'UDSpec('` — d329500b أنشأ الـ٦٤، و59d6bd74 نزّلهم لـ٦٣.)
    // والـ٦٣ بقى ٦٢ في 2026-12-13: «مصحف يراعي حالتك» (b20Mashaeri) كان بند إحالة مش شاشة بيانات،
    // فاتشال وبقى زرار في شاشة السورة بيفتح `hifzHide` — قرار main، والنص اتنقل للزرار.
    @Test fun specsAreUniqueAndSixtyTwo() {
        val ids = UserDataSpecs.ALL.map { it.id }
        assertEquals("عدد الشاشات", 62, ids.size)
        assertEquals("معرّفات مكررة", ids.size, ids.toSet().size)
    }

    @Test fun rowsRoundTrip() {
        val rows = listOf(UDRow("عنوان", "نص فيه مسافة", 0L), UDRow("ب", "", 12L))
        val back = UserData.decodeRows(UserData.encodeRows(rows))
        assertEquals(rows, back)
    }

    @Test fun tabsAndNewlinesDoNotBreakARow() {
        val back = UserData.decodeRows(UserData.encodeRows(listOf(UDRow("a\tb", "c\nd", 1L))))
        assertEquals(1, back.size)
        assertEquals("a b", back[0].title)
        assertEquals("c d", back[0].text)
    }

    @Test fun emptyStoreIsAValidEmptyList() {
        assertTrue("المخزن الفاضي لازم يرجّع قائمة فاضية", UserData.decodeRows("").isEmpty())
        assertTrue("مفاتيح فاضية = خريطة فاضية", UserData.decodeFlags("").isEmpty())
    }

    @Test fun flagsRoundTrip() {
        val m = mapOf("تشغيل" to true, "إيقاف" to false)
        assertEquals(m, UserData.decodeFlags(UserData.encodeFlags(m)))
    }

    @Test fun everyKeyIsInTheDeclaredFamily() {
        val stray = UserDataSpecs.ALL.map { UserData.key(it.id) }.filter { !it.startsWith(UserData.PREFIX) }
        assertTrue("مفاتيح بره العائلة: $stray", stray.isEmpty())
        assertEquals("قسم عائلة ud: في مخطط النسخة الاحتياطية", BackupSchema.USERDATA, BackupSchema.KEY_FAMILIES["ud:"])
        assertTrue("قسم userdata لازم يكون في الأقسام المصدَّرة", BackupSchema.SECTIONS.contains(BackupSchema.USERDATA))
    }
}
