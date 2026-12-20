/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/**
 * صفحة المراجع والمصادر: كل ما في التطبيق له مصدر مكتوب، وما ليس مثبتًا يُقال إنه غير مثبت.
 * الأرقام (٤ أصوات · ٢٧٥ نصًا · ٤٣ بلا بيانات طبعة · ٤ بعد ١٩٠٠) مأخوذة من الملفات نفسها:
 * `adhan/muezzins.json` · `library_editions.csv` · `library_rights_gaps.csv` · `rights_openiti.js`.
 */
object RefTexts {
    const val FATWA_URL = "https://www.islamweb.net/en/fatwa/379009/islwmweb-material-is-copyrighted"
    const val FATWA_DATE = "2018-07-11"
    /** نص الفتوى كما هو على الصفحة، بالإنجليزية، بلا ترجمة تُقدَّم كأنها النص. */
    const val FATWA_EN = "The material of Islwmweb is copyrighted, and benefiting from them is allowed with the condition " +
        "that one does not use them for commercial reasons to profit from them. Additionally, their source must be " +
        "mentioned and they must be attributed to the site whenever they used or benefited from."
    /** ملخص بالعربية، موسوم صريحًا بأنه ملخص لا نص. */
    const val FATWA_SUM = "ملخص بالعربية (ليس نصًّا): مواد الموقع محفوظة الحقوق، ويجوز الانتفاع بها بشرط ألا يكون " +
        "استخدامًا تجاريًّا للربح، وأن يُذكر المصدر وتُنسب المواد إلى الموقع."
    const val OPENITI = "نصوص OpenITI في هذا التطبيق: المتون لعلماء متوفين منذ قرون وهي في الملك العام، والنسخ " +
        "الرقمية من مشروع OpenITI لا يوجد لها ملف LICENSE في المستودع ولا بيان رخصة في README (تحقق ٥ ديسمبر ٢٠٢٦)؛ " +
        "ورخصة المستودع البرمجي MIT لبرنامج Kitab."
    const val MIT_URL = "https://github.com/OpenITI/RELEASE/blob/master/LICENSE"
    const val NOT_REVIEWED = "المحتوى منقول من مصادره كما هو، ولم يُراجعه عالم شرعي."
}

@Composable
fun ReferencesScreen() {
    val ctx = LocalContext.current
    val voices = remember { Muezzins.list(ctx) }
    Column(Modifier.fillMaxSize().padding(Pad.s16).verticalScroll(rememberScrollState())) {
        Text("المراجع والمصادر", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("refs_title"))

        Section("الأذان — ${ar(voices.size)} أصوات")
        for (v in voices) {
            Text(Muezzins.displayName(v), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("ref_voice_" + v.key))
            val bits = listOf("${ar(v.sec.toInt())} ثانية", "المصدر المذكور: ${v.source.ifBlank { "غير مذكور" }}")
            Text(bits.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
            if (v.note.isNotBlank()) Text(v.note, style = MaterialTheme.typography.bodySmall)
            // A licence is stated only when it was established; "unverified" is still said out loud, never hidden.
            val lic = v.licence.trim()
            if (lic.isBlank() || lic == "unverified") {
                Text("الترخيص غير مثبت — المصدر غير مثبت", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            } else {
                Text("الترخيص: " + lic, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ref_voice_licence_" + v.key))
            }
        }

        Section("شروط استخدام مواد إسلام ويب — islamweb.net (${RefTexts.FATWA_DATE})")
        Text("نص شروط الموقع (بالإنجليزية كما هو، منشور على صفحة الموقع):", style = MaterialTheme.typography.bodySmall)
        Text(RefTexts.FATWA_EN, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ref_fatwa_en"))
        Text(RefTexts.FATWA_SUM, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ref_fatwa_sum"))
        Text(RefTexts.FATWA_URL, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ref_fatwa_url"))

        Section("الكتب")
        Text(RefTexts.OPENITI, style = MaterialTheme.typography.bodySmall)
        Text(RefTexts.MIT_URL, style = MaterialTheme.typography.bodySmall)
        Text("التطبيق نقل المتن فقط، ولم ينقل حواشي المحققين ولا تعليقاتهم ولا فهارسهم.", style = MaterialTheme.typography.bodySmall)
        Text("٢٧٥ نصًّا من OpenITI؛ منها ٤٣ بلا أي بيانات طبعة في الملف الرقمي، ومكتوب لها «غير مذكورة في الملف الرقمي» لا «طبعة محقّقة».",
            style = MaterialTheme.typography.bodySmall)
        Text("٤ نصوص مؤلَّفة بعد ١٩٠٠ (القاسمى ١٩١٤ · الخضرى ١٩٢٧ · العظيم آبادى ١٩١١ · المباركفورى ١٩٣٤): ملك عام في مصر والسعودية " +
            "(حياة المؤلف + ٥٠ سنة). ويبقى عمل المحقّق في الطبعة الحديثة محميًّا، ولذلك لم ننقل حواشيه.",
            style = MaterialTheme.typography.bodySmall)
        Text("٢٦ بندًا في ملف الرخص بلا معرّف نص (من ١٩٩) — عيب مسجّل، ولم يُصلَح بغير دليل.", style = MaterialTheme.typography.bodySmall)

        Section("ملاحظات على النص")
        Text("الأقواس المزدوجة [[ ]] داخل الأحاديث تنصيص المصدر: تُعرض كما هي ولا تُحذف.", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("ref_brackets"))
        Text("«الم» في المصحف تُكتب بعلامات رسم إضافية؛ تركناها كما في نصّنا — فرق رسم لا فرق قراءة.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ref_aliflam"))
        Text("لم يُترجم شيء ولم يُولَّد نص: كل حرف معروض جاء من ملف بيانات.", style = MaterialTheme.typography.bodySmall)

        Text(RefTexts.NOT_REVIEWED, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = Pad.s16).testTag("ref_not_reviewed"))
    }
}

@Composable
private fun Section(t: String) {
    Text(t, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Pad.s16, bottom = Pad.s4))
}
