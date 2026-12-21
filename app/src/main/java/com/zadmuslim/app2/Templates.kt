package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** One row of data shown by a template: a title, an optional subtitle and an optional detail body. */
class Row(val title: String, val sub: String? = null, val body: String? = null)

/**
 * الصف الواحد في القوالب: العنوان بدور TITLE والشرح بدور CAPTION من سلّم الاتجاه،
 * والارتفاع والمسافات من [DesignTokens] و[ZadIdentity.space]، والفاصل من [ZadRule].
 * مفيش صف Material ولا خط Material هنا: القوالب دي بترسم ٦ شاشات على الأقل،
 * فأي رقم فيها بيتكرر ٦ مرات — عشان كده هو أول مكان اتحوّل.
 */
@Composable
fun ZadListRow(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    title: String,
    sub: String? = null,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val click = onClick
    val tail = trailing
    Column(Modifier.fillMaxWidth()) {
        // مؤهّل بالكامل: `Row` في الملف ده هو صف البيانات (class Row)، وده مش صف الـlayout.
        androidx.compose.foundation.layout.Row(
            Modifier
                .fillMaxWidth()
                .then(if (tag == null) Modifier else Modifier.testTag(tag))
                .then(if (click == null) Modifier else Modifier.zadClickable { click() })
                .heightIn(min = dpx(if (sub == null) DesignTokens.ROW_MIN_DP else DesignTokens.ROW_TWO_LINE_MIN_DP))
                .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(DesignTokens.ROW_V_PAD_DP)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                ZadType(title, ZadIdentity.Role.TITLE, d, p.ink, maxLines = 2)
                if (sub != null) {
                    ZadType(
                        sub, ZadIdentity.Role.CAPTION, d, p.inkMuted, maxLines = 2,
                        modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                    )
                }
            }
            if (tail != null) Box(Modifier.padding(start = dpx(ZadIdentity.space(2)))) { tail() }
        }
        if (showDivider) ZadRule(d, p, insetStartDp = d.rowPadDp)
    }
}

/** رجوع للرئيسية: الرئيسية مش مسار في السجل — بتترجع بتفريغ الهدف (نفس اللي MainActivity بيعمله). */
internal fun backToHome() { Nav.target = null }

/** Template 1: flat list (rows from data). */
@Composable
fun ListTemplate(
    rows: List<Row>,
    d: ZadIdentity.Direction = ZadIdentity.current,
    p: ZadIdentity.Palette = zadPalette(d),
    emptyTitle: String = "مفيش محتوى",
    emptyBody: String? = "الشاشة دي ملهاش صفوف في البيانات المشحونة.",
) = ZadListState(
    count = rows.size,
    emptyTitle = emptyTitle,
    emptyBody = emptyBody,
    emptyActionLabel = "رجوع للرئيسية",
    emptyAction = { backToHome() },
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = dockReserve())) {
        // 2026-12-13 (قرار main): المفتاح كان `rows[i].title` — أي عنوان مكرر بيوقع الشاشة.
        // المفتاح بقى رقم الصف: فريد دايمًا ومستقر على نفس القايمة.
        items(rows.size, key = { i -> i }) { i -> val r = rows[i]
            ZadListRow(d, p, r.title, r.sub, showDivider = i != rows.size - 1)
        }
    }
}

