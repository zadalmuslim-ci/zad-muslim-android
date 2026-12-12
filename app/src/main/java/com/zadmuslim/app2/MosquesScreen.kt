/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlin.math.roundToInt

/**
 * «مساجد قريبة» — أقرب المساجد **بالنسبة لمسجد المستخدم المحفوظ**، مش بالنسبة لموقع الجهاز.
 *
 * السبب: الفهرس المشحون (`mosques_eg.tsv.gz`، ٢٤٢٧ مسجدًا من OpenStreetMap) عنده إحداثيات
 * بس، ومسجد المستخدم محفوظ عنده إحداثيات — فالمسافة بينهم معنى حقيقي. أما موقع الجهاز
 * فمحتاج صلاحية `ACCESS_COARSE_LOCATION` وطلب وقت التشغيل، والتطبيق مش بيطلبها في أي شاشة
 * تانية؛ الشاشة دي مش هتبقى أول مكان يطلبها من غير قرار صريح.
 *
 * يعني: **صفر صلاحيات، صفر شبكة، صفر تقدير.** لو مفيش مسجد محفوظ أو مالوش إحداثيات،
 * الشاشة بتقول كده وبتوجّه لـ«مسجدي والإقامة» بدل ما تعرض قايمة مالهاش معنى.
 */

/** أقصى عدد صفوف معروضة. الفهرس ٢٤٢٧ مسجدًا، والقايمة مش مكان للتصفّح كله. */
const val MOSQUES_LIMIT = 50

/** نقطة الارتكاز: مسجد المستخدم. بقت باراميتر عشان التست يقيس الشاشة من غير مخزن مشفّر. */
class MosquesAnchor(val name: String, val lat: Double, val lon: Double)

/** المسافة بالكيلومتر بعُشر واحد وبأرقام عربية. دالة نقية — بتتقاس في تست JVM. */
fun mosqueKmText(km: Double): String {
    val tenths = (km.coerceAtLeast(0.0) * 10.0).roundToInt()
    return ar("" + (tenths / 10)) + "." + ar("" + (tenths % 10)) + " كم"
}

/** اسم المسجد للعرض. OSM فيه مساجد بلا اسم — بنقولها، مش بنخفي الصف. */
fun mosqueTitle(name: String): String = name.trim().ifEmpty { "مسجد بلا اسم (OSM)" }

/** الحالة اللي الشاشة بتعرضها بدل القايمة، أو null لو فيه قايمة. */
fun mosquesBlocker(hasMasjid: Boolean, hasCoords: Boolean): String? = when {
    !hasMasjid -> "مفيش مسجد محفوظ — سجّل مسجدك الأول، والمساجد هتترتب بالنسبة له."
    !hasCoords -> "المسجد المحفوظ مالوش إحداثيات — حدّد موقعه من «مسجدي والإقامة» عشان نرتّب المساجد بالنسبة له."
    else -> null
}

// @feature mosques | مساجد قريبة | app/src/main/java/com/zadmuslim/app2/MosqueIndex.kt::fun nearest | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("mosques" | wired | ترتيب المساجد بالمسافة من مسجد المستخدم — صفر صلاحيات
@Composable
fun MosquesScreen(tag: String = "mosques", anchor: MosquesAnchor? = null) {
    val ctx = LocalContext.current
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val stored = remember { if (anchor == null) MasjidStore.load(ctx) else null }
    val name = anchor?.name ?: stored?.name
    val lat = anchor?.lat ?: stored?.lat ?: 0.0
    val lon = anchor?.lon ?: stored?.lon ?: 0.0
    var query by remember { mutableStateOf("") }

    val hasCoords = name != null && (lat != 0.0 || lon != 0.0)
    val blocker = mosquesBlocker(name != null, hasCoords)
    val found = remember(name, lat, lon, query) {
        if (blocker != null) emptyList()
        else if (query.trim().length < 2) MosqueIndex.nearest(ctx, lat, lon, MOSQUES_LIMIT)
        else MosqueIndex.search(ctx, query, lat, lon, MOSQUES_LIMIT)
    }

    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(4)))) {
        Text(
            "مساجد قريبة",
            style = ZadStyle(ZadIdentity.Role.HEADLINE, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_title"),
        )
        if (blocker != null) {
            Text(blocker, style = ZadStyle(ZadIdentity.Role.BODY, d), modifier = Modifier.testTag(tag + "_empty"))
            return@Column
        }
        Text(
            "أقرب " + ar(found.size) + " مسجد لـ«" + mosqueTitle(name ?: "") + "»",
            style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_head"),
        )
        Text(
            "المسافات من مسجدك المحفوظ — مش من موقعك الحالي.",
            style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_note"),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(60) },
            label = { Text("دوّر باسم المسجد") },
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag(tag + "_search"),
            singleLine = true,
            textStyle = AppFont.fieldTextStyle(),
        )
        LazyColumn(
            Modifier.fillMaxSize().padding(top = dpx(ZadIdentity.space(2))),
            contentPadding = PaddingValues(bottom = dockReserve()),
        ) {
            items(found.size, key = { i -> i }) { i ->
                val m = found[i]
                ZadListRow(
                    d = d, p = p,
                    title = mosqueTitle(m.first.name),
                    sub = mosqueKmText(m.second),
                    showDivider = i != found.size - 1,
                )
            }
        }
    }
}
