/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * 2026-12-12 — صدق تقارير طبقة الإصلاح الذاتي.
 *
 * كل تست هنا بيبني الحالة اللي بتكسّر المسار، ويأكد على **النص اللي المستخدم بيقراه**،
 * مش على وجود قسم في التقرير. الخمسة اللي فوق بيفشلوا على الشجرة اللي قبل الإصلاح؛
 * والسادس (`clearPoison`) مش بيتجمّع عليها أصلًا لأن الدالة كانت ترجّع `Unit` — وده نفسه العيب:
 * المنادي مكانش يقدر يعرف إن فك العزل فشل.
 *
 * القاعدة اللي بتحكم الملف (قرار المالك): الافتراضي مش نجاح، والرقم مش مقيس قبل ما يتقاس.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RepairHonestyTest {

    private val ctx get() = org.robolectric.RuntimeEnvironment.getApplication()

    @Before fun bootKeyLayer() { KeyHolder.init(ctx) }

    /** SelfHeal.boot بيلف مرة واحدة لكل عملية، والتست محتاج الإقلاع اللي بعده. */
    private fun resetHeal() {
        val c = SelfHeal::class.java
        for (n in listOf("booted", "installed")) {
            val f = c.getDeclaredField(n); f.isAccessible = true; f.setBoolean(SelfHeal, false)
        }
        val f = c.getDeclaredField("last"); f.isAccessible = true; f.set(SelfHeal, null)
    }

    // ---------- ع١: انهيار المحرك ----------

    @Test fun anEngineCrashIsNeverReportedAsHealthy() {
        val r = RepairPass.run(cycles = 3, ctx = null, engine = { _, _, _ -> throw IllegalStateException("engine down") })
        val line = r.line()
        assertTrue("السطر لازم يقول إن الفحص انهار: $line", line.contains("انهار"))
        assertFalse("ممنوع ادعاء السلامة بعد انهيار: $line", line.contains("سليمة"))
        assertEquals("مفيش فحص اتقاس", 0, r.checks)
        assertTrue("التقرير الكامل لازم يقول انهيار: " + r.full(), r.full().contains("انهار"))
        assertTrue("سطر القياس لازم يعلّم الفشل: " + r.measured, r.measured.contains("engine=FAILED"))
    }

    @Test fun aStoppedRunIsNotAVerdict() {
        val stopped = RepairPass.Report(150, 40, 500, 0, 7, emptyList(), emptyList(), "m").line()
        assertTrue("حالة التوقف لازم تتقال: $stopped", stopped.contains("ما كملش"))
        assertTrue("الرقمين لازم يبانوا: $stopped", stopped.contains("40") && stopped.contains("150"))
        assertFalse("ممنوع «سليمة» على فحص ناقص: $stopped", stopped.contains("سليمة"))
        val complete = RepairPass.Report(150, 150, 500, 0, 7, emptyList(), emptyList(), "m").line()
        assertTrue("الفحص الكامل لسه بيقول سليمة: $complete", complete.contains("سليمة"))
    }

    /**
     * كاناري ع١: الحالة اللي بيولّدها الانهيار ما بتقدرش تتقري «سليمة» في أي شكل.
     * لو الإصلاح اتشال ورجع الفرع القديم، الشكلين التانيين (done == requested) بيقعوا في «سليمة» والتست بيحمر.
     */
    @Test fun theCrashStateCanNeverReadAsHealthy() {
        val shapes = listOf(
            RepairPass.Report(3, 3, 0, 0, 5, emptyList(), emptyList(), "m", engineFailed = true),
            RepairPass.Report(150, 20, 0, 0, 5, emptyList(), emptyList(), "m", engineFailed = true),
            RepairPass.Report(150, 150, 0, 0, 5, emptyList(), emptyList(), "m", engineFailed = true),
        )
        for (r in shapes) {
            assertFalse("شكل انهيار طلع «سليمة»: " + r.line(), r.line().contains("سليمة"))
            assertTrue("شكل انهيار ما قالش انهار: " + r.line(), r.line().contains("انهار"))
            assertTrue("التقرير الكامل ما قالش انهار: " + r.full(), r.full().contains("انهار"))
        }
    }

    // ---------- ع٢: خطوة إنعاش على البديل ----------

    /** كاناري ع٢: البديل بيتحسب فشل، والقيمة الحقيقية بتتحسب نجاح — الاتجاهين. */
    @Test fun theFallbackIsAFailureAndARealValueIsNot() {
        val bad = Guard.attempt("canary", "fallback") { throw IllegalStateException("boom") }
        assertFalse("البديل اتحسب نجاح", bad.ok)
        assertEquals("fallback", bad.value)
        val good = Guard.attempt("canary", "fallback") { "real" }
        assertTrue("القيمة الحقيقية اتحسبت فشل", good.ok)
        assertEquals("real", good.value)
    }

    @Test fun aReviveStepThatRanOnTheFallbackIsAFailure() {
        val dir = File(ctx.filesDir, "datadir").apply { mkdirs() }
        DataStore.dir = dir
        dir.setWritable(false)
        try {
            val r = Revive.run(null, userData = listOf(File(ctx.filesDir, "state").apply { writeText("x") }))
            val derived = r.steps.first { it.name == "derived" }
            assertFalse("خطوة اشتغلت على البديل مش نجاح: " + derived.note, derived.ok)
            val cache = r.steps.first { it.name == "cache" }
            assertFalse("الكاش كمان: " + cache.note, cache.ok)
        } finally { dir.setWritable(true) }
    }

    // ---------- ع٤: بصمة فاضية مش «متطابق» ----------

    @Test fun anUnreadableUserFileIsNotAMatch() {
        val dir = Files.createTempDirectory("revive-unmeasured").toFile()
        val f = File(dir, "state").apply { writeText("bm=1") }
        f.setReadable(false)
        try {
            assumeTrue("التست محتاج ملفًا غير قابل للقراءة (مش بيتعمل تحت root)", !f.canRead())
            val r = Revive.run(null, userData = listOf(f))
            val ud = r.steps.first { it.name == "userdata" }
            assertFalse("ملف ما اتقريش مش «متطابق»: " + ud.note, ud.ok)
            assertTrue("السبب لازم يقول غير مقيس: " + ud.note, ud.note.contains("غير مقيس"))
        } finally { f.setReadable(true); dir.deleteRecursively() }
    }

    /** كاناري ع٤: العلامة بتمسك غير المقروء وما بتصطادش ملفًا سليمًا. */
    @Test fun theUnmeasuredMarkerDoesNotCatchHealthyFiles() {
        val dir = Files.createTempDirectory("revive-ok").toFile()
        val a = File(dir, "state").apply { writeText("bm=1") }
        val before = Revive.snapshot(listOf(a))
        val after = Revive.snapshot(listOf(a))
        assertEquals("ملف سليم اتصوّر", 1, before.size)
        assertEquals("ملف سليم اتعلّم غير مقيس", before, after)
        assertFalse("بصمة ملف سليم بقت علامة", before.values.any { it == Revive.UNMEASURED })
        dir.deleteRecursively()
    }

    // ---------- ع٧: ماركر عطل مش مقروء ----------

    @Test fun anUnreadableCrashMarkerIsCountedAsAFailure() {
        val heal = File(ctx.filesDir, "heal").apply { mkdirs() }
        val m = File(heal, "crash.marker").apply { writeText("main NPE\nhome\n0") }
        m.setReadable(false)
        try {
            assumeTrue("التست محتاج ملفًا غير قابل للقراءة (مش بيتعمل تحت root)", !m.canRead())
            resetHeal()
            val r = SelfHeal.boot(ctx)
            assertTrue("ماركر موجود وما اتقراش لازم يتحسب فشل: failed=" + r.failed, r.failed >= 1)
        } finally { m.setReadable(true) }
    }

    // ---------- ع٣: فك العزل بيتحقق بالقراءة ----------

    @Test fun releasingAQuarantineIsProvenByReadingItBack() {
        val heal = File(ctx.filesDir, "heal").apply { mkdirs() }
        File(heal, "crash.marker").writeText("main NPE\nhome\n0")
        resetHeal()
        SelfHeal.boot(ctx)
        assertTrue("العزل لازم يتكتب", SelfHeal.isPoisoned("home"))
        heal.setWritable(false)
        try {
            assertFalse("فك عزل مش متحقق منه مش نجاح", SelfHeal.clearPoison("home"))
            assertTrue("العزل لازم يفضل قايم بعد محاولة فاشلة", SelfHeal.isPoisoned("home"))
        } finally { heal.setWritable(true) }
        assertTrue("بعد ما المجلد رجع قابل للكتابة", SelfHeal.clearPoison("home"))
        assertFalse(SelfHeal.isPoisoned("home"))
    }

    // ---------- ع٥: «غير قابل للإصلاح» رقم مقيس مش صفر ثابت ----------

    @Test fun aFileWithNoSourceAndACorruptCopyIsCountedUnrecoverable() {
        DataStore.init(ctx)
        val name = "probe_missing.txt"
        File(DataStore.dir, name).writeText("corrupt")
        val r = DataStore.init(ctx, mapOf(name to Pair("0000000000000000", 7L)))
        assertTrue("لازم يتعدّ غير قابل للإصلاح: " + r.unrecoverable, r.unrecoverable.contains(name))
        val text = StatusReport.text()
        assertTrue("النص لازم يعرض الرقم المقيس: $text", text.contains(r.unrecoverable.size.toString() + " غير قابلة للإصلاح"))
    }
}
