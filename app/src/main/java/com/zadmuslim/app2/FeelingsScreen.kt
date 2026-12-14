/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign

/**
 * «إنت حاسس بإيه؟» — المستخدم بيختار حالته، فترجّع له آية وحديث ودعاء **بمصدرهم**.
 *
 * **الشكل من نظام التصميم، مش مخترع هنا:** المقاسات من `V2.Role` والمسافات من `V2.Space` (عن طريق
 * `v2space`)، والألوان من `zadPalette`، والحركة والزجاج من `ZadScreenHost` اللي بيلف الشاشة في
 * `MainActivity`. صفر رقم مكتوب بالإيد: النص القرآني دوره `QURAN`، والحديث والدعاء `BODY`،
 * والمصدر `CAPTION` — فالشاشة بتتنفّس مع اتجاه الهوية زي باقي الشاشات.
 *
 * **المحتوى مش مكتوب هنا:** كله من [FeelingStates] (الأصل المشحون `feelings_states.js`). الشاشة
 * بترسم اللي في الأصل، ولو الأصل ناقص بتقول كده — ما بتخترعش نص ولا مصدر.
 */
@Composable
fun FeelingsScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val states = remember(Assets.feelings) { FeelingStates.all() }
    var picked by remember { mutableStateOf("") }
    val state = states.firstOrNull { it.id == picked }

    LazyColumn(
        Modifier.fillMaxSize().testTag("feelings_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                "إنت حاسس بإيه؟",
                d, p,
                tag = "feelings_title",
                sub = "اختار حالتك، وتلاقي آية وحديث ودعاء — كل واحد بمصدره من كتب ابن القيم",
            )
        }
        if (states.isEmpty()) {
            item(key = "empty") {
                V2Type(
                    // 2026-12-14: الشاشة بتقول السبب بالنصّ، مش «مش متحمّل» بس لمّا يبقى فيه سبب معروف.
                    "محتوى الحالات مش متحمّل (" + FeelingStates.ASSET + ")." +
                        (FeelingStates.lastFault?.let { " — السبب: " + it } ?: ""),
                    V2.Role.BODY, p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = v2space(3), vertical = v2space(2)),
                    tag = "feelings_empty",
                )
            }
            return@LazyColumn
        }
        if (state == null) {
            states.chunked(2).forEachIndexed { rowIdx, pair ->
                item(key = "row_" + rowIdx) {
                    Row(
                        Modifier.fillMaxWidth().padding(
                            start = v2space(3), end = v2space(3), top = v2space(1),
                        ),
                        horizontalArrangement = Arrangement.spacedBy(v2space(1)),
                    ) {
                        for (s in pair) {
                            FeelStateButton(s, p, Modifier.weight(1f)) { picked = s.id }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            item(key = "back") {
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = v2space(3), end = v2space(3), top = v2space(1))
                        .zadClickable { picked = "" }
                        .testTag("feelings_back"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    V2Type("اختيار حالة تانية", V2.Role.LABEL, p.primary)
                }
            }
            item(key = "state_head") {
                Column(
                    Modifier.fillMaxWidth().padding(
                        start = v2space(3), end = v2space(3), top = v2space(2), bottom = v2space(1),
                    )
                ) {
                    V2Type(state.name, V2.Role.H1, p.ink, tag = "feelings_state_name")
                    if (state.hint.isNotBlank()) {
                        V2Type(state.hint, V2.Role.CAPTION, p.inkMuted)
                    }
                }
            }
            items(state.texts) { t -> FeelCard(t, p) }
        }
    }
}

/** زر الحالة: اسم الحالة وسطر قصير. نفس كارت النظام (سطح + حد + استدارة التوكن). */
@Composable
private fun FeelStateButton(s: FeelingState, p: ZadIdentity.Palette, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .background(p.raised, V2.Shape.card())
            .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
            .zadClickable { onClick() }
            .padding(horizontal = v2space(2), vertical = v2space(2))
            .testTag("feeling_" + s.id)
    ) {
        V2Type(s.name, V2.Role.H2, p.ink, maxLines = 1)
        if (s.hint.isNotBlank()) {
            V2Type(s.hint, V2.Role.CAPTION, p.inkMuted, maxLines = 2)
        }
    }
}

/**
 * كارت النص: النوع، ثم النص (الآية بدور QURAN)، ثم المرجع والكتاب، ثم جملة الأساس من كلام ابن القيم.
 * النص الشرعي على سطح مصمت (`p.raised`) بلا زجاج — قاعدة G33.
 */
@Composable
private fun FeelCard(t: FeelingText, p: ZadIdentity.Palette) {
    Column(
        Modifier.fillMaxWidth()
            .padding(start = v2space(3), end = v2space(3), top = v2space(2))
            .background(p.raised, V2.Shape.card())
            .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
            .padding(horizontal = v2space(3), vertical = v2space(3))
            .testTag("feeling_card_" + t.kind)
    ) {
        V2Type(FeelingStates.kindLabel(t.kind), V2.Role.LABEL, p.primary, tag = "feeling_kind_" + t.kind)
        Spacer(Modifier.height(v2space(1)))
        val role = if (t.kind == FeelingStates.AYAH) V2.Role.QURAN else V2.Role.BODY
        V2Type(
            t.text, role, p.ink,
            modifier = Modifier.fillMaxWidth(),
            textAlign = if (t.kind == FeelingStates.AYAH) TextAlign.Center else TextAlign.Start,
            tag = "feeling_text_" + t.kind,
        )
        if (t.grade.isNotBlank()) {
            Spacer(Modifier.height(v2space(1)))
            V2Type(t.grade, V2.Role.CAPTION, p.inkMuted, tag = "feeling_grade_" + t.kind)
        }
        if (t.ref.isNotBlank()) {
            Spacer(Modifier.height(v2space(1)))
            V2Type("سورة " + t.ref, V2.Role.CAPTION, p.primary, tag = "feeling_ref_" + t.kind)
        }
        Spacer(Modifier.height(v2space(1)))
        V2Type(t.src, V2.Role.CAPTION, p.inkMuted, tag = "feeling_src_" + t.kind)
        if (t.basis.isNotBlank()) {
            Spacer(Modifier.height(v2space(2)))
            V2Type("ليه النص ده لحالتك؟ — بكلام ابن القيم", V2.Role.CAPTION, p.primary)
            Spacer(Modifier.height(v2space(1)))
            V2Type(t.basis, V2.Role.CAPTION, p.inkMuted, tag = "feeling_basis_" + t.kind)
        }
    }
}
