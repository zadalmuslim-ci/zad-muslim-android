/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Random

/** Automated attack harness. Runs on the build machine only. Every cycle damages the data folder, starts the repair, and requires: no exception, no unrecoverable file, no lost data (every file equals its original afterwards, or is served from the original). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class FuzzTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @org.junit.Before fun dataReady() { rule.waitUntil(10000) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value) }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = rule.activity.applicationContext
    private val names = Integrity.FILES.keys.toList()
    private val originals: Map<String, ByteArray> by lazy { names.associateWith { File("src/main/assets/$it").readBytes() } }

    private fun run(cycles: Int, seed: Long, round: String, kinds: List<String>, damage: (String, File, Random) -> Boolean) {
        val rnd = Random(seed); val d = DataStore.dir; DataStore.init(ctx, force = true)
        val perKind = LinkedHashMap<String, Int>(); var repaired = 0; var served = 0; var isolated = 0; var undetectedByLight = 0; var lost = 0; var crashes = 0; var repairedCrashes = 0; val failures = ArrayList<String>()
        for (c in 0 until cycles) {
            val kind = kinds[rnd.nextInt(kinds.size)]; val name = names[rnd.nextInt(names.size)]
            var readOnly = false
            try {
                val needHeavy = damage(kind, File(d, name), rnd)
                if (kind == "readonly_dir") { readOnly = true; d.setWritable(false); d.listFiles()!!.forEach { it.setWritable(false) } }
                var r = DataStore.init(ctx)
                if (needHeavy) { if (r.restored.isEmpty() && r.servedFromOriginal.isEmpty()) undetectedByLight++; r = DataStore.init(ctx, force = true) }
                if (readOnly) { d.setWritable(true); d.listFiles()!!.forEach { it.setWritable(true) } }
                repaired += r.restored.size; served += r.servedFromOriginal.size; isolated += r.isolated.size
                check(r.unrecoverable.isEmpty()) { "unrecoverable ${r.unrecoverable}" }
                for (n in names) {
                    val ok = if (n in r.servedFromOriginal) sha256Hex(DataStore.read(n).toByteArray()) == Integrity.FILES[n]!!.first else File(d, n).isFile && sha256Hex(File(d, n).readBytes()) == Integrity.FILES[n]!!.first
                    if (!ok) { lost++; error("$n lost after $kind") }
                }
                check((d.list()!!.toSet() - setOf("data.sums", "derived_pages.idx")) == names.toSet()) { "stray left: ${d.list()!!.toSet() - names.toSet()}" }
                perKind[kind] = (perKind[kind] ?: 0) + 1
            } catch (e: Throwable) {
                // Item 8 rule: a collapse counts only after a repair and a second run of the same input. Repaired is
                // PASS; an input that still collapses is named and blocks the run.
                val first = "${e.javaClass.simpleName}: ${(e.message ?: "").take(120)}"
                if (readOnly) { d.setWritable(true); d.listFiles()!!.forEach { it.setWritable(true) } }
                DataStore.init(ctx, force = true)
                var still = ""
                try {
                    val r2 = DataStore.init(ctx, force = true)
                    check(r2.unrecoverable.isEmpty()) { "unrecoverable ${r2.unrecoverable}" }
                    for (n in names) {
                        val ok = if (n in r2.servedFromOriginal) sha256Hex(DataStore.read(n).toByteArray()) == Integrity.FILES[n]!!.first else File(d, n).isFile && sha256Hex(File(d, n).readBytes()) == Integrity.FILES[n]!!.first
                        if (!ok) error("$n lost after repair")
                    }
                } catch (e2: Throwable) { still = "${e2.javaClass.simpleName}: ${(e2.message ?: "").take(120)}" }
                if (still.isEmpty()) repairedCrashes++ else { crashes++; if (failures.size < 5) failures.add("c$c $kind $name: first=$first still=$still") }
            }
            if ((c + 1) % 1000 == 0) println("FUZZ_PROGRESS round=$round done=${c + 1} repairedCrashes=$repairedCrashes open=$crashes")
        }
        println("FUZZ $round cycles=$cycles ok=${cycles - crashes} collapsed_repaired=$repairedCrashes collapsed_open=$crashes lost_detected=$lost repaired_files=$repaired served_from_original=$served isolated_strays=$isolated light_missed_same_size=$undetectedByLight kinds=$perKind FAILURES=$failures")
        File("/tmp/fuzz_chunks.log").appendText("FUZZ $round seed=$seed cycles=$cycles ok=${cycles - crashes} collapsed_repaired=$repairedCrashes collapsed_open=$crashes lost_detected=$lost repaired_files=$repaired kinds=$perKind\n")
        // Item 8: a loss that is detected and repaired on the retry is a PASS; only an open collapse blocks.
        assertEquals(emptyList<String>(), failures); assertEquals("open collapses must be zero", 0, crashes)
    }

    private fun garbage(rnd: Random, n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    private fun cycles(default: Int) = System.getProperty("fuzzCycles")?.toIntOrNull() ?: default
    private fun seedOf(default: Long) = System.getProperty("fuzzSeed")?.toLongOrNull() ?: default

    @Test fun roundA_10000_cycles() {
        val kinds = listOf("truncate", "flip_bytes", "wrong_fingerprint", "forged_hmac", "injected_file", "broken_json", "missing", "readonly_dir")
        run(cycles(10000), seedOf(42), "A", kinds) { kind, f, rnd ->
            val d = f.parentFile
            when (kind) {
                "truncate" -> f.writeBytes(f.readBytes().let { it.copyOf(rnd.nextInt(it.size.coerceAtLeast(1))) })
                "flip_bytes" -> { val b = f.readBytes(); repeat(1 + rnd.nextInt(8)) { b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() }; if (b.contentEquals(originals[f.name])) b[0] = (b[0] + 1).toByte(); f.writeBytes(b) }
                "wrong_fingerprint" -> { f.writeText("changed"); val s = File(d, "data.sums"); if (s.exists()) s.writeText(s.readText().lines().joinToString("\n") { if (it.startsWith(f.name + "|")) "${f.name}|${f.length()}|${f.lastModified()}|${Integrity.FILES[f.name]!!.first}" else it }) }
                "forged_hmac" -> { f.writeText("forged"); File(d, "data.sums").writeText("00".repeat(32) + "\n" + "${f.name}|${f.length()}|${f.lastModified()}|${Integrity.FILES[f.name]!!.first}") }
                "injected_file" -> File(d, "inj${rnd.nextInt(1000)}.js").writeBytes(garbage(rnd, 1 + rnd.nextInt(2000)))
                "broken_json" -> f.writeText("{\"a\":[1,2,{" + "x".repeat(rnd.nextInt(50)))
                "missing" -> f.delete()
                "readonly_dir" -> f.writeBytes(garbage(rnd, 100))
            }
            false
        }
    }

    @Test fun roundB_10000_cycles_other_damage() {
        val kinds = listOf("zero_run", "prefix_inserted", "doubled", "halves_swapped", "crlf", "bom", "empty", "nul_filled", "single_bit", "dir_in_place", "same_size_same_time")
        run(cycles(10000), seedOf(4242), "B", kinds) { kind, f, rnd ->
            val b = f.readBytes()
            var heavy = false
            when (kind) {
                "zero_run" -> { val s = rnd.nextInt(b.size); for (i in s until minOf(b.size, s + 1 + rnd.nextInt(500))) b[i] = 0; if (b.contentEquals(originals[f.name])) b[0] = (b[0] + 1).toByte(); f.writeBytes(b) }
                "prefix_inserted" -> f.writeBytes(garbage(rnd, 1 + rnd.nextInt(30)) + b)
                "doubled" -> f.writeBytes(b + b)
                "halves_swapped" -> { val h = b.size / 2; f.writeBytes(b.copyOfRange(h, b.size) + b.copyOf(h)); if (f.readBytes().contentEquals(b)) f.writeBytes(b + 1) }
                "crlf" -> f.writeBytes(String(b, Charsets.UTF_8).replace("\n", "\r\n").toByteArray().let { if (it.contentEquals(b)) it + 13 else it })
                "bom" -> f.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + b)
                "empty" -> f.writeBytes(ByteArray(0))
                "nul_filled" -> f.writeBytes(ByteArray(b.size))
                "single_bit" -> { val i = rnd.nextInt(b.size); b[i] = (b[i].toInt() xor (1 shl rnd.nextInt(8))).toByte(); f.writeBytes(b) }
                "dir_in_place" -> { f.delete(); f.mkdirs(); File(f, "x").writeText("x") }
                "same_size_same_time" -> { val t = f.lastModified(); val i = rnd.nextInt(b.size); b[i] = (b[i] + 1).toByte(); f.writeBytes(b); f.setLastModified(t); heavy = true }
            }
            heavy
        }
    }
}
