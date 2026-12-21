/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import com.zadmuslim.app2.ui.Pad
import java.util.Calendar
import java.util.Locale

/**
 * شاشة «مسجدي» (٢٠٢٦-١٢-١١، قرار الوكيل): الأذان والإقامة جنب بعض.
 *
 * **مصدر الإقامة (٢٠٢٦-١٢-١٢):** إدخال المستخدم بس. ملف المساجد الأوفلاين فيه اسم وإحداثيات
 * فقط — مفيش فيه أذان ولا إقامة ولا فروق — فمفيش رقم بيتخترع. المستخدم بيسجّل **تفضيلاته
 * المعتادة** مرة واحدة، وتبقى نقطة بداية لأي مسجد يختاره، ويقدر يعدّلها لكل مسجد على حدة.
 *
 * **الشرط الحاكم:** الشاشة ما بتقولش إن دي مواقيت المسجد الفعلية. سطر الإقامة جنب كل صلاة
 * هو «تفضيلاتك»، وتحته تنبيه صريح: «المسجد ممكن يختلف».
 *
 * القائمة اللي تحت اختيار مسجد بس (من ملف OSM الأوفلاين)، ومسافة «الأقرب» من إحداثيات المدينة
 * اللي المستخدم اختارها للمواقيت — التطبيق مابيقراش الموقع (صفر صلاحية موقع).
 */
