/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «الفحص الشامل» ٣٠ دورة على الـJVM: بيقيس **الزمن الحقيقي** والأرقام الأربعة، وبيقول إيه اللي بيمنع
 * الفحص في بيئة من غير جهاز.
 *
 * **ليه التست دي:** السؤال كان «إيه اللي بيمنع الـ٣٠ دورة في Robolectric؟». الإجابة مش رأي:
 * المحرك بيتنادى فعلًا في التستات الموجودة (`SelfCheck.run(1, …)` في `SelfCheckButtonsTest`)،
 * واللي ناقص هو **قياس**: كام دورة بتخلص، في كام مللي، وكام فحص بيفشل هنا واسمه إيه.
 *
 * **اللي بتأكده (ثابت في أي بيئة):** ٣٠ دورة بتخلص كلها · `onCycle` بيتنادى ٣٠ مرة · فيه فحوص اتعملت ·
 * والجملة اللي المستخدم بيشوفها فيها الأربعة أرقام.
 *
 * **اللي بتطبعه ومش بتأكده (لأنه بيتغيّر بالبيئة):** الزمن · عدد الفحوص · عدد اللي فشل · أسماء الفشل.
 * الفشل هنا **نتيجة**، مش عطل: فحص التوقيع والحزم والحماية بيسألوا أندرويد، والـJVM مش جهاز.
 * اللي مش مسموح هو إننا نسكت عنه: الأسماء بتتطبع في اللوج.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelfCheck30CyclesJvmTest {
    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    /** استنى حالة لحد مدة، وبلاش تعلّق: اللي ماوصلش بيتطبع، مش بيتخفي. */
    private fun waitFor(limitMs: Int, cond: () -> Boolean): Boolean {
        var waited = 0
        while (waited < limitMs) {
            if (runCatching(cond).getOrDefault(false)) return true
            Thread.sleep(100); waited += 100
        }
        return runCatching(cond).getOrDefault(false)
    }

    @Test fun thirtyCyclesCompleteInTheJvmAndReportFourNumbers() {
        val app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        CorpusImport.skipped = true

        val dataReady = waitFor(30_000) { Data.ready.value || Data.loadFailed.value } && Data.ready.value
        val packsReady = waitFor(10_000) { Packs.ready }

        val cycles = ArrayList<Int>()
        val repairs = ArrayList<String>()
        val t0 = System.nanoTime()
        // لو المحرك وقع، السطر بيتطبع وبعدها الاستثناء بيكمل: سطر غايب من الـXML مش دليل نجاح.
        val ran = runCatching {
            SelfCheck.run(30, app, SelfCheck.Hooks(
                onCycle = { c -> cycles.add(c) },
                onRepair = { n, _ -> repairs.add(n) },
            ))
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        val r = ran.getOrElse {
            println("SELFCHECK_30 error=" + it.javaClass.simpleName + ": " + (it.message ?: "") + " ms=" + ms + " cycles_seen=" + cycles.size)
            throw it
        }

        val perSecond = if (ms > 0) "%.2f".format(r.done * 1000.0 / ms) else "N/A"
        println(
            "SELFCHECK_30 data_ready=" + dataReady + " packs_ready=" + packsReady +
                " cycles=" + r.done + "/" + r.cycles + " checks=" + r.checks +
                " failed=" + r.failed + " content_failed=" + r.contentFailed +
                " env=" + r.envChecks + " self=" + r.selfChecks +
                " repaired=" + r.repaired + " ms=" + ms + " cycles_per_s=" + perSecond,
        )
        // الجملة اللي المستخدم بيشوفها، من نتيجة محرك حقيقية مش من كائن مصنوع.
        println("SELFCHECK_30_VERDICT " + SelfCheckVerdict.line(r))
        // أسماء اللي فشل، مرتّبة بالتكرار: دي اللي بتقول إيه اللي بيمنع الفحص في الـJVM.
        val top = r.failedByName.entries.sortedByDescending { it.value }.take(8)
            .joinToString(" · ") { it.key + "×" + it.value }
        println("SELFCHECK_30_FAILED " + (top.ifEmpty { "لا شيء" }))
        println("SELFCHECK_30_REPAIRED " + (repairs.distinct().take(8).joinToString(" · ").ifEmpty { "لا شيء" }))

        assertEquals("الدورات الـ٣٠ ماخلصوش", 30, r.done)
        assertEquals("onCycle ما اتناداش ٣٠ مرة", 30, cycles.size)
        assertTrue("مفيش ولا فحص اتعمل", r.checks > 0)
        val line = SelfCheckVerdict.line(r)
        for (n in listOf(r.cycles, r.passedCycles, r.repaired, r.failed)) {
            assertTrue("الرقم " + n + " مش في جملة المستخدم: " + line, line.contains(ar(n)))
        }
    }
}
