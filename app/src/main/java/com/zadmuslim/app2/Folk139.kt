/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * بند ١٣٩ — سير وقصص شعبية، ببديل مرخّص (قرار 2026-12-05): «الزير سالم (سيرة شعبية)» من المكتبة المشحونة
 * (key=oiz، ٢١ مقطعًا، ٢٢٩٩٦٣ حرفًا، من السيرة الهلالية). ملف الشجرة data/sirpop139.js فارغ (items=[]).
 * تنبيه ثابت فوق النص: سيرة شعبية غير مراجعة شرعيًا — كما كان في الشاشة القديمة، والمصدر والترخيص في صفحة المصادر.
 */
object Folk139 {
    const val BOOK_KEY = "oiz"
    const val WARNING = "سيرة شعبية غير مراجعة شرعيًا: تُنقل كما وردت في طبعتها القديمة، وقد تحوي خيالًا أو أخبارًا لا تصح تاريخيًا ولا شرعيًا."
}

@Composable
fun Folk139Screen() {
    val lib = remember { Oi.load(Assets.oi) }
    val book = remember(lib) { lib?.books?.firstOrNull { it.key == Folk139.BOOK_KEY } }
    // the index arrives on a background thread; re-key so the volumes appear when it does (fix 5)
    val oiIdx = Assets.oiIndexOrStart()
    val vols = remember(book, oiIdx) { book?.let { Oi.volumes(it, oiIdx) } }
    val secs = remember(vols) {
        book?.let { b -> vols?.firstOrNull()?.let { v -> Oi.sections(b, v.id) } }
    }
    Column(Modifier.fillMaxSize()) {
        Text(Folk139.WARNING, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(Pad.s12).testTag("folk139_warn"))
        Text("البديل المرخّص: الزير سالم (سيرة شعبية) — من المكتبة المشحونة", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = Pad.s12))
        if (secs == null) Text("تعذّر تحميل نص السيرة من المكتبة", Modifier.padding(Pad.s12).testTag("folk139_missing"))
        else CategoryTemplate(secs.map { Row(it.title.ifBlank { "مقطع" }, null, it.text) }) { listOf(it) }
    }
}
