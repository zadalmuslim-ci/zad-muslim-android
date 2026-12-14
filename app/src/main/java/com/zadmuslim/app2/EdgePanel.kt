/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/**
 * الحرف الجانبي واللوحة السريعة — ميزة «Nudge Edge».
 *
 * **مشكلة الإيماءات، وحلّها بالترتيب:**
 *  ١. **الحافة بتاعة النظام.** أندرويد ١٠+ بيسحب «رجوع» من حرف الشاشة. فالحرف هنا **مش على الحرف**:
 *     بيقعد بعد منطقة إيماءة النظام (system gesture insets من النافذة) وبحد أدنى [MIN_INSET_DP]،
 *     والسحب اللي بيبدأ من الحرف نفسه بيسيب النظام يتصرّف فيه. الدليل: تست بيبدأ السحب من x=1dp.
 *  ٢. **مساحة لمس صغيرة، مش الحافة كلها.** [HIT_W_DP]×[HIT_H_DP] في نص الشاشة. أي سحب بره المستطيل
 *     ده مش بتاعنا خالص.
 *  ٣. **عتبة تفتيح مقصودة.** [ACTIVATION_DP] أفقي للداخل، وأفقي أكتر من ١٫٥× الرأسي. سحب مايل
 *     أو رأسي ما بيفتحش.
 *  ٤. **القارئ ما بيتغيّرش فيه حاجة.** في شاشة المصحف (قلب الصفحة بسحب أفقي) الحرف **ما بيسحبش خالص**:
 *     كل اللي بيعمله إنه **يتفرّج** على اللمسة بلا استهلاك ([watchTap])، فلمسة واحدة بتفتح اللوحة،
 *     والسحب الأفقي بيوصل لقلب الصفحة زي ما هو. تست بيقيس الاتنين.
 *  ٥. **اللوحة نفسها ما بتسرقش سحب.** الستارة بتقفل بلمسة **بلا استهلاك**، ومحتوى اللوحة في
 *     `LazyColumn`، فالسحب جواها بيسكرول عادي. تست بيقيس إن السحب جوه اللوحة بيسكرول وما بيقفلهاش.
 *
 * **التنقّل ما بيتغيّرش:** اللوحة طبقة فوق الشجرة. فتحها وقفلها مش بيمسّوا [Nav] ولا الـback stack،
 * فالمستخدم بيرجع بالظبط على الشاشة اللي كان فيها.
 */
object EdgePanel {

    /** حالة اللوحة. بتتكتب من معالِجات اللمس بس (main thread)، ومفيش نسخة تانية للحالة. */
    val open = mutableStateOf(false)

    /**
     * تفتيح اللوحة من أي مكان. SAFE-MAIN: بتتنادى من معالِجات لمس (onClick/pointerInput) بس،
     * فالحالة بتتكتب على الـmain thread — نفس عقد [Nav.go].
     */
    fun show() {
        // SAFE-MAIN: معالِجات لمس بس.
        open.value = true
    }

    /** قفل اللوحة. SAFE-MAIN: نفس العقد — من معالِجات لمس بس. */
    fun close() {
        // SAFE-MAIN: معالِجات لمس بس.
        open.value = false
    }

    /** أقل مسافة من حرف الشاشة — أكبر من منطقة إيماءة النظام دايمًا. */
    const val MIN_INSET_DP = 24f

    /** مستطيل اللمس: عرض وارتفاع. */
    const val HIT_W_DP = 40f
    const val HIT_H_DP = 96f

    /** الشكل المرئي: شريط رفيع وسهم للداخل. */
    const val VISUAL_W_DP = 6f
    const val VISUAL_H_DP = 64f

    /** عتبة التفتيح: سحب أفقي للداخل بالمسافة دي، وأفقي أكتر من ١٫٥× الرأسي. */
    const val ACTIVATION_DP = 28f

    /** عرض اللوحة. */
    const val PANEL_W_DP = 320f

