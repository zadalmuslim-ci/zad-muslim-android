/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * بوابة محتوى الشاشات: مفيش شاشة في السجل تفتح على سطر الفشل.
 *
 * العيب اللي البوابة دي اتكتبت عشانه (مقيس ٢٠٢٦-١٢-١٠ على ffa958b):
 * `genDefs` بيبني ٦٠٦ شاشة من `GEN_ENTRIES`. ٥٠ منهم ليهم مسار في `LegacyRoutes.destinations`،
 * و٥٥٦ جسمهم الوحيد `ContentScreen(id)` اللي بيقرا `Snaps.map[id]` من `screens_snap.json`،
 * والملف مش مشحون في الـassets (مسجّل في `tools/PACK_ONLY.tsv` كـdynamic)، فكلهم بيطلعوا
 * `SnapReader.FALLBACK` = «تعذّر تحميل محتوى هذه الشاشة».
 *
 * القاعدة اللي البوابة بتفرضها: كل id في `GEN_ENTRIES` له مالك واحد من تلاتة —
 *   (١) شاشة مكتوبة باليد في `Screens.kt` (فمش داخل في genDefs أصلًا)،
 *   (٢) مسار في `LegacyRoutes.destinations` لشاشة حقيقية،
 *   (٣) نص حقيقي في اللقطة المشحونة.
 * أي id بره التلاتة = شاشة مكسورة، والبوابة بتفشل وبتطبع الأرقام والـids.
 *
 * **مفيش fixture هنا بقصد.** `ContentScreenTest.setUp` بيحط ٢٠ سطر تجريبي لكل شاشة لما الملف يغيب،
 * فاختباره بيبقى أخضر والتطبيق بيوري سطر الفشل. البوابة دي بتقرا الملف المشحون بس؛ غيابه معناه
 * غياب النص، مش سبب لاختراع بديل.
 *
 * Robolectric (JVM)، مش Compose: البوابة بتقيس نص الشاشة زي ما القارئ بيقراه، مش شكلها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ScreenContentGateTest {

    private val screensKt = java.io.File("src/main/java/com/zadmuslim/app2/Screens.kt")
    private val shippedSnap = java.io.File("src/main/assets/screens_snap.json")
    private val baseline = java.io.File("tools/SCREENS_BASELINE.tsv")
    private val removals = java.io.File("tools/SCREENS_REMOVED.tsv")

    /** نفس استخراج ContentScreenTest: الـids اللي شاشات اليد ماسكاها. */
    private val hand: Set<String> by lazy {
        // 2026-12-11: مع الشكل الجديد للتسجيل، وإلا الشاشات الموصوفة هتتعدّ مولّدة.
        val src = screensKt.readText()
        (src.split("ScreenDef(\"").drop(1).map { it.substringBefore("\"") } +
            Regex("SpecRegistry\\.of\\(\"([a-zA-Z0-9_]+)\"\\)").findAll(src).map { it.groupValues[1] }).toSet()
    }
    private val genIds: List<String> by lazy { GEN_ENTRIES.map { it.id } }
    private val generated: List<String> by lazy { genIds.filter { it !in hand } }
    private val routes: Map<String, String> get() = LegacyRoutes.destinations

    /** الـ٥٥٦ النهارده: جسمها الوحيد ContentScreen(id) — نفس شرط genDefs بالحرف. */
    private val snapshotBacked: List<String> by lazy { generated.filter { it !in routes } }

    @Before fun setUp() {
        // النص من الملف المشحون فقط. لو غاب، Snaps فاضية وكل شاشة لقطة بتفشل — وده المقاس الحقيقي.
        Snaps.raw = if (shippedSnap.isFile) shippedSnap.readText() else "{}"
    }

    private fun isDead(id: String): Boolean {
        val l = SnapReader.lines(id)
        return l.isEmpty() || (l.size == 1 && l[0] == SnapReader.FALLBACK)
    }

    /** الأرقام الخمسة في سطر واحد، عشان كل تشغيل يقول الحالة من غير ما حد يفتح الشجرة. */
    @Test fun registrySplitIsPrinted() {
        println(
            "GATE hand=${hand.size} gen=${generated.size} routed=${generated.size - snapshotBacked.size} " +
                "snap=${snapshotBacked.size} dead=${snapshotBacked.count { isDead(it) }} " +
                "snapAsset=${shippedSnap.isFile} total=${hand.size + generated.size}"
        )
    }

    /** البوابة نفسها: أي شاشة لقطة بتطلع سطر الفشل = فشل، بالـids. */
    @Test fun noRegisteredScreenOpensOnTheFailureLine() {
        val deadIds = snapshotBacked.filter { isDead(it) }
        assertTrue(
            "شاشات بتفتح على «${SnapReader.FALLBACK}» (${deadIds.size} من ${snapshotBacked.size}، " +
                "اللقطة المشحونة=${shippedSnap.isFile}): " + deadIds.take(60).joinToString(",") +
                (if (deadIds.size > 60) " …" else ""),
            deadIds.isEmpty()
        )
    }

    /** كل id في الجدول له مالك واحد بالظبط: مسار أو لقطة. مفيش id بيتوه ولا بيتحسب مرتين. */
    @Test fun everyGeneratedIdHasExactlyOneOwner() {
        val dup = genIds.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        assertTrue("ids مكررة في GEN_ENTRIES: $dup", dup.isEmpty())
        val routed = generated.count { it in routes }
        assertTrue(
            "genDefs=${generated.size} لازم يساوي routed=$routed + snap=${snapshotBacked.size}",
            routed + snapshotBacked.size == generated.size
        )
        val routeKeysOutsideTable = routes.keys.filter { it !in genIds.toSet() }
        assertTrue("مسارات لـids مش في GEN_ENTRIES: $routeKeysOutsideTable", routeKeysOutsideTable.isEmpty())
    }

    /**
     * مفيش إزالة صامتة: كل id كان في الجدول يوم ٢٠٢٦-١٢-١٠ واختفى، لازم يكون له سطر بسبب في
     * `tools/SCREENS_REMOVED.tsv`. البوابة بتقرا الـbaseline من الشجرة، فحذف سطر منها بيبان هنا.
     */
    @Test fun noScreenWasDroppedSilently() {
        if (!baseline.isFile) return
        val known = baseline.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.substringBefore('\t').trim() }.filter { it.isNotEmpty() }.toSet()
        val declared = if (removals.isFile) {
            removals.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
                .associate { it.substringBefore('\t').trim() to it.substringAfter('\t', "").trim() }
        } else emptyMap()
        val gone = known - genIds.toSet()
        val silent = gone.filter { declared[it].isNullOrBlank() }
        assertTrue("ids اتشالت من GEN_ENTRIES بلا سبب في tools/SCREENS_REMOVED.tsv: " + silent.take(60).joinToString(","), silent.isEmpty())
        val stale = declared.keys.filter { it !in gone }
        assertTrue("سطور إزالة لشاشات لسه موجودة (أو مش في الـbaseline): " + stale.take(60).joinToString(","), stale.isEmpty())
        println("GATE removed=${gone.size} declared=${declared.size} baseline=${known.size}")
    }
}
