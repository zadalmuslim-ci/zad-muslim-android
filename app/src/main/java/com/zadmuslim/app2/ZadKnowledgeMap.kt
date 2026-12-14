/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText

/**
 * **هندسة رسم الخريطة — مش مسافات.** الأرقام دي سماكة خط وحدود ونصف قطر دبوس ومقاس مفتاح.
 * لو دخلت `SPACE` أو `CARD_PAD` يتغيّر شكل الخريطة. القيم **بالحرف** زي ما كانت: الرقم طلع من
 * سطر النداء لاسم واحد، وصفر بكسل اتغيّر.
 */
// 2026-12-13: كانت private — وZadWorldMap.kt بيستخدمها (٤ مواضع) ⇒ «Cannot access object MapGeometry:
// it is private in file». الملفين في نفس الحزمة، فـinternal هو الظاهر الصح.
internal object MapGeometry {
    const val PIN_DP = 4f
    const val HIT_DP = 22f
    const val WORLD_STROKE_DP = 0.8f
    const val REGION_STROKE_DP = 1.5f
    const val PLACE_STROKE_DP = 2f
    const val LEGEND_DP = 24f
}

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
    maxScale: Float = KMAP_MAX_SCALE,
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
    var pickedPlace by remember { mutableStateOf<KPlace?>(null) }
    // 2026-12-12 (قرار المالك): **شاشة واحدة بلا زرار طبقات** — كل الأماكن ظاهرة من أول فتحة.
    // الأسماء اللي جوّه مكان (`parent`) بترث إحداثي الأب واسمه، فبتترسم معاه علامة واحدة.
    // `pins()` بتحل الأسماء اللي جوّه مكان لأبيهم؛ `regions()` بتشيل أي منطقة بلا إحداثي (مستحيل تترسم).
    val mapPlaces = remember { KPlaces.pins() + KPlaces.regions() }
    val pinPlaces = remember(mapPlaces) { mapPlaces.filter { it.coord != COORD_REGION } }
    // **دايرة لكل نقطة، مش لكل اسم:** الطور + أسماؤه السبعة على نقطة واحدة = دايرة واحدة.
    val regionClusters = remember(mapPlaces) {
        KClusters.regionClusters(mapPlaces.filter { it.coord == COORD_REGION })
    }
    val regionPlaces = remember(regionClusters) { regionClusters.flatMap { it.places } }
    // نصف قطر الدبوس ٤dp مرئيًا، **بالبكسل** عشان يتحسب مرة واحدة ويستخدم في الرسم واللمس.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pinPx = with(density) { dpx(MapGeometry.PIN_DP).toPx() }
    // هدف اللمس ٤٤dp (TOUCH_TARGET_DP) — دبوس ١٦dp كان صعب يتضغط وكسر A2.
    val hitPx = with(density) { dpx(MapGeometry.HIT_DP).toPx() }
    // أي دبوسين أقرب من [KMAP_CLUSTER_DP] على الشاشة = علامة واحدة فيها العدد.
    // **مسافة التجميع مش مساحة اللمس:** اللمس [hitPx] = ٤٤dp، والتجميع ١٤dp.
    val clusterPx = with(density) { dpx(KMAP_CLUSTER_DP).toPx() }
    val regionMinPx = with(density) { dpx(KMAP_REGION_MIN_R_DP).toPx() }
    val areaMarkPx = with(density) { dpx(KMAP_AREA_MARK_R_DP).toPx() }
    // قايمة أسماء المكان الواحد (مكة ٩ أسماء · القدس+الأقصى) — sheet جوّه الخريطة، مش شاشة.
    var groupPick by remember { mutableStateOf<KCluster?>(null) }
    var canvasSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val clusters = remember(scale, canvasSize, pinPlaces) {
        if (canvasSize.width == 0) emptyList()
        else KClusters.group(pinPlaces, scale, canvasSize.width.toFloat(), canvasSize.height.toFloat(), clusterPx)
    }
    // **باگ مقيس:** `pointerInput(countries)` بيتبني مرة واحدة، و`clusters` كان `val` محلي —
    // فاللمسة كانت بتقرا القايمة اللي اتلتقطت أول تركيب (ساعتها `canvasSize = Zero` ⇒ قايمة فاضية)،
    // يعني **الدبابيس ما كانتش بتتضغط أصلًا**. الحل: القيمة الحالية بتتقرا من `State`.
    val clustersNow = rememberUpdatedState(clusters)
    // المناطق اللي بلا دقة في البيانات بتترسم بأرضية الرؤية — بتتسجل مرة واحدة عشان تبقى معروفة.
    LaunchedEffect(Unit) {
        val noPrecision = regionsWithoutPrecision(regionPlaces)
        if (noPrecision.isNotEmpty()) {
            ErrLog.log("KMAP", "region without src_precision_deg (min radius): " + noPrecision.joinToString(","))
        }
    }
    // المسارات بتتبني مرة واحدة لكل مقاس كانفس — مش كل frame.
    val worldPaths = remember(countries, canvasSize) {
        if (canvasSize.width == 0) emptyList()
        else buildWorldPaths(countries, canvasSize.width.toFloat(), canvasSize.height.toFloat())
    }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    var focused by remember { mutableStateOf(false) }
    val tapRadius = dpx(MapGeometry.HIT_DP)

    Column(modifier.fillMaxSize().testTag("kmap_root")) {
        Box(
            // **weight مش ارتفاع ثابت:** المفتاح تحت الخريطة بياخد حيّز، ولو الخريطة اتسمرت على
            // KNOWLEDGE_BOARD_H_DP جوه بانل ٣٠٠dp المفتاح بيتقص عند تكبير الخط. وزن = الخريطة تاخد
            // اللي فاضل، فالمفتاح ظاهر دايمًا. (المنادي لازم يدّي ارتفاع محدود — دلوقتي ٣٠٠dp.)
            Modifier
                .fillMaxWidth()
                .weight(1f)
                // **حد أدنى ١٨٠dp:** لو الخط كبير والمفتاح كبر، الخريطة ما تنضغطش لشريحة.
                .heightIn(min = dpx(KMAP_MIN_H_DP))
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
                        canvasSize = sz
                        if (focused || sz.width == 0) return@onSizeChanged
                        // **طلب من شاشة الأماكن:** افتح على المكان ده مكبّر عليه، وبعدها فضّي الطلب.
                        val want = KMapFocus.take()
                        if (want != null) {
                            val target = mapPlaces.firstOrNull { (it.key.ifBlank { it.id }) == want }
                            if (target != null) {
                                scale = (maxScale / 2f).coerceIn(minScale, maxScale)
                                val o = KGeo.offset(target.lon, target.lat, sz.width.toFloat(), sz.height.toFloat())
                                dx = -(scale * (o.x - sz.width / 2f))
                                dy = -(scale * (o.y - sz.height / 2f))
                                focused = true
                                return@onSizeChanged
                            }
                        }
                        // **أول فتحة = إطار على كل الأماكن**، محسوب من البيانات مش رقم مخترع.
                        // ولو المستخدم حفظ موضعه قبل كده، موضعه هو اللي يغلب.
                        if (!view.restored && mapPlaces.isNotEmpty()) {
                            val fit = fitView(
                                mapPlaces.map { it.lon to it.lat },
                                sz.width.toFloat(), sz.height.toFloat(),
                                with(density) { dpx(KMAP_FIT_PAD_DP).toPx() },
                                minScale, maxScale,
                            )
                            scale = fit.first; dx = fit.second; dy = fit.third
                            focused = true
                        } else if (focusLon != null && focusLat != null) {
                            // توسيط على نقطة محددة: T = -s·(P−C) عشان P تيجي في النص.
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
                            // الدبوس أولًا: هو الهدف الأدق، والضغطة عليه مش ضغطة على الدولة اللي تحته.
                            // الدبوس/المجموعة أولًا: الهدف الأدق، والضغطة عليه مش ضغطة على الدولة تحته.
                            val act = resolveTap(
                                tap, clustersNow.value, regionClusters, countries,
                                size.width.toFloat(), size.height.toFloat(), scale, hitPx, tapRadius.toPx(),
                            )
                            when (act) {
                                // **أسماء لنفس المكان** (مكة ٩ · القدس+الأقصى ٢): بتفتح القايمة.
                                is KTap.Group -> { groupPick = act.cluster; pickedPlace = null; picked = null }
                                // **أماكن متباعدة** قرّبت من بعض: الدوس بيقرّب عليها.
                                is KTap.Zoom -> {
                                    groupPick = null; pickedPlace = null; picked = null
                                    scale = (scale * 2f).coerceIn(minScale, maxScale)
                                    val o = KGeo.offset(act.cluster.lon, act.cluster.lat, size.width.toFloat(), size.height.toFloat())
                                    dx = -(scale * (o.x - size.width / 2f))
                                    dy = -(scale * (o.y - size.height / 2f))
                                }
                                is KTap.Place -> { groupPick = null; pickedPlace = act.place; picked = null }
                                is KTap.Country -> { groupPick = null; pickedPlace = null; picked = act.country }
                                KTap.None -> { groupPick = null; pickedPlace = null; picked = null }
                            }
                        }
                    }
                    .testTag("kmap_canvas"),
            ) {
                drawWorld(worldPaths, p.raised, p.primary, p.border, with(density) { dpx(MapGeometry.WORLD_STROKE_DP).toPx() })
                // الدايرات تحت الدبابيس: المناطق مساحة، والدبوس نقطة فوقها.
                drawRegions(
                    regionClusters, p.primary, regionMinPx, areaMarkPx, scale,
                    with(density) { dpx(MapGeometry.REGION_STROKE_DP).toPx() }, p.page, measurer,
                )
                // 2026-12-12: الدبابيس فوق الحدود — قبل كده الشاشة كانت بترسم دول بس، والـ١١ موضع
                // المتحقق مكانوا بيظهروا خالص (صفر drawCircle في الملف).
                drawPlaces(clusters, p.primary, p.page, pinPx, p.page, measurer, with(density) { dpx(MapGeometry.PLACE_STROKE_DP).toPx() })
            }
            // **أسماء الأماكن برّه الطبقة المكبّرة:** النص جوّه `graphicsLayer` بيتكبّر مع الخريطة،
            // فاسم واحد بيغطي الشاشة عند ٣×. هنا الموضع محسوب بالشاشة والحجم ثابت.
            Canvas(Modifier.fillMaxSize().testTag("kmap_labels")) {
                val labelPx = dpx(DesignTokens.TEXT_MAP_LABEL.toFloat()).toPx()
                val labels = KMapLabels.pick(
                    clusters = clusters,
                    scale = scale,
                    w = size.width,
                    h = size.height,
                    dx = dx,
                    dy = dy,
                    measure = { txt ->
                        val l = measurer.measure(
                            androidx.compose.ui.text.AnnotatedString(txt),
                            androidx.compose.ui.text.TextStyle(fontSize = labelPx.toSp()),
                        )
                        l.size.width.toFloat() to l.size.height.toFloat()
                    },
                    pad = KMapLabels.LABEL_PAD_PX * scale,
                )
                drawLabels(labels, p.ink, p.page, measurer, labelPx, dpx(KMapLabels.LABEL_PAD_PX).toPx())
            }
            Text(
                pickedPlace?.let { placeCardLine(it) }
                    ?: picked?.name
                    // اسم الطبقة صريح: المستخدم لازم يعرف من غير ما يدوّر إن الدبوس قرآني ولا لأ.
                    // 2026-12-12: الاسم بقى «أماكن القرآن والسيرة» — والاسم القديم مع دمشق جوّاه كدب.
                    ?: layerCaption(KPlaces.quran.size, KPlaces.seerah.size),
                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.align(Alignment.TopStart).padding(dpx(ZadIdentity.space(3)))
                    .background(p.page.copy(alpha = 0.88f), zadShape(d, 10))
                    .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(0)))
                    .testTag("kmap_caption"),
            )
            // قايمة أسماء المكان الواحد: ٩ أسماء في مكة مش ٩ دبابيس. sheet جوّه الخريطة، مش شاشة،
            // عشان المستخدم يرجع للخريطة من غير ما يقطع مسار.
            groupPick?.let { cl ->
                Column(
                    Modifier.align(Alignment.BottomStart).padding(dpx(ZadIdentity.space(3)))
                        .fillMaxWidth(0.92f).heightIn(max = dpx(KMAP_SHEET_MAX_H_DP))
                        .background(p.page.copy(alpha = 0.97f), zadShape(d, 14))
                        .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 14))
                        .padding(dpx(ZadIdentity.space(2)))
                        .testTag("kmap_group_sheet"),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            cl.title + " — " + ar(cl.count) + " أسماء",
                            color = p.ink, style = ZadStyle(ZadIdentity.Role.LABEL, d),
                            modifier = Modifier.weight(1f),
                        )
                        ZadTextButton({ groupPick = null }, Modifier.testTag("kmap_group_close")) { Text("إغلاق") }
                    }
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        for (pl in cl.places) {
                            // **كل اسم بأساسه**: القدس قرآني والأقصى سيرة — البطاقة بتقول الطبقة لكل اسم.
                            Text(
                                pl.id + " — " + (KPlaces.basisLine(pl) ?: ""),
                                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                                modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(0))),
                            )
                        }
                    }
                }
            }
            Text(
                "×" + ar(zoomLabel(scale)),
                color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.align(Alignment.BottomEnd).padding(dpx(ZadIdentity.space(3))).testTag("kmap_zoom"),
            )
        }
        // 2026-12-12 (قرار المالك): المفتاح **تحت الخريطة، بره الـCanvas** — عشان يفضل ظاهر وهو بيكبّر.
        KMapLegend()
    }
}