    /** مدة ظهور اللوحة — من نفس مزاج حركة الاتجاه. */
    const val ANIM_MS = 180

    /**
     * قرار التفتيح كدالة خالصة: [inwardPx] المسافة للداخل (دايمًا موجبة لو السحب جوّه)،
     * [crossPx] الحركة العمودية، [activationPx] العتبة. بتتقاس على JVM بلا واجهة.
     */
    fun dragOpens(inwardPx: Float, crossPx: Float, activationPx: Float): Boolean =
        inwardPx >= activationPx && inwardPx > 1.5f * kotlin.math.abs(crossPx)

    /** الشاشات اللي قلب الصفحة فيها بسحب أفقي — الحرف فيها بيلمس بس وما بيسحبش. */
    fun isReaderRoute(id: String?): Boolean = id == "mushaf"
}

/**
 * بيقيس ضغطة **بلا ما يستهلك أي حدث**: كل حاجة بتوصل للطبقات اللي تحت.
 * ده اللي بيخلّي قلب صفحة المصحف شغال والحرف فوقه.
 */
private suspend fun PointerInputScope.watchTap(onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var moved = 0f
        var consumed = false
        var pressed = true
        while (pressed) {
            val ev = awaitPointerEvent()
            val change = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed) consumed = true
            val d = change.position - down.position
            moved = maxOf(moved, kotlin.math.sqrt(d.x * d.x + d.y * d.y))
            if (!change.pressed) pressed = false
        }
        // اللي تحت لو استهلك اللمسة، دي مش لمستنا: الحرف ما بياخدش لمسة من عنصر شغّال تحته.
        if (!consumed && moved <= viewConfiguration.touchSlop * 2f) onTap()
    }
}

/** «باقي ١:٢٤:٠٥» — أرقام عربية، ومن غير أرقام مخترعة لو الوقت فات. */
internal fun countdownText(remainingMs: Long): String {
    if (remainingMs <= 0L) return "دخل وقتها"
    val total = remainingMs / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    val body = if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    return "باقي " + ar(body)
}

/**
 * الحرف واللوحة فوق الشجرة كلها. [reader] = الشاشة الحالية بتقلب صفحات بسحب أفقي.
 */
