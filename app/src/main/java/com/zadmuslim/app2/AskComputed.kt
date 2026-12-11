/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.AskAnswer
import zadcore.AskBook
import zadcore.AskData
import zadcore.AskIndex
import zadcore.QAsk
import zadcore.Reader

/**
 * «اسأل التطبيق — محسوب»: سؤال عربي حر، وجوابه رقم من عدّ على النص المشحون، مع مواضعه وطريقة حسابه.
 *
 * مفيش توليد نص ومفيش تخمين: [QAsk] بيرجّع «مش قادر أحسب ده» + أقرب سؤالين لما السؤال مش مفهوم.
 * الفهرس بيتقرأ مرة واحدة على خيط خلفي أول ما الشاشة تفتح، وكل سؤال بعده عدّ على الذاكرة.
 */
object ZadAskReader : Reader {
    /** الملفات اللي المحرك بيقراها. المصحف وخريطة السجدات في الأصول، والأحاديث من الباك أو الأصول. */
    private val PATHS = listOf(
        "quran.js", "quran_pages.json",
        "data/had_bukhari.js", "data/had_muslim.js", "data/had_tirmidhi.js",
        "had_arbaeen.js", "riyad.js"
    )

    override fun paths(): List<String> = PATHS + AskCatalog.all().flatMap { it.paths }

    override fun text(path: String): String? = when {
        path == "quran.js" || path == "quran_pages.json" || path == "had_arbaeen.js" || path == "riyad.js" -> DataStore.txtG(path)
        else -> BookPack.volumeJs(path)
    }

    override fun catalog(): List<AskBook> = AskCatalog.all()
}

/** فهرس واحد للشاشة كلها، بيتفتح مرة. */
object ZadAsk {
    @Volatile private var index: AskIndex? = null

    fun ensure(): AskIndex {
        val c = index
        if (c != null) return c
        val b = AskData.build(ZadAskReader)
        index = b
        return b
    }

    fun ask(q: String): AskAnswer = QAsk.ask(ensure(), q)
}

/** فتح موضع: آية → المصحف عند السورة/الآية، حديث → شاشة المجموعة. */
private fun openPos(p: zadcore.AskPos) {
    if (p.surah > 0) {
        Store.setResume(p.surah, if (p.ayah > 0) p.ayah else 1)
        Nav.go("surah", p.surah)
        return
    }
    val id = when (p.book) {
        "bukhari" -> "bukhari"
        "muslim" -> "muslim"
        "tirmidhi" -> "tirmidhi"
        "riyad" -> "riyad"
        else -> null
    }
    if (id != null) Nav.go(id, 1)
}

@Composable
fun AskComputedScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var q by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<AskAnswer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var gen by remember { mutableIntStateOf(0) }

    LaunchedEffect(gen) {
        if (gen == 0) return@LaunchedEffect
        val text = q.trim()
        if (text.isEmpty()) { answer = null; return@LaunchedEffect }
        busy = true
        answer = withContext(Dispatchers.Default) { ZadAsk.ask(text) }
        busy = false
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("ask_calc_screen"),
        contentPadding = PaddingValues(bottom = dockReserve())
    ) {
        item(key = "t") {
            ZadLargeTitle("اسأل التطبيق", d, p, tag = "ask_calc_title",
                sub = "سؤال محسوب من المصحف والكتب المشحونة: رقم + المواضع + طريقة الحساب")
        }
        item(key = "f") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    label = { Text("مثال: كم مرة ذكر الصبر في القرآن") },
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("ask_calc_field")
                )
                Spacer(Modifier.height(8.dp))
                ZadTextButton({ if (q.isNotBlank()) gen++ }, Modifier.testTag("ask_calc_go")) { Text("احسب") }
            }
        }
        val a = answer
        if (busy) {
            item(key = "busy") { Text("بيحسب…", color = p.inkMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).testTag("ask_calc_busy")) }
        }
        if (a != null && !busy) {
            if (!a.understood) {
                item(key = "no") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        .background(p.raised, zadShape(d, 24)).border(1.dp, p.border, zadShape(d, 24))
                        .padding(horizontal = 18.dp, vertical = 18.dp).testTag("ask_calc_no")) {
                        Text(a.note, color = p.ink, fontSize = 18.sp)
                        Spacer(Modifier.height(10.dp))
                        for (alt in a.alternatives) {
                            ZadTextButton({ q = alt; gen++ }, Modifier.testTag("ask_calc_alt_" + a.alternatives.indexOf(alt))) {
                                Text(alt, color = p.primary, fontSize = 15.sp)
                            }
                        }
                    }
                }
            } else {
                item(key = "num") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        .background(p.raised, zadShape(d, 24)).border(1.dp, p.border, zadShape(d, 24))
                        .padding(horizontal = 18.dp, vertical = 18.dp).testTag("ask_calc_number")) {
                        Text(ar(a.number) + " " + (a.unit?.label ?: ""), color = p.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        if (a.note.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(a.note, color = p.inkMuted, fontSize = 15.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(a.method, color = p.inkMuted, fontSize = 12.sp)
                        Text("النطاق: " + (a.scope?.label ?: "—"), color = p.inkMuted, fontSize = 12.sp)
                        /* الإجماليات (عدد المصحف/الكتاب كله) حالة خاصة: رقم + سطر واضح، وبلا قائمة مواضع
                           — ممنوع تطلع قائمة فاضية كأنها عطل. */
                        if (a.total) Text("إجمالي الكتاب كله", color = p.primary, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.testTag("ask_calc_total"))
                    }
                }
                if (a.positions.isNotEmpty()) {
                    item(key = "hdr") {
                        Text("المواضع — " + ar(a.positions.size), color = p.inkMuted, fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).testTag("ask_calc_pos_hdr"))
                    }
                    items(a.positions.size) { i ->
                        val pos = a.positions[i]
                        ZadListRow(d, p, pos.label, pos.text.take(70), tag = "ask_calc_pos_" + i,
                            onClick = { openPos(pos) }, showDivider = i != a.positions.size - 1)
                    }
                }
            }
        }
    }
}
