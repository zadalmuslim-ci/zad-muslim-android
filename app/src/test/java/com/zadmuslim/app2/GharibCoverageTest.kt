/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * قياس الغريب على المشحون الحقيقي: الباك + مصحف الأصول.
 *
 * الأرقام اللي بتتطبع هي اللي تتقال، ومفيش رقم منها مكتوب بالإيد:
 *  - `entries` / `seen` / `accepted` / `dropped`: شكل الملف اتقرأ ولا لأ.
 *  - `tokens` / `distinct` / `resolved` / `pct`: كام كلمة في المصحف لقيت معنى، وكام لأ.
 *  - `load_ms`: زمن أول قراءة كاملة (فك الباك + الفهرسة).
 *
 * الفشل هنا مش «الملف شكله غير متوقّع» بس: لو `accepted == 0` التست بيفشل، لأن ده معناه إن الشكل
 * اتغيّر أو الملف مش موجود — وساعتها الرقم المقيس الحقيقي هو صفر، والكود محتاج يتظبّط على الشكل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class GharibCoverageTest {

    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack()
        assertTrue("corpus pack missing: " + f.path, f.isFile)
        val r = zpk.ZpkReader.open(f)
        CorpusPath.manifest().takeIf { it.isFile }?.let {
            r.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII)))
        }
        // 2026-12-13: gap252.pack مش بيتشحن في الـAPK. التست بيقيس اللي بيتشحن: موجود → بيتقرا، مش موجود → null
        // وبيتسجّل سطر unmeasured بسبب مكتوب، بدل فشل بيقول «input missing» على حزمة عمرها ما وصلت المنتج.
        val gr = TestPaths.optionalAsset("gap252.pack")?.let { g ->
            zpk.ZpkReader.open(g).also { x ->
                TestPaths.refOrNull("gap252.manifest")?.takeIf { it.isFile }?.let {
                    x.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII)))
                }
            }
        }
        BookPack.reader = r
        BookPack.gapReader = gr
        // القارئ الحقيقي كان بيفضل مربوط بعد التست، فأي تست JVM بعديه (GharibTest) بيقرا باك حقيقي.
        // ده اللي وقّف الطاقم: قراءة حاوية ١٩ ميجا من جوه تست وحدة. بنرجّع المصدر زي ما كان.
        val savedSource = Gharib.source
        Gharib.source = { p -> BookPack.volumeJs(p) }
        try {
            block()
        } finally {
            Gharib.source = savedSource
            Gharib.forget()
            BookPack.reader = null
            BookPack.gapReader = null
            r.close()
            gr?.close()
        }
    }

    @Test fun measuresTheShippedGharibAgainstTheWholeQuran() = withPacks {
        Gharib.forget()
        val t0 = System.nanoTime()
        val entries = Gharib.load()
        val ms = (System.nanoTime() - t0) / 1_000_000
        val st = Gharib.stats()
        println("GHARIB_MEASURE file=" + Gharib.FILE + " root=" + st.root + " seen=" + st.seen +
            " accepted=" + st.accepted + " dropped=" + st.dropped + " load_ms=" + ms)
        assertTrue("the shipped file produced no entries: " + st.note, entries.isNotEmpty())

        val quran = zadcore.Quran.parse(TestPaths.asset("quran.js").readText())
        var tokens = 0
        var resolved = 0
        val distinct = HashSet<String>()
        val missing = ArrayList<String>(64)
        for (s in quran) for (v in s.verses) for (w in v.split(' ', '\n', '\u00A0', '\t')) {
            val word = AyahWords.clean(w)
            if (word.isEmpty()) continue
            tokens++
            distinct.add(word)
            if (Gharib.meaning(word) != null) resolved++
            else if (missing.size < 64) missing.add(word)
        }
        val pct = if (tokens == 0) 0.0 else 100.0 * resolved / tokens
        println("GHARIB_MEASURE tokens=" + tokens + " distinct=" + distinct.size +
            " resolved=" + resolved + " pct=" + String.format("%.2f", pct))
        println("GHARIB_MEASURE missing_sample=" + missing.joinToString(" · "))
        assertTrue("no quran tokens were read: " + tokens, tokens > 70_000)
    }
}
