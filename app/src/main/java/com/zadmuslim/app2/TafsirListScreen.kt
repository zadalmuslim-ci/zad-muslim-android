/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * صف واحد في شاشة التفاسير: مفتاح التفسير ([key]) ← شاشة السجل اللي بتفتحه ([go]).
 *
 * الحقل اسمه `go` عن قصد: بوابة `NavTargetsTest` بتقرا `go = "…"` من كل ملفات الشجرة، فأي معرّف
 * غلط هنا بيتلقط في التست قبل ما يوصل للمستخدم.
 */
class TafsirEntry(val key: String, val go: String)

/**
 * التفاسير الخمسة المشحونة، بترتيب العرض. المصدر واحد: [Tafsir] هو اللي بيعرف العناوين وبيقرا النص،
 * والقايمة دي بتوصل كل واحد بشاشته المسجّلة (Screens.kt: tafsirJalalayn · tafsirBaghawi · tafsirSadi ·
 * tafsirMuyassar · tafsirMokhtasar).
 */
val TAFSIR_ROWS: List<TafsirEntry> = listOf(
    TafsirEntry("jalalayn", go = "tafsirJalalayn"),
    TafsirEntry("baghawi", go = "tafsirBaghawi"),
    TafsirEntry("sadi_qenc", go = "tafsirSadi"),
    TafsirEntry("muyassar", go = "tafsirMuyassar"),
    TafsirEntry("mokhtasar", go = "tafsirMokhtasar"),
)

/**
 * «التفاسير»: قايمة الخمسة بدل ما صف الإعدادات يفتح واحد منهم بس ويوعد بالباقي.
 *
 * العنوان من [Tafsir.title] (نفس الاسم اللي الشاشة بتطبعه)، والصف بيفتح شاشة التفسير نفسها — مفيش نص
 * ولا قايمة مكتوبة بالإيد في مكانين.
 */
@Composable
fun TafsirListScreen(tag: String = "tafsirList") {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    Column(Modifier.fillMaxSize()) {
        ZadType(
            "التفاسير · " + ar(TAFSIR_ROWS.size),
            ZadIdentity.Role.TITLE, d, p.ink,
            tag = "${tag}_title",
        )
        LazyColumn(Modifier.fillMaxSize().testTag("${tag}_list")) {
            items(TAFSIR_ROWS.size, key = { TAFSIR_ROWS[it].key }) { i ->
                val e = TAFSIR_ROWS[i]
                ZadListRow(
                    d, p,
                    Tafsir.title(e.key),
                    "افتح التفسير",
                    tag = "${tag}_row_$i",
                    onClick = { Nav.go(e.go, 1) },
                    showDivider = i != TAFSIR_ROWS.size - 1,
                )
            }
        }
    }
}
