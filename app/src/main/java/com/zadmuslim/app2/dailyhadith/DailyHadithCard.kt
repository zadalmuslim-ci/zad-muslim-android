/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.dailyhadith

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import com.zadmuslim.app2.ZadCard
import com.zadmuslim.app2.ZadIdentity
import com.zadmuslim.app2.ZadType
import com.zadmuslim.app2.dpx
import com.zadmuslim.app2.zadClickable
import com.zadmuslim.app2.zadPalette
import zadcore.IsnadParser

/**
 * كارت «حديث اليوم» على الرئيسية: المتن، ودرجته، ومصدره — وفوقهم زخرفة مرسومة.
 *
 * النص من [DailyHadithEntry.text] اللي مولَّد من الحزمة المشحونة حرفيًا. الكارت بيعرض **المتن**
 * المستخرج بـ[IsnadParser] (نفس المستخرج اللي شاشة الحديث بتستعمله)، والمتن ده جزء من النص نفسه مش نص تاني.
 * لو الاستخراج ما طلّعش متنًا، الكارت بيرجع للنص كامل — مفيش نص بديل مكتوب بالإيد في أي حالة.
 *
 * الزخرفة رسم (خطوط ومعينات) مش صورة: بتتلوّن من لوحة السمة، فبتفضل متناسقة مع الـ٣٧ سمة.
 */
@Composable
fun DailyHadithCard(
    entry: DailyHadithEntry?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    // 2026-12-13: المتن بيتحسب **مرة واحدة** لكل حديث وبيتخزن. قبل كده كان بيتحسب وقت الرسم، و`IsnadParser`
    // بسقف ٥٠ مللي (حالة TIMEOUT بترجّع النص كامل) — فنفس الحديث كان بيطلع بمتن تارة وبسند تارة على جهاز مشغول.
    val body = remember(entry) { entry?.let { matnCached(it) } ?: "" }
    ZadCard(
        d, p,
        modifier.fillMaxWidth()
            .zadClickable(onClick = onOpen)
            // G87: هدف اللمس ٤٨ بعد الـclickable، وإلا البوابة بتقرا المسار بلا توكن لمس.
            .heightIn(min = dpx(com.zadmuslim.app2.DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .testTag("home_daily_hadith"),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            ZadType("حديث اليوم", ZadIdentity.Role.LABEL, d, p.inkMuted, tag = "home_hadith_head")
            if (entry != null && entry.grade.isNotEmpty())
                ZadType(entry.grade, ZadIdentity.Role.CAPTION, d, p.primaryInk, tag = "home_hadith_grade")
        }
        HadithOrnament(p.primary, p.border, Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))))
        if (entry == null) {
            ZadType(DailyHadith.EMPTY, ZadIdentity.Role.BODY, d, p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("home_hadith_empty"))
            return@ZadCard
        }
        ZadType(body, ZadIdentity.Role.BODY, d, p.ink,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("home_hadith_text"))
        ZadType(entry.source, ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("home_hadith_source"))
        // مسافة سفلية: السطر ده كان ملزوق في حد الكارت (شوفناه في الرسم 2026-12-13).
        ZadType(entry.gradeBasis, ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1)), bottom = dpx(ZadIdentity.space(2)))
                .testTag("home_hadith_grade_basis"))
    }
}

/**
 * كاش المتن: أول حساب هو اللي بيتعرض على طول، مش كل رسم بيحسب من جديد.
 *
 * **المفتاح قيمي** (`id` + نص الحديث بالحرف)، مش مقارنة مرجعية: كائنين بنفس القيمة ومختلفين في المرجع
 * بيدّوا كاش-hit، فلو الكومبوزر أعاد بناء المدخل كل رسم الكاش بيفضل شغّال. والمفتاح بيحمل النص نفسه
 * مش بصمته، فمفيش احتمال تصادم يخلّي حديث ياخد متن حديث تاني. الكاش لمدخل واحد كفاية — الكارت بحديث يوم.
 */
@Volatile private var cachedKey: String = ""
@Volatile private var cachedBody: String = ""

/** عدد الحسابات الفعلية للمتن — التست بيقيس بيه إن ١٠٠ رسم = حساب واحد. */
@Volatile var matnComputations: Int = 0
    private set

fun matnCached(entry: DailyHadithEntry): String {
    val k = entry.id.toString() + "\u0000" + entry.text
    if (cachedKey == k && cachedBody.isNotEmpty()) return cachedBody
    val v = matnOf(entry)
    matnComputations += 1
    cachedKey = k
    cachedBody = v
    return v
}

/** المتن من النص الأصلي، وإلا النص كامل. مش بيكتب حرف من عنده. */
fun matnOf(entry: DailyHadithEntry): String {
    val parsed = IsnadParser.parse(entry.text)
    val m = parsed.matn.trim()
    return if (m.isNotEmpty() && entry.text.contains(m)) m else entry.text.trim()
}

/**
 * زخرفة الكارت: إطار شعرة بزوايا مقصوصة، ومعين في النص فوق، وثلاث نقاط تحته.
 * كل المقاسات نسبة من عرض الكارت، فالشكل واحد على أي مقاس شاشة.
 */
// 2026-12-13: `invisibleToUser()` في semantics بقت @ExperimentalComposeUiApi، والـciTest بيكومبايلها
// كخطأ مش تحذير ⇒ :app:compileCiTestKotlin فشل على السطر 95. نفس النمط الموجود في TestTagResourceIds.kt:16.
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HadithOrnament(accent: Color, line: Color, modifier: Modifier = Modifier) {
    // الزخرفة ديكور: بتتشال من شجرة القارئ الشاشي عشان ما تقرأش حاجة مالهاش معنى.
    Canvas(modifier.height(dpx(26f)).testTag("hadith_ornament").semantics { invisibleToUser() }) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val ink = line.copy(alpha = 0.9f)
        val arm = w * 0.30f
        // خطان أفقيان بينهم معين في النص.
        drawLine(ink, Offset(0f, cy), Offset(w / 2f - h * 0.55f, cy), 1.2f)
        drawLine(ink, Offset(w / 2f + h * 0.55f, cy), Offset(w, cy), 1.2f)
        val r = h * 0.26f
        val dia = Path().apply {
            moveTo(w / 2f, cy - r); lineTo(w / 2f + r, cy); lineTo(w / 2f, cy + r); lineTo(w / 2f - r, cy); close()
        }
        drawPath(dia, accent, style = Stroke(width = 1.6f))
        drawPath(dia, accent.copy(alpha = 0.12f))
        // ثلاث نقاط صغيرة تحت المعين — إيقاع خفيف مش زحمة.
        for (i in -1..1) {
            val x = w / 2f + i * (w * 0.02f)
            drawCircle(ink, radius = 1.4f, center = Offset(x, h - 2f))
        }
        // زاويتان مقطوعتان على الطرفين.
        drawRect(line.copy(alpha = 0.5f), topLeft = Offset(0f, cy - h * 0.12f), size = Size(h * 0.12f, h * 0.24f), style = Stroke(1f))
        drawRect(line.copy(alpha = 0.5f), topLeft = Offset(w - h * 0.12f, cy - h * 0.12f), size = Size(h * 0.12f, h * 0.24f), style = Stroke(1f))
    }
}
