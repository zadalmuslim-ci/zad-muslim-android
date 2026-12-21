/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.DataJs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import zadcore.DataJs
import zadcore.Jx

/**
 * «بطاقات الحديث» — ٤٢ بطاقة من `assets/hadith_cards.json` (الصحيحان، النص حرفي).
 *
 * القواعد (طلب محمد 2026-12-21، وقراره 2026-12-13 على بطاقة الآية):
 *  · **صفر نص مكتوب بالإيد**: كل حقل من الملف — العنوان اسم الباب، والمتن كلام النبي ﷺ بين «»،
 *    والمصدر (الكتاب + الباب + رقم الحديث)، والـ`ref` بيقول إن الترقيم ترقيم النسخة الرقمية.
 *  · البطاقة في القايمة بتعرض **المتن** أساسًا؛ النص الكامل بالسند بيتفتح عند الضغط.
 *  · صفر شبكة · صفر صلاحيات · عربي.
 *  · مشاركة الصورة بنفس مولّد بطاقة الحديث ([HadithCardGenerator]) — مفيش ريندرر جديد.
 */
object HadithCards {
    const val ASSET = "hadith_cards.json"

    data class Card(val id: Int, val title: String, val text: String, val matn: String, val source: String, val ref: String)

    /** ملاحظة الملف نفسها (الترقيم ترقيم النسخة الرقمية) — بتتعرض للمستخدم زي ما هي. */
    data class Deck(val note: String, val cards: List<Card>)

    fun parse(raw: String): Deck {
        val root = runCatching { DataJs.parse(raw, "hadith_cards") }.getOrNull() ?: return Deck("", emptyList())
        val m = Jx.map(root) ?: return Deck("", emptyList())
        val note = Jx.str(m["note"]) ?: ""
        val list = Jx.list(m["entries"]) ?: return Deck(note, emptyList())
        val out = ArrayList<Card>(list.size)
        for (e in list) {
            val c = Jx.map(e) ?: continue
            val id = Jx.int(c["id"]) ?: continue
            val text = Jx.str(c["text"]) ?: continue
            val matn = Jx.str(c["matn"]) ?: continue
            out.add(
                Card(
                    id = id,
                    title = Jx.str(c["title"]) ?: "",
                    text = text,
                    matn = matn,
                    source = Jx.str(c["source"]) ?: "",
                    ref = Jx.str(c["ref"]) ?: "",
                )
            )
        }
        return Deck(note, out)
    }

    fun load(): Deck {
        val ctx = App.ctx ?: return Deck("", emptyList())
        val raw = runCatching {
            AssetIo.openOrNull(ctx, ASSET)?.use { s -> String(s.readBytes(), Charsets.UTF_8) }
        }.getOrNull() ?: return Deck("", emptyList())
        return parse(raw)
    }
}

@Composable
fun HadithCardsScreen() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf<HadithCards.Card?>(null) }
    var note by remember { mutableStateOf("") }
    val deck = remember { HadithCards.load().also { note = it.note } }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("hadith_cards_root")) {
        val cur = open
        if (cur == null) {
            Text("بطاقات الحديث — " + ar(deck.cards.size.toString()) + " حديثًا", style = MaterialTheme.typography.titleLarge)
            Text(deck.note, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("hadith_cards_note"))
            ZadListState(count = deck.cards.size, emptyTitle = "البطاقات مش متحمّلة",
                emptyBody = "ملف البطاقات جزء من التطبيق — لو مش موجود، دي مشكلة في الحزمة.",
                emptyActionLabel = "افتح المكتبة",
                emptyAction = { Nav.go("library", 1) }) {
                LazyColumn(Modifier.fillMaxWidth().testTag("hadith_cards_list")) {
                    items(deck.cards.size) { i ->
                        val c = deck.cards[i]
                        ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current), c.title, c.matn.take(90),
                            tag = "hadith_card_" + c.id, showDivider = i != deck.cards.size - 1,
                            onClick = { open = c })
                    }
                }
            }
        } else {
            ZadTextButton({ open = null }, Modifier.testTag("hadith_card_back")) { Text("البطاقات") }
            Text("«" + cur.matn + "»", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("hadith_card_matn"))
            Text(cur.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("hadith_card_text"))
            Text(cur.source, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("hadith_card_source"))
            Text(cur.ref, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("hadith_card_ref"))
            ZadFilledButton({
                val r = HadithCardGenerator.render(ctx, HadithCardGenerator.Hadith(cur.id, cur.matn))
                if (r is CardResult.Ok) {
                    val uri = HadithCardGenerator.writeToCache(ctx, r.bitmap, "hadith_" + cur.id + ".png")
                    if (uri != null) HadithCardGenerator.share(ctx, uri)
                }
            }, Modifier.testTag("hadith_card_share")) { Text("صوّر البطاقة وشاركها") }
        }
    }
}
