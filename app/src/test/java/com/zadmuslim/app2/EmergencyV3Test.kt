/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * أرقام الطوارئ: الملف هو الحكم. كل رقم هنا مقيس من `emergency_v3.json` نفسه مش من ملخص.
 *
 * على `c77bd5b`: ١٤٣ صف في ٢٤ قسم · ٢٣ مصدرها صورة فقط · ٣ أرقام متعارضة (منهم `185` مشترك)
 * ⇒ **١١٨ معروض في ٢٢ قسم** · صفر صف يحتاج «اتأكد» · ٢ بلا زرار اتصال.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EmergencyV3Test {
    private val file = File("src/main/assets/emergency_v3.json")
    private val json by lazy { file.readText() }
    private val all by lazy { EmergencyV3.parse(json) }

    @Test fun theFileIsTheSourceAndItIsComplete() {
        assertTrue("الملف مش موجود — المسار غلط", file.exists())
        assertEquals("عدد صفوف المصدر", 143, all.size)
        assertEquals("عدد الأقسام اللي فيها صفوف", 24, all.map { it.section }.toSet().size)
        println("EMERGENCY_SOURCE rows=${all.size} sections=${all.map { it.section }.toSet().size}")
    }

    @Test fun displayedIsExactlyTheFilteredTruth() {
        val shown = EmergencyV3.displayed(all)
        assertEquals("المعروض", 118, shown.size)
        assertEquals("أقسام المعروض", 22, shown.map { it.section }.toSet().size)
        assertEquals("مستبعد", 25, EmergencyV3.excludedCount(all))
        assertTrue("صف بلا مصدر نصّي وصل للعرض", shown.none { it.imageOnly })
        assertTrue("رقم متعارض وصل للعرض", shown.none { it.number in EmergencyV3.CONFLICT_NUMBERS })
        assertEquals("بلا زرار اتصال", 85, shown.count { !it.dialSafe })
        println("EMERGENCY_SHOWN=${shown.size} SECTIONS=${shown.map { it.section }.toSet().size} EXCLUDED=${EmergencyV3.excludedCount(all)}")
    }

    @Test fun canaryAnImageOnlyRowIsDropped() {
        val fake = EmergencyV3.Row("999", "اختبار", "قسم", true, "https://x", imageOnly = true)
        assertTrue("صف «صورة فقط» عدّى الفلتر", EmergencyV3.displayed(listOf(fake)).isEmpty())
    }

    @Test fun canaryAConflictingNumberIsDropped() {
        val fake = EmergencyV3.Row("185", "اختبار", "قسم", true, "https://x", imageOnly = false)
        assertTrue("رقم متعارض عدّى الفلتر", EmergencyV3.displayed(listOf(fake)).isEmpty())
        val ok = EmergencyV3.Row("122", "شرطة", "قسم", true, "https://x", imageOnly = false)
        assertEquals("صف سليم اتشال", 1, EmergencyV3.displayed(listOf(ok)).size)
        assertFalse("122 المفروض يفضل", EmergencyV3.displayed(listOf(ok)).isEmpty())
    }
}
