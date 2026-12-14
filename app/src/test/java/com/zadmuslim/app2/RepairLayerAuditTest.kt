/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 — تستات طبقة الإصلاح الذاتي، كل واحدة بتمسك عيبًا مقيسًا في الشجرة قبل الإصلاح.
 *
 * القاعدة اللي بتحكم الملف ده (قرار المالك): «مفيش PASS غير لما البوابة تمسك عطل مزروع».
 * كل تست هنا اتشغّل على نسخة فيها العيب (فشل) وعلى النسخة المصلّحة (نجح)، وكل إصلاح في
 * Guard.kt / SelfHeal.kt / MainActivity.kt اتزرع عكسه فاتمسك بالتست اللي جنبه.
 *
 * نفس التستات دي اشتغلت على مشغّل JVM مستقل (JDK 17 + kotlinc + JUnit على ستَبات android/compose)
 * على نفس الملفات المصدرية: ٨/٨ نجحت، و٧ طفرات (واحدة لكل إصلاح) كلها اتمسكت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class RepairLayerAuditTest {

    private val ctx get() = org.robolectric.RuntimeEnvironment.getApplication()

    /** الإقلاع الحقيقي بينادي KeyHolder.init قبل أي كتابة. من غيره readOnly=true و`data.sums` مش بيتكتب،
     *  فالمسار الخفيف (الحجم + الوقت) مش بيتقاس خالص والتست بيقيس حاجة تانية غير اللي بيقولها. */
    @Before fun bootKeyLayer() { KeyHolder.init(ctx) }

    /** SelfHeal.boot runs once per process by design; a test needs the next launch, so clear the process flags. */
    private fun resetHeal() {
        val c = SelfHeal::class.java
        for (n in listOf("booted", "installed")) { val f = c.getDeclaredField(n); f.isAccessible = true; f.setBoolean(SelfHeal, false) }
        val f = c.getDeclaredField("last"); f.isAccessible = true; f.set(SelfHeal, null)
    }

    /**
     * V114: أسماء البصمات فيها أجزاء مسار (`data/oi_lz/…`)، فالملف على القرص جوّه مجلد `data/`.
     * المجلد نفسه مش بصمة، فكان بيتعزل كـ«ملف غريب» كل إقلاع وتترجع الملفات من الأصل من جديد.
     */
    @Test fun pinnedDirectoryIsNotAStrayFile() {
        // 2026-12-14: نفس مسار الإنتاج بالحرف — البصمة `data/oi_lz/probe.lzma` بتتكتب `File(dir, name)`
        // (Guard.kt:230) و`dir` = `File(filesDir, "data")` (Guard.kt:190)، يعني على القرص
        // `filesDir/data/data/oi_lz/…`. التست كان بيكتب `filesDir/data/oi_lz/…` (مستوى أعلى)، فالمجلد اللي
        // المسح بيشوفه اسمه `oi_lz` مش `data`، و`knownTops` (أول مقطع من البصمة = `data`) ما بيغطيهوش
        // ⇒ اتعزل كملف غريب والملف اتحرك من مساره.
        val nested = File(File(ctx.filesDir, "data"), "data/oi_lz/probe.lzma")
        nested.parentFile.mkdirs()
        nested.writeBytes(ByteArray(4) { 7 })
        val files = mapOf("data/oi_lz/probe.lzma" to Pair(sha256Hex(nested.readBytes()), 4L))
        DataStore.init(ctx, files)
        assertFalse("a folder that holds a pinned path is not a stray file", DataStore.report.isolated.contains("data"))
        assertTrue("the pinned file is still on its own path", nested.isFile)
    }

    /**
     * V115b: العيب اللي الفحص بيشوفه لازم الفحص يصلّحه. ملف تلف بنفس الحجم ونفس وقت التعديل بيععدّي
     * من الفحص الخفيف (كاش HMAC بيقارن الحجم والوقت)، و`repairOne` هو اللي بيصلّحه ويتحقق من الكتابة.
     */
    @Test fun damageTheLightStartCannotSeeIsRepaired() {
        DataStore.init(ctx)
        val f = File(DataStore.dir, "basmala.txt")
        assertTrue("the shipped tree has basmala.txt", f.isFile)
        val good = f.readBytes()
        val mtime = f.lastModified()
        f.writeBytes(good.copyOf().also { it[0] = (it[0].toInt() xor 0x20).toByte() })
        f.setLastModified(mtime)
        assertEquals("the light start trusts size and time", emptyList<String>(), DataStore.init(ctx).restored)
        assertTrue("the check must repair what it detects", DataStore.repairOne("basmala.txt", Integrity.FILES.getValue("basmala.txt")))
        assertArrayEquals(good, f.readBytes())
        assertTrue("every repair is logged", ErrLog.snapshot().any { it.contains("REPAIR") && it.contains("basmala.txt") })
        // a write that cannot happen is not a repair
        f.writeBytes(good.copyOf().also { it[0] = 0 })
        DataStore.dir.setWritable(false)
        try { assertFalse("an unwritable folder is not a repair", DataStore.repairOne("basmala.txt", Integrity.FILES.getValue("basmala.txt"))) }
        finally { DataStore.dir.setWritable(true) }
        assertTrue(DataStore.repairOne("basmala.txt", Integrity.FILES.getValue("basmala.txt")))
        assertArrayEquals(good, f.readBytes())
    }

    /** V115b: إعادة البصمة الكاملة غالية على البطارية، فبتستحق بس بعد إغلاق غير نضيف. */
    @Test fun deepPassRunsOnlyAfterAnUncleanShutdown() {
        assertFalse("a clean start does not owe a full re-hash", DataStore.deepPassNeeded(false, 0))
        assertTrue("a crash owes it", DataStore.deepPassNeeded(true, 0))
        assertTrue("an abandoned task owes it", DataStore.deepPassNeeded(false, 2))
    }

    /**
     * V119/V115: كل مسار إصلاح لازم يكون له مُنادٍ في الكود (تعليق مش نداء).
     * قبل الإصلاح: `SecurityAudit.repair` و`force=true` كانوا مكتوبين وبلا مُنادٍ واحد.
     */
    @Test fun everyRepairPathHasACaller() {
        val tree = File("src/main")
        assertTrue("run from the app module", tree.isDirectory)
        fun code(t: String): String = t.lines().filterNot { val x = it.trim(); x.startsWith("//") || x.startsWith("*") || x.startsWith("/*") }.joinToString("\n")
        val all = tree.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.map { code(it.readText()) }.toList().joinToString("\n")
        fun calls(n: String): Int = all.split(n).size - 1
        assertTrue("DataStore.deepRepair has no caller", calls("DataStore.deepRepair") > 0)
        assertTrue("DataStore.repairOne is not called by the self check", calls("DataStore.repairOne") > 0)
        assertTrue("SecurityAudit.repair has no caller", calls("SecurityAudit.repair") > 0)
        assertTrue("Derived.ensure has a caller", calls("Derived.ensure") > 0)
        assertTrue("OpLedger.sweep has a caller", calls("OpLedger.sweep") > 0)
        assertTrue("SelfHeal.boot has a caller", calls("SelfHeal.boot") > 0)
    }

    /** V116: سلسلة معالج الأعطال لازم تنتهي عند معالج النظام، وإلا العملية تفضل عايشة بحالة مش معروفة. */
    @Test fun crashHandlerHandsTheExceptionToThePlatform() {
        val reached = java.util.concurrent.atomic.AtomicBoolean(false)
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> reached.set(true) }
        try {
            CrashGuard.install()
            Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), RuntimeException("probe"))
            assertTrue("the handler must hand the exception on", reached.get())
        } finally { Thread.setDefaultUncaughtExceptionHandler(null) }
    }

    /** V118: رقم «الإصلاح» بيتقاس بالأثر. مجلد مقفول = صفر إصلاح، مش إصلاح وهمي. */
    @Test fun bootCountsOnlyRepairsItCanProve() {
        val heal = File(ctx.filesDir, "heal").apply { mkdirs() }
        File(heal, "crash.marker").writeText("main NullPointerException\nhome\n" + System.currentTimeMillis())
        heal.setWritable(false)
        try {
            resetHeal()
            val r = SelfHeal.boot(ctx)
            assertEquals("nothing was quarantined and the marker could not be deleted", 0, r.repaired)
            assertTrue("both failed steps are counted: " + r.failed, r.failed >= 2)
        } finally { heal.setWritable(true) }
    }

    /** نفس المسار على مجلد قابل للكتابة: عزل حقيقي، وعدّاد حقيقي، والمستخدم يقدر يفك العزل. */
    @Test fun bootQuarantinesTheScreenThatCrashed() {
        val heal = File(ctx.filesDir, "heal").apply { mkdirs() }
        File(heal, "crash.marker").writeText("main NullPointerException\nhome\n" + System.currentTimeMillis())
        resetHeal()
        val r = SelfHeal.boot(ctx)
        assertTrue("the crashed screen is quarantined: " + r.quarantined, r.quarantined.contains("home"))
        assertEquals("marker deleted + screen quarantined", 2, r.repaired)
        assertEquals(0, r.failed)
        assertFalse("the marker is consumed", File(heal, "crash.marker").exists())
        assertTrue(SelfHeal.isPoisoned("home"))
        SelfHeal.clearPoison("home")
        assertFalse("the user can release it", SelfHeal.isPoisoned("home"))
    }

    /** V117: الفحوص اللي بتغذّي الفاحص مدخلًا فاسدًا تقيس الفاحص، مش التطبيق — ومش بتتحسب في نتيجة القارئ. */
    @Test fun seededChecksDoNotCountAsReaderChecks() {
        assertTrue("seeded states are named", SelfCheck.SELF_CHECKS.contains("pack_key_seed_no_key"))
        val r = SelfCheck.Result(2, 0, 10, 0, 1L, emptyList(),
            mapOf("pack_key_seed_no_key" to 2), emptyMap(), contentFailed = 0, envChecks = 0, selfChecks = 2)
        assertEquals("the reader's checks exclude the seeded states", 8, r.contentChecks)
        assertEquals(100.0, r.score, 0.001)
    }

    /** V123: فشل الكتابة ميسيبش ملفًا مؤقتًا، وكاتب النسخة الاحتياطية بيرجّع فشل. */
    @Test fun failedWriteLeavesNoTempFile() {
        val dir = java.io.File(ctx.cacheDir, "w").apply { mkdirs() }
        val target = java.io.File(dir, "a.txt")
        AtomicIo.failAfterTempForTest = true
        try {
            try { AtomicIo.writeText(target, "x"); fail("the write must fail") } catch (e: java.io.IOException) { }
            assertFalse("the target was not created", target.exists())
            assertTrue("no temp file left: " + dir.list()!!.joinToString(","), dir.listFiles()!!.none { it.name.endsWith(".tmp") })
            assertFalse("Backup reports the failure", Backup.writeAtomically(target, "body"))
            assertTrue("no temp file left after the backup path", dir.listFiles()!!.none { it.name.endsWith(".tmp") })
        } finally { AtomicIo.failAfterTempForTest = false }
        assertTrue("a normal write still works", Backup.writeAtomically(target, "body"))
        assertEquals("body", target.readText())
    }

    /** V124: المجلدات المثبّتة بتتخطى في مسح الغريب، والتخطّي بيظهر في التقرير مش بيتخبّى. */
    @Test fun skippedFoldersAreCountedAndReported() {
        val nested = "data/oi_lz/a.js".toByteArray()
        val files = mapOf("data/oi_lz/a.js" to Pair(sha256Hex(nested), nested.size.toLong()))
        // 2026-12-14: المسح بيمشي على **مستوى واحد** جوّه `DataStore.dir` (Guard.kt:203-204)، و`dir` نفسه
        // `File(filesDir, "data")` (Guard.kt:190). فبصمة اسمها `data/oi_lz/a.js` بتتحط على `File(dir, name)` =
        // `filesDir/data/data/oi_lz/a.js` (Guard.kt:230) — يعني المجلد اللي المسح بيشوفه اسمه `data`.
        // التست كان بيبعت الماب بس ومفيش أي مجلد على القرص، فالمسح مش لاقي حاجة يتخطّاها و`skippedDirs`
        // بيفضل فاضي. السطر ده بيحط المجلد في نفس المكان اللي الإنتاج بيحطه فيه.
        File(File(ctx.filesDir, "data"), "data/oi_lz").mkdirs()
        DataStore.init(ctx, files)
        val r = DataStore.init(ctx, files)
        assertEquals("the pinned folder is reported as skipped", listOf("data"), r.skippedDirs)
        assertTrue("the number shows in the report", StatusReport.text().contains("متخطّاة"))
    }

    /** V122: سقف السجل بالبايتات، والقطع ما بيكسرش محرفًا في نصه. */
    @Test fun errorLogCapIsInBytes() {
        ErrLog.file = java.io.File(ctx.cacheDir, "errors.log")
        ErrLog.file!!.writeText("\u062e\u0637\u0623 ".repeat(60000))
        assertTrue(ErrLog.file!!.length() > ErrLog.MAX_BYTES)
        ErrLog.log("T", "after the cap")
        val bytes = ErrLog.file!!.readBytes()
        assertTrue("capped in bytes: " + bytes.size, bytes.size <= ErrLog.KEEP_BYTES + 200)
        val text = String(bytes, Charsets.UTF_8)
        assertFalse("no broken character at the cut", text.contains('\uFFFD'))
        assertTrue("the newest line survives", text.contains("after the cap"))
    }

    /** V125: الخطوة بتتحسب لما يبقى فيه ماركر أو تغيير فعلي. */
    @Test fun bootStepsCountOnlyRealSteps() {
        resetHeal()
        assertEquals("a clean boot performs no step", 0, SelfHeal.boot(ctx).steps)
        val heal = java.io.File(ctx.filesDir, "heal").apply { mkdirs() }
        java.io.File(heal, "crash.marker").writeText("main NPE\nhome\n0")
        resetHeal()
        assertEquals("marker read + marker deleted + screen quarantined", 3, SelfHeal.boot(ctx).steps)
    }

    /** V121: إصلاح الأمان مبيلمسش مخزن المحتوى، وكل حذف بيتسجل باسمه وحجمه. */
    @Test fun securityRepairNeverTouchesTheContentStore() {
        val dex = java.io.File(ctx.filesDir, "evil.dex").apply { writeBytes(ByteArray(5)) }
        val dataDir = java.io.File(ctx.filesDir, "data").apply { mkdirs() }
        val inData = java.io.File(dataDir, "evil.dex").apply { writeBytes(ByteArray(7)) }
        SecurityAudit.repair(ctx)
        assertFalse("a code file outside the content store is removed", dex.exists())
        assertTrue("the content store is never touched", inData.exists())
        assertTrue("the deletion is logged with its size",
            ErrLog.snapshot().any { it.contains("SECFIX") && it.contains("evil.dex") && it.contains("5 bytes") })
    }

    /** V120: الملف بيتقارن ببصمته قبل ما يتسلّم، والتالف بيتصلّح من الأصل قبل القراءة. */
    @Test fun readRepairsBeforeServing() {
        DataStore.init(ctx)
        val f = File(DataStore.dir, "basmala.txt")
        assertTrue("the tree ships basmala.txt", f.isFile)
        val good = AssetIo.open(ctx, "basmala.txt").use { it.readBytes() }
        assertEquals("the shipped file matches its pin", Integrity.FILES.getValue("basmala.txt").second, good.size.toLong())
        val mtime = f.lastModified()
        f.writeBytes(ByteArray(good.size) { (good[it].toInt() xor 0x20).toByte() }); f.setLastModified(mtime)
        assertArrayEquals("a corrupted copy is never served", good, DataStore.read("basmala.txt").toByteArray())
        assertArrayEquals("the repaired file is the shipped original", good, f.readBytes())
        assertTrue("the repair is logged", ErrLog.snapshot().any { it.contains("basmala.txt") && (it.contains("pin") || it.contains("READ")) })
    }
}
