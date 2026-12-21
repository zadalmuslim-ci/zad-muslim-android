/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * «تربية الأبناء» — قسم محتوى من **الأدب المفرد للبخاري** المشحون في المكتبة
 * (`vol/data/oi_lz/admuf01.lzma` + فهرسه `admuf_idx.lzma`).
 *
 * القواعد اللي اتبنت عليها (طلب محمد 2026-12-21):
 *  · **صفر نص مؤلّف**: النص بيتقرا من الأصل المشحون حرفيًا بأبوابه، زي ما هو.
 *  · المصدر مكتوب فوق الشاشة، واسم الكتاب في العنوان.
 *  · أوفلاين بالكامل، ومفيش صلاحية جديدة، ونفس مسار المكتبة اللي «السيرة» بتستخدمه
 *    ([Oi.volumes] + [Oi.sections]) — مفيش قارئ تاني بيتفرّع عن المكتبة.
 */
object Tarbiya {
    const val KEY = "admuf"
    const val NAME = "الأدب المفرد للبخاري"
    const val SOURCE = "المصدر: الأدب المفرد للبخاري — من المكتبة المشحونة، النص كما هو بأبوابه."

    /** الكتاب زي ما المكتبة بتعرّفه: جزء واحد، فهرسه `admuf_idx.lzma`. */
    fun book(): OiBook = OiBook(
        key = KEY, cat = "tarbiya", name = NAME, note = "أبواب في البر والأدب وتربية الأهل والولد",
        flag = "", lic = "", n = 1, idxGroup = null,
    )
}

@Composable
fun TarbiyaScreen() {
    val book = remember { Tarbiya.book() }
    val oiIdx = Assets.oiIndexOrStart()
    val vols = remember(book, oiIdx) { Oi.volumes(book, oiIdx) }
    val secs = remember(vols) { vols?.firstOrNull()?.let { v -> Oi.sections(book, v.id) } }
    Column(Modifier.fillMaxSize()) {
        Text(Tarbiya.NAME, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(dpx(DesignTokens.SPACE[4].toFloat())).testTag("tarbiya_title"))
        Text(Tarbiya.SOURCE, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = dpx(DesignTokens.SPACE[4].toFloat())).testTag("tarbiya_source"))
        if (secs == null) {
            ZadListState(count = 0, emptyTitle = "النص مش متاح على الجهاز",
                emptyBody = "الأدب المفرد جزء من حزمة المحتوى. لو مش مستوردة، استوردها من شاشة الاستيراد.",
                emptyActionLabel = "استورد حزمة المحتوى",
                emptyAction = { Nav.go("corpusImport", 1) }) { }
        } else {
            CategoryTemplate(secs.map { Row(it.title.ifBlank { "باب" }, null, it.text) }, tag = "tarbiya") { listOf(it) }
        }
    }
}
