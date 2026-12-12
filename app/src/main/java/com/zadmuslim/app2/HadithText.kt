/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.IsnadParser

/**
 * شاشة الحديث الواحد: النص، وتحته سلسلة السند كسلسلة قابلة للفتح، وزر «المتن فقط».
 *
 * اللي بتقوله الشاشة واللي مش بتقوله:
 *  - بتعرض أسماء الرجال زي ما المصنف كتبهم، وموضع كل واحد في السلسلة، وصيغة الأداء اللي قبله.
 *  - **حال الراوي**: مفيش قاعدة حال في النص نفسه. السطر الصريح [Rijal.NOTICE] بيتعرض دايمًا فوق السلسلة،
 *    والفتح على راوٍ بيعرض حاله بس لو لقى ترجمة بالنصّ في الملفات المشحونة — ومعاها اسم الملف. غير كده:
 *    «حال هذا الراوي غير متاح في المصادر المشحونة». مفيش «ثقة» ولا «ضعيف» من عندنا.
 *  - «المتن فقط» بيخفي السند ويعرض كلام النبي من نفس النص الأصلي.
 *  - الانقطاع بيتقال بس لما النص نفسه يقول حاجة صريحة («عن رجل» · «عن بعض أصحابه» · «بلغني» · «عن عن»).
 */
@Composable
fun HadithTextView(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    row: HadithRow,
    tag: String,
    numLabel: String,
    onBack: () -> Unit,
) {
    val chain = remember(row) { IsnadParser.parse(row.text) }
    var matnOnly by remember(row) { mutableStateOf(false) }
    var openNarrator by remember(row) { mutableIntStateOf(-1) }

    // حال الرواة بيتحمّل في الخلفية مرة واحدة؛ الشاشة بتفتح بالسطر الصريح وبعدها بس تبقى الحالة متاحة.
    LaunchedEffect(row) { withContext(Dispatchers.IO) { Rijal.warm() } }

    Column(Modifier.fillMaxSize()) {
        ZadTextButton(onBack, Modifier.testTag("${tag}_back3")) { Text("الأحاديث") }
        Text(numLabel, style = ZadStyle(ZadIdentity.Role.CAPTION, d))
        ZadTextButton({ matnOnly = !matnOnly }, Modifier.testTag("${tag}_matn_toggle")) {
            Text(if (matnOnly) "الحديث بالسند" else "المتن فقط")
        }
        val body = if (matnOnly && chain.matn.isNotBlank()) chain.matn else row.text
        val paras = remember(row, matnOnly) { body.split("\n") }
        LazyColumn {
            items(paras.size, key = { it }) { i ->
                Text(paras[i], Modifier.testTag("${tag}_p_$i"))
            }
            if (!matnOnly) {
                if (chain.status == IsnadParser.TIMEOUT) {
                    // التحليل وقف على سقف الوقت: بنقولها صريحة بدل «لا سند في هذا النص» — ده مش نص بلا سند.
                    item(key = "snadtimeout") {
                        Text("التحليل تجاوز الوقت — جرّب تاني", Modifier.testTag("${tag}_snad_timeout"))
                    }
                } else if (chain.narrators.isEmpty()) {
                    item(key = "nosnad") {
                        Text("لا سند في هذا النص", Modifier.testTag("${tag}_nosnad"))
                    }
                } else {
                    item(key = "chead") {
                        Column {
                            Text(
                                "سلسلة السند — ${ar(chain.narrators.size)} رجال",
                                style = ZadStyle(ZadIdentity.Role.TITLE, d),
                                modifier = Modifier.testTag("${tag}_chain_head"),
                            )
                            Text(
                                Rijal.NOTICE,
                                style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                                modifier = Modifier.testTag("${tag}_rijal"),
                            )
                        }
                    }
                    items(chain.narrators.size, key = { "n$it" }) { i ->
                        val n = chain.narrators[i]
                        Column {
                            ZadListRow(
                                d, p,
                                ar("${i + 1}") + ". " + n.name,
                                n.via,
                                tag = "${tag}_n_$i",
                                showDivider = i != chain.narrators.size - 1,
                                onClick = { openNarrator = if (openNarrator == i) -1 else i },
                            )
                            if (openNarrator == i) {
                                Text(
                                    Rijal.lineFor(n.name),
                                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                                    modifier = Modifier.testTag("${tag}_n_${i}_state"),
                                )
                            }
                        }
                    }
                    for (g in chain.gaps) {
                        item(key = "gap${g.at}") {
                            Text(
                                "انقطاع ظاهر في النص: «${g.phrase}»",
                                style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                                modifier = Modifier.testTag("${tag}_gap"),
                            )
                        }
                    }
                }
            }
        }
    }
}
