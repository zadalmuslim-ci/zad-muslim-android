/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import zadcore.Hifz
import zadcore.Khatma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * G622 — إثبات استرجاع النسخة قبل أي تغيير في مفاتيح التخزين (V-09/V-10).
 *
 * **الشرط:** صدّر ⇒ (امسح) ⇒ استورد ⇒ كل قسم رجع بنفس العدّ. الاختبار بيبني حالة معروفة، بيصدّرها
 * بكلمة سر، بيفكّها من النص تاني (زي ما الاستيراد بيعمل)، ويقارن العدّادات عنصر بعنصر. بعدها بيكتب
 * `RESULTS/backup_restore.json` عشان بوابة `G622` تقراه في الـCI وترفض أي انحراف.
 *
 * ليه codec مش مخزن: التغيير اللي بنحميه هو **المفتاح**؛ لو المفتاح اتغيّر وفك الترميز اشتغل،
 * الأقسام بترجع. السبعة كلهم بيتزرعوا ويقارنوا — صفر في أي قسم = MISSING مش نجاح.
 */
@RunWith(AndroidJUnit4::class)
class BackupRestoreProofTest {

    private fun counts(s: BackupState): Map<String, Int> = mapOf(
        "reading" to s.reading.bookmarks.size,
        "settings" to listOf(s.settings.theme, s.settings.viewMode, s.settings.muezzin, s.settings.uiDir)
            .count { it.isNotEmpty() },
        "notes" to s.notes.size,
        "readers" to s.readers.size,
        "userdata" to s.userdata.size,
        "prayer" to (if (s.prayer != null) 1 else 0),
        "hifz" to s.hifz.size,
        "khatma" to (if (s.khatma != null) 1 else 0),
    )

    @Test
    fun exportWipeImportKeepsEverySection() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val before = BackupState(
            reading = ReadingState(lastRead = 7, bookmarks = listOf(1, 2, 3, 4, 5), resume = mapOf(1 to 2, 3 to 4)),
            settings = SettingsState(theme = "dark", viewMode = "list", muezzin = "m1", uiDir = "rtl"),
            notes = mapOf("n1" to "a", "n2" to "b"),
            readers = mapOf("r1" to "x"),
            userdata = mapOf("ud:1" to "{}", "ud:2" to "{}", "ud:3" to "{}"),
            hifz = listOf(
                Hifz.Item(id = "h1", kind = Hifz.Kind.SURAH, title = "البقرة", ref = "2", due = 100, added = 90),
                Hifz.Item(id = "h2", kind = Hifz.Kind.AYAH, title = "آية الكرسي", ref = "2:255", due = 101, added = 91),
            ),
            khatma = Khatma.Plan(targetDay = 30, nextPage = 5),
            prayer = PrayerState(
                lat = 30.5, lng = 31.7, method = "eg", on = listOf("fajr", "dhuhr"),
                voice = mapOf("fajr" to "v1"), manualMin = 0, dstAuto = true,
            ),
        )
        val password = "restore-proof-2026".toCharArray()
        val text = Backup.export(before, createdAt = "2026-12-13T00:00:00Z", appVersion = "proof", password = password)
        assertTrue("النص المصدَّر لازم يبدأ بترويسة النسخة", text.startsWith(Backup.MAGIC))
        val read = Backup.read(text, password)
        assertTrue("الاستيراد رفض النسخة: " + read, read is Backup.Outcome.Ok)
        val after = (read as Backup.Outcome.Ok).state
        val b = counts(before)
        val a = counts(after)
        assertEquals("الأقسام اختلفت", b.keys, a.keys)
        for (k in b.keys) assertEquals("قسم $k ما رجعش زي ما كان", b[k], a[k])
        assertTrue("قسم بصفر قبل التصدير — صفر = MISSING", b.values.all { it > 0 })
        // التقرير اللي بوابة G622 بتقراه
        val out = File(ctx.filesDir, "backup_restore.json")
        val body = StringBuilder("{")
        body.append(b.keys.joinToString(",") { "\"$it\":{\"before\":${b[it]},\"after\":${a[it]}}" })
        body.append("}")
        out.writeText(body.toString())
        // ونسخة في مجلد RESULTS لو الجهاز بيسمح (الـCI بيجمّعها)
        val res = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "RESULTS")
        res.mkdirs()
        File(res, "backup_restore.json").writeText(body.toString())
    }
}