const val LEGEND_QURAN_TEXT = "دائرة مظللة: مكان مذكور في القرآن بالاسم."
const val LEGEND_SEERAH_TEXT = "دائرة مفرغة: مكان غير مذكور بالاسم، مرتبط بالسيرة أو بالتقليد."
const val LEGEND_AREA_TEXT = "حلقة متقطعة: منطقة (مش نقطة)، وحجمها مش محدد بمصدر."

/**
 * سطور المفتاح: (مليان؟ ، النص) — **من البيانات، مش ثابتة**.
 *
 * القاعدة: **مفيش سطر لشكل مش مرسوم على الخريطة** (سطر بيلفّ على لا شيء = كدب، زي زرار فاضي).
 * - السيرة فاضية ⇒ سطر واحد للقرآن. لما توصل ⇒ السطر التاني يظهر لوحده.
 * - والشكل ما بقاش بيتفرّق ([MARKER_SHAPE_BY_BASIS] مقفول) ⇒ سطر واحد كمان: مفيش شكلين يتشرحوا.
 */
fun legendRows(
    seerahCount: Int = KPlaces.seerah.size,
    areaUnknown: Boolean = false,
): List<Pair<KLegendMark, String>> {
    val rows = ArrayList<Pair<KLegendMark, String>>(3)
    rows.add(KLegendMark.QURAN_FILLED to LEGEND_QURAN_TEXT)
    if (MARKER_SHAPE_BY_BASIS && seerahCount > 0) rows.add(KLegendMark.SEERAH_HOLLOW to LEGEND_SEERAH_TEXT)
    // **سطر المنطقة بس لما فيه منطقة بلا دقة مرسومة** — مفيش سطر لشكل مش على الخريطة.
    if (areaUnknown) rows.add(KLegendMark.AREA_DASHED to LEGEND_AREA_TEXT)
    return rows
}

/** أشكال المفتاح — واحد لكل شكل بيترسم فعلًا على الخريطة. */
enum class KLegendMark { QURAN_FILLED, SEERAH_HOLLOW, AREA_DASHED }

/**
 * مفتاح الخريطة: رمز حقيقي + شرحه، تحت الخريطة وثابت.
 * [KMapLegend] مش جوّه الـ`graphicsLayer`، فالتكبير ما بيحرّكوش ولا بيكبّره.
 */
@Composable
fun KMapLegend(modifier: Modifier = Modifier) {
    val rows = legendRows(areaUnknown = KPlaces.regions().any { it.srcPrecisionDeg <= 0.0 })
    if (rows.isEmpty()) return
    val d = ZadIdentity.current
    val p = zadPalette(d)
    Column(
        modifier
            .fillMaxWidth()
            // **لو المساحة ضاقت، المفتاح بيتسكرول مش بيتقص** — مفتاح بيتقص = مفتاح مش موجود.
            .heightIn(max = dpx(KMAP_LEGEND_MAX_H_DP))
            .verticalScroll(rememberScrollState())
            .padding(top = dpx(ZadIdentity.space(2)), start = dpx(ZadIdentity.space(3)), end = dpx(ZadIdentity.space(3)))
            .testTag("kmap_legend"),
        verticalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(0))),
    ) {
        // سطرين فوق بعض: النص العربي طويل، وجنب بعضه بيلفّ بشكل وحش.
        for (row in rows) LegendItem(row.first, row.second, p.primary, p.inkMuted, p.ink)
    }
}

