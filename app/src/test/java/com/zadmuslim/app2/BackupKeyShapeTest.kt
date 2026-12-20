/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (red team، 1-B): التحقق عند الحدود. الأسماء الوحيدة غير الموثوقة هي اللي جاية من ملف نسخة
 * احتياطية، فبتتقبل بس لو طابقت عائلة معلنة. أى اسم تانى بيترفض، فمفيش ملف مستورد بيكتب فوق حالة حقيقية.
 */
class BackupKeyShapeTest {

    @Test fun readerKeysAreLimitedToTheDeclaredFamilies() {
        assertTrue(BackupIo.readerNameOk("rf"))
        assertTrue(BackupIo.readerNameOk("rn"))
        assertTrue(BackupIo.readerNameOk("rb_114"))
        assertTrue(BackupIo.readerNameOk("rp_9"))
        assertTrue(BackupIo.readerNameOk("rb_data/asd/asd01.js"))

        assertFalse("اسم حالة حقيقية اتحسب مفتاح قارئ", BackupIo.readerNameOk("state"))
        assertFalse(BackupIo.readerNameOk("prayer"))
        assertFalse(BackupIo.readerNameOk("theme"))
        assertFalse(BackupIo.readerNameOk("../zad_corpus.pack"))
        assertFalse(BackupIo.readerNameOk("rb_"))
        assertFalse(BackupIo.readerNameOk(""))
    }

    @Test fun noteKeysMustHaveBothParts() {
        assertTrue(BackupIo.noteNameOk("note:quran:1"))
        assertTrue(BackupIo.noteNameOk("note:data/asd/asd01.js:screen"))
        assertTrue(BackupIo.noteNameOk("note:bk9f3a:section"))

        assertFalse(BackupIo.noteNameOk("state"))
        assertFalse(BackupIo.noteNameOk("note::1"))
        assertFalse(BackupIo.noteNameOk("note:a:"))
        assertFalse(BackupIo.noteNameOk("note:"))
        assertFalse(BackupIo.noteNameOk("note:a:b\n"))
    }
}
