/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-14 (أمر المالك · المراجعة المستقلة): **صف واحد مرفوض ⇒ الخريطة كلها غير صالحة.**
 *
 * السبب: الخريطة الناقصة كانت بتتحمّل و`ensure()` ترجّع true، فالصفحة ترسم بخرم — آية ناقصة
 * بلا أي رسالة. صفحة قرآن ناقصة أخطر من أي رسالة خطأ. الرفض الكلي بيرجّع المسار للنص الكامل
 * (`QuranScreens.kt:441` → `pageAyat` فاضية → فرع «عرض نصّي»).
 *
 * تست JVM خالص: `load()` بتاخد نص JSON، مفيش أصول ولا Android.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MushafMapRejectionTest {

    @After fun tearDown() { MushafMap.clear() }

    private fun row(page: Int, juz: Int = 1, hizb: Int = 1, rub: Int = 1, sajda: Int = 0) =
        "[$page,$juz,$hizb,$rub,$sajda]"

    @Test
    fun goodMap_loadsAndRejectsNothing() {
        MushafMap.load("""{"1:1":${row(1)},"1:2":${row(1)},"2:255":${row(42)}}""")
        assertTrue("خريطة سليمة لازم تتحمّل", MushafMap.isLoaded())
        assertTrue("مفيش صف مرفوض في خريطة سليمة: " + MushafMap.loadRejected, MushafMap.loadRejected.isEmpty())
        assertEquals("صفحة الآية من الخريطة", 42, MushafMap.pageOf(2, 255))
    }

    @Test
    fun oneShortRow_invalidatesTheWholeMap() {
        // صف بـ٤ أعمدة بدل ٥ — الصف الواحد ده كفاية عشان الخريطة كلها تترفض
        MushafMap.load("""{"1:1":${row(1)},"1:2":[1,1,1,1],"1:3":${row(1)}}""")
        assertFalse("صف ناقص واحد ⇒ الخريطة كلها غير صالحة", MushafMap.isLoaded())
        assertEquals(1, MushafMap.loadRejected.size)
        assertTrue("الصف المرفوض لازم يتسمّى: " + MushafMap.loadRejected,
            MushafMap.loadRejected[0].startsWith("1:2"))
    }

    @Test
    fun oneNonNumericRow_invalidatesTheWholeMap() {
        // a.getInt بترمي JSONException على نص — قبل كده كانت بتتبلع في ensure وترجّع خريطة فاضية بصمت
        MushafMap.load("""{"1:1":${row(1)},"1:2":[1,"س",1,1,1]}""")
        assertFalse(MushafMap.isLoaded())
        assertTrue("السبب لازم يكون بالنص: " + MushafMap.loadRejected,
            MushafMap.loadRejected.any { it.startsWith("1:2") })
    }

    @Test
    fun oneOutOfRangePage_invalidatesTheWholeMap() {
        // صفحة ٩٩٩ كانت بتتسقّط بصمت في page() (`if (pg in 1..PAGES)`) فالصفحة ترسم ناقصة آية
        MushafMap.load("""{"1:1":${row(1)},"1:2":${row(999)}}""")
        assertFalse("صفحة بره ١..٦٠٤ ⇒ الخريطة كلها غير صالحة", MushafMap.isLoaded())
        assertTrue("الصف لازم يتسمّى: " + MushafMap.loadRejected,
            MushafMap.loadRejected.any { it.startsWith("1:2") && it.contains("999") })
    }

    @Test
    fun emptyMap_isNotLoaded() {
        MushafMap.load("{}")
        assertFalse("خريطة فاضية مش «جاهزة»", MushafMap.isLoaded())
    }
}
