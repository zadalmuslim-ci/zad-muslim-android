/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize

/**
 * خريطة العالم بثلاث طبقات تفصيل — **من Natural Earth**، مبسّطة ومقيسة في `tools/zmap/build_levels.py`.
 *
 * كل طبقة أصل لوحده في `assets/`: `world_z0_3.js` · `world_z4_6.js` · `world_z7_9.js`.
 * الطبقة بتتغيّر مع التكبير: أقصى تفصيل بيبان لما تقرّب، عشان ما نرسمش ١١٥ ألف رأس على شاشة مش شايفاها.
 *
 * **الأرقام المقيسة عند البناء** (سطح مكتب، `build_levels.py`):
 * - z0-3: ١٦٧ دولة · ٣٬٩٠٠ رأس · ٥٩ كيلو (gzip ٢٣ كيلو)
 * - z4-6: ١٩٥ دولة + ٢٦ محافظة · ٢١٬٢٦٤ رأس · ٤٢٥ كيلو (gzip ١٧٣ كيلو)
 * - z7-9: ٢٤٢ دولة + ٢٧ محافظة + ٥٧٠ حلقة بحيرة + ٩٣٧ خط نهر + ٧٬٣٤٢ مدينة
 *         · ١١٥٬٠٨٢ رأس · ٢٫١٦ ميجا (gzip ٨٧١ كيلو) · فك gzip ١٠٫٧ مللي · قراءة JSON ٢١٫٢ مللي
 *
 * **مفتاح الطوارئ [enableDetailLevel] = false:** بيشيل طبقة z7-9 (٢٫١٦ ميجا) ويقفل التكبير عند ٦٫٥.
 *
 * **الفرق بين الشاشتين — مقصود، ومتسجّل هنا عشان محدش يرجّعه:**
 * - **دي شاشة «خريطة العالم»:** بتفتح على **إطار العالم كله** (×١)، والطبقات بتفصّل مع التكبير
 *   (z0-3 لحد ٢٫٥ · z4-6 لحد ٨ · z7-9 فوق كده). شاشة اسمها خريطة العالم تفتح على محافظات مصر =
 *   اسم بيوعد بحاجة والشاشة بتسلّم غيرها، وطبقة z0-3 (٥٩ كيلو) عمرها ما كانت هتتعرض.
 * - **[ZadKnowledgeMap] في «بنك المعرفة»:** بتفضل على **قرار المالك ٢٠٢٦-١٢-١٢** («أول فتحة = إطار
 *   على كل الأماكن»). القرار ده **لسه ساري هناك**، وما اتلغاش — اتحدد نطاقه بس.
 */

/** طبقة واحدة: حدود الدول والمحافظات، ومياه (بحيرات/أنهار)، ومدن. */
class ZLevel(
    val name: String,
    /** أقصى تكبير بتُستخدم فيه الطبقة دي (شامل). */
    val upTo: Float,
    val countries: List<KCountry>,
    val govs: List<KCountry>,
    val lakes: List<FloatArray>,
    val rivers: List<FloatArray>,
    /** `[lon, lat, pop]` — نفس ترتيب [cityNames]. */
    val cities: List<FloatArray>,
    val cityNames: List<String>,
) {
    /**
     * عدد الرؤوس اللي بتترسم فعلًا في الطبقة — الرقم اللي بيتقارن بالبناء.
     * **بيتحسب من الحلقات نفسها** مش من عدّاد متخزّن، عشان ما يختلفش عن المرسوم.
     */
    val vertexCount: Int
        get() {
            var n = 0
            for (c in countries) for (r in c.rings) n += r.size / 2
            for (g in govs) for (r in g.rings) n += r.size / 2
            for (l in lakes) n += l.size / 2
            for (r in rivers) n += r.size / 2
            return n
        }

    val isEmpty: Boolean get() = countries.isEmpty() && govs.isEmpty()
}