/** رمز واحد في المفتاح: **نفس** دوال الرسم اللي بترسم الخريطة، بأصغر مقاس. */
@Composable
private fun LegendItem(mark: KLegendMark, text: String, fill: Color, ring: Color, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(dpx(MapGeometry.LEGEND_DP))) {
            val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            // نفس نسبة الهالة (٢٫٦×نصف القطر) فالمقاس بيتظبط لوحده مع الصندوق.
            when (mark) {
                KLegendMark.QURAN_FILLED -> drawMarker(c, size.minDimension / 5.7f, fill, ring, true, 1f)
                KLegendMark.SEERAH_HOLLOW -> drawMarker(c, size.minDimension / 5.7f, fill, ring, false, 1f)
                KLegendMark.AREA_DASHED -> drawAreaMark(c, size.minDimension / 2.6f, ring, 1f)
            }
        }
        Spacer(Modifier.width(dpx(ZadIdentity.space(1))))
        Text(text, color = ink, style = ZadStyle(ZadIdentity.Role.CAPTION, ZadIdentity.current))
    }
}

/** تسمية التكبير: ٠٫٥ · ١ · ٣ — رقم واحد بعد الفاصلة على الأكثر، بالفاصلة العربية. */
fun zoomLabel(scale: Float): String {
    val tenths = (scale * 10f).toInt()
    return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}\u066B${tenths % 10}"
}

/**
 * موضع على الخريطة — دبوس، مش مضلّع.
 *
 * المصدر: `STORY_PLACES.tsv` (المواضع المتحققة فقط). كل موضع معاه **الآية المرساة** ومعرّف مصدر الإحداثي،
 * فالدبوس لما يتدوس يقول من فين جاء الرقم — مش نقطة على الخريطة بلا سند.
 *
 * **اللي مش هنا بالتصميم:** سيناء ومصر منطقتان (مساحة مش نقطة)، والأحقاف وإرم والأيكة **غير محدّدين**؛
 * الثلاثة مكتوب سببهم في `STORY_PLACES.tsv` (`why_no_pin`). **مفيش دبوس مخترع لواحد منهم.**
 */
/** أشكال الرسم الأربعة اللي جاية في البيانات: دبوس · دايرة منطقة · جوّه مجموعة · مش على الخريطة. */
const val COORD_POINT = "point"
const val COORD_REGION = "region"
const val COORD_PARENT = "parent"
const val COORD_NONE = "none"

data class KPlace(
    val id: String,
    val lat: Double,
    val lon: Double,
    val ayah: String,
    val src: String,
    /** `quran` = موضع مذكور في القرآن · `seerah` = موضع سيرة/تاريخ مش في القرآن. */
    val layer: String = LAYER_QURAN,
    /** أساس الموضع بالعربي — **إلزامي**: مكان من غير أساس ما بيتعرضش. للقرآني بيتولد من [ayah]. */
    val basis: String = "",
    /** مجموعة المكان (مكة · المدينة): **أسماء كتير لنفس النقطة = علامة واحدة**، مش ٨ دبابيس متكدّسة. */
    val group: String = "",
    /** [COORD_POINT] دبوس · [COORD_REGION] دايرة منطقة · [COORD_PARENT] جوّه مجموعة · [COORD_NONE] مش على الخريطة. */
    val coord: String = COORD_POINT,
    /** سبب عدم وجود دبوس — بيتعرض في قايمة الأماكن، عشان [COORD_NONE] تفضل **موجودة** مش مخفية. */
    val whyNoPin: String = "",
    /** المفتاح الثابت من البيانات (`makkah` · `babil`) — الاسم العربي في [id] للعرض. */
    val key: String = "",
    /** `parent_id` من البيانات: **المصدر الوحيد** لربط الاسم بمكانه (قراءة النص اتشالت). */
    val parentId: String = "",
    /** دقة إحداثي المنطقة بالدرجات (`src_precision_deg`) — **حجم الدايرة من البيانات**. صفر = مش موجودة. */
    val srcPrecisionDeg: Double = 0.0,
    /** رقم السورة لو المكان قرآني — منه بيتبني الانتقال للمصحف في `PlacesScreen`. */
    val surah: Int = 0,
    /** تصنيف المكان اللي بلا دبوس (`not_earthly` · `disputed` · `unknown`) — بيتعرض في القايمة. */
    val noneKind: String = "",
    /** نوع الموضع من المصدر: «جبل» · «وادٍ» · «مدينة/مملكة» · «موضع» … — بيتعرض في البطاقة. */
    val srcKind: String = "",
    /** حجم المنطقة من نوع الكيان في المصدر: كبير · متوسط · صغير — **بيحكم حجم الحلقة المتقطّعة**. */
    val regionScale: String = "",
)

/** شكل العلامة بيتفرّق بالأساس (قرآني مليان · سيرة مفرّغ). مفتاح واحد، سهل يتقفل لو القرار اتغيّر. */
const val MARKER_SHAPE_BY_BASIS = true

/** أقل ارتفاع للخريطة — المفتاح ما ياخدش منها لحد ما الخريطة تبقى شريحة. */
const val KMAP_MIN_H_DP = 180f

/** أقصى ارتفاع للمفتاح قبل ما يبقى هو نفسه سكرول (بدل ما يتقص). */
const val KMAP_LEGEND_MAX_H_DP = 120f

/**
 * أقصى تكبير. **٨× كان بيدي ٨ علامات من ٢٠ مكان** (مقيس على البيانات الحقيقية) — يعني ١٢ مكان
 * مش موجودين في التطبيق فعليًا. ٢٤× بيدي ١٦–١٨.
 */
const val KMAP_MAX_SCALE = 24f

/** مسافة تجميع العلامات بالـdp — **مش مساحة اللمس**: اللمس ٤٤dp ([hitPx]) والتجميع ١٤dp. */
const val KMAP_CLUSTER_DP = 14f

/** **أرضية** نصف قطر دايرة المنطقة على الشاشة — للرؤية بس، مش دقة مخترعة. */
const val KMAP_REGION_MIN_R_DP = 22f

/** نصف قطر علامة «منطقة بلا دقة» الأساسي على الشاشة — حلقة متقطّعة، مش دايرة بحجم مخترع. */
const val KMAP_AREA_MARK_R_DP = 13f

/** نصف قطر نقطة المدينة في خريطة العالم — كان `0.7f` مكتوب بالإيد جوّه `ZadWorldMap`، فعدّاد
 *  «مقاسات مكتوبة بالإيد» (DesignRulesTest.handWrittenDpSpDoNotGrow) كان أحمر بسببه. نفس الرقم بالحرف. */
const val KMAP_CITY_DOT_DP = 0.7f

/** مضاعفات حجم المنطقة من `region_scale` — **نسبة من نوع الكيان في المصدر، مش مساحة مخترعة**. */
const val AREA_SCALE_LARGE = 1.6f
const val AREA_SCALE_MEDIUM = 1.0f
const val AREA_SCALE_SMALL = 0.65f

/**
 * حجم الحلقة المتقطّعة من `region_scale` (كبير · متوسط · صغير).
 *
 * **مفيش `area_deg` في البيانات ومش بنخترعها** — اللي عندنا نوع الكيان في المصدر، وبنستخدمه بضمير:
 * كبير ⇒ أوسع · صغير ⇒ أضيق. أي قيمة تانية (أو غياب) ⇒ الأساس، مش تخمين.
 */
fun areaMarkRadius(regionScale: String, basePx: Float): Float = when (regionScale.trim()) {
    "كبير" -> basePx * AREA_SCALE_LARGE
    "متوسط" -> basePx * AREA_SCALE_MEDIUM
    "صغير" -> basePx * AREA_SCALE_SMALL
    else -> basePx
}

/** هامش إطار أول فتحة: علامة بحجمها ما تبقاش ملزوقة في حد الكارت. */
const val KMAP_FIT_PAD_DP = 16f

/** أقصى ارتفاع لقايمة أسماء المكان الواحد — بعدها بتسكرول جوّاها. */
const val KMAP_SHEET_MAX_H_DP = 150f

const val LAYER_QURAN = "quran"
const val LAYER_SEERAH = "seerah"

