/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * الانتقال لآية، والبحث جوه السورة المفتوحة — واجهة للطريق الموجود، مش طريق تاني.
 *
 * **مفيش مصدر تانٍ للحقيقة:** [goTo] بينادي [QuranOpen.request] (الطلب) و`Nav.go("surah", surah)`
 * (الانتقال) — نفس اللي الخريطة وشاشة الأماكن بيعملوه — والشاشة بتفتح على الآية بـ[initialAyahIndex].
 * مفيش رقم مركّب ولا دالة تحويل جديدة.
 *
 * **مفيش محرك بحث جديد:** [search] بينادي [SnapReader.hits] — نفس مطبِّع شاشة الأرشيف وقارئ الكتاب
 * (بيشيل التشكيل ويوحّد الألف/الياء/التاء المربوطة).
 *
 * **الرقم برّه السورة مرفوض:** "٥٠٠" في سورة ٢٨٦ آية بترجع null — رسالة، مش قفزة صامتة لمكان تاني.
 */
object AyahNav {
    /** أرقام عربية-هندية وفارسية وإنجليزية → رقم. "٥" و"۵" و"5" كلهم ٥، وأي حرف تاني بيتشال. */
    fun digits(s: String): String = buildString {
        for (c in s) {
            val d = when (c) {
                in '\u0660'..'\u0669' -> c - '\u0660'
                in '\u06F0'..'\u06F9' -> c - '\u06F0'
                in '0'..'9' -> c - '0'
                else -> -1
            }
            if (d in 0..9) append(d)
        }
    }

    /** رقم الآية اللي المستخدم كتبه، أو null لو مش رقم أو برّه السورة. */
    fun parseAyah(text: String, verseCount: Int): Int? {
        if (verseCount <= 0) return null
        val n = digits(text).toIntOrNull() ?: return null
        return if (n in 1..verseCount) n else null
    }

    /**
     * الانتقال لآية: الطلب في [QuranOpen] ثم `Nav.go("surah", surah)`.
     *
     * نفس المسار اللي الخريطة بتستخدمه، فالقارئ بيفتح على `initialAyahIndex(ayah, verseCount)`.
     * بترجّع false لو الرقم مش صالح (والشاشة ساعتها بتقول السبب، مش بتتنقّل).
     */
    fun goTo(ayah: Int, surah: Int): Boolean {
        if (surah !in 1..114 || ayah < 1) return false
        QuranOpen.request(ayah)
        Nav.go("surah", surah)
        return true
    }

    /** أرقام الآيات اللي فيها نص البحث، جوه السورة المفتوحة بس. فاضية لو البحث فاضي. */
    fun search(verses: List<String>, query: String): List<Int> {
        if (query.isBlank()) return emptyList()
        return SnapReader.hits(verses, query)
    }
}

/**
 * صف الانتقال والبحث اللي بيتحط في ترويسة السورة. بيدّي النتيجة لبرّه ([onJump] و[onSearch])
 * عشان الشاشة هي اللي تعرف تعمل تمرير وتلوين، مش الصف ده.
 *
 * الحالة محفوظة بـ[rememberSaveable] مش `remember`: الصف جوّه أول عنصر في `LazyColumn`، والعنصر
 * بيتشال من التركيب لما يطلع برّه الشاشة — بـ`remember` الرقم اللي المستخدم كتبه كان هيضيع وهو بيسكرول.
 */
@Composable
fun AyahNavRow(
    verses: List<String>,
    surah: Int,
    onJump: (ayah: Int) -> Unit,
    onSearch: (List<Int>) -> Unit,
    tint: Color,
    tag: String = "an",
) {
    var num by rememberSaveable { mutableStateOf("") }
    var q by rememberSaveable { mutableStateOf("") }
    var msg by rememberSaveable { mutableStateOf("") }
    var found by rememberSaveable { mutableStateOf(-1) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Pad.s6),
        horizontalArrangement = Arrangement.spacedBy(Pad.s3),
    ) {
        OutlinedTextField(
            value = num, onValueChange = { num = it; msg = "" },
            label = { Text("رقم الآية") }, singleLine = true,
            textStyle = AppFont.fieldTextStyle(),
            modifier = Modifier.zadFieldGlass().weight(1f).testTag(tag + "_field"),
        )
        ZadTextButton({
            val a = AyahNav.parseAyah(num, verses.size)
            if (a == null) msg = "الرقم برّه السورة (١–" + ar(verses.size) + ")"
            else { msg = ""; onJump(a) }
        }, Modifier.testTag(tag + "_go")) { Text("انتقل لآية", color = tint, fontSize = Type.body) }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Pad.s6),
        horizontalArrangement = Arrangement.spacedBy(Pad.s3),
    ) {
        OutlinedTextField(
            value = q, onValueChange = { q = it; msg = ""; found = -1 },
            label = { Text("ابحث في السورة") }, singleLine = true,
            textStyle = AppFont.fieldTextStyle(),
            modifier = Modifier.zadFieldGlass().weight(1f).testTag(tag + "_q"),
        )
        ZadTextButton({
            val h = AyahNav.search(verses, q)
            found = h.size
            if (h.isEmpty()) msg = if (q.isBlank()) "" else "مفيش نتيجة في السورة دي"
            else onSearch(h)
        }, Modifier.testTag(tag + "_find")) { Text("ابحث", color = tint, fontSize = Type.body) }
        Text(
            if (found >= 0) ar(found) + " نتيجة" else "",
            color = tint, fontSize = Type.caption,
            modifier = Modifier.padding(horizontal = Pad.s4).testTag(tag + "_hits"),
        )
    }
    if (msg.isNotEmpty()) {
        Text(msg, color = tint, fontSize = Type.caption,
            modifier = Modifier.padding(horizontal = Pad.s12).testTag(tag + "_msg"))
    }
}
