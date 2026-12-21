/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * قسم «السير الشعبية»: نصان كاملان بترخيص مفتوح، وسيرة ثالثة من المكتبة المشحونة،
 * وثلاث سير أصلية لا تُعرض لأن نسخها المتاحة مسح آلي غير مصحّح.
 *
 * المصادر (كلها عبر مشروع OpenITI/RELEASE@cfc4157a — لا يوجد بيان رخصة في المصدر):
 *  - oir_hilal     «سيرة بني هلال» لشوقي عبد الحكيم، طبعة مؤسسة هنداوي — نص مطبوع لا مسح آلي.
 *  - oir_tabacina  «سيرة الملوك التَّبَاعِنَة» لشوقي عبد الحكيم، طبعة مؤسسة هنداوي — نص مطبوع لا مسح آلي.
 *  - oiz           «الزير سالم» — موجودة أصلًا في المكتبة المشحونة، تُعرض من مكانها.
 *
 * سيرة عنترة وسيرة الظاهر بيبرس وسيرة سيف بن ذي يزن: لا توجد نسخة سليمة بترخيص مفتوح.
 * الموجود في OpenITI مسح آلي غير مصحّح (٤٬٥٣٦٬٨٥٨ و٤٬٢١٤٬٧٩٢ حرفًا) فيه أخطاء بالآلاف،
 * وويكي مصدر لا تحمل أيًّا منها. فلا يُعرض نص مشوّه، ويُقال ذلك صريحًا في البانر.
 */
object FolkSira {
    const val LIC = "المصدر: OpenITI/RELEASE@cfc4157a · لا يوجد بيان رخصة في المصدر"

    /** نص البانر النهائي: يُعرض مرة واحدة على القسم كله. */
    const val MISSING = "السير الأصلية الكاملة لعنترة والظاهر بيبرس وسيف بن ذي يزن مش متاحة بترخيص مفتوح في نسخة مظبوطة. اللي موجود نسخ مسح آلي غير مصحّحة فيها أخطاء بالآلاف، فمش بنعرضها. النص اللي معروض هنا تعريف بالسيرة مش السيرة نفسها."

    class Entry(val key: String, val name: String, val note: String, val lic: String, val available: Boolean)

    /** ما يُعرض نصه كاملًا. */
    val available = listOf(
        Entry("oiz", "الزير سالم (سيرة شعبية)", "من المكتبة المشحونة مع التطبيق", "من المكتبة المشحونة", true),
    )

    /** ما لا يُعرض نصه، ويُقال سببه. */
    val unavailable = listOf(
        // ٢٠٢٦-١٢-٢١ (قرار main): النص كان من حزمة ed2 اللي اتشالت من الشجرة (٢٢ ملف · ٦٬٣٠٨٬٩٥٨ بايت)
        // ومفيش له نسخة مشحونة تانية — فالمدخل يتقال سببه بدل ما الشاشة توعد بنص مش موجود.
        Entry("oir_hilal", "سيرة بني هلال", "النص مش مشحون في النسخة دي", "", false),
        Entry("oir_tabacina", "سيرة الملوك التَّبَاعِنَة", "النص مش مشحون في النسخة دي", "", false),
        Entry("oir_antara", "سيرة عنترة بن شداد", "المتاح مسح آلي غير مصحّح لطبعة بيروت ١٨٦٥", "", false),
        Entry("oir_baybars", "سيرة الظاهر بيبرس", "المتاح مسح آلي غير مصحّح، وجودته أقل", "", false),
        Entry("oir_sayf", "سيرة سيف بن ذي يزن", "لا توجد نسخة بترخيص مفتوح في أي مصدر", "", false),
    )

    val all: List<Entry> get() = available + unavailable

