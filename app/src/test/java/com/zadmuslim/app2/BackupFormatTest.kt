/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.Hifz
import zadcore.Khatma

/**
 * صيغة الملف: تصدير ثم استيراد = نفس الحالة بالظبط، والملف المقطوع/التالف/الغريب/الفاضي
 * بيترفض برسالة عربية من غير ما يلمس حاجة. منطق نقي على JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupFormatTest {

    private fun sample(): BackupState = BackupState(
        reading = ReadingState(
            lastRead = 18,
            bookmarks = listOf(2, 36, 112),
            resume = mapOf(2 to 255, 18 to 10, 112 to 4),
        ),
        hifz = listOf(
            Hifz.Item("surah|البقرة|1", Hifz.Kind.SURAH, "البقرة", "1", due = 20000, added = 19900,
                ease = 2.6, interval = 6, reps = 3, lapses = 1, lastGrade = 4, lastDay = 19994),
            Hifz.Item("ayah|آية الكرسي|2:255", Hifz.Kind.AYAH, "آية الكرسي", "2:255", due = 20010, added = 19999),
        ),
        khatma = Khatma.Plan(targetDay = 20100, nextPage = 137, maxDailyPages = 20),
        prayer = PrayerState(30.0444, 31.2357, "egypt", listOf("fajr", "isha"), mapOf("fajr" to "16dce64a"),
            manualMin = 0, dstAuto = true),
        settings = SettingsState(
            theme = "الزمرد", viewMode = "night", appIcon = "3", uiDir = "b", muezzin = "16dce64a",
            clockMin = 0, liTab = "2", boostLine = "سريع", hijriOffset = 1, gregOffset = -1,
        ),
        notes = mapOf("note:r3:screen" to "ملاحظة على الصفحة", "note:tafsir:2:255" to "تدبر"),
        readers = mapOf("rf" to "1.3", "rn" to "1", "rp_r3" to "42", "rb_r7" to "1"),
    )

    // ١) تصدير ثم استيراد = نفس الحالة بالظبط
    @Test
    fun exportThenImportGivesTheExactSameState() {
        val state = sample()
        val file = Backup.export(state, "2026-12-11T06:00:00Z", "1.0.0")
        val out = Backup.read(file)
        assertTrue("لازم يتقبل: $out", out is Backup.Outcome.Ok)
        assertEquals(state, (out as Backup.Outcome.Ok).state)
        assertEquals("2026-12-11T06:00:00Z", out.createdAt)
        assertEquals("1.0.0", out.appVersion)
    }

    @Test
    fun exportIsDeterministic() {
        val a = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
        val b = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
        assertEquals(a, b)
    }

    @Test
    fun fileCarriesMagicVersionAndChecksum() {
        val lines = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0").trimEnd('\n').split('\n')
        assertEquals(3, lines.size) // design: behavior
        assertEquals("ZADMUSLIM-BACKUP " + Backup.VERSION, lines[0])
        assertTrue("سطر البصمة", lines[2].matches(Regex("^SHA256 [0-9a-f]{64}$")))
        assertEquals(Backup.sha256Hex(lines[1].toByteArray()), lines[2].removePrefix("SHA256 "))
        // مفيش مفتاح ولا سر بيسافر
        for (k in Backup.FORBIDDEN) assertFalse("ممنوع: $k", lines[1].contains("\"" + k + "\""))
    }

    // ٢) ملف مقطوع
    @Test
    fun truncatedFileIsRejected() {
        val file = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
        val cut = file.substring(0, file.length * 2 / 3)
        val err = (Backup.read(cut) as Backup.Outcome.Rejected).reason
        assertTrue("رسالة القطع: $err", err.contains("ناقص"))
        assertTrue(err.contains(BackupMessages.NOTHING_CHANGED))
    }

    @Test
    fun fileCutRightAfterTheHeaderIsRejected() {
        val file = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
        val cut = file.substring(0, file.indexOf('\n') + 1)
        val err = (Backup.read(cut) as Backup.Outcome.Rejected).reason
        assertTrue(err.contains("ناقص"))
    }

    // ٣) إصدار أقدم: بيتقرا بالترحيل، مش بيترفض — بيانات المستخدم على جهاز قديم مش بتضيع.
    /** ملف بإصدار محدّد وبصمة صحيحة، واختياري: قسم محذوف أو عنصر حفظ تالف. */
    private fun fileAt(version: Int, drop: String? = null, corruptHifz: Boolean = false): String {
        val enc = BackupStateCodec.encode(sample())
        val fields = LinkedHashMap<String, BVal>()
        for (k in BackupSchema.SECTIONS) {
            if (k == drop) continue
            fields[k] = enc.field(k)!!
        }
        if (corruptHifz) fields[BackupSchema.HIFZ] = BVal.Arr(listOf(bObj("id" to bStr("x"))))
        val payload = BJson.write(
            bObj(
                "format" to bStr(Backup.FORMAT),
                "version" to bInt(version),
                "createdAt" to bStr("2026-11-01T00:00:00Z"),
                "appVersion" to bStr("0.9.0"),
                "sections" to BVal.Obj(fields),
            )
        )
        return "ZADMUSLIM-BACKUP " + version + "\n" + payload + "\nSHA256 " +
            Backup.sha256Hex(payload.toByteArray()) + "\n"
    }

    @Test
    fun olderVersionIsReadWithMigration() {
        val out = Backup.read(fileAt(2))
        assertTrue("لازم يتقبل: $out", out is Backup.Outcome.Ok)
        val ok = out as Backup.Outcome.Ok
        assertEquals(2, ok.migratedFrom) // design: behavior
        assertEquals(sample(), ok.state)
    }

    @Test
    fun olderVersionWithoutASectionKeepsTheRest() {
        val out = Backup.read(fileAt(2, drop = BackupSchema.READERS))
        assertTrue("لازم يتقبل: $out", out is Backup.Outcome.Ok)
        val ok = out as Backup.Outcome.Ok
        assertEquals(2, ok.migratedFrom) // design: behavior
        assertEquals(emptyMap<String, String>(), ok.state.readers)
        assertEquals(sample().notes, ok.state.notes)
        assertEquals(sample().reading, ok.state.reading)
    }

    @Test
    fun olderVersionWithACorruptHifzItemIsRejected() {
        val out = Backup.read(fileAt(2, corruptHifz = true))
        assertTrue("عنصر حفظ تالف = الملف كله يترفض: $out", out is Backup.Outcome.Rejected)
    }

    @Test
    fun versionZeroIsRejectedWithItsOwnMessage() {
        val out = Backup.read(fileAt(0))
        assertTrue(out is Backup.Outcome.Rejected)
        val err = (out as Backup.Outcome.Rejected).reason
        assertTrue("رسالة الإصدار: $err", err.contains("أقدم"))
        assertTrue(err.contains(BackupMessages.NOTHING_CHANGED))
    }

    @Test
    fun newerVersionIsRejected() {
        val file = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
            .replaceFirst("ZADMUSLIM-BACKUP " + Backup.VERSION, "ZADMUSLIM-BACKUP " + (Backup.VERSION + 5))
        val err = (Backup.read(file) as Backup.Outcome.Rejected).reason
        assertTrue(err.contains("أحدث"))
    }

    // ٤) ملف غريب
    @Test
    fun foreignFilesAreRejected() {
        val foreign = listOf(
            "{\"hello\":\"world\",\"items\":[1,2,3]}",
            "بسم الله الرحمن الرحيم\nده ملف ملاحظات مش نسخة احتياطية\n",
            "PK\u0003\u0004binary-ish",
            "<html><body>404</body></html>",
        )
        for (f in foreign) {
            val out = Backup.read(f)
            assertTrue("لازم يترفض: $f", out is Backup.Outcome.Rejected)
            assertTrue((out as Backup.Outcome.Rejected).reason.contains(BackupMessages.NOTHING_CHANGED))
        }
    }

    // ٥) ملف فاضي
    @Test
    fun emptyFileIsRejected() {
        for (empty in listOf("", "   \n\n\t\n")) {
            val out = Backup.read(empty)
            assertTrue(out is Backup.Outcome.Rejected)
            assertTrue((out as Backup.Outcome.Rejected).reason.contains("فاضي"))
        }
    }

    // تلاعب في حرف واحد
    @Test
    fun singleCharacterTamperIsCaught() {
        val file = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
        val tampered = file.replace("\"lastRead\":18", "\"lastRead\":19")
        assertFalse("التست لازم يغيّر حاجة", tampered == file)
        val err = (Backup.read(tampered) as Backup.Outcome.Rejected).reason
        assertTrue(err.contains("تالف"))
    }

    @Test
    fun wrongChecksumLineIsCaught() {
        val lines = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0").trimEnd('\n').split('\n').toMutableList()
        lines[2] = "SHA256 " + "0".repeat(64)
        val err = (Backup.read(lines.joinToString("\n")) as Backup.Outcome.Rejected).reason
        assertTrue(err.contains("تالف"))
    }

    // قسم ناقص داخل ملف بصمته صحيحة
    @Test
    fun missingSectionIsRejectedEvenWithAGoodChecksum() {
        val state = sample()
        val payload = BJson.write(
            bObj(
                "format" to bStr(Backup.FORMAT),
                "version" to bInt(Backup.VERSION),
                "createdAt" to bStr("x"),
                "appVersion" to bStr("y"),
                "sections" to bObj(
                    BackupSchema.READING to BackupStateCodec.encode(state).field(BackupSchema.READING)!!,
                    BackupSchema.HIFZ to BackupStateCodec.encode(state).field(BackupSchema.HIFZ)!!,
                ),
            )
        )
        val file = "ZADMUSLIM-BACKUP " + Backup.VERSION + "\n" + payload + "\nSHA256 " + Backup.sha256Hex(payload.toByteArray()) + "\n"
        val err = (Backup.read(file) as Backup.Outcome.Rejected).reason
        assertTrue("لازم يقول القسم الناقص: $err", err.contains("ناقص قسم"))
        assertTrue(err.contains("خطة الختمة"))
    }

    // نهايات سطور ويندوز و BOM
    @Test
    fun crlfAndBomAreTolerated() {
        val file = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0")
        val windows = "\uFEFF" + file.replace("\n", "\r\n")
        assertTrue(Backup.read(windows) is Backup.Outcome.Ok)
    }

    // طبقة كلمة السر: جاهزة، والبنية ما بتتغيّرش
    @Test
    fun passwordLayerRoundTripsAndRefusesWithoutIt() {
        val state = sample()
        val file = Backup.export(state, "2026-12-11T06:00:00Z", "1.0.0", "كلمة-سر-قوية-٢٠٢٦".toCharArray())
        assertTrue("البنية زي ما هي", file.startsWith("ZADMUSLIM-BACKUP " + Backup.VERSION + "\n"))
        assertTrue("المحتوى بقى حاوية", file.contains("\"mode\":\"password\""))
        assertFalse("المحتوى ما بقاش مقروء", file.contains("\"lastRead\""))
        assertEquals(3, file.trimEnd('\n').split('\n').size) // design: behavior

        val noPw = (Backup.read(file) as Backup.Outcome.Rejected).reason
        assertTrue("لازم يطلب كلمة السر: $noPw", noPw.contains("محمي بكلمة سر"))

        val wrong = (Backup.read(file, "غلط".toCharArray()) as Backup.Outcome.Rejected).reason
        assertTrue("كلمة سر غلط: $wrong", wrong.contains("غلط"))

        val ok = Backup.read(file, "كلمة-سر-قوية-٢٠٢٦".toCharArray())
        assertTrue(ok is Backup.Outcome.Ok)
        assertEquals(state, (ok as Backup.Outcome.Ok).state)
    }

    @Test
    fun passwordFileTamperIsCaughtBeforeDecryption() {
        val file = Backup.export(sample(), "2026-12-11T06:00:00Z", "1.0.0", "سر".toCharArray())
        val tampered = file.replace("\"iv\":\"", "\"iv\":\"A")
        val err = (Backup.read(tampered, "سر".toCharArray()) as Backup.Outcome.Rejected).reason
        assertTrue("البصمة قبل أي فك تشفير: $err", err.contains("تالف"))
    }

    // القارئ ما بيرميش أبدًا على أي مدخل
    @Test
    fun readerNeverThrowsOnRandomInput() {
        val rnd = java.util.Random(11)
        val alphabet = "ZADMUSLIM-BACKUP 0123456789{}[]\":,ab\u0000\u00ff\n"
        repeat(500) {
            val n = rnd.nextInt(200)
            val sb = StringBuilder(n)
            for (i in 0 until n) sb.append(alphabet[rnd.nextInt(alphabet.length)])
            val out = Backup.read(sb.toString())
            assertNotNull(out)
        }
    }

    @Test
    fun bookmarksOutsideTheRangeAreDroppedOnApply() {
        assertEquals(listOf(1, 114), Backup.saneBookmarks(listOf(0, 1, 115, 114, -3)))
    }

    @Test
    fun jsonRoundTripsNumbersAndArabic() {
        val v = bObj(
            "neg" to bInt(-42),
            "d" to bDouble(2.6),
            "ar" to bStr("وَإِذَا سَأَلَكَ عِبَادِي عَنِّي فَإِنِّي قَرِيبٌ"),
            "esc" to bStr("سطر\nجدول\t\"اقتباس\""),
        )
        val back = BJson.parse(BJson.write(v)).asObj()!!
        assertEquals(-42, back.int("neg")) // design: behavior
        assertEquals(2.6, back.double("d")!!, 0.0) // design: behavior
        assertEquals("وَإِذَا سَأَلَكَ عِبَادِي عَنِّي فَإِنِّي قَرِيبٌ", back.str("ar"))
        assertEquals("سطر\nجدول\t\"اقتباس\"", back.str("esc"))
    }

    @Test
    fun jsonParserRejectsJunk() {
        for (bad in listOf("", "{", "{\"a\":}", "{\"a\":1,}", "[1,2", "\"abc", "tru", "01", "{\"a\" 1}", "{} x")) {
            var threw = false
            try {
                BJson.parse(bad)
            } catch (e: BJsonError) {
                threw = true
            }
            assertTrue("لازم يرفض: <$bad>", threw)
        }
    }

    /** مفتاح مكرر في كائن واحد = رفض صريح، مش آخر قيمة تكسب بصمت. */
    @Test fun duplicateKeyIsRejectedNotSilentlyOverwritten() {
        val dup = "{\"format\":\"zad-backup\",\"format\":\"other\"}"
        val threw = try { BJson.parse(dup); false } catch (e: BJsonError) { true }
        assertTrue("مفتاح مكرر لازم يترفض", threw)
        assertNotNull(BJson.parse("{\"format\":\"zad-backup\"}"))
    }

    /** مصفوفة أكبر من السقف = رفض قبل أي بناء كامل في الذاكرة. */
    @Test fun arrayOverItemCapIsRejected() {
        val n = BJson.MAX_ARRAY_ITEMS + 1
        val sb = StringBuilder(n * 2 + 2).append('[')
        for (i in 0 until n) { if (i > 0) sb.append(','); sb.append('0') }
        sb.append(']')
        val threw = try { BJson.parse(sb.toString()); false } catch (e: BJsonError) { true }
        assertTrue("مصفوفة فوق ${BJson.MAX_ARRAY_ITEMS} عنصر لازم تترفض", threw)
    }

    /** السقف بالبايتات UTF-8: ٣٢ مليون حرف عربي = ~٦٤ ميجا بايت، فلازم يترفض. */
    @Test fun arabicTextOverByteCapIsRejected() {
        val chars = 32_000_000
        val text = "ا".repeat(chars)
        assertTrue("الحروف أقل من السقف", chars.toLong() < Backup.MAX_BYTES)
        assertTrue("لكن بايتاته أكتر من السقف", Backup.utf8Bytes(text) > Backup.MAX_BYTES)
        assertTrue("٣٢ مليون حرف عربي لازم يترفض", Backup.read(text) is Backup.Outcome.Rejected)
    }
}
