/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * Item 36, the visible half: every one of the books is listed with its author note, its source and its licence, so the
 * attribution the licence asks for is in front of the user and not only in a file. The full licence text travels
 * inside the APK as assets/LICENSES.txt.
 */
object Licences {
    class Row(val name: String, val author: String, val licence: String)

    fun rows(json: String): List<Row> = Guard.safe("licences", emptyList()) {
        val root = zadcore.Jx.map(zadcore.Json(json).parsePrefix()) ?: return@safe emptyList()
        val books = zadcore.Jx.list(root["books"]) ?: return@safe emptyList()
        books.mapNotNull { b ->
            val m = zadcore.Jx.map(b) ?: return@mapNotNull null
            if (zadcore.Jx.str(m["alias"]) != null) return@mapNotNull null
            val name = zadcore.Jx.str(m["name"]) ?: return@mapNotNull null
            val author = zadcore.Jx.str(m["note"]) ?: ""
            val lic = zadcore.Jx.str(m["lic"]) ?: ""
            Row(name, author.trim(), lic.trim())
        }
    }

    /** How many books the shipped catalogue carries. */
    fun count(json: String): Int = rows(json).size
}

@Composable
fun LicencesScreen(tag: String = "licenses") {
    val list = androidx.compose.runtime.remember { Licences.rows(Assets.oi) }
    if (list.isEmpty()) { Text("قائمة التراخيص غير متاحة الآن", Modifier.testTag("${tag}_bad")); return }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "h") {
            Column(Modifier.padding(Pad.s12)) {
                Text("التراخيص والإسناد", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)), modifier = Modifier.testTag("${tag}_head"))
                Text("${list.size} كتابًا · كل كتاب باسمه ومؤلفه ومصدره ونص رخصته · النص الكامل للرخصة داخل التطبيق",
                    fontSize = Type.label, modifier = Modifier.testTag("${tag}_sub"))
                Text("التطبيق مجاني: صفر إعلانات · صفر بيع · صفر تبرعات", fontSize = Type.label, modifier = Modifier.testTag("${tag}_free"))
                Text("بعض أقسام التطبيق، ومنها قسم التدبر، تُولَّد آليًا من نصوص مرخّصة؛ لم يراجعه مختص. " +
                    "أما الكتب المنقولة حرفيًا فمصدرها مذكور باسمه، والنص كما في مصدره.",
                    fontSize = Type.label, modifier = Modifier.testTag("${tag}_auto"))
                Text("الفتاوى مصنّفة تحت تصنيف واحد: فتاوى ابن باز؛ التصنيف الموضوعي الأصلي غير مستعاد.",
                    fontSize = Type.label, modifier = Modifier.testTag("${tag}_fatawa"))
            }
        }
        item(key = "fonts") {
            Column(Modifier.padding(Pad.s12).testTag("${tag}_fonts")) {
                Text("الخطوط", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)), modifier = Modifier.testTag("${tag}_fonts_head"))
                Text("ثمانية ملفات خط مضمَّنة داخل التطبيق في assets/fonts/: KFGQPC Hafs V3 لخط المصحف، " +
                    "وNoto Naskh Arabic وReadex Pro (ملف متغيّر لكل منهما، والوزن من محور wght)، " +
                    "وAmiri (عادي وسميك) للمواقيت والتاريخ، وAref Ruqaa لاسم التطبيق واسم الصلاة، " +
                    "وDejaVu Sans مقتطع للحروف اللاتينية والترقيم والرموز، " +
                    "وNoto Sans Egyptian Hieroglyphs مقتطع لأرقام صفحات المصحف.",
                    fontSize = Type.caption, modifier = Modifier.testTag("${tag}_fonts_list"))
                Text("الترخيص: " + "SIL Open Font License 1.1" + " لخطوط Noto وReadex Pro وAmiri وAref Ruqaa، ورخصة DejaVu لخط DejaVu Sans، " +
                    "ورخصة مجمع الملك فهد لخط المصحف. النص الكامل للرخص داخل التطبيق في assets/fonts/. " +
                    "الخطوط مجانية للاستخدام والتوزيع، ولا تُباع منفصلة.",
                    fontSize = Type.caption, modifier = Modifier.testTag("${tag}_fonts_lic"))
                // سند الإسناد أعلاه (مش من عندنا): NextTokens/quransvg · NOTICE.md — «Quran Foundation's current
                // Mushaf source directory identifies the providers for "QCF V4 Tajweed" as the King Fahd Glorious
                // Qur'an Printing Complex and Dar Al Maarifah» ومحيل على
                // https://api-docs.quran.com/legal/mushaf-fonts-and-images/ (اتقرأ ١٢ ديسمبر ٢٠٢٦).
                Text("النص القرآني وأشكال الحروف من مجمع الملك فهد لطباعة المصحف الشريف ودار المعرفة.",
                    fontSize = Type.caption, modifier = Modifier.testTag("${tag}_fonts_attrib"))
            }
        }
        items(list.size, key = { it }) { i ->
            val r = list[i]
            Column(Modifier.padding(horizontal = Pad.s12, vertical = Pad.s6).testTag("${tag}_row_$i")) {
                Text(r.name, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)), modifier = Modifier.testTag("${tag}_n_$i"))
                if (r.author.isNotEmpty()) Text(r.author, fontSize = Type.caption, modifier = Modifier.testTag("${tag}_a_$i"))
                Text(r.licence, fontSize = Type.caption, modifier = Modifier.testTag("${tag}_l_$i"))
            }
        }
    }
}
