/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import zadcore.Hifz

/**
 * «ورد المراجعة» — المستحق النهاردة من اللي المستخدم بيحفظه، بتقييم ٠–٥ لكل عنصر.
 *
 * الشاشة ما بتحسبش جدول مراجعة بنفسها: كل الحساب في [Hifz] (منطق نقي متختبر على الـJVM)، وهنا
 * عرض + نقر + تخزين. الفصل ده مقصود: لو الحساب في الشاشة، أى تعديل في التصميم بيغيّر مواعيد المراجعة.
 *
 * التقييم بيتم بالترتيب: تختار العنصر (بضغطة)، بعدها تختار ٠–٥. العنصر اللي بيتراجع بيفضل مستحقًا
 * بكرة، فبيخرج من «مستحق النهاردة» وبيظهر تاني في يومه.
 */
@Composable
fun HifzReviewScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val today = remember { HifzStore.today() }
    var deck by remember { mutableStateOf(HifzStore.loadDeck()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var ref by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf(Hifz.Kind.SURAH) }
    var note by remember { mutableStateOf<String?>(null) }

    val due = Hifz.due(deck, today)
    val stats = Hifz.stats(deck, today)

    LazyColumn(
        Modifier.fillMaxSize().testTag("hifz_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                "ورد المراجعة",
                d,
                p,
                tag = "hifz_title",
                sub = "كل حاجة حفظتها بترجع لك في يومها، وتقييمك بعد المراجعة بيحدد بعدها كام يوم",
            )
        }
        item(key = "stats") {
            ZadCard(
                d, p,
                Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                    .testTag("hifz_stats"),
            ) {
                ZadType("مستحق النهاردة: " + ar(stats.due), ZadIdentity.Role.TITLE, d, p.ink, tag = "hifz_due_count")
                ZadType(
                    "فات موعده: " + ar(stats.overdue) + " · الإجمالي: " + ar(stats.total),
                    ZadIdentity.Role.LABEL, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(0))),
                    tag = "hifz_overdue_count",
                )
                ZadType(
                    "اتُراجع النهاردة: " + ar(stats.sessionDone) + " من " + ar(stats.sessionTotal),
                    ZadIdentity.Role.LABEL, d, p.primary,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(0))),
                    tag = "hifz_progress",
                )
            }
        }
        item(key = "add") {
            ZadCard(
                d, p,
                Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                    .testTag("hifz_add_card"),
            ) {
                ZadGroupHeader("أضف اللي بتحفظه", d, p, tag = "hifz_add_head", topPadDp = 0f)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; note = null },
                    label = { Text("مثال: سورة الملك") },
                    singleLine = true,
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("hifz_add_title"),
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                OutlinedTextField(
                    value = ref,
                    onValueChange = { ref = it },
                    label = { Text("الموضع (اختياري): ١-٥ أو صفحة ٥٨٢") },
                    singleLine = true,
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("hifz_add_ref"),
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(0))),
                ) {
                    for (k in Hifz.Kind.values()) {
                        ZadTextButton(
                            onClick = { pick = k; note = null },
                            modifier = Modifier.testTag("hifz_kind_" + k.id),
                        ) {
                            ZadType(
                                if (k == pick) "• " + k.label else k.label,
                                ZadIdentity.Role.CAPTION, d,
                                if (k == pick) p.primaryInk else p.inkMuted,
                            )
                        }
                    }
                }
                ZadFilledButton(
                    onClick = {
                        val t = title.trim()
                        if (t.isEmpty()) {
                            note = "اكتب اسم اللي بتحفظه الأول"
                        } else {
                            val item = Hifz.newItem(pick, t, ref, today)
                            val before = deck.size
                            val next = Hifz.add(deck, item)
                            // 2026-12-13 (G212): الحفظ الأول — القايمة على الشاشة ما بتتقدمش غير لما القرص
                            // يقبل، والخانة بتفضل مليانة عشان المستخدم يعيد المحاولة بدل ما يكتب تاني.
                            if (HifzStore.saveDeck(next)) {
                                deck = next
                                note = if (next.size == before) "العنصر ده موجود بالفعل" else null
                                title = ""
                                ref = ""
                            } else {
                                note = SaveNote.FAILED
                            }
                        }
                    },
                    modifier = Modifier.testTag("hifz_add_btn"),
                    kind = HapticKind.COMMIT,
                ) { Text("أضف للورد") }
                val n = note
                if (n != null) {
                    ZadType(n, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "hifz_add_note")
                }
            }
        }
        if (due.isEmpty()) {
            item(key = "empty") {
                ZadCard(
                    d, p,
                    Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                        .testTag("hifz_empty"),
                ) {
                    ZadType("مفيش حاجة مستحقة النهاردة", ZadIdentity.Role.TITLE, d, p.ink, tag = "hifz_empty_title")
                    ZadType(
                        if (deck.isEmpty()) "لسه مفيش محفوظ — أضف أول سورة أو حديث من فوق"
                        else "الورد خلص. اللي راجعته رجع لك في يومه الجديد",
                        ZadIdentity.Role.LABEL, d, p.inkMuted,
                    )
                }
            }
        } else {
            item(key = "due_head") {
                ZadGroupHeader("مستحق النهاردة", d, p, tag = "hifz_due_head")
            }
            items(due, key = { it.id }) { item ->
                val sel = selected == item.id
                val over = Hifz.overdueDays(item, today)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(0)))
                        .testTag("hifz_item_" + item.id)
                        .testTag("hifz_a").zadClickable { selected = if (sel) null else item.id }
                        .padding(vertical = dpx(ZadIdentity.space(1))),
                ) {
                    ZadType(item.title, ZadIdentity.Role.TITLE, d, p.ink, maxLines = 2)
                    ZadType(
                        item.kind.label + (if (item.ref.isBlank()) "" else " · " + item.ref) +
                            (if (over > 0) " · متأخر " + ar(over) + " يوم" else " · مستحق النهاردة"),
                        ZadIdentity.Role.CAPTION, d, if (over > 0) p.primary else p.inkMuted,
                    )
                    if (sel) {
                        Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                        // ٢٠٢٦-١٢-١٢: القرار الأساسي زرّان (حفظت / نسيت)، والتقييم الستّي تحتهم
                        // «تقييم أدق». الحساب كله في [Hifz] والكتابة في [HifzStore.review] — مسار واحد
                        // مع كارت «مستحق النهارده»، فالتقدّم ما بيتفرّقش بين شاشتين.
                        Row(
                            Modifier.fillMaxWidth().testTag("hifz_primary_row"),
                            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1))),
                        ) {
                            ZadTextButton(
                                onClick = {
                                    HifzStore.review(item.id, Hifz.PASS + 1, today)
                                    deck = HifzStore.loadDeck()
                                    selected = null
                                },
                                modifier = Modifier.weight(1f).testTag("hifz_done"),
                            ) { ZadType("حفظت", ZadIdentity.Role.TITLE, d, p.primaryInk) }
                            ZadTextButton(
                                onClick = {
                                    HifzStore.review(item.id, Hifz.PASS - 2, today)
                                    deck = HifzStore.loadDeck()
                                    selected = null
                                },
                                modifier = Modifier.weight(1f).testTag("hifz_forgot"),
                            ) { ZadType("نسيت", ZadIdentity.Role.TITLE, d, p.inkMuted) }
                        }
                        Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                        ZadType("تقييم أدق (٠–٥)", ZadIdentity.Role.CAPTION, d, p.inkMuted)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("hifz_grade_row"),
                            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(0))),
                        ) {
                            for (g in 0..Hifz.TOP_GRADE) {
                                ZadTextButton(
                                    onClick = {
                                        HifzStore.review(item.id, g, today)
                                        deck = HifzStore.loadDeck()
                                        selected = null
                                    },
                                    modifier = Modifier.testTag("hifz_grade_" + g),
                                ) {
                                    ZadType(
                                        ar(g) + " " + GRADE_LABEL[g],
                                        ZadIdentity.Role.CAPTION, d,
                                        if (g < Hifz.PASS) p.inkMuted else p.primaryInk,
                                    )
                                }
                            }
                        }
                    }
                }
                ZadRule(d, p, d.rowPadDp)
            }
        }
    }
}

/** أسماء التقييمات الستة: ٠ نسيت … ٥ سهل. النص من هنا، والحساب من [Hifz] وحده. */
private val GRADE_LABEL = arrayOf("نسيت", "صعب جدًا", "صعب", "متوسط", "كويس", "سهل")
