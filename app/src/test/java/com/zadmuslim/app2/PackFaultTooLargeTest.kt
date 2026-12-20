/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 2026-12-11 (V5): «الحزمة فيها كتاب أكبر من ذاكرة الجهاز» سطر مختلف عن «تالف».
 * لو الاتنين طلعوا نفس الكلام، المستخدم هيعيد تثبيت التطبيق على كتاب مش هيفتح على جهازه أبدًا.
 * صافى: PackFault مفيهوش أندرويد، وzpk كله JVM.
 */
class PackFaultTooLargeTest {

    @Test fun aTooLargeEntryIsNotReportedAsCorruption() {
        val e = zpk.ZpkTooLargeException("data/big.bin: entry declares 100663296 bytes; this device allows 24330240")
        assertEquals(PackFault.TOO_LARGE, PackFault.of(e))
        assertNotEquals(PackFault.CORRUPT, PackFault.of(e))
        assertEquals("too-large", PackFault.tag(e))
    }

    @Test fun aCorruptPackStillSaysCorrupt() {
        assertEquals(PackFault.CORRUPT, PackFault.of(zpk.ZpkCorruptException("chunk 3 crc mismatch")))
        assertEquals("corrupt", PackFault.tag(zpk.ZpkCorruptException("chunk 3 crc mismatch")))
    }

    @Test fun theTooLargeBranchIsCheckedBeforeTheCorruptParent() {
        // ZpkTooLargeException بيورث ZpkCorruptException، فترتيب الفروع هو اللى بيمنع السطر الغلط.
        assertEquals(PackFault.TOO_LARGE, PackFault.of(zpk.ZpkTooLargeException("x")))
        assertEquals(PackFault.SEALED, PackFault.of(zpk.ZpkSealException("x")))
        assertEquals(PackFault.NO_KEY, PackFault.of(zpk.ZpkNoKeyException("x")))
    }
}
