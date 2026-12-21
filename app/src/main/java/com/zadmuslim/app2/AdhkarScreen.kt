/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow

/**
 * شاشة الأذكار (`adhkarSabah` · `adhkarMasa` حسب التبويب المفتوح) — مستهلكة [AdhkarData].
 *
 * **النص بيتعرض حرفيًا** زي ما هو في الأصل (بلا تشكيل مضاف ولا تصحيح)، **والعدد ما بيتعرضش** لأن
 * الأصل كل قيمه `null` — [AdhkarData.Dhikr.countLabel] بترجّع فاضي وده اللي الشاشة بتستخدمه.
 * **وسطر المصدر** بيظهر بس للأذكار اللي ليها `hadith_number`.
 * **وسطر الرخصة** ثابت في آخر الشاشة: [AdhkarData.LICENSE_NOTE].
 */
@Composable
fun AdhkarScreen(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    items: List<AdhkarData.Dhikr>,
    /** الباب اللي الشاشة بتفتح عليه. الافتراضي ٠ (أول باب) — نفس سلوك الشاشة قبل الإضافة. */
    startTab: Int = 0,
) {
    val p = SkinC.pal(dark)
    val chapters = remember(items) { AdhkarData.chapters(items) }
    // 2026-12-21: الشاشة بقت **قايمة أبواب** مش ١٣٥ تبويب في صف واحد. القياس: ١٣٥ تبويب × `weight(1f)`
    // على شاشة ٣٦٠dp = أقل من ٣ بكسل للتبويب — الشريط كان مش قابل للاستخدام أصلًا.
    // الضغط على باب بيفتحه لوحده، والرجوع بيرجّع للقايمة على نفس مكان السكرول (`listState` عايش بره الفرعين).
    var open by remember(items, startTab) {
        mutableIntStateOf(if (startTab > 0 && startTab < chapters.size) startTab else -1)
    }
    var q by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val headingsOnly = remember(items) {
        chapters.count { (_, l) -> l.isNotEmpty() && l.all { isHeading(it.text) } }
    }
    LaunchedEffect(headingsOnly) {
        if (headingsOnly > 0) ErrLog.log("ADHKAR", "chapters rendered as information lists: " + headingsOnly)
    }

    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.gutter)) {
        Spacer(Modifier.height(SkinC.S.g20))
        if (open < 0) {
            Text(title, style = SkinC.style(SkinC.Role.HEADLINE, p.ink, fonts), maxLines = 1)
            Spacer(Modifier.height(SkinC.S.g12))
            // البحث بالاسم: المطابقة بالبداية الأول، وبعدها أي حرف في الاسم — فـ«أذكار النوم» بتطلع
            // فوق لو المستخدم كتب «النوم». البحث في **المتن** شغل تاني ومش هنا.
            Box(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(SkinC.R.chip))
                    .background(p.surface)
                    .border(
                        dpx(DesignTokens.DIVIDER_DP),
                        p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                        RoundedCornerShape(SkinC.R.chip),
                    )
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .padding(horizontal = SkinC.S.g12, vertical = SkinC.S.g8),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (q.isEmpty()) {
                    Text(
                        "ابحث باسم الباب",
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    textStyle = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                    modifier = Modifier.fillMaxWidth().testTag("adhkar_search"),
                )
            }
            Spacer(Modifier.height(SkinC.S.g12))
            val shown = remember(chapters, q) {
                val s = q.trim()
                val all = chapters.withIndex().toList()
                if (s.isEmpty()) all
                else all.filter { it.value.first.contains(s) }.sortedBy { if (it.value.first.startsWith(s)) 0 else 1 }
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).testTag("adhkar_chapters")) {
                items(shown) { row ->
                    val idx = row.index
                    val ch = row.value
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = SkinC.S.g8)
                            .testTag("adhkar_chapter_" + idx)
                            .clip(RoundedCornerShape(SkinC.R.card)).background(p.surface)
                            .border(
                                dpx(DesignTokens.DIVIDER_DP),
                                p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                RoundedCornerShape(SkinC.R.card),
                            )
                            .zadClickable(
                                indication = LocalIndication.current,
                                interactionSource = remember { MutableInteractionSource() },
                            ) { open = idx }
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .padding(SkinC.S.g16),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ch.first,
                                style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(SkinC.S.g8))
                            Text(
                                Digits.num(ch.second.size),
                                style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                                maxLines = 1,
                            )
                        }
                    }
                }
                item {
                    Text(
                        AdhkarData.LICENSE_NOTE,
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                        modifier = Modifier.padding(vertical = SkinC.S.g12),
                    )
                }
            }
        } else {
            val ch = chapters[open]
            // رجوع للقايمة. نفس `listState` فالمستخدم بيرجع على نفس مكان السكرول.
            Box(
                // 2026-12-22 (G87): `heightIn` كان **قبل** `zadClickable`، ومساحة اللمس بتتحسب
                // بعد الـclickable — فكانت بتفضل صغيرة على زرار الرجوع. الرقم نفسه، مكانه بس اتأخّر.
                Modifier.fillMaxWidth()
                    .testTag("adhkar_back")
                    .zadClickable(
                        indication = LocalIndication.current,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { open = -1 }
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    "→  كل الأبواب",
                    style = SkinC.style(SkinC.Role.CAPTION, p.gold, fonts),
                    maxLines = 1,
                )
            }
            Text(ch.first, style = SkinC.style(SkinC.Role.HEADLINE, p.ink, fonts), maxLines = 2)
            Spacer(Modifier.height(SkinC.S.g12))
            LazyColumn(Modifier.weight(1f).testTag("adhkar_list")) {
                items(ch.second) { d ->
                    // عنوان: سطر مقروء، مش بطاقة ذكر — مفيش حد يضغط عليه ومفيش إيحاء إنه متن يُقرأ.
                    // نفس المسار بيخدم الباب المختلط والباب اللي كله عناوين.
                    if (isHeading(d.text)) {
                        Text(
                            "•  " + d.text,
                            style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                            modifier = Modifier.fillMaxWidth()
                                .padding(top = SkinC.S.g8, bottom = SkinC.S.g8)
                                .testTag("adhkar_head_" + d.itemIndex),
                        )
                        return@items
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = SkinC.S.g8).testTag("adhkar_item_" + d.itemIndex)
                            .clip(RoundedCornerShape(SkinC.R.card)).background(p.surface)
                            .border(
                                dpx(DesignTokens.DIVIDER_DP),
                                p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                RoundedCornerShape(SkinC.R.card),
                            )
                            .padding(SkinC.S.g16),
                    ) {
                        Column {
                            // النص حرفي — بلا أي معالجة.
                            Text(d.text, style = SkinC.style(SkinC.Role.BODY, p.ink, fonts))
                            val count = d.countLabel()
                            val src = d.sourceLine()
                            if (count.isNotEmpty()) {
                                Spacer(Modifier.height(SkinC.S.g8))
                                Text(
                                    "× " + count,
                                    style = SkinC.style(SkinC.Role.CAPTION, p.gold, fonts),
                                    maxLines = 1,
                                )
                            }
                            if (src.isNotEmpty()) {
                                Spacer(Modifier.height(SkinC.S.g8))
                                Text(src, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                            }
                        }
                    }
                }
                item {
                    // الرخصة ظاهرة، مش مخفية.
                    Text(
                        AdhkarData.LICENSE_NOTE,
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                        modifier = Modifier.padding(vertical = SkinC.S.g12),
                    )
                }
            }
        }
    }
}

/**
 * هل النص **عنوان** مش ذكر؟
 *
 * مقيس على الأصل المشحون (`adhkar_hisn61.json` · ٣٤٥ صفًا · ١٣٥ بابًا): القاعدة دي بتطلع **٧ صفوف**
 * بالظبط، كلهم في باب «أماكن وأوقات إجابة الدعاء»، وكلهم عناوين فعلًا. وبتسيب الأذكار القصيرة
 * الحقيقية زي «سُبْحانَ اللهِ وَبِحَمْدِهِ» و«((بِسْمِ اللَّهِ))» لأنها إما بين قوسين أو فيها تشكيل.
 *
 * القاعدة: بلا `(` ولا `)` · بلا تشكيل (U+064B–U+0652) · طوله ≤ ٤٠ حرفًا.
 * الرقم ٤٠ مش زينة: أطول عنوان في الأصل ٢٢ حرفًا، وأقصر ذكر حقيقي بلا أقواس ٤٥ حرفًا.
 */
private fun isHeading(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty()) return true
    if (t.contains('(') || t.contains(')')) return false
    for (c in t) if (c in '\u064B'..'\u0652' || c == '\u0670' || c == '\u0640') return false
    return t.length <= 40
}