@Composable
fun EdgeHandleHost(reader: Boolean, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val density = LocalDensity.current
    val view = LocalView.current
    val openNow = EdgePanel.open.value
    // بعد منطقة إيماءة النظام، وبحد أدنى محسوب — مش على الحرف.
    // القراءة من نافذة الشاشة نفسها بالبكسل (`systemGestureInsets`، من API 29): رقم جاهز بلا أي
    // استنتاج أنواع من Compose، وصفر على المضيف اللي ما بيردّش — وقتها الأرضية هي الحاكمة.
    val gestureRightPx = remember(view) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            view.rootWindowInsets?.systemGestureInsets?.right ?: 0
        } else 0
    }
    val insetDp = with(density) {
        val floor = dpx(EdgePanel.MIN_INSET_DP).toPx()
        maxOf(gestureRightPx.toFloat(), floor).toDp()
    }
    val activationPx = with(density) { dpx(EdgePanel.ACTIVATION_DP).toPx() }
    Box(modifier.fillMaxSize()) {
        if (!openNow) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = insetDp)
                    .width(dpx(EdgePanel.HIT_W_DP))
                    .height(dpx(EdgePanel.HIT_H_DP))
                    .testTag("edge_handle")
                    .semantics { contentDescription = "اللوحة السريعة" }
                    // لمسة بتفتح — بلا استهلاك، فالقارئ ما بيتأثرش.
                    .pointerInput(reader) { watchTap { EdgePanel.show() } }
                    // سحب للداخل بيفتح — بره القارئ بس.
                    .pointerInput(reader) {
                        if (reader) return@pointerInput
                        var dx = 0f
                        var dy = 0f
                        detectDragGestures(
                            onDragStart = {
                                dx = 0f
                                dy = 0f
                            },
                            onDragEnd = {
                                // RTL: «للداخل» = ناحية اليسار = dx سالب.
                                if (EdgePanel.dragOpens(-dx, dy, activationPx)) EdgePanel.show()
                            },
                            onDrag = { change, amount ->
                                dx += amount.x
                                dy += amount.y
                                change.consume()
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(width = dpx(EdgePanel.VISUAL_W_DP), height = dpx(EdgePanel.VISUAL_H_DP))) {
                    val r = size.width / 2f
                    drawRoundRect(color = p.primary.copy(alpha = 0.85f), cornerRadius = CornerRadius(r, r))
                    val cx = size.width / 2f
                    val arrow = Path().apply {
                        moveTo(cx + size.width * 0.10f, size.height * 0.42f)
                        lineTo(cx - size.width * 0.10f, size.height * 0.50f)
                        lineTo(cx + size.width * 0.10f, size.height * 0.58f)
                    }
                    drawPath(arrow, p.onPrimary, style = Stroke(width = size.width * 0.16f))
                }
            }
        }
        AnimatedVisibility(
            visible = openNow,
            enter = fadeIn(tween(EdgePanel.ANIM_MS)) +
                slideInHorizontally(tween(EdgePanel.ANIM_MS)) { it / 3 },
            exit = fadeOut(tween(EdgePanel.ANIM_MS)),
        ) {
            Box(Modifier.fillMaxSize()) {
                // الستارة **جانب** اللوحة مش تحتها: مفيش تراكب، فمفيش لمسة على المحتوى بتقفل اللوحة،
                // والسحب جوّاها بيسكرول عادي. (RTL: اللوحة على اليمين، والستارة بتاخد الباقي.)
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(start = dpx(EdgePanel.PANEL_W_DP))
                        .background(p.ink.copy(alpha = 0.30f))
                        .testTag("edge_scrim")
                        .pointerInput(Unit) { watchTap { EdgePanel.close() } },
                )
                CardGlass(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight(0.92f)
                        .width(dpx(EdgePanel.PANEL_W_DP))
                        .padding(vertical = dpx(ZadIdentity.space(4)))
                        .testTag("edge_panel"),
                ) {
                    EdgePanelBody(onClose = { EdgePanel.close() })
                }
            }
        }
    }
}