/** Template 2: categories -> items -> (optional) detail. */
@Composable
fun CategoryTemplate(
    cats: List<Row>,
    tag: String = "",
    d: ZadIdentity.Direction = ZadIdentity.current,
    p: ZadIdentity.Palette = zadPalette(d),
    itemsOf: (Row) -> List<Row>,
) {
    var cat by remember { mutableStateOf<Row?>(null) }
    var item by remember { mutableStateOf<Row?>(null) }
    val c = cat; val it = item
    // خطوة رجوع جاهزة للحالة الفاضية (قاعدة A5): بترجّع للقايمة الكاملة.
    val goBack: () -> Unit = { cat = null }
    when {
        // 2026-12-13 (قرار main): «مفيش شاشة تفتح بيضا». القالب كان بيرسم `items(0)` على بيانات
        // فاضية = شاشة فاضية بلا كلمة. الحالتين (أقسام/عناصر) بقوا تحت `ZadListState` اللي بيرسم
        // حالة EMPTY برسالة وفعل، والصفوف نفسها ما بتترسمش.
        c == null -> ZadListState(
            count = cats.size,
            emptyTitle = "مفيش أقسام",
            emptyBody = "الشاشة دي ملهاش أقسام في البيانات المشحونة.",
            modifier = if (tag.isEmpty()) Modifier else Modifier.testTag(tag),
            emptyActionLabel = "رجوع للرئيسية",
            emptyAction = { backToHome() },
        ) { LazyColumn(
            if (tag.isEmpty()) Modifier.fillMaxSize() else Modifier.fillMaxSize().testTag(tag),
            contentPadding = PaddingValues(bottom = dockReserve()),
        ) { items(cats.size, key = { i -> i }) { i -> val r = cats[i]
            ZadListRow(
                d, p, r.title, r.sub,
                tag = if (tag.isEmpty()) null else tag + "_cat_" + i,
                onClick = { cat = r },
                showDivider = i != cats.size - 1,
            ) } } }
        it == null -> Column(Modifier.fillMaxSize()) {
            ZadTextButton(onClick = { cat = null }, Modifier.testTag(tag.ifBlank { "cat" } + "_back")) { Text("رجوع") }
            val l = itemsOf(c)
            ZadListState(
                count = l.size,
                emptyTitle = "مفيش عناصر",
                emptyBody = "القسم ده ملهوش عناصر في البيانات المشحونة.",
                emptyActionLabel = "رجوع للأقسام",
                emptyAction = goBack,
            ) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = dockReserve())) { items(l.size, key = { i -> i }) { i -> val r = l[i]
                ZadListRow(
                    d, p, r.title, r.sub,
                    tag = if (tag.isEmpty()) null else tag + "_item_" + i,
                    onClick = if (r.body != null) ({ item = r }) else null,
                    showDivider = i != l.size - 1,
                ) } } } }
        else -> Column(Modifier.fillMaxSize().padding(Pad.s16)) {
            ZadTextButton(onClick = { item = null }, Modifier.testTag(tag.ifBlank { "cat" } + "_back_item")) { Text("رجوع") }
            Text(it.title, style = ZadStyle(ZadIdentity.Role.TITLE, d))
            Text(it.body ?: "", style = ZadStyle(ZadIdentity.Role.BODY, d))
            it.sub?.let { s -> Text(s, style = ZadStyle(ZadIdentity.Role.CAPTION, d)) }
        }
    }
}

/** Template 3: pager card (one entry at a time with a Next button). */
@Composable
fun CardTemplate(
    count: Int,
    start: Int,
    d: ZadIdentity.Direction = ZadIdentity.current,
    p: ZadIdentity.Palette = zadPalette(d),
    // 2026-12-12: بادئة تاج الصف/الزرار. القالب ده كان بيبني تاجات من `tag` وهو **مش في توقيعه**
    // (النسخة الأولى من الدفعة كانت هتكسر الكومبايل) — الباراميتر اتضاف بدل ما الاسم يتثبّت.
    tag: String = "",
    card: @Composable (Int) -> Unit,
) {
    var off by remember { mutableIntStateOf(0) }
    // العدّاد صفر كان بيعمل `% 0` جوّه الرسم = استثناء يوقف الشاشة. الشاشة بتقول إن مفيش محتوى بدل ما تقع.
    if (count <= 0) { Text("لا يوجد محتوى في هذه الشاشة", style = ZadStyle(ZadIdentity.Role.BODY, d)); return }
    Column(Modifier.fillMaxSize().padding(Pad.s16)) {
        card(((start + off) % count + count) % count)
        ZadTextButton(onClick = { off++ }, Modifier.testTag(tag.ifBlank { "cat" } + "_next")) { Text("التالي") }
    }
}

/** Template 4: static text / cards. */
