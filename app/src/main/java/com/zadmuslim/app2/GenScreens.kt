/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import zadcore.Json

/** Snapshot template: the text lines of an original view as rendered by the original app (screens_snap.json). Static: no interaction, no state. */
object Snaps {
    var raw: String = "{}"
    private var cached: Pair<String, Map<*, *>>? = null
    /** Parsed once per distinct raw text; a broken raw text throws every time (the screen then shows its safe fallback). */
    val map: Map<*, *> get() {
        val r = raw
        val c = cached
        if (c != null && c.first === r) return c.second
        // 2026-12-21 (عطل مقيس، رن 50703557973): `screens_snap.json` اتشال من الشجرة، و`txtOpt` بترجّع
        // "" للملف الغايب، فـ`Json("").parse()` بترمي `JsonError: eof` من `Showable.yes` جوّه
        // `Registry.all()` — يعني **الإقلاع** بيموت، مش شاشة واحدة: ٣٨/٣٨ تست فشلوا.
        // النص الفاضي = «مفيش ملف» ⇒ خريطة فاضية. النص المكسور اللي مش فاضي لسه بيرمي زي ما
        // `brokenSnapshotDataDoesNotCloseTheApp` بيتوقع.
        val m = if (r.isBlank()) emptyMap<Any?, Any?>() else Json(r).parse() as Map<*, *>
        cached = Pair(r, m); return m
    }
}


/**
 * 2026-12-11 (قرار الوكيل، مكتوب هنا كقاعدة دائمة): **مفيش `ScreenDef` بيتسجّل وهو معروف إنه هيرسم
 * `SnapReader.FALLBACK`.** لو النص مش موجود، الشاشة مش موجودة.
 *
 * السبب: ٢٣٠ شاشة مولّدة مالهاش نص في `screens_snap.json` ومالهاش مسار في `LegacyRoutes`، وكانت
 * بتفتح على «تعذّر تحميل محتوى هذه الشاشة» — رسالة تقول للمستخدم «فيه حاجة بايظة» في تطبيق سليم.
 *
 * `GEN_ENTRIES` بتفضل زي ما هي (٣٣٥): البيانات تفضل، الظهور يتوقف. الرجوع لأي شاشة = سطر واحد
 * لما يبقى لها نص أو مسار.
 */
/**
 * 2026-12-13 (عيب مقيس): `hifzSrs` كان ليه كومبوزابل حقيقي ([HifzDueToday]) والفلتر بيرميه لأنه
 * بيدوّر على نص لقطة أو مسار تحويل بس — يعني شاشة شغّالة ومخفيّة. الفلتر بقى بيعدّي أي معرّف
 * له جسم حقيقي في [genDefs] نفسه، مش لقطة ومش تحويل.
 */
internal val GEN_REAL_BODY: Set<String> = setOf("hifzSrs", "b3Group", "futuhat")

fun genDefs(skip: Set<String>): List<ScreenDef> =
    GEN_ENTRIES
        .filter { it.id !in skip }
        .filter { SnapReader.hasText(it.id) || LegacyRoutes.destinations.containsKey(it.id) || it.id in GEN_REAL_BODY }
        .map { g -> ScreenDef(g.id, g.probe.takeIf { it.isNotBlank() && it != "undefined" } ?: "شاشة إضافية", { g.probe }) {
        // 2026-12-12: «مراجعة الحفظ» كانت بتفتح ContentScreen — لقطة قديمة — بدل الشاشة الشغّالة.
        // وبعد توحيد المخزن (٢٠٢٦-١٢-١٢) الكارت ده بيقرا نفس جدول «ورد المراجعة» ويكتب فيه.
        // 2026-12-13 (main): «خطط الحفظ الجماعية» — جسم حقيقي محلي ([MyGroupScreen])، فالمعرّف
        // بيظهر بقرار صريح بدل ما يفضل صف في السجل بلا شاشة.
        // 2026-12-13 (main): «أطلس الفتوحات» — المصدر بقى على الشجرة (فتوح البلدان للبلاذري، `oje`،
        // ٩٢ قسمًا)، والشاشة بتفتح قارئ المكتبة على الكتاب نفسه. مفيش خريطة مرسومة بالإيد.
        if (g.id == "futuhat") {
            FutuhatScreen()
        } else if (g.id == "b3Group") {
            MyGroupScreen()
        } else if (g.id == "hifzSrs") {
            HifzDueToday(
                dark = Theme22Material.active().mode == "dark",
                fonts = rememberSkinCFonts(),
                title = g.probe,
                emptyText = "مفيش مراجعة مستحقة النهارده",
            )
        } else {
            val route = LegacyRoutes.destinations[g.id]
            if (route != null) LegacyForward(g.id, route, g.probe) else ContentScreen(g.id)
        }
    } }
