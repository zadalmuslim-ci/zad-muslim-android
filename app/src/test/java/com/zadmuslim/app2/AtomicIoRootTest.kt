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
 * 2026-12-11 (red team، 1-B): `AtomicIo` هو المكان الوحيد اللي بيلمس القرص. الجذر بيتفرض هنا كطبقة تالتة،
 * فحتى لو مسار جديد نادى `write` باسم جاي من محتوى، مش هيقدر يكتب بره المجلد.
 */
class AtomicIoRootTest {

    private fun tmp(prefix: String): File = Files.createTempDirectory(prefix).toFile()

    @Test fun aTargetOutsideTheRootIsRefused() {
        val root = tmp("root"); val out = tmp("out")
        val target = File(out, "zad_corpus.pack")
        val thrown = runCatching { AtomicIo.write(target, byteArrayOf(1, 2, 3), root) }.exceptionOrNull()
        assertTrue("ما اترفضش: " + thrown, thrown is IllegalArgumentException)
        assertFalse("الملف بره الجذر اتكتب", target.exists())
    }

    @Test fun aTraversalTargetIsRefused() {
        val root = tmp("root")
        val target = File(root, "../escaped")
        val thrown = runCatching { AtomicIo.write(target, byteArrayOf(1), root) }.exceptionOrNull()
        assertTrue("ما اترفضش: " + thrown, thrown is IllegalArgumentException)
        assertFalse("الملف هرب بره الجذر", File(root.parentFile, "escaped").exists())
    }

    @Test fun aTargetInsideTheRootIsWritten() {
        val root = tmp("root")
        val target = File(root, "state")
        AtomicIo.write(target, byteArrayOf(1, 2, 3), root)
        assertTrue(target.isFile)
        assertEquals(3L, target.length())
    }

    /** السلوك القديم بلا جذر زي ما هو: ملفات النسخة الاحتياطية بتتكتب بره `enc/`. */
    @Test fun withoutARootTheOldBehaviourStands() {
        val out = tmp("out")
        val target = File(out, "backup.zad")
        AtomicIo.write(target, byteArrayOf(7), null)
        assertTrue(target.isFile)
    }
}
