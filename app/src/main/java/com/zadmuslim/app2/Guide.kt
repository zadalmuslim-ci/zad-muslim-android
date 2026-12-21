package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ListItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import zadcore.DataJs

/**
 * Item 44: the usage guide. It explains buttons, never scripture: not one religious sentence is written here. Every
 * section names a screen that is really registered, and the test opens that screen, so the guide cannot point at a
 * button that does not exist.
 */
object Guide {
    class Section(val id: String, val title: String, val lines: List<String>)

    fun sections(js: String): List<Section> = Guard.safe("guide", emptyList()) {
        val root = zadcore.Jx.list(DataJs.parse(js, "guide")) ?: return@safe emptyList()
        root.mapNotNull { row ->
            val m = zadcore.Jx.map(row) ?: return@mapNotNull null
            val id = zadcore.Jx.str(m["id"]) ?: return@mapNotNull null
            val title = zadcore.Jx.str(m["title"]) ?: return@mapNotNull null
            val lines = zadcore.Jx.strings(m["lines"]) ?: return@mapNotNull null
            if (lines.isEmpty()) null else Section(id, title, lines)
        }
    }

    /** Every section must point at a screen the registry really has. */
    fun brokenTargets(secs: List<Section>, ids: Set<String>): List<String> = secs.map { it.id }.filter { it !in ids }
}

@Composable
fun GuideScreen(onOpen: (String) -> Unit = {}, tag: String = "guide") {
    val secs = androidx.compose.runtime.remember { Guide.sections(Assets.guide) }
    if (secs.isEmpty()) { Text("الدليل غير متاح الآن", Modifier.testTag("${tag}_bad")); return }
    ZadListState(
        count = secs.size,
        modifier = Modifier.fillMaxSize(),
        emptyTitle = "مفيش أقسام في هذا الدليل",
        emptyBody = "حزمة المحتوى ناقصة — استوردها من الإعدادات",
        emptyAction = { Nav.go("corpusImport", 1) },
        emptyActionLabel = "استورد حزمة المحتوى",
    ) {
    LazyColumn(Modifier.fillMaxSize().testTag("${tag}_list")) {
        item(key = "h") { Text("دليل الاستخدام", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)), modifier = Modifier.padding(Pad.s12).testTag("${tag}_head")) }
        items(secs.size, key = { secs[it].id }) { i ->
            val s = secs[i]
            Column(Modifier.padding(horizontal = Pad.s12, vertical = Pad.s6).testTag("${tag}_sec_${s.id}")) {
                Text(s.title.ifBlank { "قسم ${Digits.num(s.id)}" }, fontSize = Type.title, modifier = Modifier.testTag("${tag}_t_${Digits.num(s.id)}"))
                for ((k, line) in s.lines.withIndex()) Text("• $line", fontSize = Type.body, modifier = Modifier.testTag("${tag}_l_${Digits.num(s.id)}_$k"))
                ZadTextButton({ onOpen(s.id) }, Modifier.testTag("${tag}_open_${Digits.num(s.id)}")) { Text("افتح الشاشة") }
            }
        }
    }
    }
}