const val ZWORLD_MIN_SCALE = 0.5f
const val ZWORLD_MAX_SCALE = 24f
/** التكبير المسموح لما الطبقة التفصيلية مقفولة. */
const val ZWORLD_CAP_SCALE = 6.5f
/** من التكبير ده وطالع المدن بتترسم نقط — ٧٬٣٤٢ نقطة تحت كده بتبقى غبار. */
const val ZWORLD_CITY_SCALE = 9f
const val ZWORLD_NAME_Z03 = "z0-3"
const val ZWORLD_NAME_Z46 = "z4-6"
const val ZWORLD_NAME_Z79 = "z7-9"

/**
 * قراءة طبقات العالم — **بلا مكتبة JSON** زي [KMapData]، بس بقارئ كامل بدل regex،
 * لأن الحلقات متداخلة على ٣ مستويات (كائن ← مصفوفة ← مصفوفة أرقام) والـregex ما بيمشّيهاش.
 */
object ZWorldData {

    fun parse(text: String, name: String, upTo: Float): ZLevel? {
        if (text.isBlank()) return null
        val root = ZJson(text).root() as? Map<*, *> ?: return null
        val countries = ArrayList<KCountry>()
        for (c in root["countries"] as? List<*> ?: emptyList<Any?>()) {
            val m = c as? Map<*, *> ?: continue
            val rings = ringsOf(m["rings"])
            if (rings.isEmpty()) continue
            val at = labelPoint(rings)
            countries.add(
                KCountry(
                    k = countries.size,
                    iso = m["iso"] as? String ?: "",
                    name = m["n"] as? String ?: "",
                    nameEn = "",
                    lon = at.first,
                    lat = at.second,
                    rings = rings,
                )
            )
        }
        val govs = ArrayList<KCountry>()
        for (g in root["govs"] as? List<*> ?: emptyList<Any?>()) {
            val m = g as? Map<*, *> ?: continue
            val rings = ringsOf(m["rings"])
            if (rings.isEmpty()) continue
            val at = labelPoint(rings)
            govs.add(
                KCountry(
                    k = govs.size,
                    iso = "",
                    name = m["n"] as? String ?: "",
                    nameEn = "",
                    lon = at.first,
                    lat = at.second,
                    rings = rings,
                )
            )
        }
        val lakes = flatArrays(root["lakes"])
        val rivers = flatArrays(root["rivers"])
        val cities = flatArrays(root["cities"])
        val names = (root["city_names"] as? List<*>)?.map { it as? String ?: "" } ?: emptyList()
        return ZLevel(name, upTo, countries, govs, lakes, rivers, cities, names)
    }

    private fun ringsOf(v: Any?): List<FloatArray> {
        val src = v as? List<*> ?: return emptyList()
        val out = ArrayList<FloatArray>(src.size)
        for (r in src) {
            val l = r as? List<*> ?: continue
            val a = FloatArray(l.size) { (l[it] as? Double)?.toFloat() ?: 0f }
            if (a.size >= 6) out.add(a)
        }
        return out
    }

    private fun flatArrays(v: Any?): List<FloatArray> {
        val src = v as? List<*> ?: return emptyList()
        val out = ArrayList<FloatArray>(src.size)
        for (r in src) {
            val l = r as? List<*> ?: continue
            val a = FloatArray(l.size) { (l[it] as? Double)?.toFloat() ?: 0f }
            if (a.size >= 2) out.add(a)
        }
        return out
    }

    /** نقطة التسمية: أول رأس في أكبر حلقة — مش مركز محسوب، عشان ما نخترعش مركزًا. */
    private fun labelPoint(rings: List<FloatArray>): Pair<Double, Double> {
        val big = rings.maxByOrNull { it.size } ?: return 0.0 to 0.0
        return big[0].toDouble() to big[1].toDouble()
    }
}

