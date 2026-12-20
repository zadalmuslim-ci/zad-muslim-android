/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import java.time.Instant
import java.time.ZoneId
import zadcore.PrayerCalc

/**
 * اختبارات إثبات الإصلاح: كل تست هنا **بيفشل قبل الباتش وينجح بعده**.
 * تُوضع في app/src/test/java/com/zadmuslim/app2/FixVerificationTest.kt
 * وتُشغَّل بـ: ./gradlew :app:testDebugUnitTest --tests "com.zadmuslim.app2.FixVerificationTest"
 */
class FixVerificationTest {
    @org.junit.Before fun jvmBase64() {
        // android.util.Base64 is a stub on the JVM: swap the seam, do not silence the stub.
        B64.enc = { java.util.Base64.getEncoder().encodeToString(it) }
        B64.dec = { java.util.Base64.getDecoder().decode(it) }
    }

    /** V60: الهيلبر rowsOf كان بيعمل `v as List<*>` على Any? ⇒ مفتاح غايب = انهيار الشاشة. */
    @Test fun rowsOf_survives_missing_key() {
        val r = rowsOf(null) { Row("x") }
        assertTrue("rowsOf(null) لازم ترجع فاضية مش ترمى", r.isEmpty())
    }

    /** V74: QTools.juz كانت بتفهرس j[n-1] بلا حدود ⇒ IndexOutOfBounds على جزء غير موجود. */
    @Test fun juz_out_of_range_does_not_throw() {
        val c = zadcore.QTools.juz(emptyList<zadcore.Surah>(), emptyList<IntArray>(), emptyList<IntArray>(), 99)
        assertEquals(99, c.juz)
        assertEquals(0, c.verses)
    }

    /** V75: مانيفست فاضي أو سطر بلا مسافة كان بيرمى استثناء عام بدل ZpkCorruptException. */
    @Test(expected = zpk.ZpkCorruptException::class)
    fun manifest_empty_is_typed_corrupt() {
        zpk.ZpkReader.parseManifest("")
    }

    @Test(expected = zpk.ZpkCorruptException::class)
    fun manifest_line_without_space_is_typed_corrupt() {
        zpk.ZpkReader.parseManifest("ZPKMANIFEST2 1\nNOSPACEHERE\nZPKMANIFEST2-END deadbeef")
    }

    /** V86: decode كان بيرجّع DEFAULT (القاهرة) على إعدادات باظت ⇒ المستخدم يصحى على وقت غلط في صمت. */
    @Test fun decode_returns_null_for_damaged_blob() {
        assertNull("إعدادات باظت لازم ترجع null مش القاهرة", PrayerSettings.decode("lat=oops;lng=also-bad;method=egypt"))
        assertNull("مفيش إعدادات محفوظة => null", PrayerSettings.decode(null))
    }

