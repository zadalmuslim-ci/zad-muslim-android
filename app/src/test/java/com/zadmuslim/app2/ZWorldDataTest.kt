/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * طبقات خريطة العالم: **القراءة من الأصل المشحون، والأرقام من الملف نفسه**.
 *
 * التست بيقيس اللي اتبنى فعلًا (`tools/zmap/build_levels.py` من Natural Earth 10m):
 * ٢٧ محافظة مصرية · ٧٬٣٤٢ مدينة · كل الرؤوس في كل طبقة · واختيار الطبقة حسب التكبير.
 *
 * **ليه الأرقام مكتوبة هنا:** لو الأصل اتغيّر أو القارئ وقع، الرقم بيتحرك والتست بيفشل — وده المطلوب.
 * الأرقام دي مقيسة، مش متوقّعة.
 */
class ZWorldDataTest {

    private fun level(file: String, name: String, upTo: Float): ZLevel {
        val f = File("src/main/assets/$file")
        assertTrue("الأصل مش موجود: $file", f.exists())
        val l = ZWorldData.parse(f.readText(), name, upTo)
        assertNotNull("القارئ رجّع null لـ$file — الشكل اتغيّر", l)
        return l!!
    }

    @Test fun theThreeShippedLevelsParse() {
        val z03 = level("world_z0_3.js", ZWORLD_NAME_Z03, 2.5f)
        val z46 = level("world_z4_6.js", ZWORLD_NAME_Z46, 8f)
        val z79 = level("world_z7_9.js", ZWORLD_NAME_Z79, Float.MAX_VALUE)
        assertTrue("z0-3 فاضية", z03.countries.size > 100)
        assertTrue("z4-6 فاضية", z46.countries.size > 100)
        assertTrue("z7-9 فاضية", z79.countries.size > 100)
        // التفصيل بيزيد مع الطبقة — ده معنى الطبقات أصلًا.
        assertTrue("z7-9 مش أتفص من z4-6: ${z79.vertexCount} ≤ ${z46.vertexCount}", z79.vertexCount > z46.vertexCount)
        assertTrue("z4-6 مش أتفص من z0-3: ${z46.vertexCount} ≤ ${z03.vertexCount}", z46.vertexCount > z03.vertexCount)
    }

    @Test fun egyptHasTwentySevenGovernoratesInTheDetailedLevels() {
        val z46 = level("world_z4_6.js", ZWORLD_NAME_Z46, 8f)
        val z79 = level("world_z7_9.js", ZWORLD_NAME_Z79, Float.MAX_VALUE)
        assertEquals("محافظات مصر في z4-6", 27, z46.govs.size)
        assertEquals("محافظات مصر في z7-9", 27, z79.govs.size)
        // أسماء حقيقية من المصدر، مش عدّاد فاضي.
        assertTrue("مفيش محافظة باسمها", z79.govs.all { it.name.isNotBlank() })
    }

    @Test fun everyCityOfTheSourceIsThere() {
        val z79 = level("world_z7_9.js", ZWORLD_NAME_Z79, Float.MAX_VALUE)
        assertEquals("مدن z7-9", 7342, z79.cities.size)
        assertEquals("أسماء المدن لازم تساوي عدد المدن", z79.cities.size, z79.cityNames.size)
        // كل مدينة عندها إحداثي في نطاق الأرض — نقطة (٠٫٠) معناها صف انكسر.
        val bad = z79.cities.count { c -> c.size < 2 || (c[0] == 0f && c[1] == 0f) }
        assertEquals("مدن بإحداثي صفر", 0, bad)
    }

    @Test fun theDetailedLevelVertexCountIsTheMeasuredOne() {
        val z79 = level("world_z7_9.js", ZWORLD_NAME_Z79, Float.MAX_VALUE)
        // المقيس عند البناء: ١١٥٬٠٨٢ رأس (مقابل ١١٥٬٣١٦ في تقرير الطبقات القديم — فرق ٠٫٢٪).
        assertEquals("رؤوس z7-9", 115082, z79.vertexCount)
    }

    @Test fun theLevelFollowsTheZoomAndTheEmergencySwitchCapsIt() {
        val levels = listOf(
            level("world_z0_3.js", ZWORLD_NAME_Z03, 2.5f),
            level("world_z4_6.js", ZWORLD_NAME_Z46, 8f),
            level("world_z7_9.js", ZWORLD_NAME_Z79, Float.MAX_VALUE),
        )
        assertEquals("تكبير ١", ZWORLD_NAME_Z03, ZWorld.pick(levels, 1f, true)?.name)
        assertEquals("تكبير ٥", ZWORLD_NAME_Z46, ZWorld.pick(levels, 5f, true)?.name)
        assertEquals("تكبير ١٢", ZWORLD_NAME_Z79, ZWorld.pick(levels, 12f, true)?.name)
        // مفتاح الطوارئ: أقصى تفصيل بيختفي والتكبير بيتقفل على ٦٫٥.
        assertEquals("مفتاح الطوارئ", ZWORLD_NAME_Z46, ZWorld.pick(levels, 12f, false)?.name)
        assertTrue("سقف التكبير لما التفصيل مقفول", ZWORLD_CAP_SCALE < 8f)
    }

    @Test fun theCaptionCountsComeFromTheLevelItself() {
        val z79 = level("world_z7_9.js", ZWORLD_NAME_Z79, Float.MAX_VALUE)
        val cap = zLevelCaption(z79)
        assertTrue("اللافتة مش فيها عدد المحافظات: «$cap»", cap.contains(ar(z79.govs.size) + " محافظة"))
        assertTrue("اللافتة مش فيها عدد المدن: «$cap»", cap.contains(ar(z79.cities.size) + " مدينة"))
        assertTrue("لافتة الطبقة مش بتقول اسمها: «$cap»", cap.contains(ZWORLD_NAME_Z79))
    }
}