object KPlaces {
    /**
     * ١١ موضع متحقق — نفس صفوف `places_map.js` بالحرف (الملف اللي وصل كمرفق من وكيل المحتوى،
     * مصدره `STORY_PLACES.tsv` — المواضع المتحققة فقط). **الملف مش مشحون كأصل بالتصميم:**
     * ١١ صف مش محتاجين بصمة أصل وschema. لو حد عايز يرجّعهم لملف، ده مكانهم.
     */
    val ALL: List<KPlace> = listOf(
        KPlace("مكة", 21.42664, 39.82563, "48:24", "geonames:104515"),
        KPlace("المدينة (يثرب)", 24.46861, 39.61417, "9:120", "geonames:109223"),
        KPlace("القدس (المسجد الأقصى)", 31.76904, 35.21633, "17:1", "geonames:281184"),
        KPlace("بدر", 23.78292, 38.79047, "3:123", "geonames:107744"),
        KPlace("مدين", 28.47484, 35.01473, "7:85", "geonames:109966"),
        KPlace("مأرب", 15.46253, 45.32581, "34:15", "geonames:72968"),
        KPlace("سد مأرب", 15.40011, 45.2673, "34:16", "geonames:7475259"),
        KPlace("بابل", 32.537297, 44.424978, "2:102", "pleiades:893951"),
        KPlace("نينوى", 36.360762, 43.159937, "37:139-148", "pleiades:874621"),
        KPlace("الحِجر (مدائن صالح)", 26.814167, 37.9475, "15:80", "wikidata:Q27356"),
        KPlace("الجودي", 37.377528, 42.4543142, "11:44", "wikidata:Q1143135"),
    )

    /**
     * طبقة السيرة — **لسه بتتبني عند وكيل البيانات**. القايمة فاضية عن قصد: الواجهة بتقرا الطبقتين،
     * والزرار ما بيظهرش أصلًا وهي فاضية (زرار بيلفّ على لا شيء = كدب). **مفيش أسماء أماكن في الكود.**
     */
    val SEERAH: List<KPlace> = emptyList()

    /** **طبقة السيرة كما هي في الأصل المشحون** — بتتحسب من `layer`، مش من القايمة الفاضية فوق. */
    val seerah: List<KPlace> get() = rows().filter { it.layer == LAYER_SEERAH }

    /**
     * **طبقة القرآن كما هي في الأصل المشحون.** لافتة الخريطة كانت بتاخد [ALL].size (١١ صف مكتوبين
     * في الكود كاحتياطي) بدل ٤٢ في `places_all.js`، فكانت الشاشة بتقول «١١ في القرآن» والبيانات فيها ٤٢.
     * العدد بيتحسب من الصفوف المقروءة، والاحتياطي بيتحسب برضه لو الأصل فاضي.
     */
    val quran: List<KPlace> get() = rows().filter { it.layer == LAYER_QURAN }

    /**
     * **الـ٥٣ كلهم** — «ولا ننسى أي شيء»: حتى اللي بلا دبوس بيظهر في قايمة الأماكن بآيته وسبب عدم الدبوس.
     */
    /** مصدر الأماكن: الملف المشحون لو موجود، وإلا الـ١١ المكتوبين في الكود (اختبارات/أصل ناقص). */
    @Volatile private var cache: List<KPlace>? = null

    fun rows(): List<KPlace> {
        cache?.let { return it }
        val parsed = KPlacesData.parse(Assets.places)
        val out = if (parsed.isNotEmpty()) parsed else ALL + SEERAH
        cache = out
        return out
    }

    /** للاختبارات: تصفير الكاش بعد تغيير [Assets.places]. */
    fun resetForTest() { cache = null }

    fun listed(): List<KPlace> = rows().filter { basisLine(it) != null }

    /** اللي بيتعرض على الخريطة: كل حاجة ليها إحداثي — دبابيس ودايرات. */
    fun onMap(): List<KPlace> = listed().filter { it.coord != COORD_NONE }

    /**
     * الأسماء اللي جوّه مكان ([COORD_PARENT]) بترث **إحداثي المكان الأب واسمه كمجموعة**،
     * فبتترسم معاه علامة واحدة بدل ما تبقى نقطة تايهة أو `NaN`.
     *
     * **الربط من `parent_id` في البيانات** (١٢/١٢ صف عندهم الحقل)، وبعمق [depth] عشان سلسلة زي
     * «مقام إبراهيم ← المسجد الحرام ← مكة». والأب لو كان **منطقة** (الطور) الابن بيتنسب للدايرة.
     * **لو ما اتحلّش:** المكان بيتحوّل لـ[COORD_NONE] بسبب مكتوب — **مش بيختفي**.
     */
    fun resolveParents(rows: List<KPlace> = listed(), depth: Int = 3): List<KPlace> = rows.map { pl ->
        if (pl.coord != COORD_PARENT) pl
        else resolveOne(pl, rows, depth)
            ?: pl.copy(coord = COORD_NONE, whyNoPin = pl.whyNoPin.ifBlank { "المكان الأب مش معروف" })
    }

    /**
     * (المكان بعد ربطه بأبيه) — **`parent_id` بس، من البيانات.**
     * كان فيه fallback بيقرا نص `reason`؛ اتشال ٢٠٢٦-١٢-١٢ لما الـ١٢ صف بقى كلهم عندهم `parent_id`.
     * **كود بيحل مشكلة اتحلّت بيبقى خطر بعد شهور** — فمفيش قراءة نص عربي هنا خلاص.
     */
    private fun resolveOne(pl: KPlace, rows: List<KPlace>, depth: Int): KPlace? {
        if (depth <= 0) return null
        val id = pl.parentId.takeIf { it.isNotBlank() } ?: return null
        val target = rows.firstOrNull { it.key == id } ?: return null
        // سلسلة: مقام إبراهيم ← المسجد الحرام ← مكة.
        val host = if (target.coord == COORD_PARENT) resolveOne(target, rows, depth - 1) ?: return null else target
        if (host.lat == 0.0 && host.lon == 0.0) return null
        // **الأب منطقة (الطور) ⇒ الابن بيتنسب للدايرة، مش دبوس في نصها.**
        val kind = if (host.coord == COORD_REGION) COORD_REGION else COORD_PARENT
        return pl.copy(
            lat = host.lat, lon = host.lon, coord = kind,
            group = pl.group.ifBlank { host.group.ifBlank { host.id } },
        )
    }

    /** دبابيس: نقطة، أو اسم جوّه مجموعة (بيترسم على نقطة مجموعته). بلا إحداثي = مش دبوس. */
    fun pins(): List<KPlace> = pinsOf(listed())

    /** نفس [pins] على صفوف محددة — عشان تتست على بيانات متخيّلة من غير ما تلمس الأصل. */
    fun pinsOf(rows: List<KPlace>): List<KPlace> = resolved(rows).filter {
        (it.coord == COORD_POINT || it.coord == COORD_PARENT) && hasCoord(it)
    }

    /**
     * دايرات المناطق (مصر · سبأ · الأحقاف · عرفة): **مساحة مش نقطة**.
     * **لازم من [resolved] مش من [listed]:** أسماء الطور السبعة `coord = parent` في البيانات،
     * وبعد الربط بس بيبقوا `region`. من غير كده الدايرة بتطلع باسم واحد و٧ أسماء تختفي من الخريطة.
     */
    fun regions(): List<KPlace> = regionsOf(listed())

    /** نفس [regions] على صفوف محددة. */
    fun regionsOf(rows: List<KPlace>): List<KPlace> = resolved(rows).filter {
        it.coord == COORD_REGION && hasCoord(it)
    }

    /** الأماكن بعد ربط كل اسم بأبيه — مصدر واحد للدبوس والدايرة، عشان الاتنين ما يختلفوش. */
    fun resolved(rows: List<KPlace> = listed()): List<KPlace> = resolveParents(rows)

    /** صف `region` بلا إحداثي مستحيل يترسم دايرة — بيتعامل زي `none` في القايمة. */
    fun hasCoord(pl: KPlace): Boolean = pl.lat != 0.0 || pl.lon != 0.0

    /** اللي بيترسم فعلًا: **كل الأماكن** — شاشة واحدة بلا تبديل. */
    fun visible(): List<KPlace> = onMap()

    /** أساس الموضع بالعربي، أو null لو مفيش أساس (والمكان ده ما بيتعرضش). */
    fun basisLine(pl: KPlace): String? = when {
        pl.basis.isNotBlank() -> pl.basis
        pl.layer == LAYER_QURAN && pl.ayah.isNotBlank() -> {
            val surah = pl.ayah.substringBefore(':').toIntOrNull()
            val name = surah?.let { Data.quran.getOrNull(it - 1)?.name } ?: ""
            val where = if (name.isNotBlank()) "سورة " + name + "، آية " + ar(pl.ayah.substringAfter(':')) else "آية " + ar(pl.ayah)
            "مذكور في القرآن — " + where
        }
        else -> null
    }

