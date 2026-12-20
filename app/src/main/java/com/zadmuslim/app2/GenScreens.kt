/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
    val map: Map<*, *> get() { val c = cached; if (c != null && c.first === raw) return c.second; val m = Json(raw).parse() as Map<*, *>; cached = Pair(raw, m); return m }
}


/**
 * 2026-12-11 (قرار المالك، مكتوب هنا كقاعدة دائمة): **مفيش `ScreenDef` بيتسجّل وهو معروف إنه هيرسم
 * `SnapReader.FALLBACK`.** لو النص مش موجود، الشاشة مش موجودة.
 *
 * السبب: ٢٣٠ شاشة مولّدة مالهاش نص في `screens_snap.json` ومالهاش مسار في `LegacyRoutes`، وكانت
 * بتفتح على «تعذّر تحميل محتوى هذه الشاشة» — رسالة تقول للمستخدم «فيه حاجة بايظة» في تطبيق سليم.
 *
 * `GEN_ENTRIES` بتفضل زي ما هي (٣٣٥): البيانات تفضل، الظهور يتوقف. الرجوع لأي شاشة = سطر واحد
 * لما يبقى لها نص أو مسار.
 */
fun genDefs(skip: Set<String>): List<ScreenDef> =
    GEN_ENTRIES
        .filter { it.id !in skip }
        .filter { SnapReader.hasText(it.id) || LegacyRoutes.destinations.containsKey(it.id) }
        .map { g -> ScreenDef(g.id, g.probe.takeIf { it.isNotBlank() && it != "undefined" } ?: "شاشة إضافية", { g.probe }) {
        // 2026-12-12: «مراجعة الحفظ» كانت بتفتح ContentScreen — لقطة قديمة — بدل الشاشة الشغّالة
        // (HifzDueToday فوق HifzSrs). المستخدم بيدوّرها، بيلاقيها، وبيفتحها فيلاقي حاجة تانية.
        if (g.id == "hifzSrs") {
            HifzDueToday(
                dark = Theme22Material.active().mode == "dark",
                fonts = rememberSkinCFonts(),
                title = g.probe,
                emptyText = "مفيش مراجعة مستحقة النهارده",
            )
        } else {
            val route = LegacyRoutes.destinations[g.id]
            if (route != null) RoutedLegacyScreen(g.id, route, g.probe) else ContentScreen(g.id)
        }
    } }
