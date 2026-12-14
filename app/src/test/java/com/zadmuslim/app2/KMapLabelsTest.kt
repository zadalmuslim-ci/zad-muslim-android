/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * أسماء الأماكن على الخريطة — **الزحمة بتتقاس بالعدد، والاسم ما بيتقصّش.**
 *
 * الخريطة كانت **٢٩ موضع بإحداثي و٨ مناطق بلا اسم واحد**. التستات بتقيس:
 *  - **سقف**: ≤ [KMapLabels.MAX_LABELS] عند كل تكبير.
 *  - **تغطية حبر ≤ ٦٪** من الشاشة — الرقم اللي اختار السقف.
 *  - **صفر تداخل** بين أي اسمين، و**صفر قصّ**.
 *  - **الإطار الحقيقي**: بنستخدم `fitView` نفسه اللي التطبيق بيستخدمه، مش إطار مخترع.
 */
class KMapLabelsTest {

    private val W = 360f
    private val H = 640f

    /** قياس نص حتمي: ٧px للحرف × ١٦px — رقم ثابت يتكرر، مش تقريب للعين. */
    private val fakeMeasure: (String) -> Pair<Float, Float> = { t -> (t.length * 7f) to 16f }

    private fun loadShipped() {
        if (Assets.places.isBlank()) {
            Assets.places = File("src/main/assets/places_all.js").readText()
            KPlaces.resetForTest()
        }
    }

    /** نفس إطار التطبيق: `fitView` على المواضع الحقيقية. */
    private fun fit(): Triple<Float, Float, Float> {
        loadShipped()
        val pts = KPlaces.onMap().map { it.lon to it.lat }
        return fitView(pts, W, H, 16f, 0.5f, KMAP_MAX_SCALE)
    }

    private fun clustersAt(scale: Float) =
        KClusters.group(KPlaces.onMap(), scale, W, H, 20f)

    private fun labelsAt(scale: Float, dx: Float = 0f, dy: Float = 0f) =
        KMapLabels.pick(clustersAt(scale), scale, W, H, dx, dy, fakeMeasure)

    // ——— إطار التطبيق الحقيقي ———

    @Test fun atTheRealFramingSomeNamesAppearAndNoneOverflow() {
        val (s, dx, dy) = fit()
        val labels = labelsAt(s, dx, dy)
        assertTrue("الخريطة بلا أسماء أصلًا", labels.isNotEmpty())
        assertTrue("${labels.size} > السقف ${KMapLabels.MAX_LABELS}", labels.size <= KMapLabels.MAX_LABELS)
        val ink = KMapLabels.inkRatio(labels, W, H)
        assertTrue("الحبر ${ink * 100}٪ > ٦٪", ink <= 0.06f)
    }

    /** الأهلية بتزيد مع التكبير — قاعدة العتبة، مستقلة عن الإطار. */
    @Test fun moreClustersBecomeEligibleAsYouZoom() {
        val counts = listOf(0.6f, 1.0f, 1.5f, 2.0f, 3.0f).map { sc ->
            clustersAt(sc).count { c -> c.places.any { sc >= KMapLabels.labelScaleFor(it) } }
        }
        for (i in 1 until counts.size) {
            assertTrue("التكبير قلّل المؤهل: $counts", counts[i] >= counts[i - 1])
        }
        assertTrue("عند ٣× كلهم مؤهلين", counts.last() == clustersAt(3.0f).size)
    }

    /** والمرسوم فعلًا ما بينزلش عن اسم ولا بيزيد عن السقف — مع قصّ الإطار. */
    @Test fun drawnCountStaysInsideTheBounds() {
        val (base, dx, dy) = fit()
        for (m in listOf(1.0f, 1.3f, 1.7f, 2.2f, 3.0f)) {
            val n = labelsAt(base * m, dx * m, dy * m).size
            assertTrue("صفر أسماء عند ×$m", n >= 1)
            assertTrue("$n > السقف عند ×$m", n <= KMapLabels.MAX_LABELS)
        }
    }

    @Test fun noTwoLabelsOverlapAndNothingIsTruncated() {
        loadShipped()
        val names = clustersAt(KMAP_MAX_SCALE).map { it.title }.toSet()
        val (base, dx, dy) = fit()
        for (m in listOf(1.0f, 1.7f, 3.0f)) {
            val labels = labelsAt(base * m, dx * m, dy * m)
            for (i in labels.indices) for (j in i + 1 until labels.size) {
                assertTrue(
                    "تداخل بين «${labels[i].text}» و«${labels[j].text}» عند ×$m",
                    !labels[i].overlaps(labels[j], 0f)
                )
            }
            for (l in labels) {
                assertTrue("«${l.text}» مش اسم من البيانات", l.text in names)
                assertTrue("فيه قصّ: ${l.text}", !l.text.contains("…") && !l.text.contains("..."))
                assertTrue("«${l.text}» بلا مصدر", l.source.isNotBlank())
            }
        }
    }

    @Test fun thePickIsDeterministic() {
        val (s, dx, dy) = fit()
        assertEquals("نفس المدخل ⇒ نفس الأسماء", labelsAt(s, dx, dy), labelsAt(s, dx, dy))
    }

    @Test fun aLabelOutsideTheViewportIsNotDrawn() {
        // إزاحة ترمي كل حاجة برّه الشاشة ⇒ صفر أسماء، مش أسماء متقصّة على الحرف الأول.
        val off = labelsAt(KMAP_MAX_SCALE, 1e6f, 0f)
        assertTrue("مفيش أسماء برّه الشاشة", off.isEmpty())
    }

    // ——— قاعدة الأولوية على بيانات مصطنعة (مش على أرقام المشحون) ———

    private fun synthetic(): List<KCluster> {
        fun pl(id: String, lat: Double, lon: Double, coord: String, scale: String = "") = KPlace(
            id = id, lat = lat, lon = lon, ayah = "2:1", src = "test:1",
            coord = coord, regionScale = scale,
        )
        return listOf(
            KCluster(listOf(pl("كبير", 24.0, -40.0, COORD_REGION, "كبير"))),
            KCluster(listOf(pl("صغير", 40.0, 0.0, COORD_REGION, "صغير"))),
            KCluster(listOf(pl("دبوس", 10.0, 40.0, COORD_POINT))),
        )
    }

    @Test fun zoomedOutShowsTheBigRegionOnly() {
        val one = KMapLabels.pick(synthetic(), 1.0f, W, H, 0f, 0f, fakeMeasure)
        assertEquals("عند ١× المنطقة الكبيرة بس: ${one.map { it.text }}", listOf("كبير"), one.map { it.text })
    }

    @Test fun regionsComeBeforePinsAndPinsLast() {
        val all = KMapLabels.pick(synthetic(), 3.0f, W, H, 0f, 0f, fakeMeasure).map { it.text }
        assertEquals("الترتيب: منطقة كبيرة ← منطقة ← دبوس", listOf("كبير", "صغير", "دبوس"), all)
    }
}
