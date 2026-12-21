/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.DataJs
import zadcore.Json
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
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import zadcore.DataJs
import zadcore.Jx

/**
 * «حلال وحرام» — ٤٠ مدخل من `assets/halal_haram.json` كما هو مشحون.
 *
 * قرار main 2026-12-21: الحقول هي **`t` عنوان · `b` نص الدليل · `s` المصدر** وبس.
 * **مفيش حقل «حكم» ولا «سبب» ولا تعليق مؤلّف** — الشاشة بتعرض اللي في الملف بالحرف،
 * والعنوان نفسه هو اللي بيقول الموضوع. أوفلاين، بلا صلاحيات، عربي.
 */
object HalalHaram {
    const val ASSET = "halal_haram.json"

    data class Entry(val t: String, val b: String, val s: String)

    data class Deck(val note: String, val entries: List<Entry>)

    fun parse(raw: String): Deck {
        // 2026-12-21 (وكيل التستات): الملف المشحون `halal_haram.json` هو **JSON خام**
        // ({"note":…,"entries":[…]})، والكود كان بيقراه بـ`DataJs.parse(raw, "halal_haram")` — والدالة دي
        // بتدوّر على `DB.halal_haram=` وترمي لو مش موجود. يعني القارئ كان بيرمي **دايمًا**، و`Deck` يطلع
        // فاضي، والشاشة تقول للمستخدم «مفيش مداخل» والملف فيه ٤٠. القراءة بقت: JSON خام الأول (الشكل
        // المشحون فعلًا)، و`DB.` كاحتياطي لو الملف اتحوّل لصيغة الداتا في يوم.
        val root = runCatching { Json(raw).parsePrefix() }.getOrNull()
            ?: runCatching { DataJs.parse(raw, "halal_haram") }.getOrNull()
            ?: return Deck("", emptyList())
        val m = Jx.map(root) ?: return Deck("", emptyList())
        val note = Jx.str(m["note"]) ?: ""
        val list = Jx.list(m["entries"]) ?: return Deck(note, emptyList())
        val out = ArrayList<Entry>(list.size)
        for (e in list) {
            val c = Jx.map(e) ?: continue
            val t = Jx.str(c["t"]) ?: continue
            val b = Jx.str(c["b"]) ?: continue
            out.add(Entry(t, b, Jx.str(c["s"]) ?: ""))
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
fun HalalHaramScreen() {
    val deck = remember { HalalHaram.load() }
    var open by remember { mutableStateOf<HalalHaram.Entry?>(null) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("halal_haram_root")) {
        val cur = open
        if (cur == null) {
            Text("حلال وحرام — " + ar(deck.entries.size.toString()) + " مدخلًا",
                style = MaterialTheme.typography.titleLarge)
            Text(deck.note, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("halal_haram_note"))
            ZadListState(count = deck.entries.size, emptyTitle = "المداخل مش متحمّلة",
                emptyBody = "ملف المداخل جزء من التطبيق — لو مش موجود، دي مشكلة في الحزمة.",
                emptyActionLabel = "افتح المكتبة",
                emptyAction = { Nav.go("library", 1) }) {
                LazyColumn(Modifier.fillMaxWidth().testTag("halal_haram_list")) {
                    items(deck.entries.size) { i ->
                        val e = deck.entries[i]
                        ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current), e.t, null,
                            tag = "halal_haram_" + i, showDivider = i != deck.entries.size - 1,
                            onClick = { open = e })
                    }
                }
            }
        } else {
            ZadTextButton({ open = null }, Modifier.testTag("halal_haram_back")) { Text("المداخل") }
            Text(cur.t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("halal_haram_title"))
            Text(cur.b, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("halal_haram_text"))
            Text(cur.s, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("halal_haram_source"))
        }
    }
}