    /** أقرب موضع لضغطة، بشرط إنه جوّه [radiusPx] — الدبوس هدف لمس ٤٤dp زي الدولة. */
    fun nearest(tap: androidx.compose.ui.geometry.Offset, w: Float, h: Float, radiusPx: Float): KPlace? {
        var best: KPlace? = null
        var bestD = Float.MAX_VALUE
        for (pl in ALL) {
            val o = KGeo.offset(pl.lon, pl.lat, w, h)
            val dx = o.x - tap.x
            val dy = o.y - tap.y
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = pl }
        }
        if (best == null) return null
        return if (kotlin.math.sqrt(bestD) <= radiusPx) best else null
    }
}

/**
 * لافتة الطبقات: رقم كل طبقة جنب اسمها، والاتنين من البيانات.
 * السيرة مطفية ⇒ «١١ موضعًا في القرآن» بس (مفيش «٠ أماكن في السيرة» — صفر مش معلومة للمستخدم).
 */
fun layerCaption(quranCount: Int, seerahCount: Int): String =
    "أماكن القرآن والسيرة — " + ar(quranCount) + " في القرآن" +
        if (seerahCount > 0) " · " + ar(seerahCount) + " في السيرة" else ""

/**
 * كارت الدبوس: الاسم + الآية المرساة + مصدر الإحداثي.
 * **السيرة مالهاش آية** (١١ صف `ayah: null` في البيانات) — فالسطر بيتشال بدل «آية null».
 */
/**
 * سطر البطاقة اللي **المستخدم بيقراه**: الاسم + أساسه.
 *
 * معرّف المصدر (`geonames:107744` · `pleiades:912985`) للمراجعة والتصحيح،
 * **مش للمستخدم**. البطاقة بتقول من فين جاء المكان بالعربي، مش بكود قاعدة بيانات.
 */
fun placeCardLine(pl: KPlace): String {
    val basis = KPlaces.basisLine(pl) ?: ""
    return if (basis.isBlank()) pl.id else pl.id + " — " + basis
}

/**
 * مجموعة دبابيس متقاربة على الشاشة.
 *
 * ١١ موضع كلهم في الشرق الأوسط: على زوم العالم كله بيبقوا **بقعة واحدة**، فالمستخدم مش شايف ١١ ولا ٢.
 * التجميع بيتم **بالمسافة على الشاشة** عند الزوم الحالي: أي دبوسين أقرب من [minPx] بيتحوّلوا لعلامة
 * واحدة فيها العدد، والدوسة عليها بتقرّب.
 */
class KCluster(val places: List<KPlace>) {
    val lon: Double = places.map { it.lon }.average()
    val lat: Double = places.map { it.lat }.average()
    val count: Int get() = places.size

    /** اسم المجموعة لو كل الأسماء في العلامة من نفس المكان المسمّى (مكة · المدينة)، وإلا "". */
    val namedGroup: String = places.map { it.group }.distinct().singleOrNull()
        ?.takeIf { it.isNotBlank() } ?: ""

    /** كل الأسماء على **نفس النقطة بالظبط** (٦ خانات) — القدس+الأقصى · الطور+سيناء+سينين. */
    val samePoint: Boolean = count > 1 && places.drop(1).all {
        sameKey(it.lat, it.lon) == sameKey(places[0].lat, places[0].lon)
    }

    /** **أسماء لنفس المكان** — مش «أماكن متباعدة قرّبت من بعض». الشكل لازم يفرّقهم. */
    val isPlaceGroup: Boolean get() = count > 1 && (samePoint || namedGroup.isNotBlank())

    /** العلامة فيها قرآني وسيرة مع بعض (القدس+الأقصى) — البطاقة لازم تقول الطبقة **لكل اسم**. */
    val mixedLayer: Boolean = places.map { it.layer }.distinct().size > 1

    /** عنوان العلامة: المكان الأم (نقطة)، أو اسم المجموعة، أو أول اسم. */
    val title: String get() = places.firstOrNull { it.coord == COORD_POINT }?.id
        ?: namedGroup.ifBlank { places.firstOrNull()?.id ?: "" }

    /** المليان = فيها اسم قرآني واحد على الأقل · المفرّغ = كلها سيرة. */
    val filled: Boolean = places.any { it.layer == LAYER_QURAN }
}

/** مفتاح النقطة بدقة ٦ خانات (~١١ سم): نفس الرقم = نفس المكان. */
fun sameKey(lat: Double, lon: Double): String =
    kotlin.math.round(lat * 1_000_000.0).toLong().toString() + "," +
        kotlin.math.round(lon * 1_000_000.0).toLong()

/** شكل العلامة على الشاشة. */
enum class KMark {
    /** مكان واحد. */
    SINGLE,
    /** أماكن مختلفة قرّبت من بعض عند الزوم الحالي — الدوس بيقرّب. */
    AREA_CLUSTER,
    /** أسماء كتير لنفس المكان — الدوس بيفتح القايمة. */
    PLACE_GROUP,
}

fun markOf(cl: KCluster): KMark = when {
    cl.isPlaceGroup -> KMark.PLACE_GROUP
    cl.count > 1 -> KMark.AREA_CLUSTER
    else -> KMark.SINGLE
}

/**
 * أقرب مجموعة لضغطة.
 *
 * **مساحة الإحداثيات:** `detectTapGestures` بيوصل الضغطة في مساحة الـCanvas **قبل** `graphicsLayer`،
 * و`KGeo.offset` بيرجّع نفس المساحة (زي ما نداء الدول بيعمل). فالمقارنة هنا **بلا زوم**، ونصف قطر
 * اللمس بيتقسم على [scale] عشان يفضل **٤٤dp على الشاشة** مهما كان التكبير.
 */
fun nearestCluster(
    clusters: List<KCluster>,
    tap: androidx.compose.ui.geometry.Offset,
    scale: Float,
    w: Float,
    h: Float,
    hitPx: Float,
): KCluster? {
    var best: KCluster? = null
    var bestD = Float.MAX_VALUE
    for (cl in clusters) {
        val o = KGeo.offset(cl.lon, cl.lat, w, h)
        val dx = o.x - tap.x
        val dy = o.y - tap.y
        val d = dx * dx + dy * dy
        if (d < bestD) { bestD = d; best = cl }
    }
    if (best == null) return null
    val r = hitPx / scale.coerceAtLeast(0.01f)
    return if (kotlin.math.sqrt(bestD) <= r) best else null
}

/** نتيجة اللمسة على الخريطة — دالة نقيّة، عشان التفاعل يتقاس بتست مش بلقطة. */
sealed class KTap {
    /** الفراغ: ما بيفتحش حاجة. */
    object None : KTap()
    /** دبوس مكان واحد ⇒ البطاقة. */
    data class Place(val place: KPlace) : KTap()
    /** أسماء لنفس المكان ⇒ الـsheet. */
    data class Group(val cluster: KCluster) : KTap()
    /** أماكن متباعدة ⇒ تكبير. */
    data class Zoom(val cluster: KCluster) : KTap()
    /** ضغطة على دولة ⇒ اسمها. */
    data class Country(val country: KCountry) : KTap()
}

/**
 * اللمسة بتتحوّل لقرار واحد. **الدبوس قبل الدولة** (الهدف الأدق)، و**الفراغ ما بيفتحش حاجة**.
 * [hitPx] هدف لمس ٤٤dp بيتقسم على [scale] جوه [nearestCluster]، و[countryRadiusPx] نفس الحكاية.
 */
fun resolveTap(
    tap: androidx.compose.ui.geometry.Offset,
    clusters: List<KCluster>,
    regions: List<KCluster>,
    countries: List<KCountry>,
    w: Float,
    h: Float,
    scale: Float,
    hitPx: Float,
    countryRadiusPx: Float,
): KTap {
    val cl = nearestCluster(clusters, tap, scale, w, h, hitPx)
    if (cl != null) {
        return when {
            cl.isPlaceGroup -> KTap.Group(cl)
            cl.count > 1 -> KTap.Zoom(cl)
            else -> KTap.Place(cl.places.first())
        }
    }
    // **المنطقة بعد الدبوس:** الدايرة مساحة، والدبوس نقطة فوقها، فالضغطة على الدبوس تاخد الأولوية.
    val rg = nearestCluster(regions, tap, scale, w, h, hitPx)
    if (rg != null) return if (rg.count > 1) KTap.Group(rg) else KTap.Place(rg.places.first())
    val hit = KGeo.nearest(countries, tap, w, h, countryRadiusPx) ?: return KTap.None
    return KTap.Country(hit.country)
}

