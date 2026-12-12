package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** الإنعاش: حارس بيانات المستخدم، والصدق فى الخطوات اللى مش قادرة تتحقق. */
class ReviveTest {
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("revive").toFile() }

    @After fun tearDown() { dir.deleteRecursively() }

    @Test fun snapshotIsStableWhenFilesDoNotChange() {
        val a = File(dir, "state").apply { writeText("lastread=5;bm=1,2") }
        val b = File(dir, "prayer").apply { writeText("fajr=4:30") }
        val before = Revive.snapshot(listOf(a, b))
        val after = Revive.snapshot(listOf(a, b))
        assertTrue("ملفين اتصوّروا", before.size == 2)
        assertTrue("البصمة متطابقة", before == after)
    }

    @Test fun snapshotChangesWhenAFileChanges() {
        val a = File(dir, "state").apply { writeText("bm=1") }
        val before = Revive.snapshot(listOf(a))
        a.writeText("bm=1,2")
        val after = Revive.snapshot(listOf(a))
        assertFalse("أى تغيير بيبان", before == after)
    }

    @Test fun noUserListIsNotAPass() {
        // قائمة فاضية = «غير مقيس» ⇒ الخطوة تفشل، ما تعدّيش بصمت.
        val r = Revive.run(null, userData = emptyList())
        val ud = r.steps.first { it.name == "userdata" }
        assertFalse("مفيش PASS بلا قائمة", ud.ok)
        assertTrue("والسبب مكتوب", ud.note.contains("غير مقيس"))
    }

    @Test fun noContextNeverReportsSuccess() {
        // بلا سياق: prayer و settings مش قادرين يتحققوا ⇒ التقرير مش ناجح، والسبب مكتوب.
        val r = Revive.run(null, userData = listOf(File(dir, "state").apply { writeText("x") }))
        assertFalse("مش ناجح بلا سياق", r.ok)
        assertTrue(r.failed.any { it.name == "prayer" })
        assertTrue(r.steps.first { it.name == "prayer" }.note.contains("غير مقيس"))
    }
}