    /**
     * The book the resolver needs. A group book keeps one key per part, so its volume file is
     * "<key>01.lzma" and its sections are stored under DB.oi["<key>1"] — the shape OiPaths already
     * resolves and FolkEpicsResolverTest already proves.
     */
    fun book(e: Entry): OiBook = if (e.key == "oiz") {
        OiBook(key = e.key, cat = "sira", name = e.name, note = e.note, flag = "", lic = e.lic, n = 1, idxGroup = null)
    } else {
        OiBook(key = e.key, cat = "sira", name = e.name, note = e.note, flag = "", lic = e.lic, n = 1, idxGroup = null,
            shape = "group", parts = listOf(e.key + "|" + e.name))
    }
}

@Composable
fun FolkSiraScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var openKey by remember { mutableStateOf<String?>(null) }
    val entry = FolkSira.all.firstOrNull { it.key == openKey }

    if (entry == null) {
        Column(Modifier.fillMaxSize()) {
            ZadLargeTitle("السير الشعبية", d, p, tag = "folksira_title",
                sub = "نصان كاملان و«الزير سالم»")
            Text(Folk139.WARNING, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(Pad.s12).testTag("folksira_warn"))
            Text(FolkSira.MISSING, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = Pad.s12).testTag("folksira_missing"))
            LazyColumn {
                item(key = "have") {
                    ZadGroup(d, p, title = "متاح كاملًا", tag = "folksira_have") {
                        FolkSira.available.forEachIndexed { i, e ->
                            ZadRow(
                                d = d, p = p, icon = ZadIcons.BOOK,
                                title = e.name, sub = e.note,
                                tag = "folksira_have_$i",
                                onClick = { openKey = e.key },
                                showDivider = i < FolkSira.available.size - 1,
                            )
                        }
                    }
                }
                item(key = "have_not") {
                    ZadGroup(d, p, title = "مش متاح", tag = "folksira_have_not") {
                        FolkSira.unavailable.forEachIndexed { i, e ->
                            ZadRow(
                                d = d, p = p, icon = ZadIcons.BOOK,
                                title = e.name, sub = e.note,
                                tag = "folksira_missing_$i",
                                onClick = { openKey = e.key },
                                showDivider = i < FolkSira.unavailable.size - 1,
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        ZadTextButton({ openKey = null }, Modifier.testTag("folksira_back")) { Text("السير") }
        Text(entry.name, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Pad.s12).testTag("folksira_bookname"))
        if (entry.lic.isNotEmpty()) {
            Text(entry.lic, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = Pad.s12).testTag("folksira_lic"))
        }
        if (!entry.available) {
            // ٢٠٢٦-١٢-٢١: السبب بقى **بتاع المدخل نفسه**، مش فقرة واحدة عن كتب تانية.
            // قبل كده ضغطة على «سيرة بني هلال» كانت بتقول كلام عن عنترة وبيبرس — سبب مش بتاعه.
            Text(entry.note.ifBlank { FolkSira.MISSING }, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(Pad.s12).testTag("folksira_missing2"))
            return@Column
        }
        Text(Folk139.WARNING, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(Pad.s12).testTag("folksira_warn2"))
        val book = remember(entry) {
            // «الزير سالم» كتاب في الكتالوج المشحون: نقراه منه كما هي عادته في Folk139،
            // فلا نختلف عن المكتبة لو كان له أكثر من جزء. والباقي مجموعات بمفتاح لكل جزء.
            if (entry.key == "oiz") Oi.load(Assets.oi)?.book(entry.key) ?: FolkSira.book(entry)
            else FolkSira.book(entry)
        }
        // the index arrives on a background thread; re-key so the sections appear when it does
        val oiIdx = Assets.oiIndexOrStart()
        val vols = remember(book, oiIdx) { Oi.volumes(book, oiIdx) }
        val secs = remember(vols) { vols?.firstOrNull()?.let { v -> Oi.sections(book, v.id) } }
        if (secs == null) {
            Text("تعذّر تحميل نص السيرة من المكتبة", Modifier.padding(Pad.s12).testTag("folksira_noload"))
        } else {
            CategoryTemplate(secs.map { Row(it.title.ifBlank { "مقطع" }, null, it.text) }, tag = "folksira_secs") { listOf(it) }
        }
    }
}
