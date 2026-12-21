/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * «من فهرس المكتبة» — كل حاجة فيها بتتولّد من فهرس المكتبة المشحون، **مفيش قايمة مكتوبة بإيد**.
 *
 * قرار main 2026-12-21 (بعد ما سحبنا «موضوع من المكتبة» لأن مفاتيحه كانت مبنية على فهرس قديم):
 * القايمة المكتوبة بإيد بتفسد أول ما الفهرس يتغيّر ومحدش بيلاحظ. اللي بيتولّد من الفهرس بيفضل صح.
 *
 * الشكل: الكتاب ⇒ أبوابه ⇒ متنه، بـ[OiBookHost] الموجود (نفس مكوّن «أسد الغابة») — مفيش قارئ جديد.
 * والكتالوج نفسه من [Oi.load] (فهرس المكتبة)، مش من قايمة عندنا.
 */
object LibIndex {
    /** الكتب المتاحة للتصفّح، بترتيب الفهرس نفسه — دالة نقية عشان تتقاس على JVM. */
    fun books(lib: OiLib?): List<OiBook> = lib?.books.orEmpty()

    /** عدّ الكتب في تصنيف واحد — التصنيفات نفسها من الفهرس. */
    fun countIn(lib: OiLib?, cat: String): Int = books(lib).count { it.cat == cat }

    /** «أبواب مقترحة»: أول كتاب في الفهرس لكل تصنيف — مولّدة من الفهرس، مش مكتوبة. */
    fun suggested(lib: OiLib?): List<OiBook> =
        books(lib).groupBy { it.cat }.values.mapNotNull { it.firstOrNull() }
}

@Composable
fun LibIndexScreen() {
    val lib = remember { Oi.load(Assets.oi) }
    var open by remember { mutableStateOf<OiBook?>(null) }
    val books = remember(lib) { LibIndex.books(lib) }
    val cur = open
    if (cur != null) {
        Column(Modifier.fillMaxSize()) {
            ZadTextButton({ open = null }, Modifier.testTag("libindex_back")) { Text("فهرس المكتبة") }
            OiBookHost(cur.key, cur.name, "libindex_book")
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text("من فهرس المكتبة", style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(dpx(DesignTokens.SPACE[4].toFloat())).testTag("libindex_title"))
        Text("اختر كتابًا — أبوابه ومتنه من الحزمة المشحونة، بلا شبكة.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = dpx(DesignTokens.SPACE[4].toFloat())).testTag("libindex_hint"))
        // «أبواب مقترحة» — أول كتاب في كل تصنيف، مولّدة من الفهرس (قرار main 2026-12-21):
        // قايمة الكتب مسطّحة، والمقترحات بتخلي الشاشة مفيدة من أول ثانية بلا أي قايمة مكتوبة.
        val suggested = remember(lib) { LibIndex.suggested(lib) }
        if (suggested.isNotEmpty()) {
            Text("مقترحة", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = dpx(DesignTokens.SPACE[4].toFloat())).testTag("libindex_suggested_title"))
            LazyColumn(Modifier.heightIn(max = dpx(DesignTokens.SPACE[4].toFloat() * 34))) {
                items(suggested.size) { i ->
                    val b = suggested[i]
                    ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current), b.name,
                        if (b.n > 1) ar(b.n.toString()) + " جزء" else null,
                        tag = "libindex_s_" + i, showDivider = i != suggested.size - 1,
                        onClick = { open = b })
                }
            }
        }
        ZadListState(count = books.size, emptyTitle = "فهرس المكتبة مش محمّل",
            emptyBody = "الفهرس جزء من حزمة المحتوى — استوردها وارجع.",
            emptyActionLabel = "استورد حزمة المحتوى",
            emptyAction = { Nav.go("corpusImport", 1) }) {
            LazyColumn {
                items(books.size) { i ->
                    val b = books[i]
                    ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current), b.name,
                        if (b.n > 1) ar(b.n.toString()) + " جزء" else null,
                        tag = "libindex_b_" + i, showDivider = i != books.size - 1,
                        onClick = { open = b })
                }
            }
        }
    }
}
