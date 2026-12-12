/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * صفحة تفاصيل المكان — **صفحة، مش كارت صغير**.
 *
 * المحتوى بيوصل ٢٠ سطر (ملخص · آيات بنصها · قصة · تفسير · مصادر · أماكن مرتبطة)، فالصفحة بسكرول
 * من أول سطر، والآيات في **صندوق مميز** (خلفية ورقي + خط المصحف) مش نص وسط الكلام.
 *
 * المصدر: `places_content.js` (محتوى غني لبعض الأماكن) — والربط بـ`places_all.js` **بالـ`id`**،
 * فلو الملفين اتدمجوا بعدين، القارئ ده بيتشال وخلاص.
 */

/** المكان اللي الصفحة بتعرضه — حالة صريحة واحدة بدل ما نمرّر مفتاح في `Nav.arg`. */
object KPlaceDetail {
    @Volatile private var pending: String = ""

    fun open(key: String) {
        pending = key
        Nav.go("placeDetail", 1)
    }

    fun consume(): String {
        val v = pending
        pending = ""
        return v
    }
}

/** مفتاح «المدينة» في `places_all.js` — المدخل الكتالوجي `placeItem`. */
const val PLACE_MADINAH = "madinah"

/**
 * عنوان المكان لمفتاح معيّن — **نفس التعبير اللي الشاشة بترسمه**.
 * موجود عشان مدخل الكتالوج يعرّف بروبه من نفس المصدر: بروب بيحسب حاجة تانية غير المرسومة = وعد كاذب.
 */
fun placeTitle(key: String): String {
    val c = KPlaceContent.of(key)
    val pl = KPlaces.listed().firstOrNull { it.key.ifBlank { it.id } == key }
    return c?.name ?: pl?.id ?: "مفيش تفاصيل للمكان ده."
}

/**
 * تفاصيل مكان واحد. [fixedKey] بيخلّي الشاشة تعرض مكانًا محددًا بدل اللي جاي من التنقّل —
 * ده اللي بيسمح لمدخل الكتالوج «المدينة المنورة» يفتح صفحتها هي بالذات.
 */
