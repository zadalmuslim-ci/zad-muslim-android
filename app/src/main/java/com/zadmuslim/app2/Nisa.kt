/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * 2026-12-21 (طلب محمد): «قسم النساء».
 *
 * **الفلتر على حقل الباب/الموضوع** في فهرس كل مجموعة — العمود السابع في
 * `[[n, title, file, pos, pageFrom, pageTo, category], ...]` — **مش** على عنوان الفتوى ولا على نصّها.
 * يعني الفتوى بتتحسب «نساء» لو بابها فيه واحد من [TOPIC_KEYS]، والكلمة اللي مسكتها بتتعرض على
 * الشاشة عشان الرقم يكون قابل للمراجعة، مش رقم على الثقة.
 *
 * **العدد بيتحسب وقت العرض** من الفهرس نفسه — مفيش رقم مكتوب بالإيد في الكود.
 *
 * ٢٠٢٦-١٢-٢١: «١٤٥٧» اللي اتقال هو **حجم مجموعة `bzj` كلها** (فتاوى الجامع الكبير) بالعدّ،
 * مش عدد فتاوى النساء. النساء فيها ١٣٧، وفي الأربع مجموعات ١٥٤٦ من ٢٤٬١٣٣.
 */
object Nisa {
    /** كلمات الباب اللي بتخلّي الفتوى داخلة القسم. معلنة هنا عشان الرقم يتفسّر ويتناقش. */
    val TOPIC_KEYS: List<String> = listOf(
        "النساء", "المرأة", "الحيض", "المحيض", "النفاس", "الطلاق", "العدة", "الخلع",
        "الحجاب", "الرضاع", "الزواج", "الجنابة", "التبرج", "السفور", "الخلوة", "المساواة",
    )

    fun isWomenCat(cat: String): Boolean = TOPIC_KEYS.any { cat.contains(it) }

    /** الكلمة اللي مسكت الباب — للعرض على الشاشة (أول كلمة بتطابق). */
    fun matchedKey(cat: String): String? = TOPIC_KEYS.firstOrNull { cat.contains(it) }

    class Coll(val title: String, val js: String, val meta: String, val idx: String, val coll: String, val tag: String)

    val COLLECTIONS: List<Coll> = listOf(
        Coll("مجموع فتاوى ومقالات الشيخ ابن باز", Assets.bz, "bzMeta", "bzIndex", "bz", "nisa_bz"),
        Coll("فتاوى الدروس", Assets.bzd, "bzdMeta", "bzdIndex", "bzd", "nisa_bzd"),
        Coll("فتاوى الجامع الكبير", Assets.bzj, "bzjMeta", "bzjIndex", "bzj", "nisa_bzj"),
        Coll("نور على الدرب", Assets.bzn, "bznMeta", "bznIndex", "bzn", "nisa_bzn"),
    )
}

@Composable
fun NisaScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var open by remember { mutableIntStateOf(-1) }

    if (open in Nisa.COLLECTIONS.indices) {
        val c = Nisa.COLLECTIONS[open]
        FatawaScreen(c.js, c.meta, c.idx, c.coll, c.tag, only = Nisa::isWomenCat)
        return
    }

    val counts = remember { Nisa.COLLECTIONS.map { c -> Fatawa.index(c.js, c.idx)?.count { Nisa.isWomenCat(it.cat) } ?: 0 } }
    val totals = remember { Nisa.COLLECTIONS.map { c -> Fatawa.index(c.js, c.idx)?.size ?: 0 } }
    val women = counts.sum()
    val all = totals.sum()

    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("nisa_root")) {
        Text("قسم النساء", style = ZadStyle(ZadIdentity.Role.TITLE, d))
        Text(
            "الفلتر على حقل الباب في فهرس كل مجموعة. المقيس: " + ar(women) + " فتوى في " + ar(all) + " فتوى.",
            Modifier.testTag("nisa_total"),
        )
        LazyColumn(Modifier.fillMaxSize().testTag("nisa_list")) {
            items(Nisa.COLLECTIONS.size) { i ->
                val c = Nisa.COLLECTIONS[i]
                ZadListRow(
                    d, p, c.title, ar(counts[i]) + " من " + ar(totals[i]),
                    tag = "nisa_coll_$i",
                    onClick = { open = i },
                    showDivider = i != Nisa.COLLECTIONS.size - 1,
                )
            }
        }
    }
}