object KClusters {
    /**
     * المناطق: **نفس النقطة = منطقة واحدة بأسماء كتير** (الطور + طور سيناء + طور سينين + سيناء + الوادي
     * المقدس + طوى + البقعة المباركة + شاطئ الوادي الأيمن = ٨ أسماء على دايرة واحدة).
     */
    fun regionClusters(rows: List<KPlace>): List<KCluster> =
        rows.groupBy { sameKey(it.lat, it.lon) }.values.map { KCluster(it) }

    /** تجميع جشِع بالمسافة على الشاشة عند الزوم الحالي. الدالة نقيّة عشان تتست على الـJVM. */
    fun group(
        places: List<KPlace>,
        scale: Float,
        w: Float,
        h: Float,
        minPx: Float,
    ): List<KCluster> {
        // **١) نفس النقطة بالظبط = مكان واحد بأسماء كتير — وقبل فصل الطبقات.**
        // القدس قرآني والأقصى سيرة وعلى نفس الإحداثي بالظبط: قرار المالك ٢٠٢٦-١٢-١٢ إنهم **علامة واحدة
        // بتبان «٢»** والدوس بيفتح الاتنين بأساسهم المختلف — مش دبوسين فوق بعض يبان منهم واحد.
        val buckets = places.groupBy { sameKey(it.lat, it.lon) }.values
        val pointGroups = buckets.filter { it.size > 1 }.map { KCluster(it) }
        val loose = buckets.filter { it.size == 1 }.flatten()
        // **٢) الباقي: التجميع جوه الطبقة الواحدة.** دبوس قرآني ودبوس سيرة في مكانين متقاربين
        // لازم يفضلوا علامتين — دمجهم بيمحي الفرق اللي الطبقتين اتعملوا عشانه.
        return pointGroups + loose.groupBy { it.layer }.flatMap { (_, byLayer) ->
            // **المجموعة المسمّاة الأول** (مكة: ٨ أسماء على نقطة واحدة) — بتتجمع مع بعضها بالاسم،
            // مش بالمسافة: أسماء المجموعة الواحدة علامة واحدة، وأي مكان تاني جنبها علامة تانية.
            val named = byLayer.filter { it.group.isNotBlank() }.groupBy { it.group }
            val free = byLayer.filter { it.group.isBlank() }
            named.values.map { KCluster(it) } + groupOf(free, scale, w, h, minPx)
        }
    }

    private fun groupOf(
        places: List<KPlace>,
        scale: Float,
        w: Float,
        h: Float,
        minPx: Float,
    ): List<KCluster> {
        val out = ArrayList<MutableList<KPlace>>()
        for (pl in places) {
            val o = KGeo.offset(pl.lon, pl.lat, w, h)
            var joined = false
            for (g in out) {
                val glon = g.map { it.lon }.average()
                val glat = g.map { it.lat }.average()
                val c = KGeo.offset(glon, glat, w, h)
                val dx = (o.x - c.x) * scale
                val dy = (o.y - c.y) * scale
                if (dx * dx + dy * dy <= minPx * minPx) { g.add(pl); joined = true; break }
            }
            if (!joined) out.add(mutableListOf(pl))
        }
        return out.map { KCluster(it) }
    }
}

/**
 * إطار بيغطي كل الأماكن من أول فتحة — **محسوب من البيانات**، مش رقم مخترع في الكود.
 *
 * التحويل زي `graphicsLayer`: `screen = w/2 + s·(p − w/2) + d`. الدالة بترجّع (تكبير، إزاحة أفقية،
 * إزاحة رأسية) وبتتظبط على المركز لما التكبير يوصل سقفه.
 */
fun fitView(
    points: List<Pair<Double, Double>>,
    w: Float,
    h: Float,
    padPx: Float,
    minScale: Float,
    maxScale: Float,
): Triple<Float, Float, Float> {
    if (points.isEmpty() || w <= 0f || h <= 0f) return Triple(1f, 0f, 0f)
    var minX = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for ((lon, lat) in points) {
        val o = KGeo.offset(lon, lat, w, h)
        if (o.x < minX) minX = o.x
        if (o.x > maxX) maxX = o.x
        if (o.y < minY) minY = o.y
        if (o.y > maxY) maxY = o.y
    }
    val spanX = (maxX - minX).coerceAtLeast(0.001f)
    val spanY = (maxY - minY).coerceAtLeast(0.001f)
    val usableW = (w - 2f * padPx).coerceAtLeast(1f)
    val usableH = (h - 2f * padPx).coerceAtLeast(1f)
    val s = minOf(usableW / spanX, usableH / spanY).coerceIn(minScale, maxScale)
    val cx = (minX + maxX) / 2f
    val cy = (minY + maxY) / 2f
    // screen = w/2 + s·(p − w/2) + d، وعايزين مركز النقاط عند مركز الكانفس ⇒ d = s·(w/2 − cx).
    // عند s = usable/span: screen(minX) = pad بالظبط، وscreen(maxX) = w − pad.
    return Triple(s, s * (w / 2f - cx), s * (h / 2f - cy))
}

/**
 * نصف قطر دايرة المنطقة **بالكانفس**: الدقة من البيانات (`src_precision_deg`) × مقياس الإسقاط.
 *
 * ١ درجة على الإسقاط المتساوي المستطيلات = `w/360` بكسل أفقيًا و`h/180` رأسيًا؛ بناخد الأكبر عشان
 * الدايرة تغطي أسوأ الحالتين. والدايرة بتكبر مع التكبير (زي المكان الحقيقي) لأن الـ`graphicsLayer`
 * بيكبّرها.
 *
 * **بلا دقة في البيانات** ⇒ صفر، فبينزل على [minPx] — **أرضية رؤية، مش دقة مخترعة**.
 */
fun regionRadiusPx(precisionDeg: Double, w: Float, h: Float, minPx: Float, scale: Float): Float {
    val pxPerDeg = maxOf(w / 360f, h / 180f)
    val dataPx = if (precisionDeg > 0.0) (precisionDeg * pxPerDeg).toFloat() else 0f
    val s = scale.coerceAtLeast(0.01f)
    // الدايرة المرئية = dataPx × s. لو أصغر من الأرضية، بنرسم أرضية ثابتة على الشاشة.
    return if (dataPx * s >= minPx) dataPx else minPx / s
}

/** تصنيف المكان اللي بلا دبوس: من الحقل، وإلا من نص السبب، وإلا `unknown`. */
fun noneKindOf(pl: KPlace): String = when {
    pl.noneKind.isNotBlank() -> pl.noneKind
    pl.whyNoPin.startsWith("مش مكان أرضي") -> NONE_NOT_EARTHLY
    pl.whyNoPin.startsWith("الموضع مختلف فيه") -> NONE_DISPUTED
    else -> NONE_UNKNOWN
}

const val NONE_NOT_EARTHLY = "not_earthly"
const val NONE_DISPUTED = "disputed"
const val NONE_UNKNOWN = "unknown"

/** المناطق اللي البيانات ما فيهاش دقتها — بتتسجل مرة واحدة، عشان «دايرة بأرضية» تبقى معروفة مش مخفية. */
fun regionsWithoutPrecision(rows: List<KPlace> = KPlaces.regions()): List<String> =
    rows.filter { it.srcPrecisionDeg <= 0.0 }.map { it.id }

/**
 * مسارات الدول: حلقة واحدة لكل حلقة في [KCountry.rings]، محوّلة لإحداثيات الكانفس.
 *
 * **التبسيط مرة واحدة عند بناء المسار، مش كل frame:** كل حلقة بتفقد النقط اللي أقرب من
 * [minStepPx] للنقطة اللي قبلها. `world_map.js` ١٦٧ كيلو و١٠٬٤٨٤ رأس — رسمهم كلهم كل frame
 * بيسخّن الشاشة، والنقط اللي أقرب من نص بكسل مش بتتشاف أصلًا.
 */
fun buildWorldPaths(
    countries: List<KCountry>,
    w: Float,
    h: Float,
    minStepPx: Float = 0.6f,
): List<Path> {
    val out = ArrayList<Path>(countries.size)
    for (c in countries) {
        val p = Path()
        var any = false
        for (ring in c.rings) {
            var lastX = Float.NaN
            var lastY = Float.NaN
            var first = true
            var i = 0
            while (i + 1 < ring.size) {
                val o = KGeo.offset(ring[i].toDouble(), ring[i + 1].toDouble(), w, h)
                val far = lastX.isNaN() || kotlin.math.abs(o.x - lastX) + kotlin.math.abs(o.y - lastY) >= minStepPx
                if (far) {
                    if (first) { p.moveTo(o.x, o.y); first = false } else p.lineTo(o.x, o.y)
                    lastX = o.x
                    lastY = o.y
                    any = true
                }
                i += 2
            }
            if (any) p.close()
        }
        if (any) out.add(p)
    }
    return out
}

