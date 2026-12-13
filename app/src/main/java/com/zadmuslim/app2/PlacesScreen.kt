/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * شاشة الأماكن: **الـ٥٣ كلهم**، مش الدبابيس بس.
 *
 * «ولا ننسى أي شيء»: المكان اللي بلا دبوس بيظهر هنا بآيته وسبب عدم الدبوس، مقسوم بتصنيفه
 * (`not_earthly` · `disputed` · `unknown`) — **مش مخفي ومش مدمج في قسم عام**.
 *
 * البحث محلي بالكامل فوق القايمة المشحونة ([KPlaces.listed])، بنفس تطبيع النص العربي اللي
 * «كمّل الآية» بيستخدمه ([zadNormAyah]) — اللي بيكتب من الذاكرة بيكتب بلا تشكيل وبإملاء مختلف.
 */

/** ارتفاع خريطة العالم في شاشة الأماكن — بانل واحد مش نص الشاشة، عشان اللستة تفضل هي الأساس. */
const val PLACES_MAP_H_DP = 240f

/** رقم السورة: الحقل، وإلا من `"سورة:آية"` (الأماكن المكتوبة في الكود عندها الآية بس). */
fun surahOf(pl: KPlace): Int =
    pl.surah.takeIf { it > 0 } ?: pl.ayah.substringBefore(':', "").toIntOrNull() ?: 0

/** رقم الآية من `"سورة:آية"`. */
fun ayahOf(pl: KPlace): Int = pl.ayah.substringAfter(':', "").toIntOrNull() ?: 0

/** قسم في الشاشة: عنوان + صفوفه. */
class PlacesSection(val title: String, val rows: List<KPlace>)

/** عنوان قسم «بلا دبوس» حسب التصنيف — **التصنيف من الحقل، مش من نص السبب**. */
fun noneSectionTitle(kind: String): String = when (kind) {
    NONE_NOT_EARTHLY -> "بلا دبوس — مش مكان أرضي"
    NONE_DISPUTED -> "بلا دبوس — موضع مختلف فيه"
    else -> "بلا دبوس — موضع غير معروف"
}

/**
 * الأقسام: على الخريطة · مناطق · وبلا دبوس بتصنيفاته.
 * **القسم الفاضي ما بيظهرش** — عنوان بقايمة فاضية بيوهم إن فيه حاجة.
 */
fun placesSections(rows: List<KPlace> = KPlaces.listed()): List<PlacesSection> {
    val out = ArrayList<PlacesSection>(6)
    val onMap = rows.filter { it.coord == COORD_POINT || it.coord == COORD_PARENT }
    if (onMap.isNotEmpty()) out.add(PlacesSection("أماكن على الخريطة", onMap))
    val regions = rows.filter { it.coord == COORD_REGION }
    if (regions.isNotEmpty()) out.add(PlacesSection("مناطق (مساحة مش نقطة)", regions))
    // التصنيفات بترتيب ثابت عشان الشاشة ما تتقافزش بين فتحة وفتحة.
    for (kind in listOf(NONE_NOT_EARTHLY, NONE_DISPUTED, NONE_UNKNOWN)) {
        val part = rows.filter { it.coord == COORD_NONE && noneKindOf(it) == kind }
        if (part.isNotEmpty()) out.add(PlacesSection(noneSectionTitle(kind), part))
    }
    // أي `none` بتصنيف غريب ما يضيعش: بينزل في قسم «غير معروف» بدل ما يختفي.
    val known = setOf(NONE_NOT_EARTHLY, NONE_DISPUTED, NONE_UNKNOWN)
    val stray = rows.filter { it.coord == COORD_NONE && noneKindOf(it) !in known }
    if (stray.isNotEmpty()) out.add(PlacesSection(noneSectionTitle(NONE_UNKNOWN), stray))
    return out
}

/** رقم عربي-هندي ← لاتيني، عشان اللي بيكتب «١٠٢» يلاقي «102». */
internal fun latinDigits(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) sb.append(if (ch in '\u0660'..'\u0669') ('0' + (ch - '\u0660')) else ch)
    return sb.toString()
}

/**
 * بحث الأماكن: بالاسم · بالسورة · برقم الآية · بنوع الموضع · وبأساس المكان.
 * **بلا نتايج لو الاستعلام فاضي** — الشاشة بتعرض الأقسام كلها في الحالة دي.
 */
fun searchPlaces(query: String, rows: List<KPlace> = KPlaces.listed(), limit: Int = 80): List<KPlace> {
    val q = zadNormAyah(latinDigits(query.trim()))
    if (q.isEmpty()) return emptyList()
    val out = ArrayList<KPlace>()
    for (pl in rows) {
        val surahName = pl.surah.takeIf { it > 0 }?.let { Data.quran.getOrNull(it - 1)?.name } ?: ""
        val hay = zadNormAyah(
            pl.id + " " + pl.basis + " " + pl.srcKind + " " + surahName + " " +
                (if (pl.ayah.isNotBlank()) pl.ayah + " " + latinDigits(ar(pl.ayah)) else "")
        )
        if (hay.contains(q)) {
            out.add(pl)
            if (out.size >= limit) return out
        }
    }
    return out
}

/**
 * المكان اللي المستخدم طلبه من الشاشة (بحث أو دوسة). الخريطة بتقراه أول ما تتركب وبتفضّيه.
 * **حالة واحدة صريحة** بدل ما نمرّر مكان في `Nav.go` اللي بياخد رقم واحد.
 */
object KMapFocus {
    @Volatile var key: String? = null

