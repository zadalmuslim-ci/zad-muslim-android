/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.material3.Text
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelfRepairTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @org.junit.Before fun dataReady() {
        // The corpus-import screen replaces the home when the separate corpus file is absent (CorpusImport.check).
        // Every other test class that needs the home does the same (SelfCheckButtonsTest.kt:25); this class tests
        // repair, not the import flow, and the import screen always carries a working skip button.
        CorpusImport.skipped = true
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value)
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = rule.activity.applicationContext
    private fun openHome(id: String) {
        // Data.ready flips on a background thread; until Compose recomposes there is no scrollable node to scroll.
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_$id").performClick()
    }

    @Test fun integrityVolMatchesAssets() {
        // The book files that ship under vol/ are the content the user actually reads: unpinned content can change
        // without anyone noticing. This walks the subtree, so a file added there with no pin fails the same way a
        // stale pin does.
        val dir = File("src/main/assets/vol")
        assertTrue("no vol/ tree at " + dir.absolutePath, dir.isDirectory)
        val names = dir.walkTopDown().filter { it.isFile }
            .map { "vol/" + it.relativeTo(dir).invariantSeparatorsPath }.toSet()
        assertEquals(names.sorted(), Integrity.VOL_FILES.keys.sorted())
        for ((n, e) in Integrity.VOL_FILES) {
            val b = File(dir, n.removePrefix("vol/")).readBytes()
            assertEquals(n, e.first, sha256Hex(b))
            assertEquals(n, e.second, b.size.toLong())
        }
    }

    /** قرار 2026-12-07: سطر الحزمة المؤجلة يبان في الإعدادات، والرئيسية تفضل نضيفة. */
    @Test fun deferredBundleLineIsInSettingsNotOnHome() {
        DataStore.init(ctx)
        assertTrue("الشجرة دي بتؤجل حزمة المحتوى (٥ ملفات) — لو اتحمّلت، التست ده لازم يتغير", DataStore.report.deferred.isNotEmpty())
        assertNull("الرئيسية مش مكان سطر الحزمة", DataStore.userLine())
        assertTrue("سطر الحزمة لازم يبان في الإعدادات", (DataStore.deferredLine() ?: "").contains("حزمة المحتوى"))
    }

    @Test fun integrityListMatchesAssets() {
        val dir = File("src/main/assets")
        // 2026-12-22 (عيب مقاس على 218c666): `listFiles()` بيرجّع **المستوى الأول بس** (٦٥ ملف)،
        // و`Integrity.FILES` فيها ٢٠٦ بند منها ١٤٠ مسار متداخل (`fonts/…` · `mushaf_frames/…` ·
        // `adhan/…` · `data/*.tsv`) ⇒ التست كان بيقارن مجموعة ناقصة بخريطة كاملة ويفشل دايمًا.
        // القياس: ٦٥ + ١٤٠ + `oi_search.idx.gz` = ٢٠٦ بالظبط.
        // المسح بقى متكرر، والمسارات اللي بتغطيها VOL_FILES و HADITH_FILES بتتستثنى لأنها
        // بتتقاس في خرائطها — الشرط بقى أوسع (١٢٦٦ ملف) مش أضيق.
        val names = dir.walkTopDown().filter { it.isFile }
            .map { it.relativeTo(dir).invariantSeparatorsPath }
            .filter { it !in Integrity.VOL_FILES.keys && it !in Integrity.HADITH_FILES.keys }
            .toSet()
        // The six sealed names are pinned but not shipped here: the pin set is the assets plus exactly that list.
        // 2026-12-21: `NOT_IN_APK` أسماء مبصومة بس **مش جوّه الـAPK** (منتَج بناء للاختبارات زي
        // `oi_index.js`، وفهرس بحث مولَّد زي `oi_search.idx.gz`). قبل السطر ده الحساب كان بيفترض إن كل
        // بصمة ليها أصل في الـAPK، والاتنين كانوا بيطلعوا «غير قابلين للإصلاح» كل إقلاع.
        assertEquals(names + Integrity.EXPECTED_MISSING + Integrity.NOT_IN_APK, Integrity.FILES.keys)
        assertTrue("EXPECTED_MISSING must be a subset of FILES", Integrity.FILES.keys.containsAll(Integrity.EXPECTED_MISSING))
        assertTrue("NOT_IN_APK must be a subset of FILES", Integrity.FILES.keys.containsAll(Integrity.NOT_IN_APK))
        assertEquals("an EXPECTED_MISSING name is present in assets, so it is not missing", emptySet<String>(), names.intersect(Integrity.EXPECTED_MISSING))
        assertEquals("pinned file neither on disk nor declared not-in-APK", emptySet<String>(), Integrity.FILES.keys - names - Integrity.EXPECTED_MISSING - Integrity.NOT_IN_APK)
        // كل بصمة ليها أصل على القرص بتتحقق — بما فيها أسماء NOT_IN_APK اللي أصلها موجود (oi_index.js).
        for ((n, e) in Integrity.FILES.filterKeys { File(dir, it).isFile }) { val b = File(dir, n).readBytes(); assertEquals(n, e.first, sha256Hex(b)); assertEquals(n, e.second, b.size.toLong()) }
    }

    @Test fun startupIsCleanWhenNothingIsDamaged() {
        val r = DataStore.init(ctx)
        assertEquals(Integrity.FILES.size - Integrity.EXPECTED_MISSING.size - Integrity.NOT_IN_APK.size, r.checked); assertEquals(emptyList<String>(), r.restored); assertEquals(emptyList<String>(), r.unrecoverable); assertNull(DataStore.userLine())
    }

    @Test fun damagedAndMissingAndTruncatedFilesAreRestored() {
        val d = DataStore.dir
        File(d, "cities.js").writeText("garbage")                                 // changed
        File(d, "asma.js").delete()                                                // missing
        val q = File(d, "quran.js"); q.writeBytes(q.readBytes().copyOf(1000))      // truncated
        val r = DataStore.init(ctx)
        assertEquals(setOf("cities.js", "asma.js", "quran.js"), r.restored.toSet()); assertEquals(emptyList<String>(), r.unrecoverable)
        for ((n, e) in Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING && it !in Integrity.NOT_IN_APK }) assertEquals(n, e.first, sha256Hex(File(d, n).readBytes()))
        assertTrue(DataStore.userLine()!!.contains("3"))
        assertTrue(ErrLog.snapshot().any { it.contains("REPAIR") && it.contains("cities.js") })
        assertNull(run { DataStore.init(ctx); DataStore.userLine() })              // second start: nothing left to repair
    }

    @Test fun damagedDerivedFileIsRebuilt() {
        val d = DataStore.dir; val f = File(d, "derived_pages.idx")
        Derived.ensure(d); assertTrue(Derived.valid(f.readText())); assertFalse(Derived.ensure(d))
        f.writeText(f.readText().replaceFirst("1,0,7", "1,0,8"))                  // flip a value, checksum no longer matches
        assertFalse(Derived.valid(f.readText())); assertTrue(Derived.ensure(d)); assertTrue(Derived.valid(f.readText()))
        f.delete(); assertTrue(Derived.ensure(d)); assertTrue(Derived.valid(f.readText()))
        f.writeText("not even close"); assertTrue(Derived.ensure(d)); assertTrue(Derived.valid(f.readText()))
    }

    @Test fun failingScreenDoesNotCloseTheApp() {
        Registry.extra.add(ScreenDef("boom", "boom", { error("synthetic failure") }) { Text("never shown") })
        try {
            openHome("boom")
            rule.onNodeWithTag("screen_fallback").assertExists()
            assertTrue(ErrLog.snapshot().any { it.contains("open:boom") && it.contains("synthetic failure") })
            rule.onNodeWithTag("back_home").performClick()
            openHome("asma"); rule.onNodeWithText("1. ${(Data.asma[0] as Map<*, *>)["n"]}", substring = true).assertExists()   // app still works
        } finally { Registry.extra.clear() }
    }

    @Test fun selfCheck30Cycles() {
        openHome("selfcheck")
        rule.onNodeWithTag("run_check").performClick()
        // The check runs on Dispatchers.IO, so its result rows exist only after it finishes.
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("sc_cycles").fetchSemanticsNodes().isNotEmpty() }
        // Thirty cycles must run. The passed-cycle count reads 0 of 30 in a debug JVM because the platform axes
        // (signature, security, permissions, speed) cannot pass there; the content and integrity axes must be full,
        // which is the property this test owns.
        SelfCheck.last?.failedByName?.forEach { (k, v) -> println("SELFCHECK_FAIL $k x$v axis=${SelfCheck.axisOf(k)}") }
        val cyclesText = rule.onNodeWithTag("sc_cycles").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text][0].text
        assertTrue(cyclesText, cyclesText.endsWith("من 30"))
        for (axis in listOf("محتوى", "سلامة")) {
            val t = rule.onNodeWithTag("sc_axis_$axis").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text][0].text
            println("SELFCHECK_AXIS $axis = $t")
            val m = Regex("([0-9]+)/([0-9]+)").find(t)!!
            assertEquals("axis $axis must be fully green: $t", m.groupValues[1], m.groupValues[2])
        }
        val nums = rule.onNodeWithTag("sc_numbers").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text][0].text
        println("SELFCHECK $nums")
        assertTrue(nums, nums.contains("الفحوص:"))
    }

    @Test fun selfCheckCanaryDetectsCorruption() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value }
        val saved = Data.cities
        try { Data.cities = saved.take(1); val r = SelfCheck.run(1); assertTrue(r.failed > 0); assertEquals(0, r.passedCycles) } finally { Data.cities = saved } // design: behavior
        assertEquals(0, SelfCheck.run(1).failed) // design: behavior
    }

    @Test fun slowOperationsAreLoggedAndFastOnesAreNot() {
        Perf.record("unit_fast", 10); Perf.record("unit_slow", 500)
        assertTrue(ErrLog.snapshot().any { it.contains("SLOW unit_slow 500ms") }); assertFalse(ErrLog.snapshot().any { it.contains("unit_fast") })
    }

    @Test fun errorLogIsCappedOnDisk() {
        ErrLog.file = java.io.File(ctx.filesDir, "errors.log")
        val f = ErrLog.file!!; f.writeText("x".repeat(300 * 1024))
        ErrLog.log("T", "after"); assertTrue(f.length() < 150 * 1024); // A concurrent writer may append after this one: the line must be there, not be the last.
        assertTrue(f.readText().contains("after"))
    }

    // ---- table of artificial damage scenarios: each must be repaired (or served from the original), content must equal the original afterwards ----
    private fun dataDamage(): List<Pair<String, (File) -> Unit>> = listOf<Pair<String, (File) -> Unit>>(
        "truncated_half" to { d -> val f = File(d, "quran.js"); f.writeBytes(f.readBytes().let { it.copyOf(it.size / 2) }) },
        "truncated_to_1000" to { d -> val f = File(d, "riyad.js"); f.writeBytes(f.readBytes().copyOf(1000)) },
        "one_byte_flipped" to { d -> val f = File(d, "asma.js"); val b = f.readBytes(); b[b.size / 2] = (b[b.size / 2] + 1).toByte(); f.writeBytes(b) },
        "empty_file" to { d -> File(d, "cities.js").writeBytes(ByteArray(0)) },
        "corrupt_json" to { d ->
            // عيّنة مخصّصة للاختبار، مش ملف محتوى حقيقي: `src/test/resources/broken_sample.json`.
            val sample = File("src/test/resources/broken_sample.json")
            check(sample.isFile) { "broken_sample.json missing" }
            val broken = sample.readText()
            // كاناري: لو حد «صلّح» العيّنة، التست يفشل بدل ما يعدّي وهو مش بيختبر إصلاح حاجة.
            check(runCatching { org.json.JSONObject(broken) }.isFailure) { "broken_sample.json is no longer broken — it does not test repair" }
            File(d, "oi_books.json").writeText(broken)
        },
        "missing_file" to { d -> File(d, "azkar.js").delete() },
        "extra_bytes_appended" to { d -> File(d, "pages.js").appendText("\n//x") },
        "nul_filled_same_size" to { d -> val f = File(d, "wisdom.js"); f.writeBytes(ByteArray(f.length().toInt())) },
        "crlf_converted" to { d -> val f = File(d, "hijri.js"); f.writeText(f.readText().replace("\n", "\r\n")) },
        "replaced_by_directory" to { d -> val f = File(d, "content1.js"); f.delete(); f.mkdirs() },
        "swapped_with_other_file" to { d -> val a = File(d, "content2.js"); val b = File(d, "content3.js"); val t = a.readBytes(); a.writeBytes(b.readBytes()); b.writeBytes(t) },
        "older_valid_version" to { d -> File(d, "dua_jami107.js").writeText(File(d, "dua_jami107.js").readText().replaceFirst("DB.duaJami", "DB.duaJamiOld")) },
        "utf8_bom_added" to { d -> val f = File(d, "basmala.txt"); f.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + f.readBytes()) },
        "snapshot_file_cut" to { d -> val f = File(d, "screens_snap.json"); f.writeBytes(f.readBytes().copyOf(5000)) },
        "all_files_damaged_at_once" to { d -> d.listFiles()!!.forEach { it.writeText("x") } },
    ).filter { (name, _) -> name != "snapshot_file_cut" || File(DataStore.dir, "screens_snap.json").isFile }
    // screens_snap.json is not a file of this tree at all any more: it was a render cache, it is not shipped, and it
    // carries no pin (ScreensSnapPinRemovedTest guards that). Its damage scenario has nothing to damage, so it stays
    // listed here and is filtered out rather than silently disappearing.

    @Test fun artificialDataDamageScenariosAreAllRepaired() {
        val d = DataStore.dir; var done = 0; val failed = ArrayList<String>()
        for ((name, damage) in dataDamage()) {
            try {
                if (System.getProperty("repairSabotage") != null && name == "empty_file") error("sabotage")
                DataStore.init(ctx)
                damage(d)
                val r = DataStore.init(ctx)
                check(r.unrecoverable.isEmpty()) { "unrecoverable ${r.unrecoverable}" }
                check(r.restored.isNotEmpty()) { "nothing restored" }
                for ((n, e) in Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING && it !in Integrity.NOT_IN_APK }) check(sha256Hex(File(d, n).readBytes()) == e.first) { "$n differs after repair" }
                check(DataStore.init(ctx).restored.isEmpty()) { "second start still repairs" }
                done++
            } catch (e: Throwable) { failed.add("$name: ${e.message}") }
        }
        println("SCENARIOS data ${done} of ${dataDamage().size} repaired FAILED=$failed")
        assertEquals(emptyList<String>(), failed)
    }

    @Test fun readOnlyStorageServesTheOriginal() {
        val d = DataStore.dir; File(d, "cities.js").writeText("garbage")
        d.setWritable(false); d.listFiles()!!.forEach { it.setWritable(false) }
        try {
            val r = DataStore.init(ctx)
            assertEquals(listOf("cities.js"), r.servedFromOriginal); assertTrue(r.unrecoverable.isEmpty())
            assertEquals(sha256Hex(File("src/main/assets/cities.js").readBytes()), sha256Hex(DataStore.read("cities.js").toByteArray()))
            assertNotNull(DataStore.userLine())
        } finally { d.setWritable(true); d.listFiles()!!.forEach { it.setWritable(true) }; DataStore.init(ctx) }
    }

    /**
     * 2026-12-12: السلوك اتغيّر، والتست بيتحدّث معاه — مش بيتشال.
     * قبل: أصل مخالف لبصمته ⇒ `unrecoverable` ⇒ «تعذّر إصلاح ١ ملف… أعد تثبيت التطبيق» (وإعادة التثبيت
     * مش بتحلّه لأن الـAPK نفسه فيه الأصل الغلط — حلقة مستحيلة).
     * بعد (پاتش `repair-source-fallback`): الأصل بيتفرّع تلاتة — أساسي ⇒ `essentialBad` + `SafeMode.enter` ·
     * مخالف وعادي ⇒ `pinMismatch` ويُقرأ من الأصل · مش موجود ⇒ `sourceMissing` ويُقرأ من النسخة.
     * `unrecoverable` مابقاش بيتملى في الحالتين. و`asma.js` أساسي، فالمسار هنا هو الوضع الآمن.
     */
    @Test fun essentialSourceMismatchEntersSafeModeWithoutReinstallLine() {
        val bad = Integrity.FILES.toMutableMap(); val e = bad["asma.js"]!!; bad["asma.js"] = Pair("0".repeat(64), e.second)
        val r = DataStore.init(ctx, bad)
        assertEquals(listOf("asma.js"), r.essentialBad)
        assertEquals(emptyList<String>(), r.unrecoverable)
        val line = DataStore.userLine()!!
        assertTrue("السطر لازم يقول وضع آمن: $line", line.contains("آمن"))
        assertFalse("«أعد تثبيت» ممنوع في أي فرع: $line", line.contains("أعد تثبيت"))
        assertFalse(line.contains("Exception")); assertFalse(line.contains("at "))
        DataStore.init(ctx)
        val firstV3 = EmergencyV3.displayed(EmergencyV3.parse(DataStore.txtG("emergency_v3.json") ?: "")).first()
        openHome("emergency"); rule.onNodeWithText(firstV3.number, substring = true).assertExists()
    }

    @Test fun derivedDamageScenarios() {
        val d = DataStore.dir; val f = File(d, "derived_pages.idx"); var n = 0
        val damage = listOf<(File) -> Unit>({ it.delete() }, { it.writeText("") }, { it.writeText("garbage") }, { it.writeBytes(it.readBytes().copyOf(200)) },
            { it.writeText(it.readText().lines().dropLast(3).joinToString("\n")) }, { it.writeText(it.readText().replaceFirst("1,0,7", "1,0,8")) }, { it.deleteRecursively(); it.mkdirs() })
        for (x in damage) { Derived.ensure(d); x(f); assertTrue(Derived.ensure(d)); assertTrue(Derived.valid(f.readText())); assertFalse(Derived.ensure(d)); n++ }
        println("SCENARIOS derived $n of ${damage.size} repaired")
        assertEquals(7, n) // design: behavior
    }

    @Test fun errorLogSurvivesItsOwnDamage() {
        val f = ErrLog.file!!; f.delete(); f.mkdirs()          // a directory where the log file should be
        ErrLog.log("T", "still fine"); // Other threads log too, so the newest line is not necessarily this one: the property is that it survived.
        assertTrue(ErrLog.snapshot().any { it.contains("still fine") })
        f.deleteRecursively(); f.writeBytes(ByteArray(5000) { (it % 251).toByte() }); ErrLog.log("T", "after binary"); assertTrue(f.readText().contains("after binary"))
        f.delete()
    }

    @Test fun brokenSnapshotDataDoesNotCloseTheApp() {
        // Home entries such as wiki118 have their own screens and never read the snapshot; the property here is that
        // the snapshot reader's own screen shows its fallback line instead of falling over, so it is driven directly.
        val saved = Snaps.raw
        val id = GEN_ENTRIES.first().id
        try {
            Snaps.raw = "{broken"
            assertEquals(listOf(SnapReader.FALLBACK), SnapReader.lines(id))
            rule.activity.setContent { ContentScreen(id) }
            rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithText(SnapReader.FALLBACK).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText(SnapReader.FALLBACK).assertExists()
            assertTrue(ErrLog.snapshot().any { it.contains("snap:") })
        } finally { Snaps.raw = saved }
    }

    @Test fun everyScreenIsCoveredByTheFullCheck() {
        // each registered screen's probe must evaluate without error; a new screen with a broken probe fails here and in the gate
        val broken = Registry.all().filter { Guard.safe("probe", null as String?) { it.probe() } == null }.map { it.id }
        assertEquals(emptyList<String>(), broken)
    }

    @Test fun everyDataAssetParses() {
        val dir = File("src/main/assets"); val bad = ArrayList<String>()
        for (f in dir.listFiles()!!.filter { it.isFile }) {
            // A .pack is binary (magic ZPK1). Reading it as text was the old behaviour and it flagged the biggest
            // pack as unparsable; the pack's own bytes are covered by the integrity pins and by the damage tests.
            if (f.name.endsWith(".pack")) {
                val head = Guard.safe("magic:${f.name}", "") { f.inputStream().use { i -> ByteArray(4).also { b -> i.read(b) }.toString(Charsets.US_ASCII) } }
                if (head != "ZPK1") bad.add(f.name)
                continue
            }
            val ok = Guard.safe("parse:${f.name}", false) { val t = f.readText(); when { f.name.endsWith(".json") -> { zadcore.Json(t).parse(); true }; f.name.endsWith(".js") -> { zadcore.DataAll.parse(t).isNotEmpty() || t.contains("DB.") }; else -> t.isNotEmpty() } }
            if (!ok) bad.add(f.name)
        }
        assertEquals(emptyList<String>(), bad)
    }
}
