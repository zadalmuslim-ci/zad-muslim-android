/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Hifz
import zadcore.Khatma

/**
 * قواعد الدمج: الاستيراد بيضيف ويقدّم، وعمره ما بيمسح. كل قاعدة هنا هي اللي الشاشة بتوعد بيها المستخدم
 * في رسالة النجاح («اللي كان عندك زي ما هو»).
 */
class BackupMergeTest {

    private val defaults = BackupState(
        prayer = PrayerState(30.0444, 31.2357, "egypt", listOf("fajr", "dhuhr", "asr", "maghrib", "isha"),
            emptyMap(), 0, true),
        settings = SettingsState(
            theme = "الأصلية", viewMode = "scroll", appIcon = "0", uiDir = "a", muezzin = "16dce64a",
            clockMin = 0, liTab = "0", boostLine = "", hijriOffset = 0, gregOffset = 0,
        ),
    )

    private fun card(id: String, lastDay: Int, reps: Int = 1, due: Int = 20000) =
        Hifz.Item(id, Hifz.Kind.SURAH, "سورة", id, due = due, added = 19900, reps = reps, lastDay = lastDay)

    private fun merge(local: BackupState, file: BackupState) = BackupMerge.merge(local, file, defaults)

    // جهاز جديد: كل حاجة افتراضية ⇒ الملف بيتملّى بالكامل
    @Test
    fun freshDeviceTakesEverythingFromTheFile() {
        val file = BackupState(
            reading = ReadingState(7, listOf(2, 3), mapOf(2 to 5)),
            hifz = listOf(card("s1", 10)),
            khatma = Khatma.Plan(20100, 50, 20),
            prayer = PrayerState(31.2, 29.9, "egypt", listOf("fajr"), mapOf("fajr" to "x"), 0, true),
            settings = SettingsState(theme = "الزمرد", viewMode = "night", appIcon = "4", uiDir = "b",
                muezzin = "m2", clockMin = 0, liTab = "2", boostLine = "", hijriOffset = 1, gregOffset = -1),
            notes = mapOf("note:a:b" to "ملاحظة"),
            readers = mapOf("rf" to "1.2"),
        )
        val (merged, counts) = merge(defaults, file)
        assertEquals(file.reading, merged.reading)
        assertEquals(file.hifz, merged.hifz)
        assertEquals(file.khatma, merged.khatma)
        assertEquals(file.prayer, merged.prayer)
        assertEquals(file.settings, merged.settings)
        assertEquals(file.notes, merged.notes)
        assertEquals(file.readers, merged.readers)
        assertTrue("لازم يقول إن حاجة اتغيّرت", counts.changed)
        assertEquals(2, counts.bookmarksAdded)
        assertEquals(1, counts.resumeUpdated)
        assertTrue(counts.positionApplied)
        assertEquals(1, counts.hifzMerged)
        assertTrue(counts.khatmaAdvanced)
        assertEquals(1, counts.notesAdded)
        assertEquals(1, counts.readersAdded)
    }

    @Test
    fun bookmarksAreUnitedNotReplaced() {
        val local = BackupState(reading = ReadingState(0, listOf(1, 2), emptyMap()))
        val file = BackupState(reading = ReadingState(0, listOf(2, 3, 4), emptyMap()))
        val (merged, counts) = merge(local, file)
        assertEquals(listOf(1, 2, 3, 4), merged.reading.bookmarks)
        assertEquals(2, counts.bookmarksAdded)
    }

    @Test
    fun bookmarksAreCappedAtTheAppLimit() {
        val local = BackupState(reading = ReadingState(0, (1..114).toList(), emptyMap()))
        val file = BackupState(reading = ReadingState(0, (1..114).toList(), emptyMap()))
        val (_, counts) = merge(local, file)
        assertEquals("مفيش إضافة لما كله موجود", 0, counts.bookmarksAdded)
        assertTrue(BackupMerge.MAX_BOOKMARKS >= 114)
    }

    @Test
    fun outOfRangeBookmarksAreIgnored() {
        val (merged, counts) = merge(
            BackupState(reading = ReadingState(0, listOf(1), emptyMap())),
            BackupState(reading = ReadingState(0, listOf(0, 115, 2), emptyMap())),
        )
        assertEquals(listOf(1, 2), merged.reading.bookmarks)
        assertEquals(1, counts.bookmarksAdded)
    }