    /**
     * **بيقرا الطلب ويفضّيه في كل الحالات** — ولو مفيش هدف مطابق. قراءة من غير تفريغ بتسيب مفتاح قديم،
     * وأول فتحة خريطة بعدها بتتمركز على مكان غلط.
     */
    fun take(): String? {
        val v = key
        key = null
        return v
    }

    /** اختيار المكان وطلب فتح الخريطة عليه. */
    fun open(pl: KPlace) {
        key = pl.key.ifBlank { pl.id }
        Nav.go("kbank", 1)
    }
}

@Composable
fun PlacesScreen(modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var query by remember { mutableStateOf("") }
    val all = remember { KPlaces.listed() }
    val hits = remember(query, all) { searchPlaces(query, all) }
    val sections = remember(query, hits, all) {
        if (query.isBlank()) placesSections(all) else listOf(PlacesSection("نتايج البحث", hits))
    }
    val shown = remember(sections) { sections.sumOf { it.rows.size } }

    Column(modifier.fillMaxSize().testTag("places_root")) {
        Text(
            "أماكن القرآن والسيرة — " + ar(shown) + " من " + ar(all.size),
            color = p.ink, style = ZadStyle(ZadIdentity.Role.TITLE, d),
            modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))).testTag("places_count"),
        )
        OutlinedTextField(
            query, { query = it },
            label = { Text("ابحث باسم المكان أو السورة أو الآية") },
            textStyle = AppFont.fieldTextStyle(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3)))
                .testTag("places_q"),
        )
        // خريطة العالم بثلاث طبقات تفصيل: الدبابيس هي نفسها أماكن القرآن والسيرة، والدوس على دبوس
        // بيفتح صفحة المكان. اللستة تحت ما اتغيّرتش — الخريطة زيادة فوقها، مش بديل عنها.
        ZadWorldMap(
            modifier = Modifier.fillMaxWidth().height(dpx(PLACES_MAP_H_DP))
                .padding(horizontal = dpx(ZadIdentity.space(3))),
            onPinClick = { KPlaceDetail.open(it.key.ifBlank { it.id }) },
        )
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = dpx(ZadIdentity.space(3)))) {
            if (query.isNotBlank() && hits.isEmpty()) {
                item {
                    Text(
                        "مفيش مكان بالاسم ده. جرّب اسم تاني أو رقم سورة.",
                        color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(3))).testTag("places_empty"),
                    )
                }
            }
            for (sec in sections) {
                item(key = "sec_" + sec.title) {
                    Text(
                        sec.title + " — " + ar(sec.rows.size),
                        color = p.ink, style = ZadStyle(ZadIdentity.Role.LABEL, d),
                        modifier = Modifier.padding(top = dpx(ZadIdentity.space(3)), bottom = dpx(ZadIdentity.space(1)))
                            .testTag("places_section_" + sec.title),
                    )
                }
                for (pl in sec.rows) {
                    item(key = "pl_" + pl.key + "_" + pl.id) {
                        PlaceRow(pl, d, p)
                    }
                }
            }
        }
    }
}

/** صف مكان: الاسم · نوعه · أساسه · آيته · ومكانه على الخريطة لو ليه دبوس. */
@Composable
private fun PlaceRow(pl: KPlace, d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(1)))
            .testTag("place_" + pl.key.ifBlank { pl.id })
    ) {
        Text(
            pl.id + (if (pl.srcKind.isNotBlank()) " · " + pl.srcKind else ""),
            color = p.ink, style = ZadStyle(ZadIdentity.Role.BODY, d),
        )
        // **الأساس إجباري** — كل صف بيقول من فين جاء المكان.
        Text(
            KPlaces.basisLine(pl) ?: "",
            color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
        )
        // الآية لو موجودة · والسبب لو المكان بلا دبوس.
        if (pl.ayah.isNotBlank()) {
            Text(
                "آية " + ar(pl.ayah) + (pl.src.takeIf { it.isNotBlank() }?.let { " · " + it } ?: ""),
                color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            )
        }
        if (pl.coord == COORD_NONE && pl.whyNoPin.isNotBlank()) {
            Text(
                "بلا دبوس: " + pl.whyNoPin,
                color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            )
        }
        // **التفاصيل لكل مكان** — الصفحة بقت بتملا نفسها من المصدر (أساس + نص الآية)، فمفيش مكان
        // بيودي لصفحة مقطوعة، ومفيش مكان بيتشال من القايمة.
        ZadTextButton({ KPlaceDetail.open(pl.key.ifBlank { pl.id }) },
            Modifier.testTag("place_detail_btn_" + pl.key.ifBlank { pl.id })) {
            Text("التفاصيل")
        }
        if (pl.coord == COORD_POINT || pl.coord == COORD_PARENT || pl.coord == COORD_REGION) {
            ZadTextButton({ KMapFocus.open(pl) }, Modifier.testTag("place_map_" + pl.key.ifBlank { pl.id })) {
                Text("على الخريطة")
            }
        }
        // **«اقرأ الآية» بس للمكان اللي ليه آية:** الـ١١ صف سيرة `ayah = null`، فزرار بيوّدي لأول
        // السورة أو لآية غلط أسوأ من زرار مش موجود.
        val surah = surahOf(pl)
        val ayah = ayahOf(pl)
        if (surah > 0 && ayah > 0) {
            ZadTextButton({
                QuranOpen.request(ayah, surah)
                Nav.go("surah", surah)
            }, Modifier.testTag("place_ayah_" + pl.key.ifBlank { pl.id })) {
                Text("اقرأ الآية")
            }
        }
    }
}