@Composable
private fun EdgePanelBody(onClose: () -> Unit) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val ctx = LocalContext.current
    // العدّاد التنازلي بيتحرّك كل ثانية **بس واللوحة مفتوحة**: الـeffect بيتعاد كل ثانية،
    // وأول ما اللوحة تقفل بيرجع فورًا من غير ما يجدّد نفسه (نفس نمط الرئيسية الزخرفية).
    var now by remember { mutableLongStateOf(AppClock.nowMillis(ctx)) }
    LaunchedEffect(now) {
        if (!EdgePanel.open.value) return@LaunchedEffect
        delay(1000L)
        now = AppClock.nowMillis(ctx)
    }
    // الصلاة القادمة من نفس مصدر الشاشة والودجت — مرة واحدة لكل فتحة.
    val next = remember { Guard.safe("panel-prayer", Triple("المواقيت", "غير متاحة الآن", false)) { NextPrayer.compute(ctx) } }
    val at = remember { Guard.safe("panel-next-at", null as Long?) { NextPrayer.nextAt(ctx) } }
    val tasbihStamp = Tasbih.version.intValue
    val tasbih = remember(tasbihStamp) { Tasbih.count(ctx) }
    LazyColumn(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(3))).testTag("edge_panel_list")) {
        item(key = "head") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ZadType("اللوحة السريعة", ZadIdentity.Role.TITLE, d, p.ink, tag = "edge_title")
                Spacer(Modifier.weight(1f))
                ZadTextButton(onClick = onClose, modifier = Modifier.testTag("edge_close")) { Text("إغلاق") }
            }
        }
        item(key = "prayer") {
            Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))).testTag("panel_prayer")) {
                ZadType("الصلاة الجاية", ZadIdentity.Role.CAPTION, d, p.inkMuted)
                ZadType(next.first + " · " + next.second, ZadIdentity.Role.HEADLINE, d, p.ink, tag = "panel_prayer_name")
                ZadType(
                    text = if (at == null) "الوقت مش متاح دلوقتي" else countdownText(at - now),
                    role = ZadIdentity.Role.BODY,
                    d = d,
                    color = p.primaryInk,
                    tag = "panel_countdown",
                )
            }
        }
        item(key = "tasbih") {
            Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4))).testTag("panel_tasbih")) {
                ZadType("السبحة", ZadIdentity.Role.CAPTION, d, p.inkMuted)
                ZadType(ar(tasbih), ZadIdentity.Role.DISPLAY, d, p.ink, tag = "panel_tasbih_count")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ZadFilledButton(
                        onClick = {
                            if (Tasbih.bump(ctx)) Tasbih.version.intValue = Tasbih.version.intValue + 1
                        },
                        modifier = Modifier.testTag("panel_tasbih_add"),
                    ) { Text("سبّح") }
                    ZadTextButton(
                        onClick = {
                            if (Tasbih.reset(ctx)) Tasbih.version.intValue = Tasbih.version.intValue + 1
                        },
                        modifier = Modifier.testTag("panel_tasbih_reset"),
                    ) { Text("تصفير") }
                }
            }
        }
        item(key = "ward") {
            Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4)))) {
                WardTodayCard(
                    onOpen = { id, a ->
                        EdgePanel.close()
                        Nav.go(id, a)
                    },
                )
            }
        }
        item(key = "foot") {
            ZadType(
                "اللوحة بتفتح فوق الشاشة اللي إنت فيها — قفلها بيرجّعك لنفس المكان.",
                ZadIdentity.Role.CAPTION,
                d,
                p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(4))),
                tag = "panel_foot",
            )
        }
    }
}

/**
 * عدّاد السبحة بتاع اللوحة — ضغطة واحدة = واحدة، والعدد بيتحفظ في المخزن المشفّر
 * (نفس `filesDir/enc` بتاع باقي الإعدادات). شاشة «السبحة الإلكترونية» القديمة ما اتلمستش.
 */
object Tasbih {

    /** مفتاح المخزن المشفّر. */
    const val KEY = "tasbih.count"

    /** سقف العدّاد — حماية من رقم تالف في الملف، مش حد شرعي. */
    const val MAX = 1_000_000

    /** رقم إصدار بيتزوّد بعد أي ضغطة، فاللي بيعرض العدد بيعيد الرسم. */
    val version = mutableIntStateOf(0)

    @Volatile private var cache: Int = -1

    /** العدد الحالي — من الذاكرة، وأول مرة من المخزن (قيمة تالفة ⇒ صفر + سطر في السجل). */
    fun count(context: android.content.Context? = null): Int {
        if (cache >= 0) return cache
        val raw = Guard.safe("tasbih-read", null as ByteArray?) { CryptoStore.read(KEY) }
        val v = raw?.let { String(it, Charsets.UTF_8).trim().toIntOrNull() } ?: 0
        cache = v.coerceIn(0, MAX)
        return cache
    }

    /** ضغطة واحدة. الحفظ على طابور المخزن (مش على خيط الرسم). */
    fun bump(context: android.content.Context): Boolean {
        val next = (count(context) + 1).coerceAtMost(MAX)
        cache = next
        Guard.safe("tasbih-write", Unit) { CryptoStore.writeAsync(KEY, next.toString().toByteArray(Charsets.UTF_8)) }
        return true
    }

    /** تصفير. */
    fun reset(context: android.content.Context): Boolean {
        cache = 0
        Guard.safe("tasbih-write", Unit) { CryptoStore.writeAsync(KEY, "0".toByteArray(Charsets.UTF_8)) }
        return true
    }

    /** للاختبارات: ينسى الذاكرة كأن العملية بدأت من جديد. */
    internal fun forget() {
        cache = -1
    }
}
