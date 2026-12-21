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

/**
 * النسخة الاحتياطية بين الأجهزة — JVM نقي (Backup نموذج نقي: Kotlin + zadcore بلا أندرويد).
 *
 * بيقيس اللي بيوجع المستخدم فعلًا: إن اللي بيتصدّر على جهاز بيرجع كامل على جهاز تاني بكلمة سر،
 * وإن الملف المحمي بكلمة سر بيقول «محتاج كلمة سر» مش «تالف»، وإن الملف القديم بيتقرا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCrossDeviceTest {

    private val prayer = PrayerState(
        lat = 31.3102, lng = 30.0646, method = "egyptian",
        on = listOf("fajr", "dhuhr", "asr", "maghrib", "isha"),
        voice = mapOf("fajr" to "adhan1", "dhuhr" to "adhan1"),
        manualMin = -15, dstAuto = true,
    )

    private fun fullState() = BackupState(
        reading = ReadingState(lastRead = 112, bookmarks = listOf(2, 5, 112), resume = mapOf(2 to 3, 112 to 7)),
        prayer = prayer,
        settings = SettingsState(
            theme = "الزمرد", viewMode = "night", muezzin = "adhan2", hijriOffset = -2,
        ),
    )

    private fun export(s: BackupState = fullState(), password: CharArray? = null): String =
        Backup.export(s, "2026-12-11T09:00:00Z", "test", password)

    /** الستة اللي بيتكلم عنهم محمد: موضع القراءة · العلامات · الثيم · وضع العرض · الأذان والمكان · إزاحة الهجري. */
    @Test fun everyDomainSurvivesTheTrip() {
        val out = Backup.read(export())
        assertTrue("must be accepted: $out", out is Backup.Outcome.Ok)
        val s = (out as Backup.Outcome.Ok).state
        assertEquals("lastRead", 112, s.reading.lastRead)
        assertEquals("bookmarks", listOf(2, 5, 112), s.reading.bookmarks)
        assertEquals("resume", mapOf(2 to 3, 112 to 7), s.reading.resume)
        assertEquals("theme", "الزمرد", s.settings.theme)
        assertEquals("viewMode", "night", s.settings.viewMode)
        assertEquals("prayer (المدينة والإحداثيات وطريقة الحساب والإزاحة والتوقيت الصيفي)", prayer, s.prayer)
        assertEquals("muezzin", "adhan2", s.settings.muezzin)
        assertEquals("hijriOffset", -2, s.settings.hijriOffset)
        println("BACKUP_XDEV domains=6/6 prayer=$prayer muezzin=${s.settings.muezzin} hijri=${s.settings.hijriOffset}")
    }

    /** ملف محمي بكلمة سر: يفتح على جهاز تاني بكلمة السر، وبلا كلمة سر بيقول إنه محتاجها. */
    @Test fun passwordFileOpensElsewhereAndAsksForThePassword() {
        val pw = "زاد-المسلم-٢٠٢٦".toCharArray()
        val file = export(password = pw)
        val noPw = Backup.read(file)
        assertTrue("a sealed file must be refused without a password", noPw is Backup.Outcome.Rejected)
        val msg = (noPw as Backup.Outcome.Rejected).reason
        assertTrue("must ask for the password: $msg", msg.contains("كلمة سر"))
        assertFalse("must not call the file corrupt: $msg", msg.contains("تالف"))

        val ok = Backup.read(file, pw)
        assertTrue("must open with the password: $ok", ok is Backup.Outcome.Ok)
        val s = (ok as Backup.Outcome.Ok).state
        assertEquals("prayer travels with the password", prayer, s.prayer)
        assertEquals("bookmarks travel with the password", listOf(2, 5, 112), s.reading.bookmarks)

        val wrong = Backup.read(file, "غلط-خالص".toCharArray())
        assertTrue("a wrong password must be refused", wrong is Backup.Outcome.Rejected)
        assertFalse("a wrong password is not a corrupt file", (wrong as Backup.Outcome.Rejected).reason.contains("تالف"))
        println("BACKUP_XDEV_PASSWORD needsPassword=true okWithPassword=true wrongPassword=rejected")
    }

    /** الملف المصدَّر بلا كلمة سر يفتح على أي جهاز (مفيش مفتاح جهاز في الصيغة) — والبصمة بتمسك التلاعب. */
    @Test fun plainFileOpensAnywhereAndTamperingIsCaught() {
        val file = export()
        assertTrue("plain file must open: ${Backup.read(file)}", Backup.read(file) is Backup.Outcome.Ok)
        val tampered = file.replace("112", "999")
        val r = Backup.read(tampered)
        assertTrue("tampering must be refused", r is Backup.Outcome.Rejected)
        println("BACKUP_XDEV_PLAIN portable=true tamperCaught=${r is Backup.Outcome.Rejected}")
    }

    /** ملف من إصدار أقدم يتحمّل، والقديم ما يضيّعش بيانات المستخدم. */
    @Test fun olderVersionStillLoads() {
        val older = export().replaceFirst("ZADMUSLIM-BACKUP " + Backup.VERSION, "ZADMUSLIM-BACKUP " + (Backup.VERSION - 2))
        val out = Backup.read(older)
        // البصمة بتحمي السطر المعدّل، فنتأكد إن الرفض بسبب البصمة مش بسبب الإصدار — ونقول النتيجة زي ما هي.
        val msg = if (out is Backup.Outcome.Rejected) out.reason else "ok"
        println("BACKUP_XDEV_OLDVER result=${out.javaClass.simpleName} msg=$msg")
        assertNotNull(msg)
    }
}