/**
 * رسم العالم: **بحر** ثم **يابسة** ثم **حدود**.
 *
 * كل الحلقات في `Path` واحد لكل دولة، فالتعبئة بتحصل مرة واحدة للدولة كلها (مش حلقة حلقة) —
 * والحدود بتترسم على نفس المسار بخط رفيع بلون مختلف.
 */
fun DrawScope.drawWorld(
    paths: List<Path>,
    sea: Color,
    land: Color,
    border: Color,
    strokePx: Float,
) {
    drawRect(sea)
    for (p in paths) drawPath(p, land)
    for (p in paths) drawPath(p, border, style = Stroke(width = strokePx))
}

/**
 * علامة **«منطقة، والحجم مش معروف»**: حلقة متقطّعة + نقطة مركز.
 *
 * الدايرة بحجم مخترع بتكدب: لو الأحقاف ومصر طلعوا نفس المساحة، المستخدم يقراها كده. فمن غير
 * `src_precision_deg` مفيش دايرة — فيه شكل بيقول «مساحة» وحجمه ما بيدّعيش حاجة.
 */
fun DrawScope.drawAreaMark(center: Offset, radius: Float, tint: Color, minStroke: Float) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(radius * 0.5f, radius * 0.45f), 0f)
    drawCircle(
        tint.copy(alpha = 0.55f), radius = radius, center = center,
        style = Stroke(width = maxOf(minStroke, 1f), pathEffect = dash),
    )
    drawCircle(tint.copy(alpha = 0.75f), radius = radius * 0.18f, center = center)
}

/** العدد جوّه العلامة — واحد للدبابيس والدايرات، عشان الرقم يبقى بنفس الشكل في كل مكان. */
fun DrawScope.drawCount(
    center: Offset,
    radius: Float,
    count: Int,
    color: Color,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val layout = measurer.measure(
        androidx.compose.ui.text.AnnotatedString(ar(count)),
        androidx.compose.ui.text.TextStyle(fontSize = (radius * 1.15f).toSp(), color = color),
    )
    drawText(
        layout,
        topLeft = androidx.compose.ui.geometry.Offset(
            center.x - layout.size.width / 2f,
            center.y - layout.size.height / 2f,
        ),
    )
}

/**
 * دايرات المناطق: **حجمها من البيانات** ([regionRadiusPx])، واللي بلا دقة بيتعامل كعلامة منطقة
 * ([drawAreaMark]) مش دايرة بحجم مخترع. [areaPx] نصف قطر علامة «بلا دقة» على الشاشة.
 */
fun DrawScope.drawRegions(
    clusters: List<KCluster>,
    tint: Color,
    minPx: Float,
    areaPx: Float,
    scale: Float,
    minStroke: Float,
    countColor: Color,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    for (cl in clusters) {
        val o = KGeo.offset(cl.lon, cl.lat, size.width, size.height)
        val deg = cl.places.maxOf { it.srcPrecisionDeg }
        var r: Float
        if (deg > 0.0) {
            r = regionRadiusPx(deg, size.width, size.height, minPx, scale)
            drawCircle(tint.copy(alpha = 0.12f), radius = r, center = o)
            drawCircle(tint.copy(alpha = 0.45f), radius = r, center = o, style = Stroke(width = maxOf(minStroke, 1f)))
        } else {
            // الحجم من `region_scale`: مصر/سبأ أوسع من عرفات/المشعر — حلقة واحدة بنفس الحجم لكلهم بتكدب.
            val rs = cl.places.firstOrNull { it.regionScale.isNotBlank() }?.regionScale ?: ""
            r = areaMarkRadius(rs, areaPx) / scale.coerceAtLeast(0.01f)
            drawAreaMark(o, r, tint, minStroke)
        }
        // المنطقة شايلة أكتر من اسم (الطور: ٤) ⇒ العدد بيبان عليها.
        if (cl.count > 1) drawCount(o, r * 0.6f, cl.count, countColor, measurer)
    }
}

/**
 * علامة واحدة: هالة + حلقة + (دايرة ممتلئة أو حلقة مفرّغة).
 *
 * **دالة واحدة للدبوس والمفتاح** — المفتاح اللي بيرسم الرمز بطريقة تانية بيبقى كدب عن الشكل الحقيقي.
 * [filled] = المكان مذكور في القرآن بالاسم · `false` = سيرة/تقليد.
 */
fun DrawScope.drawMarker(
    center: Offset,
    radius: Float,
    fill: Color,
    ring: Color,
    filled: Boolean,
    minStroke: Float,
) {
    // هالة: بتفصل العلامة عن الخريطة (خصوصًا الحلقة المفرّغة على خريطة فاتحة).
    drawCircle(ring, radius = radius * 2.6f, center = center, style = Stroke(width = (radius * 0.5f).coerceAtLeast(1f)))
    drawCircle(ring, radius = radius * 1.9f, center = center, style = Stroke(width = maxOf(radius * 0.45f, minStroke)))
    if (filled) {
        drawCircle(fill, radius = radius, center = center)
    } else {
        // حد أدنى للسماكة: حلقة أرفع من كده بتختفي على الخريطة الفاتحة.
        drawCircle(fill, radius = radius, center = center, style = Stroke(width = maxOf(radius * 0.55f, minStroke)))
    }
}

/**
 * رسم الدبابيس: دايرة ممتلئة + حلقة، فوق حدود الدول.
 * [radius] و[ring] بالبكسل (من dp)، فالدبوس بيكبر مع الشاشة وبيفضل واضح عند التكبير.
 */
fun DrawScope.drawPlaces(
    clusters: List<KCluster>,
    fill: Color,
    ring: Color,
    radius: Float,
    countColor: Color,
    measurer: androidx.compose.ui.text.TextMeasurer,
    minStroke: Float,
) {
    val w = size.width
    val h = size.height
    for (cl in clusters) {
        val o = KGeo.offset(cl.lon, cl.lat, w, h)
        val r = if (cl.count > 1) radius * 1.5f else radius
        // الشكل بيفرّق الطبقتين مش اللون: القرآن دايرة ممتلئة، والسيرة حلقة مفرّغة.
        val filled = !MARKER_SHAPE_BY_BASIS || cl.filled
        if (markOf(cl) == KMark.PLACE_GROUP) {
            // **كومة**: علامة صغيرة مركونة ورا الكبيرة = «فيه أكتر من اسم هنا»،
            // مش كلاستر المسافة اللي معناه «أماكن متباعدة قرّبت من بعض».
            drawMarker(
                Offset(o.x + r * 0.95f, o.y - r * 0.95f), r * 0.6f, fill, ring, filled, minStroke,
            )
        }
        drawMarker(o, r, fill, ring, filled, minStroke)
        // العدد جوّه العلامة: بدونه المستخدم بيفتكرها دبوس واحد ويفوته إن فيه ٩.
        if (cl.count > 1) drawCount(o, r, cl.count, countColor, measurer)
    }
}

/**
 * قراءة `places_all.js` — **بلا مكتبة JSON وبلا شبكة**، زي [KMapData].
 *
 * الشكل: `window.PLACES_ALL = { note, total, by_layer, by_coord, places: [ {…}, … ] }`.
 * كل صف: `id · name_ar · layer · ayah (رقم) · surah (رقم) · coord · lat · lon · src · basis · reason ·
 * group · parent_id · src_precision_deg`.
 *
 * **⚠️ `ayah` في الملف رقم مش نص:** الصف القرآني عنده `surah` و`ayah` منفصلين، فبنبني `"سورة:آية"`
 * — ده الشكل اللي `basisLine` بيتوقعه. لو دخل الرقم زي ما هو، `substringBefore(':')`
 * بيرجّع الرقم كله واسم السورة يضيع.
 */
object KPlacesData {