/**
 * قارئ JSON صغير: كائنات ومصفوفات وأرقام ونصوص بلا مكتبات.
 *
 * بيقبل أي بادئة قبل أول `{` (الملفات شكلها `window.WORLD_Z0_3={…};`).
 * **اللي مش مدعوم:** ما فيش — الملفات دي مولّدة عندنا ومفيش فيها NaN ولا تعليقات.
 */
private class ZJson(private val s: String) {
    private var i = 0

    fun root(): Any? {
        val open = s.indexOf('{')
        if (open < 0) return null
        i = open
        return value()
    }

    private fun ws() { while (i < s.length && s[i] <= ' ') i++ }

    private fun value(): Any? {
        ws()
        if (i >= s.length) return null
        return when (s[i]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> str()
            't' -> { i += 4; true }
            'f' -> { i += 5; false }
            'n' -> { i += 4; null }
            else -> num()
        }
    }

    private fun obj(): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        i++
        ws()
        if (i < s.length && s[i] == '}') { i++; return m }
        while (i < s.length) {
            ws()
            val k = str()
            ws()
            if (i < s.length && s[i] == ':') i++
            m[k] = value()
            ws()
            if (i < s.length && s[i] == ',') { i++; continue }
            if (i < s.length && s[i] == '}') { i++; break }
            break
        }
        return m
    }

    private fun arr(): List<Any?> {
        val l = ArrayList<Any?>()
        i++
        ws()
        if (i < s.length && s[i] == ']') { i++; return l }
        while (i < s.length) {
            l.add(value())
            ws()
            if (i < s.length && s[i] == ',') { i++; continue }
            if (i < s.length && s[i] == ']') { i++; break }
            break
        }
        return l
    }

    private fun str(): String {
        val sb = StringBuilder()
        if (i < s.length && s[i] == '"') i++
        while (i < s.length) {
            val c = s[i]
            if (c == '"') { i++; break }
            if (c == '\\' && i + 1 < s.length) {
                i++
                when (val e = s[i]) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    'u' -> {
                        if (i + 4 < s.length) {
                            val code = s.substring(i + 1, i + 5).toIntOrNull(16)
                            if (code != null) { sb.append(code.toChar()); i += 4 }
                        }
                    }
                    else -> sb.append(e)
                }
                i++
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun num(): Double {
        val st = i
        while (i < s.length && (s[i].isDigit() || s[i] == '-' || s[i] == '+' || s[i] == '.' || s[i] == 'e' || s[i] == 'E')) i++
        return s.substring(st, i).toDoubleOrNull() ?: 0.0
    }
}

/** مخزن نص الطبقات — بيتقرا مرة واحدة عند أول استخدام، مش على كل فتحة. */
private object ZWorldText {
    @Volatile var z03: String? = null
    @Volatile var z46: String? = null
    @Volatile var z79: String? = null
}

var Assets.worldZ03: String
    get() = ZWorldText.z03 ?: synchronized(ZWorldText) {
        ZWorldText.z03 ?: (DataStore.txtG("world_z0_3.js") ?: "").also { ZWorldText.z03 = it }
    }
    set(v) { ZWorldText.z03 = v }
var Assets.worldZ46: String
    get() = ZWorldText.z46 ?: synchronized(ZWorldText) {
        ZWorldText.z46 ?: (DataStore.txtG("world_z4_6.js") ?: "").also { ZWorldText.z46 = it }
    }
    set(v) { ZWorldText.z46 = v }
var Assets.worldZ79: String
    get() = ZWorldText.z79 ?: synchronized(ZWorldText) {
        ZWorldText.z79 ?: (DataStore.txtG("world_z7_9.js") ?: "").also { ZWorldText.z79 = it }
    }
    set(v) { ZWorldText.z79 = v }

object ZWorld {

    /** للاختبارات: طبقة جاهزة بدل قراءة الأصل. */
    @Volatile var override: MutableMap<String, ZLevel>? = null

    @Volatile private var cache: MutableMap<String, ZLevel> = java.util.concurrent.ConcurrentHashMap()

    fun reset() { cache = java.util.concurrent.ConcurrentHashMap(); override = null }

    /** اسم الطبقة المناسبة للتكبير. **قرار الاسم رخيص** — مش محتاج قراءة أي أصل. */
    fun nameFor(scale: Float, detail: Boolean): String = when {
        scale <= 2.5f -> ZWORLD_NAME_Z03
        !detail -> ZWORLD_NAME_Z46
        scale <= 8f -> ZWORLD_NAME_Z46
        else -> ZWORLD_NAME_Z79
    }

    private fun textOf(name: String): String = when (name) {
        ZWORLD_NAME_Z03 -> Assets.worldZ03
        ZWORLD_NAME_Z46 -> Assets.worldZ46
        else -> Assets.worldZ79
    }

    /**
     * طبقة واحدة بالاسم، بتتقرا **عند أول احتياج ليها بس**: z0-3 (٥٩ كيلو) عند أول فتحة،
     * z4-6 (٤٣١ كيلو) عند تكبير ٢٫٥، وz7-9 (٢٫١٩ ميجا) عند تكبير ٨.
     * **`null` يعني الملف مش موجود أو فاضي** — الشاشة بتقولها بالنص، مش بترسم خريطة فاضية.
     */
    fun level(name: String): ZLevel? {
        override?.get(name)?.let { return it }
        cache[name]?.let { return it }
        val text = textOf(name)
        if (text.isBlank()) return null
        val up = when (name) {
            ZWORLD_NAME_Z03 -> 2.5f
            ZWORLD_NAME_Z46 -> 8f
            else -> Float.MAX_VALUE
        }
        val l = ZWorldData.parse(text, name, up) ?: return null
        cache[name] = l
        return l
    }

    /** الطبقة الحالية للتكبير — `null` لو أصلها ناقص. */
    fun pick(scale: Float, detail: Boolean): ZLevel? = level(nameFor(scale, detail))

    /** اختيار طبقة من قايمة جاهزة — للتست ولأي شاشة بتمرّر طبقاتها. */
    fun pick(levels: List<ZLevel>, scale: Float, detail: Boolean): ZLevel? {
        if (levels.isEmpty()) return null
        val use = if (detail) levels else levels.filter { it.name != ZWORLD_NAME_Z79 }
        val list = use.ifEmpty { levels.filter { it.name == ZWORLD_NAME_Z03 }.ifEmpty { levels.take(1) } }
        for (l in list) if (scale <= l.upTo) return l
        return list.last()
    }
}

/** سطر اللافتة: أرقام الطبقة المعروضة نفسها — مش أرقام مكتوبة في الكود. */
fun zLevelCaption(l: ZLevel?): String {
    if (l == null || l.isEmpty) return "خريطة العالم — ملفات الطبقات مش موجودة"
    val parts = ArrayList<String>(4)
    if (l.govs.isNotEmpty()) parts.add(ar(l.govs.size) + " محافظة")
    if (l.lakes.isNotEmpty()) parts.add(ar(l.lakes.size) + " بحيرة")
    if (l.rivers.isNotEmpty()) parts.add(ar(l.rivers.size) + " نهر")
    if (l.cities.isNotEmpty()) parts.add(ar(l.cities.size) + " مدينة")
    return "خريطة العالم · " + l.name + " — " + parts.joinToString(" · ")
}

/** البحيرات بتتعبّى والأنهار بتترسم خط — الاثنين من نفس الحقل في الأصل، والشكل هو الفرق. */
fun DrawScope.drawWater(lakes: List<FloatArray>, rivers: List<FloatArray>, tint: Color, strokePx: Float) {
    val w = size.width
    val h = size.height
    for (ring in lakes) {
        if (ring.size < 6) continue
        val p = Path()
        var first = true
        var i = 0
        while (i + 1 < ring.size) {
            val o = KGeo.offset(ring[i].toDouble(), ring[i + 1].toDouble(), w, h)
            if (first) { p.moveTo(o.x, o.y); first = false } else p.lineTo(o.x, o.y)
            i += 2
        }
        p.close()
        drawPath(p, tint)
    }
    for (line in rivers) {
        if (line.size < 4) continue
        val p = Path()
        var first = true
        var i = 0
        while (i + 1 < line.size) {
            val o = KGeo.offset(line[i].toDouble(), line[i + 1].toDouble(), w, h)
            if (first) { p.moveTo(o.x, o.y); first = false } else p.lineTo(o.x, o.y)
            i += 2
        }
        drawPath(p, tint, style = Stroke(width = strokePx))
    }
}

/** نقط المدن — بترسم اللي جوّه الشاشة بس، والقص قبل الحساب مش بعده. */
fun DrawScope.drawCities(cities: List<FloatArray>, tint: Color, radiusPx: Float) {
    val w = size.width
    val h = size.height
    for (c in cities) {
        if (c.size < 2) continue
        val o = KGeo.offset(c[0].toDouble(), c[1].toDouble(), w, h)
        if (o.x < -radiusPx || o.y < -radiusPx || o.x > w + radiusPx || o.y > h + radiusPx) continue
        drawCircle(tint, radiusPx, o)
    }
}

/**
 * خريطة العالم بالطبقات: بتقرا الأصول مرة واحدة، بتختار الطبقة حسب التكبير، وبترسم عليها **نفس دبابيس**
 * شاشة الأماكن (من `places_all.js`) بنفس أدوات الخريطة الموجودة — مفيش نسخة تانية من منطق الدبوس.
 */
@Composable
fun ZadWorldMap(
    modifier: Modifier = Modifier,
    pins: List<KPlace> = KPlaces.pins(),
    regions: List<KPlace> = KPlaces.regions(),
    enableDetailLevel: Boolean = true,
    onPinClick: ((KPlace) -> Unit)? = null,
    minScale: Float = ZWORLD_MIN_SCALE,
    maxScale: Float = if (enableDetailLevel) ZWORLD_MAX_SCALE else ZWORLD_CAP_SCALE,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val view = rememberMapView(1f)
    var scale by view::scale
    var dx by view::dx
    var dy by view::dy
    var canvas by remember { mutableStateOf(IntSize.Zero) }
    var picked by remember { mutableStateOf<KPlace?>(null) }
    val density = LocalDensity.current
    val pinPx = with(density) { dpx(MapGeometry.PIN_DP).toPx() }
    val hitPx = with(density) { dpx(MapGeometry.HIT_DP).toPx() }
    val clusterPx = with(density) { dpx(KMAP_CLUSTER_DP).toPx() }
    val regionMinPx = with(density) { dpx(KMAP_REGION_MIN_R_DP).toPx() }
    val areaMarkPx = with(density) { dpx(KMAP_AREA_MARK_R_DP).toPx() }
    val cityPx = with(density) { dpx(KMAP_CITY_DOT_DP).toPx() }
    val measurer = rememberTextMeasurer()

    val level = remember(scale, enableDetailLevel) { ZWorld.pick(scale, enableDetailLevel) }
    val clusters = remember(scale, canvas, pins) {
        if (canvas.width == 0) emptyList()
        else KClusters.group(pins, scale, canvas.width.toFloat(), canvas.height.toFloat(), clusterPx)
    }
    val regionClusters = remember(regions) { KClusters.regionClusters(regions) }
    val countries = level?.countries ?: emptyList()
    val paths = remember(countries, canvas) {
        if (canvas.width == 0) emptyList()
        else buildWorldPaths(countries, canvas.width.toFloat(), canvas.height.toFloat())
    }
    val clustersNow = androidx.compose.runtime.rememberUpdatedState(clusters)

    Column(modifier.fillMaxSize().testTag("zworld_root")) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = dpx(KMAP_MIN_H_DP))
                .background(p.raised, zadShape(d, 18))
                .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 18))
                .clip(zadShape(d, 18))
                .testTag("zworld_box")
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = dx; translationY = dy
                    }
                    .onSizeChanged { sz ->
                        canvas = sz
                        if (view.restored || sz.width == 0) return@onSizeChanged
                        // **إطار العالم أولًا** (قرار main ٢٠٢٦-١٢-١٣): الشاشة اسمها «خريطة العالم»،
                        // فبتفتح على العالم كله (×١) والطبقات هي اللي بتفصّل مع التكبير.
                        // الإطار محسوب من أطراف الإسقاط نفسه (خط التاريخ وخط الاستواء) مش رقم مخترع.
                        val world = listOf(-180.0 to 90.0, 180.0 to -90.0)
                        val fit = fitView(
                            world, sz.width.toFloat(), sz.height.toFloat(),
                            with(density) { dpx(KMAP_FIT_PAD_DP).toPx() },
                            minScale, maxScale,
                        )
                        scale = fit.first; dx = fit.second; dy = fit.third
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(minScale, maxScale)
                            dx += pan.x * scale
                            dy += pan.y * scale
                        }
                    }
                    .pointerInput(level) {
                        detectTapGestures { tap ->
                            val act = resolveTap(
                                tap, clustersNow.value, regionClusters, countries,
                                size.width.toFloat(), size.height.toFloat(), scale, hitPx,
                                with(density) { dpx(MapGeometry.HIT_DP).toPx() },
                            )
                            when (act) {
                                is KTap.Place -> {
                                    picked = act.place
                                    onPinClick?.invoke(act.place)
                                }
                                is KTap.Zoom -> {
                                    picked = null
                                    scale = (scale * 2f).coerceIn(minScale, maxScale)
                                    val o = KGeo.offset(
                                        act.cluster.lon, act.cluster.lat,
                                        size.width.toFloat(), size.height.toFloat(),
                                    )
                                    dx = -(scale * (o.x - size.width / 2f))
                                    dy = -(scale * (o.y - size.height / 2f))
                                }
                                else -> picked = null
                            }
                        }
                    }
                    .testTag("zworld_canvas"),
            ) {
                drawWorld(paths, p.raised, p.primary, p.border, with(density) { dpx(MapGeometry.WORLD_STROKE_DP).toPx() })
                level?.let { lv ->
                    if (lv.govs.isNotEmpty()) {
                        val gp = buildWorldPaths(lv.govs, size.width, size.height, minStepPx = 0.6f)
                        for (path in gp) drawPath(path, p.border, style = Stroke(width = with(density) { dpx(MapGeometry.WORLD_STROKE_DP).toPx() }))
                    }
                    drawWater(lv.lakes, lv.rivers, p.primary, with(density) { dpx(MapGeometry.WORLD_STROKE_DP).toPx() })
                    if (scale >= ZWORLD_CITY_SCALE && lv.cities.isNotEmpty()) {
                        drawCities(lv.cities, p.inkMuted, cityPx)
                    }
                }
                drawRegions(
                    regionClusters, p.primary, regionMinPx, areaMarkPx, scale,
                    with(density) { dpx(MapGeometry.REGION_STROKE_DP).toPx() }, p.page, measurer,
                )
                drawPlaces(
                    clusters, p.primary, p.page, pinPx, p.page, measurer,
                    with(density) { dpx(MapGeometry.PLACE_STROKE_DP).toPx() },
                )
            }
            Text(
                picked?.let { placeCardLine(it) } ?: zLevelCaption(level),
                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.align(Alignment.TopStart).padding(dpx(ZadIdentity.space(3)))
                    .background(p.page.copy(alpha = 0.88f), zadShape(d, 10))
                    .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(0)))
                    .testTag("zworld_caption"),
            )
            Text(
                "×" + ar(zoomLabel(scale)),
                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.align(Alignment.BottomEnd).padding(dpx(ZadIdentity.space(3)))
                    .testTag("zworld_zoom"),
            )
        }
    }
}
