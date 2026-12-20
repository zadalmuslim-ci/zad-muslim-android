/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * 2026-12-11: قارئ الحديث الواحد ([HadithScreen]) كان مبنيًا ومفيش مسار تنقّل بيوصله — الشاشات اللي
 * بتحمل نفس الكتب كانت بتفتح قارئ المكتبة، فالقارئ ده كان كودًا بلا باب.
 *
 * الشاشة دي هي الباب: بتعرض الكتب الأحد عشر اللي [TakhrijIndex.BOOKS] بيسمّيها (نفس المفاتيح اللي
 * التخريج بيقراها من حزمة المحتوى)، والضغط على كتاب بيفتح [HadithScreen] على أقسامه وأبوابه وأحاديثه.
 *
 * **المحتوى ما اتلمسش:** الكتب بتتقرا من الحزمة المشحونة زي ما هي (`data/had_*.js`)، ولو الحزمة لسه
 * ماستوردتش الشاشة بتقول الحقيقة (`ملف هذا الكتاب غير متاح الآن` من [HadithScreen] نفسه) بدل ما تسكت.
 */
@Composable
fun HadithBooksScreen(tag: String = "hadithBooks") {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var openId by remember { mutableStateOf("") }
    val book = TakhrijIndex.BOOKS.firstOrNull { it.id == openId }

    if (book != null) {
        Column(Modifier.fillMaxSize().testTag("${tag}_reader")) {
            ZadTextButton({ openId = "" }, Modifier.testTag("${tag}_all")) { Text("كل الكتب") }
            Box(Modifier.weight(1f)) {
                HadithScreen(book.varName, book.file, "${tag}_" + book.id)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        ZadType(
            "كتب الحديث · " + ar(TakhrijIndex.BOOKS.size) + " كتابًا",
            ZadIdentity.Role.TITLE, d, p.ink, tag = "${tag}_title",
        )
        LazyColumn(Modifier.fillMaxSize().testTag("${tag}_list")) {
            items(TakhrijIndex.BOOKS.size, key = { TakhrijIndex.BOOKS[it].id }) { i ->
                val b = TakhrijIndex.BOOKS[i]
                ZadListRow(
                    d, p, b.label, "افتح الكتاب",
                    tag = "${tag}_row_$i",
                    onClick = { openId = b.id },
                    showDivider = i != TakhrijIndex.BOOKS.size - 1,
                )
            }
        }
    }
}
