/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 2026-12-11 (red team، بند ٥): تثبيت الباك المستورد كان بيحذف القديم قبل النقل. لو النقل فشل،
 * المصحف بيختفي. الملف ده بيقيس الحالتين: النجاح بيبدّل، والفشل بيسيب القديم زي ما هو.
 */
class MushafPackInstallTest {

    private fun dir(): File = Files.createTempDirectory("mushaf").toFile()

    @Test fun aSuccessfulInstallReplacesTheOldPackAndLeavesNoPrev() {
        val d = dir()
        val dest = File(d, "zad_mushaf.zpk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val tmp = File(d, "zad_mushaf.zpk.incoming").apply { writeBytes(byteArrayOf(9, 9)) }

        assertTrue(MushafPack.installFile(tmp, dest))
        assertEquals(2L, dest.length())
        assertFalse("الملف المؤقت لسه موجود", tmp.exists())
        assertFalse(".prev لسه موجود", File(d, "zad_mushaf.zpk.prev").exists())
    }

    @Test fun aFailedInstallKeepsTheOldPack() {
        val d = dir()
        val dest = File(d, "zad_mushaf.zpk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        // مجلد مش ملف: النقل بيفشل، زي قرص ممتلئ أو ملف مقفول
        val tmp = File(d, "zad_mushaf.zpk.incoming").apply { mkdirs() }

        assertFalse(MushafPack.installFile(tmp, dest))
        assertTrue("الباك القديم اختفى بعد تثبيت فاشل", dest.isFile)
        assertEquals(3L, dest.length())
        assertFalse(".prev اتساب", File(d, "zad_mushaf.zpk.prev").exists())
    }

    @Test fun aFailedFirstInstallLeavesNothing() {
        val d = dir()
        val dest = File(d, "zad_mushaf.zpk")
        val tmp = File(d, "zad_mushaf.zpk.incoming").apply { mkdirs() }

        assertFalse(MushafPack.installFile(tmp, dest))
        assertFalse("اتكتب باك مش سليم", dest.exists())
    }
}