    @Test
    fun resumeKeepsTheFurtherPosition() {
        val local = BackupState(reading = ReadingState(0, emptyList(), mapOf(2 to 100, 3 to 5)))
        val file = BackupState(reading = ReadingState(0, emptyList(), mapOf(2 to 50, 3 to 9, 4 to 1)))
        val (merged, counts) = merge(local, file)
        assertEquals(mapOf(2 to 100, 3 to 9, 4 to 1), merged.reading.resume)
        assertEquals(2, counts.resumeUpdated)
    }

    @Test
    fun lastReadIsKeptUnlessTheDeviceHasNone() {
        val kept = merge(BackupState(reading = ReadingState(18, emptyList(), emptyMap())),
            BackupState(reading = ReadingState(2, emptyList(), emptyMap())))
        assertEquals(18, kept.first.reading.lastRead)
        assertTrue(!kept.second.positionApplied)

        val applied = merge(BackupState(), BackupState(reading = ReadingState(2, emptyList(), emptyMap())))
        assertEquals(2, applied.first.reading.lastRead)
        assertTrue(applied.second.positionApplied)
    }

    @Test
    fun memorizationKeepsTheCardReviewedLater() {
        val local = BackupState(hifz = listOf(card("s1", lastDay = 100, reps = 3), card("s2", lastDay = 50)))
        val file = BackupState(hifz = listOf(card("s1", lastDay = 90, reps = 9), card("s3", lastDay = 60)))
        val (merged, counts) = merge(local, file)
        assertEquals(setOf("s1", "s2", "s3"), merged.hifz.map { it.id }.toSet())
        assertEquals("الأحدث مراجعةً هو اللي يفضل", 100, merged.hifz.first { it.id == "s1" }.lastDay)
        assertEquals("كارت جديد", 1, counts.hifzMerged)
    }

    @Test
    fun memorizationNeverGoesBackwards() {
        val local = BackupState(hifz = listOf(card("s1", lastDay = 100, reps = 1)))
        val file = BackupState(hifz = listOf(card("s1", lastDay = 100, reps = 5)))
        val (merged, _) = merge(local, file)
        assertEquals("نفس اليوم ⇒ الأكثر تكرارًا", 5, merged.hifz.single().reps)
    }

    @Test
    fun khatmaPlanAdvancesOnlyWithinTheSameTarget() {
        val local = BackupState(khatma = Khatma.Plan(20100, 100, 20))
        val ahead = merge(local, BackupState(khatma = Khatma.Plan(20100, 200, 20)))
        assertEquals(200, ahead.first.khatma!!.nextPage)
        assertTrue(ahead.second.khatmaAdvanced)

        val behind = merge(local, BackupState(khatma = Khatma.Plan(20100, 50, 20)))
        assertEquals("ما بيرجّعش لورا", 100, behind.first.khatma!!.nextPage)
        assertTrue(!behind.second.khatmaAdvanced)

        val other = merge(local, BackupState(khatma = Khatma.Plan(20200, 500, 20)))
        assertEquals("هدف مختلف ⇒ خطة الجهاز", 20100, other.first.khatma!!.targetDay)
    }

    @Test
    fun khatmaIsTakenWhenTheDeviceHasNoPlan() {
        val (merged, counts) = merge(BackupState(), BackupState(khatma = Khatma.Plan(20100, 7, 10)))
        assertEquals(7, merged.khatma!!.nextPage)
        assertTrue(counts.khatmaAdvanced)
    }

    @Test
    fun settingsKeepTheLocalChoiceButFillTheUntouchedOnes() {
        val local = BackupState(settings = SettingsState(theme = "اختياري", viewMode = "scroll", clockMin = 0))
        val file = BackupState(settings = SettingsState(theme = "من الملف", viewMode = "night", clockMin = 60,
            hijriOffset = 2))
        val (merged, counts) = merge(local, file)
        assertEquals("اختيار المستخدم ما بيتغيّرش", "اختياري", merged.settings.theme)
        assertEquals("اللي لسه افتراضي بيتكمّل", "night", merged.settings.viewMode)
        assertEquals(60, merged.settings.clockMin)
        assertEquals(2, merged.settings.hijriOffset)
        assertEquals(3, counts.settingsFields)
    }