@Composable
fun PlaceDetailScreen(modifier: Modifier = Modifier, fixedKey: String? = null) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val key = remember { fixedKey ?: KPlaceDetail.consume() }
    val c = remember(key) { KPlaceContent.of(key) }
    val hist = remember(key) { KPlaceHist.of(key) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val places = remember { KPlaces.listed() }
    val pl = remember(key, places) { places.firstOrNull { it.key.ifBlank { it.id } == key } }

    if (c == null && pl == null) {
        Text(
            "مفيش تفاصيل للمكان ده.",
            color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.BODY, d),
            modifier = modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))).testTag("place_detail_missing"),
        )
        return
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("place_detail_root")) {
        Text(
            placeTitle(key),
            color = p.ink, style = ZadStyle(ZadIdentity.Role.HEADLINE, d),
            modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))).testTag("place_detail_title"),
        )
        // الملخص
        if (!c?.summary.isNullOrBlank()) {
            Text(
                c?.summary.orEmpty(), color = p.ink, style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                    .padding(bottom = dpx(ZadIdentity.space(2))),
            )
        }
        // الأساس من قايمة الأماكن — سطر إجباري
        if (pl != null) {
            Text(
                KPlaces.basisLine(pl) ?: "", color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                    .padding(bottom = dpx(ZadIdentity.space(2))),
            )
        }
        // **الآيات بنصها في صندوق مميز** — مش وسط الكلام.
        // **مكان بلا محتوى غني (٤٣ من ٥٣):** بنعرض اللي موجود فعلًا — نص الآية بالحرف من المصحف
        // المشحون، وأسماء المجموعة — وبعدها سطر صادق إن التفصيل لسه مش متحقّق. **صفر تأليف.**
        if (c == null && pl != null) {
            val ayahNo = pl.ayah.substringAfter(':', "").substringBefore('-').toIntOrNull() ?: 0
            val verse = remember(pl) { KPlaceVerse.text(Data.quran, pl.surah, ayahNo) }
            if (!verse.isNullOrBlank()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                        .padding(vertical = dpx(ZadIdentity.space(1)))
                        .background(p.raised, zadShape(d, 12))
                        .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 12))
                        .padding(dpx(ZadIdentity.space(2)))
                        .testTag("place_detail_verse")
                ) {
                    Text(verse, color = p.ink, style = ZadStyle(ZadIdentity.Role.QURAN, d))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            KPlaceVerse.where(Data.quran, pl.surah, ayahNo), color = p.inkMuted,
                            style = ZadStyle(ZadIdentity.Role.CAPTION, d), modifier = Modifier.weight(1f),
                        )
                        ZadTextButton({
                            QuranOpen.request(ayahNo, pl.surah)
                            Nav.go("surah", pl.surah)
                        }, Modifier.testTag("place_detail_verse_go")) { Text("اقرأ في المصحف") }
                    }
                }
            }
            val siblings = remember(pl) {
                if (pl.group.isBlank()) emptyList()
                else KPlaces.listed().filter { it.group == pl.group && it.id != pl.id }.map { it.id }
            }
            if (siblings.isNotEmpty()) {
                Text(
                    "أسماء تانية لنفس المكان: " + siblings.joinToString(" · "),
                    color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                        .padding(bottom = dpx(ZadIdentity.space(2))).testTag("place_detail_siblings"),
                )
            }
            // **المصادر التاريخية لمواضع السيرة (١١ موضع):** ٨ بمصدر كلاسيكي بصفحة، و٣ حالة فاضية
            // صادقة. النص **بالحرف**، واسم الكتاب والصفحة معروضين للمستخدم مش مخفيين.
            if (hist != null) {
                if (hist.verified) {
                    SectionTitle("من المصادر", d, p)
                    Text(
                        hist.text, color = p.ink, style = ZadStyle(ZadIdentity.Role.BODY, d),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                            .padding(bottom = dpx(ZadIdentity.space(1))).testTag("place_detail_hist"),
                    )
                    Text(
                        "المصدر: " + hist.source + (if (hist.page.isNotBlank() && hist.page != "—") " — " + hist.page else ""),
                        color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                            .padding(bottom = dpx(ZadIdentity.space(1))).testTag("place_detail_hist_source"),
                    )
                    if (hist.url.isNotBlank()) {
                        ZadTextButton({ uri.openUri(hist.url) },
                            Modifier.testTag("place_detail_hist_link")) { Text("افتح صفحة المصدر") }
                    }
                } else {
                    // **حالة فاضية صادقة:** مفيش مصدر متحقّق — بنقول ليه، ما بنلفّقش نص ولا بنشيل المكان.
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                            .padding(vertical = dpx(ZadIdentity.space(1)))
                            .background(p.raised, zadShape(d, 12))
                            .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 12))
                            .padding(dpx(ZadIdentity.space(2))).testTag("place_detail_hist_empty")
                    ) {
                        Text(
                            hist.text, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        )
                        if (hist.source.isNotBlank()) {
                            Text(
                                hist.source, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                            )
                        }
                    }
                }
            }
            if (hist == null) {
                Text(
                    "التفصيل والملاحظات للمكان ده لسه مش متحقّقة — اللي فوق من المصدر مباشرة.",
                    color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                        .padding(bottom = dpx(ZadIdentity.space(2))).testTag("place_detail_thin"),
                )
            }
        }
        for (r in c?.refs ?: emptyList()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                    .padding(vertical = dpx(ZadIdentity.space(1)))
                    .background(p.raised, zadShape(d, 12))
                    .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 12))
                    .padding(dpx(ZadIdentity.space(2)))
                    .testTag("place_detail_ayah_" + r.ref)
            ) {
                Text(
                    r.text, color = p.ink, style = ZadStyle(ZadIdentity.Role.QURAN, d),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "آية " + ar(r.ref), color = p.inkMuted,
                        style = ZadStyle(ZadIdentity.Role.CAPTION, d), modifier = Modifier.weight(1f),
                    )
                    ZadTextButton({
                        QuranOpen.request(r.ayah, r.surah)
                        Nav.go("surah", r.surah)
                    }, Modifier.testTag("place_detail_go_" + r.ref)) { Text("اقرأ في المصحف") }
                }
            }
        }
        // القصة
        if (!c?.story.isNullOrBlank()) {
            SectionTitle("القصة", d, p)
            Text(
                c?.story.orEmpty(), color = p.ink, style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                    .padding(bottom = dpx(ZadIdentity.space(2))),
            )
        }
        // التفسير — **فاضي معناه لسه مش متحقّق، مش «مفيش تفسير»**.
        val tafsir = c?.tafsir ?: emptyList()
        SectionTitle(if (tafsir.isEmpty()) "التفسير (لسه مش متحقّق)" else "التفسير", d, p)
        for (t in tafsir) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                    .padding(bottom = dpx(ZadIdentity.space(2))).testTag("place_detail_tafsir_" + t.scholar)
            ) {
                Text(t.scholar + (if (t.book.isNotBlank()) " — " + t.book else ""),
                    color = p.ink, style = ZadStyle(ZadIdentity.Role.LABEL, d))
                Text(t.text, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d))
            }
        }
        // المصادر
        val sources = c?.sources ?: emptyList()
        if (sources.isNotEmpty()) {
            SectionTitle("المصادر", d, p)
            Text(
                sources.joinToString(" · "), color = p.inkMuted,
                style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3))),
            )
        }
        // الأماكن المرتبطة — بتنقل لصفحة المكان التاني
        val related = (c?.related ?: emptyList()).mapNotNull { id -> places.firstOrNull { it.key == id } }
        if (related.isNotEmpty()) {
            SectionTitle("أماكن مرتبطة", d, p)
            for (r in related) {
                ZadTextButton({ KPlaceDetail.open(r.key) }, Modifier.testTag("place_detail_rel_" + r.key)) {
                    Text(r.id)
                }
            }
        }
        // **«على الخريطة»** — الصفحة دي جزء من الخريطة، مش شاشة منفصلة عنها.
        if (pl != null) {
            ZadTextButton({ KMapFocus.open(pl) }, Modifier.testTag("place_detail_map")) {
                Text("على الخريطة")
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    Text(
        title, color = p.ink, style = ZadStyle(ZadIdentity.Role.LABEL, d),
        modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))),
    )
}