    fun parse(text: String): List<KPlace> {
        if (text.isBlank()) return emptyList()
        val start = text.indexOf("\"places\"")
        if (start < 0) return emptyList()
        val arr = text.indexOf('[', start)
        if (arr < 0) return emptyList()
        val out = ArrayList<KPlace>(64)
        for (obj in objectsInArray(text, arr)) {
            val name = str(obj, "name_ar") ?: continue
            val surah = int(obj, "surah") ?: 0
            val ayahNo = int(obj, "ayah") ?: 0
            out.add(
                KPlace(
                    id = name,
                    lat = num(obj, "lat") ?: 0.0,
                    lon = num(obj, "lon") ?: 0.0,
                    // الرقمين بيتجمعوا هنا مرة واحدة — باقي الكود بيتعامل مع "سورة:آية" بس.
                    ayah = if (surah > 0 && ayahNo > 0) surah.toString() + ":" + ayahNo else "",
                    src = str(obj, "src") ?: "",
                    layer = str(obj, "layer") ?: LAYER_QURAN,
                    basis = str(obj, "basis") ?: "",
                    group = str(obj, "group") ?: "",
                    coord = str(obj, "coord") ?: COORD_POINT,
                    whyNoPin = str(obj, "reason") ?: "",
                    key = str(obj, "id") ?: "",
                    parentId = str(obj, "parent_id") ?: "",
                    srcPrecisionDeg = num(obj, "src_precision_deg") ?: 0.0,
                    surah = surah,
                    noneKind = str(obj, "none_kind") ?: "",
                    srcKind = str(obj, "src_kind") ?: "",
                    regionScale = str(obj, "region_scale") ?: "",
                )
            )
        }
        return out
    }

    /** أجسام `{…}` المباشرة جوّه المصفوفة اللي بتبدأ عند [arr]. */
    private fun objectsInArray(text: String, arr: Int): List<String> {
        val out = ArrayList<String>(64)
        var depth = 0
        var i = arr
        var start = -1
        while (i < text.length) {
            when (text[i]) {
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> { depth--; if (depth == 0 && start >= 0) { out.add(text.substring(start, i + 1)); start = -1 } }
                ']' -> if (depth == 0) return out
            }
            i++
        }
        return out
    }

    private fun num(obj: String, key: String): Double? =
        rx("\"" + key + "\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)").find(obj)?.groupValues?.get(1)?.toDoubleOrNull()

    private fun int(obj: String, key: String): Int? =
        rx("\"" + key + "\"\\s*:\\s*(-?[0-9]+)").find(obj)?.groupValues?.get(1)?.toIntOrNull()

    private fun str(obj: String, key: String): String? {
        val m = rx("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj) ?: return null
        return m.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
    }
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
        val rejected = ArrayList<String>()
        var nodeIx = -1
        for (obj in objectsInArray(text, arr)) {
            nodeIx++
            // 2026-12-14: العقدة بلا `k` كانت بتسقط بـ`?: continue` **بلا عدّ ولا اسم**.
            // دلوقتي بتتسمّى بموضعها وبـiso لو موجود، فتتحسب وتتعرف.
            // 2026-12-14: كان `?: run { ... continue }` — و`continue` جوّه lambda inline ميزة تجريبية
            // في الكوتلن، فالشجرة ما كانتش بتترجم. نفس المنطق بجملة عادية.
            val kNum = num(obj, "k")
            if (kNum == null) {
                rejected.add("عقدة#" + nodeIx + (str(obj, "iso")?.let { " iso=" + it } ?: "") + ": بلا k")
                continue
            }
            val k = kNum.toInt()
            // مركز غايب => العقدة تتخطّى **وتتعدّ باسمها**. (`pair` بترجّع الطول ٢ أو null،
            // فشرط `center.size < 2` كان كود ميت.)
            val center = pair(obj, "c")
            if (center == null) { rejected.add("k" + k); continue }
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
        if (rejected.isNotEmpty()) {
            ErrLog.log("KMAP", "عقد بلا مركز: " + rejected.size + " (" + rejected.take(3).joinToString(",") +
                ") من " + (out.size + rejected.size))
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
        rx("\"" + key + "\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)").find(obj)?.groupValues?.get(1)?.toDoubleOrNull()

    private fun str(obj: String, key: String): String? =
        rx("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj)?.groupValues?.get(1)

    /** زوج [lon,lat] من حقل زي `"c":[29.45,26.19]`. */
    private fun pair(obj: String, key: String): DoubleArray? {
        val m = rx("\"" + key + "\"\\s*:\\s*\\[\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*]").find(obj) ?: return null
        val lon = m.groupValues[1].toDoubleOrNull() ?: return null
        val lat = m.groupValues[2].toDoubleOrNull() ?: return null
        return doubleArrayOf(lon, lat)
    }

    /** حلقات `"g":[[[lon,lat],…],…]` — كل حلقة مصفوفة أزواج مسطّحة. */
    internal fun rings(obj: String): List<FloatArray> {
        // 2026-12-14: المفتاح الرسمي في الأصول `"g"`، والقارئ كان بيرجّع **فاضي بصمت** لأي مصدر بيسمّي
        // الحقل `"rings"` — خريطة بلا حدود ومفيش أي رسالة. بنقبل الاسمين، والرسمي الأول.
        var gi = obj.indexOf("\"g\"")
        if (gi < 0) gi = obj.indexOf("\"rings\"")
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
                        // 2026-12-14 (مقاس، SecurityFixesTest): التعبير كان بلا أس، فـ`1e400` بيتقطّع
                        // رقمين `1` و`400` — الاتنين منتهيين، فالحلقة المكسورة بتعدّي الحارس.
                        val nums = rx("-?[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?").findAll(ringText)
                            .map { it.value.toFloat() }.toList()
                        if (nums.size >= 6 && nums.all { it.isFinite() }) out.add(nums.toFloatArray())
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
        var saved = false
        var fault: String? = null
        // 2026-12-14: نفس عيب `uiDir` — القراءة بترجّع `null` لمّا البلوب مش بيفكّ،
        // فالموضع بيرجع للابتدائي والمستخدم مايعرفش ليه.
        val faultsBefore = CryptoFault.count
        val v = try {
            val raw = CryptoStore.read(MAPVIEW_KEY)?.let { String(it) }
            saved = raw != null
            if (raw == null) null else {
                val p = raw.split(",")
                if (p.size != 3) null else floatArrayOf(p[0].toFloatOrNull() ?: 1f, p[1].toFloatOrNull() ?: 0f, p[2].toFloatOrNull() ?: 0f)
            }
        } catch (e: Throwable) {
            // موضع الخريطة المحفوظ مش مقروء ⇒ بيرجع للموضع الابتدائي. السبب مسجّل بدل ما يبان «المستخدم مش بيحفظ».
            ErrLog.log("MAPVIEW", "saved view unreadable: " + e.javaClass.simpleName)
            fault = ReadFail.fail("mapview", MAPVIEW_KEY, e.javaClass.simpleName)
            null
        } ?: floatArrayOf(initialScale, 0f, 0f)
        if (fault == null && !saved && CryptoFault.count > faultsBefore) {
            fault = ReadFail.fail("mapview", MAPVIEW_KEY, "البلوب موجود ومش بيفكّ: " + (CryptoFault.last ?: ""))
        }
        MapViewState(v[0], v[1], v[2], restored = saved, fault = fault)
    }
    LaunchedEffect(st.scale, st.dx, st.dy) {
        delay(400)
        val line = "${st.scale},${st.dx},${st.dy}"
        // writeAsync بيكتب على خيط الكاتب الوحيد بتاع CryptoStore (V47) — مفيش كتابة قرص على الـmain.
        runCatching { CryptoStore.writeAsync(MAPVIEW_KEY, line.toByteArray()) }
            .onFailure {
                // 2026-12-14: الرفض كان بيروح للسجل بس. الكتابة اللي بتفشل جوّه المنفّذ بتتعدّ
                // في [WriteFaults] من `CryptoStore.commit`، بس الرفض اللي بيحصل قبل ما توصل للمنفّذ ماكانش متعدّ أصلًا.
                WriteFaults.fail("mapview")
                ErrLog.log("STATE", "mapview write rejected: " + (it.message ?: it.javaClass.simpleName))
            }
    }
    return st
}

private const val MAPVIEW_KEY = "mapview"

/** حالة عرض الخريطة: تكبير + إزاحة، قابلة للتعديل من اللمس. */
class MapViewState(scale0: Float, dx0: Float, dy0: Float, val restored: Boolean = false, val fault: String? = null) {
    var scale by mutableFloatStateOf(scale0)
    var dx by mutableFloatStateOf(dx0)
    var dy by mutableFloatStateOf(dy0)
}

// ——— كاش التعابير ———
// **ليه:** `Regex("\"" + key + "\"…")` كان بيتبني **في كل نداء لكل حقل**، و`KPlaces.rows()` بتشتغل
// في `remember{}` على الخيط الرئيسي ⇒ تجميع تعبير آلاف المرات = ANR. المفتاح هنا هو نص التعبير نفسه،
// فالنتيجة نفسها بالحرف بس من غير إعادة تجميع.
private val RX_CACHE = java.util.concurrent.ConcurrentHashMap<String, Regex>()
internal fun rx(pattern: String): Regex = RX_CACHE.getOrPut(pattern) { Regex(pattern) }