@Composable
fun MasjidScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    var masjid by remember { mutableStateOf(MasjidStore.load(ctx)) }
    var prefs by remember { mutableStateOf(IqamaPrefs.load(ctx)) }
    var query by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(masjid == null) }
    val s = PrayerSettings.load(ctx)

    fun setMasjid(next: Masjid?) {
        if (next == null) {
            // 2026-12-13 (G212): الفشل اتسجّل جوه MasjidStore؛ الشاشة بتفضل على المسجد المحفوظ
            // بدل ما تعرض «مفيش مسجد» وهو لسه على القرص.
            if (!MasjidStore.clear(ctx)) return
            masjid = null
            IqamaAlarms.cancelAll(ctx)
        } else {
            // التفضيلات نقطة بداية للمسجد الجديد؛ مسجد عنده فروق ما بيتمسحش (seedFrom).
            val seeded = next.seedFrom(prefs)
            if (!MasjidStore.save(ctx, seeded)) return
            masjid = seeded
            IqamaAlarms.armAll(ctx)
        }
    }

    Column(Modifier.fillMaxSize().padding(Pad.s16).verticalScroll(rememberScrollState())) {
        Row {
            Text("مسجدي", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).testTag("masjid_title"))
            ZadTextButton({ onBack() }, Modifier.testTag("masjid_back")) { Text("رجوع") }
        }

        val m = masjid
        // اللي بيتعرض في الجدول: فروق المسجد لو مسجّل، وإلا تفضيلات المستخدم (موسومة كتفضيلات).
        val shown = m ?: if (prefs.isEmpty()) null else Masjid("تفضيلاتك", 0.0, 0.0, prefs)
        if (m == null) {
            Text(
                "مفيش مسجد مسجّل — مفيش فروق إقامة خاصة بمسجد، فالتطبيق بيعرض الأذان بس.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = Pad.s8).testTag("masjid_none"),
            )
        } else {
            Text(m.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = Pad.s4).testTag("masjid_name"))
            Text(
                if (m.source == IqamaSource.KNOWN) "الإقامة: فروق مسجدك" else "الإقامة: مش معروفة (مفيش فروق مسجّلة)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = Pad.s8).testTag("masjid_source"),
            )
        }
        // ٢٠٢٦-١٢-١٢: تنبيه دائم — الرقم اللي تحت تفضيل المستخدم، مش مواقيت المسجد المعلنة.
        Text(
            "الفروق دي تفضيلاتك — المسجد ممكن يختلف.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = Pad.s8).testTag("masjid_disclaimer"),
        )

        // 2026-12-11 (App Standby): لو النظام في وضع تقييد، تنبيه الإقامة بيتنازل — والمستخدم لازم
        // يعرف السبب بدل ما يستغرب إن الإقامة مش بتناديه. الأذان نفسه شغّال.
        IqamaAlarms.statusLine(ctx)?.let { why ->
            Text(why, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = Pad.s8).testTag("masjid_iqama_standby"))
        }

        // الأذان والإقامة جنب بعض — نفس مصدر الحساب اللي بيغذّي المنبّه.
        val today = remember {
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val adhans = remember(today, s) { PrayerAlarms.timesFor(today, s) }
        Row(Modifier.fillMaxWidth().padding(vertical = Pad.s4)) {
            Text("الصلاة", Modifier.weight(1.2f), style = MaterialTheme.typography.labelMedium)
            Text("الأذان", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text("الإقامة", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        }
        for (p in PrayerAlarms.PRAYERS) {
            val adhan = adhans[p]
            val iqama = if (shown == null || adhan == null) null else shown.iqamaAt(p, adhan)
            Row(Modifier.fillMaxWidth().padding(vertical = Pad.s4)) {
                Text(PrayerAlarms.LABEL[p] ?: p, Modifier.weight(1.2f).testTag("masjid_row_" + p),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (adhan == null) "—" else hhmm(adhan), Modifier.weight(1f).testTag("masjid_adhan_" + p),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(
                    if (iqama == null) "مش معروفة" else hhmm(iqama),
                    Modifier.weight(1f).testTag("masjid_iqama_" + p),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }

        if (m != null) {
            Text("عدّل فروق مسجدي", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Pad.s12).testTag("masjid_edit_title"))
            Text(
                "بالدقايق بعد الأذان. الصفر أو «مش محددة» معناه مفيش إقامة معروفة لهذه الصلاة.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = Pad.s4),
            )
            for (p in PrayerAlarms.PRAYERS) {
                Row(Modifier.fillMaxWidth().padding(vertical = Pad.s3)) {
                    Text(PrayerAlarms.LABEL[p] ?: p, Modifier.weight(1f))
                    ZadTextButton({ setMasjid(m.withOffset(p, m.offset(p) - 1)) }, Modifier.testTag("masjid_minus_" + p)) { Text("−") }
                    Text(
                        if (m.offset(p) == IqamaRules.NONE) "مش محددة" else IqamaRules.label(m.offset(p)),
                        Modifier.padding(top = Pad.s12).testTag("masjid_off_" + p),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    ZadTextButton({ setMasjid(m.withOffset(p, m.offset(p) + 1)) }, Modifier.testTag("masjid_plus_" + p)) { Text("+") }
                }
            }
            ZadTextButton({ setMasjid(null); picking = true }, Modifier.testTag("masjid_clear")) { Text("حذف مسجدي") }
        }

        // ٢٠٢٦-١٢-١٢: تفضيلات المستخدم المعتادة — بتتطبّق على أي مسجد يختاره بعد كده.
        Text("تفضيلاتك المعتادة", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Pad.s12).testTag("masjid_prefs_title"))
        Text(
            "بتتطبّق كنقطة بداية على أي مسجد تختاره، وتقدر تعدّلها لكل مسجد بعد كده.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = Pad.s4),
        )
        for (p in PrayerAlarms.PRAYERS) {
            Row(Modifier.fillMaxWidth().padding(vertical = Pad.s3)) {
                Text(PrayerAlarms.LABEL[p] ?: p, Modifier.weight(1f))
                ZadTextButton({
                    prefs = IqamaPrefs.with(prefs, p, IqamaPrefs.offset(prefs, p) - 1)
                    IqamaPrefs.save(ctx, prefs)
                }, Modifier.testTag("masjid_pref_minus_" + p)) { Text("−") }
                Text(
                    if (IqamaPrefs.offset(prefs, p) == IqamaRules.NONE) "مش محددة" else IqamaRules.label(IqamaPrefs.offset(prefs, p)),
                    Modifier.padding(top = Pad.s12).testTag("masjid_pref_" + p),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                ZadTextButton({
                    prefs = IqamaPrefs.with(prefs, p, IqamaPrefs.offset(prefs, p) + 1)
                    IqamaPrefs.save(ctx, prefs)
                }, Modifier.testTag("masjid_pref_plus_" + p)) { Text("+") }
            }
        }

        if (!picking) {
            ZadTextButton({ picking = true }, Modifier.testTag("masjid_pick_open")) { Text("اختار مسجد تاني") }
        } else {
            Text("اختار مسجدك", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Pad.s12).testTag("masjid_pick_title"))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("دوّر باسم المسجد") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("masjid_search"),
            )
            // 2026-12-11: مسجد المستخدم غالبًا مش في ملف OSM (مدينة متوسطة فيها ٨ مساجد، ٥ بأسماء)،
            // فلازم يقدر يضيفه باسمه من غير إحداثيات — الإقامة مش محتاجة إحداثيات أصلًا.
            if (query.trim().length >= 2) {
                ZadTextButton({
                    setMasjid(Masjid(query.trim(), 0.0, 0.0, emptyMap()))
                    picking = false
                }, Modifier.testTag("masjid_add_named")) { Text("أضف «" + query.trim() + "» كمسجدي") }
            }
            val anchorLat = s.lat
            val anchorLon = s.lng
            val found = remember(query, anchorLat, anchorLon) {
                if (query.trim().length >= 2) MosqueIndex.search(ctx, query, anchorLat, anchorLon, 15)
                else MosqueIndex.nearest(ctx, anchorLat, anchorLon, 12)
            }
            Text(
                if (query.trim().length >= 2) "نتائج البحث" else "أقرب المساجد لمدينتك (" + ar(MosqueIndex.count(ctx)) + " مسجدًا في الملف)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = Pad.s8).testTag("masjid_list_title"),
            )
            for ((mosque, km) in found) {
                Row(Modifier.fillMaxWidth().padding(vertical = Pad.s3)) {
                    ZadTextButton({
                        setMasjid(Masjid(mosque.name.ifBlank { "مسجد بلا اسم" }, mosque.lat, mosque.lon, emptyMap()))
                        picking = false
                    }, Modifier.weight(1f).testTag("masjid_pick_" + mosque.name.hashCode())) {
                        Text(mosque.name.ifBlank { "مسجد (بلا اسم)" })
                    }
                    Text(Digits.num(String.format(Locale.US, "%.1f كم", km)), Modifier.padding(top = Pad.s12), style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "بيانات المساجد: © OpenStreetMap contributors — رخصة ODbL 1.0. اختيار المسجد بس؛ فروق الإقامة من إدخالك.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = Pad.s8).testTag("masjid_osm_credit"),
            )
        }
    }
}

/** ساعة:دقيقة بصيغة ٢٤ ساعة من لحظة حقيقية. */
private fun hhmm(millis: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return Digits.num(String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
}
