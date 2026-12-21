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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import zadcore.DataJs
import zadcore.Jx

/**
 * «الصلوات غير المفروضة» — ٥ أبواب من رياض الصالحين، النص حرفيًا من `assets/salah_nafl.json`.
 *
 * قرار main 2026-12-21: **مفيش تعليق ولا حكم شرعي ولا كلمة زيادة** — اسم الباب ونص الحديث
 * ومصدره برقمه في النسخة المشحونة، وبس. الأرقام بتتاخد من `s` جوه الملف، مش من أي رسالة.
 * أوفلاين، بلا صلاحيات، عربي.
 */
object SalahNafl {
    const val ASSET = "salah_nafl.json"

    data class Chapter(val t: String, val b: String, val s: String)

    data class Deck(val note: String, val chapters: List<Chapter>)

    fun parse(raw: String): Deck {
        val root = runCatching { DataJs.parse(raw, "salah_nafl") }.getOrNull() ?: return Deck("", emptyList())
        val m = Jx.map(root) ?: return Deck("", emptyList())
        val note = Jx.str(m["note"]) ?: ""
        val list = Jx.list(m["entries"]) ?: return Deck(note, emptyList())
        val out = ArrayList<Chapter>(list.size)
        for (e in list) {
            val c = Jx.map(e) ?: continue
            val t = Jx.str(c["t"]) ?: continue
            val b = Jx.str(c["b"]) ?: continue
            out.add(Chapter(t, b, Jx.str(c["s"]) ?: ""))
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
fun SalahNaflScreen() {
    val deck = remember { SalahNafl.load() }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("salah_nafl_root")) {
        Text("الصلوات غير المفروضة — " + ar(deck.chapters.size.toString()) + " أبواب",
            style = MaterialTheme.typography.titleLarge)
        Text(deck.note, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("salah_nafl_note"))
        ZadListState(count = deck.chapters.size, emptyTitle = "الأبواب مش متحمّلة",
            emptyBody = "ملف الأبواب جزء من التطبيق — لو مش موجود، دي مشكلة في الحزمة.",
            emptyActionLabel = "افتح المكتبة",
            emptyAction = { Nav.go("library", 1) }) {
            LazyColumn(Modifier.fillMaxWidth().testTag("salah_nafl_list")) {
                items(deck.chapters.size) { i ->
                    val c = deck.chapters[i]
                    Column(Modifier.fillMaxWidth().padding(vertical = dpx(DesignTokens.SPACE[3].toFloat()))) {
                        Text(c.t, style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.testTag("salah_nafl_title_" + i))
                        Text(c.b, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("salah_nafl_body_" + i))
                        Text(c.s, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("salah_nafl_source_" + i))
                    }
                }
            }
        }
    }
}
