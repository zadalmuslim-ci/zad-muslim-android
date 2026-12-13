/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * Which corpus pack the tests read.
 *
 * It must be the file the app actually ships: `Packs.CORPUS` = `zad_corpus.pack`. The earlier default pointed at
 * a local zadlib.pack from a different build, so thirteen content tests were green on a file that never reaches the
 * APK - a gate that measures the past, not the product. `-Dzad.corpus=<path>` still points them at another build of
 * the same content on purpose (proving a re-packed corpus), and that override is named in the result.
 */
object CorpusPath {
    /**
     * `ZAD_CORPUS` points straight at the pack the app ships (CI sets it). Without it we fall back to testdata,
     * which is where the reference copy lives on a dev machine. A set-but-missing ZAD_CORPUS is ignored on purpose:
     * the test then fails on the testdata path with the name it looked for, instead of on a stale env var.
     */
    private val envCorpus: String? = System.getenv("ZAD_CORPUS")?.takeIf { it.isNotBlank() && File(it).isFile }

    val SHIPPED: String get() = envCorpus ?: "testdata/zad_corpus.pack"

    private val override: String? = System.getProperty("zad.corpus")?.takeIf { it.isNotBlank() }

    /** The pack under test. Resolved per call: a missing pack fails the test that needed it, with the reason. */
    fun pack(): File = corpusPackOrFail(override, SHIPPED)

    fun manifest(): File = File(pack().path.replace(".pack", ".manifest"))

    /** True when the tests are reading the shipped file rather than an override build. */
    val isShipped: Boolean get() = override == null

    /**
     * A named reference pack (`books_20261206.pack`, `zad_corpus_2m_v2.pack`, …).
     *
     * One search order for every pack a test reads: `-Dzad.corpus` / `ZAD_CORPUS` (the file CI downloaded) →
     * `final_pack/` → `testdata/`. Before this, each test spelled its own path (`TestPaths.ref("<name>.pack")`),
     * which only resolves under `testdata/` — a folder CI does not have — so thirteen content tests failed with
     * "reference missing under testdata" on a tree that did hold a pack, under another name and another folder.
     */
    fun named(name: String): File? {
        val env = listOf(System.getProperty("zad.corpus"), System.getenv("ZAD_CORPUS"))
            .filterNotNull().filter { it.isNotBlank() }.map { File(it) }
        val cands = buildList {
            env.filter { it.name == name }.forEach { add(it) }
            add(File("final_pack", name)); add(File("testdata", name))
            var d = File("").absoluteFile
            repeat(4) { add(File(d, "final_pack/$name")); add(File(d, "testdata/$name")); d = d.parentFile ?: d }
        }
        return cands.firstOrNull { it.isFile }
    }
}

/**
 * Resolve the pack under test, or fail with the reason. This used to be a `val` initialised with `require`, which
 * threw during class init: the first test got ExceptionInInitializerError and every later test that touched
 * [CorpusPath] got NoClassDefFoundError instead of the real reason. A missing pack must read as an unmeasured test
 * failure in the test that needed it, never as a broken object.
 */
fun corpusPackOrFail(override: String?, shipped: String): File {
    val f = File(override ?: shipped)
    if (!f.isFile) throw IllegalStateException("pack غير موجود - تست غير مقيَّم: ${f.path} (shipped file is $shipped)")
    return f
}
