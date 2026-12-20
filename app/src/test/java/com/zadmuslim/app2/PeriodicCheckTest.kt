package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** المحور ٢ — قرارات الفحص الدورى وخنقه. كل رقم هنا مقيس من الملفات اللى التست بيكتبها. */
class PeriodicCheckTest {
    private lateinit var dir: File
    private val day = PeriodicCheck.EVERY_MS

    @Before fun setUp() {
        dir = Files.createTempDirectory("pc").toFile()
        PeriodicCheck.attach(dir)
    }

    @After fun tearDown() {
        PeriodicCheck.forgetForTest()
        dir.deleteRecursively()
    }

    @Test fun noStampMeansDue() {
        assertEquals("مفيش ختم ⇒ صفر", 0L, PeriodicCheck.lastMs())
        assertTrue(PeriodicCheck.due(1_000_000L))
        assertNull(PeriodicCheck.decide(1_000_000L, 0L, 100, false))
    }

    @Test fun stampedRunWaitsTwentyFourHours() {
        val now = 10 * day
        PeriodicCheck.stamp(now)
        assertEquals(now, PeriodicCheck.lastMs())
        assertFalse("نفس اللحظة ⇒ مش مستحق", PeriodicCheck.due(now))
        assertNotNull("وبيتخطى بسببه", PeriodicCheck.decide(now, PeriodicCheck.lastMs(), 100, false))
        assertFalse(PeriodicCheck.due(now + day - 1))
        assertTrue("بعد ٢٤ ساعة بالظبط ⇒ مستحق", PeriodicCheck.due(now + day))
        assertNull(PeriodicCheck.decide(now + day, PeriodicCheck.lastMs(), 100, false))
    }

    @Test fun corruptStampMeansRun() {
        File(dir, PeriodicCheck.NAME).writeText("مش رقم")
        File(dir, PeriodicCheck.BAK).writeText("")
        assertEquals("التالف = صفر", 0L, PeriodicCheck.lastMs())
        assertTrue("التالف ⇒ افحص (عكس العدّاد)", PeriodicCheck.due(5L))
        assertNull(PeriodicCheck.decide(5L, PeriodicCheck.lastMs(), 100, false))
    }

    @Test fun corruptPrimaryFallsBackToBackup() {
        File(dir, PeriodicCheck.NAME).writeText("xx")
        File(dir, PeriodicCheck.BAK).writeText((7 * day).toString())
        assertEquals(7 * day, PeriodicCheck.lastMs())
        assertFalse(PeriodicCheck.due(7 * day + 5))
    }

    @Test fun powerSaveWithLowBatterySkips() {
        val now = 3 * day
        assertNotNull("توفير طاقة + ١٠٪ ⇒ تخطى", PeriodicCheck.decide(now, 0L, 10, true))
        assertNull("توفير طاقة + ٥٠٪ ⇒ يشتغل", PeriodicCheck.decide(now, 0L, 50, true))
        assertNull("بلا توفير + ١٠٪ ⇒ يشتغل", PeriodicCheck.decide(now, 0L, 10, false))
        assertNull("بطارية غير معروفة ⇒ يشتغل", PeriodicCheck.decide(now, 0L, -1, true))
    }

    @Test fun routineCoversEssentialOnlyWithoutPacks() {
        val n = PeriodicCheck.names()
        // الرقم من المصدر مش من الإيد: الأساسى ناقص الحزم. (كان مكتوب «١٩» بالإيد، والحزم كانت داخلة العدّ.)
        val expected = DataStore.ESSENTIAL.filter { !it.endsWith(".pack") }.sorted()
        assertEquals(expected, n)
        assertTrue("الفحص الدورى فاضي", n.isNotEmpty())
        assertEquals("كلهم من البصمات المشحونة", n.size, n.count { it in Integrity.FILES })
        // الحد المقصود: ملف غير أساسى مش بيتفحص — لو حد وسّع القائمة بلا قرار، التست يحمر.
        assertFalse("cities.js مش أساسى", "cities.js" in n)
        assertFalse("world_map.js مش أساسى", "world_map.js" in n)
        assertTrue("quran.js أساسى", "quran.js" in n)
        // الحزم بتتقري في مكانها: مش بتتفحص دوريًا ولا بتتصلح.
        assertFalse("حزمة في الفحص الدورى: " + n.filter { it.endsWith(".pack") }, n.any { it.endsWith(".pack") })
    }
}
