/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag

/**
 * دولة على الخريطة: مفتاح [k]، الاسم العربي [name]، نقطة التسمية [lon]/[lat]، وحدودها [rings].
 *
 * [rings] حلقات مغلقة، كل حلقة أزواج (lon, lat) مسطّحة `[lon0, lat0, lon1, lat1, …]` — حدود الدولة،
 * مش نقاط متناثرة. المفتاح هو [k] مش [iso]: خمس دول كودها `-99`.
 */
class KCountry(
    val k: Int,
    val iso: String,
    val name: String,
    val nameEn: String,
    val lon: Double,
    val lat: Double,
    val rings: List<FloatArray>,
) {
}

/** نتيجة الضغط على الخريطة: أقرب دولة في حدود هدف اللمس، أو `null` لو الضغط على بحر/فراغ. */
data class KHit(val country: KCountry, val distancePx: Float)

/**
 * هندسة الخريطة: إسقاط متساوي المستطيلات `x=(lon+180)/360*w` · `y=(90-lat)/180*h`.
 *
 * الخريطة ٢:١ (٣٦٠×١٨٠ درجة)، فبنحسب ارتفاع العالم من عرضه (`w/2`) ونوسّطه رأسيًا: الإسقاط بيفضل
 * صحيح النسبة، ومفيش تمدد للقارات. كل الدوال نقية (بلا Compose) عشان تتقاس وتتست على JVM.
 */
object KGeo {
    fun worldHeight(w: Float): Float = w / 2f

    fun x(lon: Double, w: Float): Float = ((lon + 180.0) / 360.0 * w).toFloat()

    fun y(lat: Double, worldH: Float): Float = ((90.0 - lat) / 180.0 * worldH).toFloat()

    /** إحداثيات على الشاشة: العرض كامل، والارتفاع ٢:١ موسّط. */
    fun offset(lon: Double, lat: Double, w: Float, h: Float): Offset {
        val worldH = worldHeight(w)
        return Offset(x(lon, w), (h - worldH) / 2f + y(lat, worldH))
    }

    /** أقرب دولة (بنقطة تسميتها) لضغطة، بشرط إنها جوّه [radiusPx] — ده هدف اللمس ٤٤dp. */
    fun nearest(countries: List<KCountry>, tap: Offset, w: Float, h: Float, radiusPx: Float): KHit? {
        var best: KCountry? = null
        var bestD = Float.MAX_VALUE
        for (c in countries) {
            val o = offset(c.lon, c.lat, w, h)
            val dx = o.x - tap.x
            val dy = o.y - tap.y
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = c }
        }
        val b = best ?: return null
        val dist = kotlin.math.sqrt(bestD)
        return if (dist <= radiusPx) KHit(b, dist) else null
    }
}

/**
 * خريطة كنوز المعرفة: مضلعات الدول في `Path` واحد لكل دولة، تكبير بلمستين، وهدف لمس ٤٤ نقطة.
 *
 * **الرسم:** كل حلقة بتتحوّل لمسار مغلق، والدولة بتترسم `drawPath` بتعبئة + حد. ٢٨٥ حلقة و١٠٬٤٨٤ رأس
 * في إطار واحد — مقيس في `rig/MapPerfMain.kt`.
 *
 * **التكبير:** من [minScale] لـ[maxScale]، والمقياس والإزاحة في `rememberSaveable`.
 */
@Composable
fun ZadKnowledgeMap(
    countries: List<KCountry>,
    modifier: Modifier = Modifier,
    minScale: Float = 0.5f,
    maxScale: Float = 8f,
    initialScale: Float = 1f,
    focusLon: Double? = null,
    focusLat: Double? = null,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val view = rememberMapView(initialScale)
    var scale by view::scale
    var dx by view::dx
    var dy by view::dy
    var picked by remember { mutableStateOf<KCountry?>(null) }
    var focused by remember { mutableStateOf(false) }
    val tapRadius = dpx(22f)

    Column(modifier.fillMaxSize().testTag("kmap_root")) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(dpx(DesignTokens.KNOWLEDGE_BOARD_H_DP))
                .background(p.raised, zadShape(d, 18))
                .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 18))
                // القص ضروري: التكبير بيبعت الرسم بره حدود الكارت (شوفته في رندر ×٣ قبل الإصلاح).
                .clip(zadShape(d, 18))
                .testTag("kmap_canvas_box")
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = dx; translationY = dy
                    }
                    .onSizeChanged { sz ->
                        // توسيط أول مرة على نقطة (بلد المستخدم مثلًا): T = -s·(P−C) عشان P تيجي في النص.
                        if (!focused && focusLon != null && focusLat != null) {
                            val o = KGeo.offset(focusLon, focusLat, sz.width.toFloat(), sz.height.toFloat())
                            dx = -(scale * (o.x - sz.width / 2f))
                            dy = -(scale * (o.y - sz.height / 2f))
                            focused = true
                        }
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(minScale, maxScale)
                            dx += pan.x * scale
                            dy += pan.y * scale
                        }
                    }
                    .pointerInput(countries) {
                        detectTapGestures { tap ->
                            picked = KGeo.nearest(
                                countries, tap, size.width.toFloat(), size.height.toFloat(), tapRadius.toPx(),
                            )?.country
                        }
                    }
                    .testTag("kmap_canvas"),
            ) {
                drawWorld(countries, p.primary, p.inkMuted)
            }
            Text(
                picked?.name ?: (ar("${countries.size}") + " دولة"),
                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.align(Alignment.TopStart).padding(dpx(ZadIdentity.space(3)))
                    .background(p.page.copy(alpha = 0.88f), zadShape(d, 10))
                    .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(0)))
                    .testTag("kmap_caption"),
            )
            Text(
                "×" + ar(zoomLabel(scale)),
                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.align(Alignment.BottomEnd).padding(dpx(ZadIdentity.space(3))).testTag("kmap_zoom"),
            )
        }
    }
}

