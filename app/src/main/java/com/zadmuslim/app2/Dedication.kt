/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.zadmuslim.app2.ui.Pad

/** Item 35: the dedication line that must be on every screen, and the dedication page.
 *
 *  The words come from صاحب المشروع order, not from memory: the brand line, and the dedication for the
 *  deceased. No name and no phone number of anyone is shown anywhere in the app (2026-12-13). */
object Dedication {
    const val LINE = "إهداء عسل نحل زاد"
    const val DEDICATEE = "يوسف عادل فؤاد"
    const val PHRASE = "صدقة جارية على روحه"

    /** The one line every screen carries. Kept as a single string so a test can compare it exactly. */
    const val FOOTER = LINE
}

/** Rendered under the content of every screen (home and every open screen). */
@Composable
fun DedicationFooter() {
    Text(
        Dedication.FOOTER,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(Pad.s6).testTag("dedication_footer"),
    )
}

@Composable
fun DedicationScreen() {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Pad.s16)) {
        Text(Dedication.LINE, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("ded_line"))
        Text(Dedication.DEDICATEE, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = Pad.s16).testTag("ded_name"))
        Text(Dedication.PHRASE, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("ded_phrase"))
        // 2026-12-13 (توصيل — الموجة ١): بطاقة الصدقة الجارية · الدعاء بالاسم · سجل الأموات.
        // التلاتة كانوا بيتخزنوا ومحدش بيقراهم. صفحة الإهداء مكانهم الطبيعي: صدقة على روحه ودعاء بأسماء من رحلوا.
        val sadaqaCards = remember { UserDataDigest.count("b20Sadaqa") }
        val names = remember { UserDataDigest.count("duanames") }
        val dead = remember { UserDataDigest.count("b3Dead") }
        val sadaqaCard = remember { UserDataDigest.last("b20Sadaqa") }
        val duaa = remember { UserDataDigest.last("duanames") }
        Text(
            "بطاقات صدقة: " + ar(sadaqaCards) + " · أسماء في الدعاء: " + ar(names) + " · سجل الأموات: " + ar(dead),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Pad.s16).testTag("ded_records"),
        )
        if (sadaqaCard != null) {
            Text("بطاقة صدقة جارية: " + sadaqaCard.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ded_sadaqa_card"))
        }
        if (duaa != null) {
            Text("دعاء لـ: " + duaa.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ded_dua_name"))
        }
    }
}

/** Item 43: the changelog. Held as data in the app so it needs no file read and no permission. */
object Changelog {
    class Entry(val version: String, val date: String, val lines: List<String>)

    val entries: List<Entry> = listOf(
        Entry("2.0.0", "2026-12-05", listOf(
            "إعادة بناء كاملة بـKotlin وCompose بدل الشيفرة القديمة.",
            "مكتبة الكتب والأرشيف داخل حزمة مضغوطة موقّعة، والفتح بلا شبكة.",
            "بحث تدريجي داخل بنك المعرفة مع زر إيقاف وسقف نتائج.",
            "المؤذن: قائمة أصوات من ملفات التطبيق واختيار افتراضي وخيار لكل صلاة.",
            "منبّهات الصلاة الخمسة موصولة بمواقيت الحساب، وتُعاد بعد إعادة التشغيل وبتغيير المدينة أو الطريقة.",
            "شاشة المراجع والمصادر بترخيص لكل مصدر.",
            "صفحة الإهداء، وسجل التغييرات، وتقرير الفحص الشامل داخل التطبيق.",
            "ثلاث صلاحيات فقط، كلها للأذان، وصفر أقفال استيقاظ وصفر شغل خلفي غير المنبّه.",
        )),
    )
}

@Composable
fun ChangelogScreen() {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Pad.s16)) {
        for (e in Changelog.entries) {
            Text("${e.version} — ${e.date}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("chg_ver_" + e.version))
            for (l in e.lines) Text("• $l", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Pad.s4))
        }
    }
}