    @Test
    fun prayerSettingsMergeFieldByField() {
        val local = BackupState(prayer = PrayerState(30.0444, 31.2357, "egypt", listOf("fajr"), emptyMap(), 0, true))
        val file = BackupState(prayer = PrayerState(24.7, 46.7, "umm", listOf("fajr", "isha"),
            mapOf("fajr" to "v1"), 30, false))
        val (merged, counts) = merge(local, file)
        val p = merged.prayer!!
        assertEquals("المدينة من الملف", 24.7, p.lat, 0.0)
        assertEquals("اختيار الصلوات المحلي", listOf("fajr"), p.on)
        assertEquals("صوت الأذان من الملف", "v1", p.voice["fajr"])
        assertEquals(30, p.manualMin)
        assertTrue("عدّاد حقول الصلاة", counts.prayerFields >= 4)
    }

    @Test
    fun notesAreUnitedAndLocalWinsOnConflict() {
        val local = BackupState(notes = mapOf("note:a:1" to "محلي", "note:a:2" to "محلي٢"))
        val file = BackupState(notes = mapOf("note:a:1" to "من الملف", "note:a:3" to "جديد"))
        val (merged, counts) = merge(local, file)
        assertEquals("محلي", merged.notes["note:a:1"])
        assertEquals("جديد", merged.notes["note:a:3"])
        assertEquals(1, counts.notesAdded)
    }

    @Test
    fun readerSettingsAreUnitedAndLocalWins() {
        val local = BackupState(readers = mapOf("rf" to "1.5", "rn" to "0"))
        val file = BackupState(readers = mapOf("rf" to "1.0", "rp_r3" to "42"))
        val (merged, counts) = merge(local, file)
        assertEquals("1.5", merged.readers["rf"])
        assertEquals("42", merged.readers["rp_r3"])
        assertEquals(1, counts.readersAdded)
    }

    @Test
    fun mergingAFileIntoItselfChangesNothing() {
        val state = BackupState(
            reading = ReadingState(5, listOf(1, 2), mapOf(1 to 7)),
            hifz = listOf(card("s1", 10), card("s2", 20)),
            khatma = Khatma.Plan(20100, 30, 20),
            prayer = defaults.prayer,
            settings = SettingsState(theme = "x", viewMode = "night"),
            notes = mapOf("note:a:b" to "ن"),
            readers = mapOf("rf" to "1.2"),
        )
        val (merged, counts) = merge(state, state)
        assertEquals(state, merged)
        assertTrue("مفيش تغيير لما الملف هو الحالة نفسها", !counts.changed)
    }

    // خاصية عامة: الدمج عمره ما بيمسح حاجة موجودة ولا بيرجّع كارت لورا
    @Test
    fun mergeNeverLosesAnythingLocal() {
        val rnd = java.util.Random(2026)
        repeat(300) {
            val localCards = (0 until rnd.nextInt(6)).map { card("c$it", rnd.nextInt(1000), rnd.nextInt(5)) }
            val fileCards = (0 until rnd.nextInt(6)).map { card("c$it", rnd.nextInt(1000), rnd.nextInt(5)) }
            val local = BackupState(
                reading = ReadingState(rnd.nextInt(3), (1..rnd.nextInt(10)).toList(),
                    (1..rnd.nextInt(5)).associateWith { rnd.nextInt(50) + 1 }),
                hifz = localCards,
                notes = (0 until rnd.nextInt(4)).associate { "note:x:$it" to "v$it" },
            )
            val file = BackupState(
                reading = ReadingState(rnd.nextInt(3), (1..rnd.nextInt(10)).toList(),
                    (1..rnd.nextInt(5)).associateWith { rnd.nextInt(50) + 1 }),
                hifz = fileCards,
                notes = (0 until rnd.nextInt(4)).associate { "note:x:$it" to "w$it" },
            )
            val (merged, _) = merge(local, file)
            for (b in local.reading.bookmarks) assertTrue("إشارة ضاعت: $b", b in merged.reading.bookmarks)
            for ((s, a) in local.reading.resume) {
                assertNotNull(merged.reading.resume[s])
                assertTrue("موضع رجع لورا", merged.reading.resume[s]!! >= a)
            }
            for (c in local.hifz) {
                val after = merged.hifz.firstOrNull { it.id == c.id }
                assertNotNull("كارت ضاع: ${c.id}", after)
                assertTrue("كارت رجع لورا", after!!.lastDay >= c.lastDay)
            }
            for ((k, v) in local.notes) assertEquals(v, merged.notes[k])
        }
    }

    @Test
    fun mergingNullPlanAndNullPrayerIsSafe() {
        val (merged, counts) = merge(BackupState(), BackupState())
        assertNull(merged.khatma)
        assertNull(merged.prayer)
        assertTrue(!counts.changed)
    }
}