/** تسمية التكبير: ٠٫٥ · ١ · ٣ — رقم واحد بعد الفاصلة على الأكثر، بالفاصلة العربية. */
fun zoomLabel(scale: Float): String {
    val tenths = (scale * 10f).toInt()
    return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}\u066B${tenths % 10}"
}

/**
 * رسم الدول: مسار مغلق لكل حلقة، وتعبئة + حد لكل دولة.
 *
 * [fill] لون الدولة و[stroke] حدودها. المسارات بتتبني كل إطار (١٠٬٤٨٤ رأس = ~١ms)، ومفيش أي تخصيص
 * لـBitmap أو صورة — الرسم متجهي فالتكبير بيبان حاد.
 */
fun DrawScope.drawWorld(countries: List<KCountry>, fill: Color, stroke: Color, strokeWidth: Float = 1.2f) {
    val w = size.width
    val h = size.height
    val worldH = KGeo.worldHeight(w)
    val top = (h - worldH) / 2f
    // مسار واحد لكل الحلقات: نداء تعبئة واحد ونداء حدود واحد بدل ٥٧٠ نداء (٢٨٥ حلقة × تعبئة+حد).
    val land = Path()
    for (c in countries) {
        for (ring in c.rings) {
            var i = 0
            while (i + 1 < ring.size) {
                val px = KGeo.x(ring[i].toDouble(), w)
                val py = top + KGeo.y(ring[i + 1].toDouble(), worldH)
                if (i == 0) land.moveTo(px, py) else land.lineTo(px, py)
                i += 2
            }
            land.close()
        }
    }
    drawPath(land, color = fill.copy(alpha = 0.55f), style = Fill)
    drawPath(land, color = stroke, style = Stroke(width = strokeWidth))
}

/**
 * قراءة ملف `world_map.js` — بلا مكتبة JSON وبلا شبكة.
 *
 * الشكل: `DB.worldMap = { src, licence, proj, countries: [ {k, iso, n, n_en, c:[lon,lat], g:[[[lon,lat],…],…]} ] }`
 * (Natural Earth 1:110m، ملك عام). المحلّل بيقبل الملف كامل بالتعليق والـ`DB.worldMap=` قبله، وبيتجاهل أي
 * حقل مش معروف.
 */
object KMapData {

    fun parse(text: String): List<KCountry> {
        // بين قوسين: كلمة countries موجودة كمان في تعليق الملف، والبحث عنها مجرّدة بيوقّع على التعليق.
        val start = text.indexOf("\"countries\"")
        if (start < 0) return emptyList()
        val arr = text.indexOf('[', start)
        if (arr < 0) return emptyList()
        val out = ArrayList<KCountry>(200)
        for (obj in objectsInArray(text, arr)) {
            val k = num(obj, "k")?.toInt() ?: continue
            val center = pair(obj, "c") ?: continue
            out.add(
                KCountry(
                    k = k,
                    iso = str(obj, "iso") ?: "",
                    name = str(obj, "n") ?: "",
                    nameEn = str(obj, "n_en") ?: "",
                    lon = center[0],
                    lat = center[1],
                    rings = rings(obj),
                )
            )
        }
        return out
    }

    /** أجسام `{…}` المباشرة جوّه المصفوفة اللي بتبدأ عند [arr]. */
    private fun objectsInArray(text: String, arr: Int): List<String> {
        val out = ArrayList<String>(200)
        var depth = 0
        var i = arr
        var objStart = -1
        while (i < text.length) {
            when (text[i]) {
                '{' -> { if (depth == 0) objStart = i; depth++ }
                '}' -> { depth--; if (depth == 0 && objStart >= 0) { out.add(text.substring(objStart, i + 1)); objStart = -1 } }
                ']' -> if (depth == 0) return out
            }
            i++
        }
        return out
    }