    /** V44: يوم تغيير التوقيت في مصر — الصلاة لازم تقع على الساعة المحلية الصحيحة، مش متأخرة ساعة. */
    @Test fun prayer_instant_matches_wall_clock_on_dst_day() {
        val old = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
            val zone = ZoneId.of("Africa/Cairo")
            val day = java.time.LocalDate.of(2026, 4, 24)              // آخر جمعة في أبريل ٢٠٢٦
            val midnight = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val s = PrayerSettings.DEFAULT
            val out = PrayerAlarms.timesFor(midnight, s)
            val maghrib = out["maghrib"] ?: return
            // الساعة اللي المفروض تطلع: حساب بإزاحة اليوم الصحيحة (+3) مش إزاحة منتصف الليل (+2)
            val t = PrayerCalc.computeTimes(2026, 4, 24, s.lat, s.lng, 3.0, s.method)
            val want = t["maghrib"] ?: return
            val got = Instant.ofEpochMilli(maghrib).atZone(zone).toLocalTime()
            assertEquals("المغرب يوم ٢٠٢٦-٠٤-٢٤ لازم يقع على الساعة المحلية الصحيحة",
                (want as Number).toInt(), got.hour)
        } finally { TimeZone.setDefault(old) }
    }

    /** V57: اسم الملف المؤقت كان ثابت ⇒ كتابتان متزامنتان بتدوس على بعض. */
    @Test fun atomic_io_concurrent_writes_leave_a_whole_file() {
        val dir = java.nio.file.Files.createTempDirectory("atomic").toFile()
        val target = java.io.File(dir, "f.bin")
        val a = ByteArray(64 * 1024) { 0x41 }
        val b = ByteArray(64 * 1024) { 0x42 }
        repeat(20) {
            val t1 = Thread { AtomicIo.write(target, a) }
            val t2 = Thread { AtomicIo.write(target, b) }
            t1.start(); t2.start(); t1.join(); t2.join()
            val got = target.readBytes()
            assertTrue("الملف لازم يكون نسخة كاملة من أ أو ب", got.contentEquals(a) || got.contentEquals(b))
        }
        dir.deleteRecursively()
    }

    // ===== النسخة الاحتياطية (صيغة v3): كلمة سر اختيارية، وملف قديم بيترفض برسالة =====
    private fun sampleState() = BackupState(
        reading = ReadingState(7, listOf(2, 5), mapOf(3 to 9)),
        settings = SettingsState(theme = "dark", viewMode = "page"),
    )

    @Test fun password_backup_round_trips_to_another_device() {
        val pw = "كلمة-سر-قوية-٢٠٢٦".toCharArray()
        val body = Backup.export(sampleState(), "2026-12-11T06:00:00Z", "test", pw)
        val out = Backup.read(body, pw)
        assertTrue("لازم يتقبل على جهاز تانى بنفس كلمة السر", out is Backup.Outcome.Ok)
        assertEquals(sampleState(), (out as Backup.Outcome.Ok).state)
    }

    @Test fun password_backup_rejects_wrong_password() {
        val body = Backup.export(sampleState(), "2026-12-11T06:00:00Z", "test", "صح".toCharArray())
        val out = Backup.read(body, "غلط".toCharArray())
        assertTrue(out is Backup.Outcome.Rejected)
        assertTrue((out as Backup.Outcome.Rejected).reason.contains("غلط"))
    }

    @Test fun password_backup_rejects_tampered_file() {
        val pw = "كلمة-سر-قوية-٢٠٢٦".toCharArray()
        val body = Backup.export(sampleState(), "2026-12-11T06:00:00Z", "test", pw)
        val tampered = body.replace("\"mode\":\"password\"", "\"mode\":\"passworD\"")
        assertTrue("تعديل حرف واحد لازم يترفض", Backup.read(tampered, pw) is Backup.Outcome.Rejected)
    }

    @Test fun plain_backup_needs_no_password() {
        val body = Backup.export(sampleState(), "2026-12-11T06:00:00Z", "test")
        val out = Backup.read(body)
        assertTrue(out is Backup.Outcome.Ok)
        assertEquals(listOf(2, 5), (out as Backup.Outcome.Ok).state.reading.bookmarks)
    }

    @Test fun older_format_is_refused_with_a_message_and_changes_nothing() {
        // صيغة v2 القديمة: سطر توقيع hex ثم الحمولة — مفيش علامة ولا إصدار.
        val old = Backup.sha256Hex("x".toByteArray()) + "\n" +
            "{\"v\":1,\"app\":\"zad2\",\"bookmarks\":[1],\"lastRead\":0,\"resume\":\"\",\"theme\":\"\",\"viewMode\":\"\"}"
        val out = Backup.read(old)
        assertTrue(out is Backup.Outcome.Rejected)
        val reason = (out as Backup.Outcome.Rejected).reason
        assertTrue("رسالة واضحة: $reason", reason.contains("مش نسخة احتياطية"))
        assertTrue("وتقول إن مفيش حاجة اتغيّرت", reason.contains(BackupMessages.NOTHING_CHANGED))
    }
}