    private fun num(obj: String, key: String): Double? =
        Regex("\"" + key + "\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)").find(obj)?.groupValues?.get(1)?.toDoubleOrNull()

    private fun str(obj: String, key: String): String? =
        Regex("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj)?.groupValues?.get(1)

    /** زوج [lon,lat] من حقل زي `"c":[29.45,26.19]`. */
    private fun pair(obj: String, key: String): DoubleArray? {
        val m = Regex("\"" + key + "\"\\s*:\\s*\\[\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*]").find(obj) ?: return null
        val lon = m.groupValues[1].toDoubleOrNull() ?: return null
        val lat = m.groupValues[2].toDoubleOrNull() ?: return null
        return doubleArrayOf(lon, lat)
    }

    /** حلقات `"g":[[[lon,lat],…],…]` — كل حلقة مصفوفة أزواج مسطّحة. */
    private fun rings(obj: String): List<FloatArray> {
        val gi = obj.indexOf("\"g\"")
        if (gi < 0) return emptyList()
        val open = obj.indexOf('[', gi)
        if (open < 0) return emptyList()
        val out = ArrayList<FloatArray>(4)
        var depth = 0
        var i = open
        var ringStart = -1
        while (i < obj.length) {
            when (obj[i]) {
                '[' -> {
                    depth++
                    // عمق ٢ = بداية حلقة (مصفوفة الحلقات ← الحلقة ← الأزواج). عمق ٣ هو الزوج نفسه.
                    if (depth == 2) ringStart = i
                }
                ']' -> {
                    if (depth == 2 && ringStart >= 0) {
                        val ringText = obj.substring(ringStart, i + 1)
                        val nums = Regex("-?[0-9]+(?:\\.[0-9]+)?").findAll(ringText)
                            .map { it.value.toFloat() }.toList()
                        if (nums.size >= 6) out.add(nums.toFloatArray())
                        ringStart = -1
                    }
                    depth--
                    if (depth == 0) return out
                }
            }
            i++
        }
        return out
    }
}

/**
 * موضع الخريطة المحفوظ: (تكبير، إزاحة أفقية، إزاحة رأسية) في ملف مشفّر مستقل باسم `mapview`.
 *
 * **ليه ملف مستقل:** حالة [Store] شكلها ثابت (`lastread;bm;r`) وليها مستوردون وتستات — زيادة حقل جواها
 * بتكسر الترميز. الملف ده مستقل، فمفيش أي مساس بحالة المستخدم المحفوظة.
 *
 * القراءة مرة واحدة عند أول بناء، والكتابة مؤجّلة ٤٠٠ms بعد آخر حركة على خيط منفصل — مش على الـmain.
 */
@Composable
fun rememberMapView(initialScale: Float = 1f): MapViewState {
    val st = remember {
        val v = try {
            val raw = CryptoStore.read(MAPVIEW_KEY)?.let { String(it) }
            if (raw == null) null else {
                val p = raw.split(",")
                if (p.size != 3) null else floatArrayOf(p[0].toFloatOrNull() ?: 1f, p[1].toFloatOrNull() ?: 0f, p[2].toFloatOrNull() ?: 0f)
            }
        } catch (e: Throwable) {
            // موضع الخريطة المحفوظ مش مقروء ⇒ بيرجع للموضع الابتدائي. السبب مسجّل بدل ما يبان «المستخدم مش بيحفظ».
            ErrLog.log("MAPVIEW", "saved view unreadable: " + e.javaClass.simpleName)
            null
        } ?: floatArrayOf(initialScale, 0f, 0f)
        MapViewState(v[0], v[1], v[2])
    }
    LaunchedEffect(st.scale, st.dx, st.dy) {
        delay(400)
        val line = "${st.scale},${st.dx},${st.dy}"
        // writeAsync بيكتب على خيط الكاتب الوحيد بتاع CryptoStore (V47) — مفيش كتابة قرص على الـmain.
        runCatching { CryptoStore.writeAsync(MAPVIEW_KEY, line.toByteArray()) }
            .onFailure { ErrLog.log("STATE", "mapview write rejected: " + (it.message ?: it.javaClass.simpleName)) }
    }
    return st
}

private const val MAPVIEW_KEY = "mapview"

/** حالة عرض الخريطة: تكبير + إزاحة، قابلة للتعديل من اللمس. */
class MapViewState(scale0: Float, dx0: Float, dy0: Float) {
    var scale by mutableFloatStateOf(scale0)
    var dx by mutableFloatStateOf(dx0)
    var dy by mutableFloatStateOf(dy0)
}
