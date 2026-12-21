/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zad.mawarith.Basis
import com.zad.mawarith.Case
import com.zad.mawarith.Heir
import com.zad.mawarith.MawarithEngine
import com.zad.mawarith.MawarithScreens
import com.zad.mawarith.Options
import com.zad.mawarith.Outcome
import com.zad.mawarith.Status
import com.zadmuslim.app2.ui.Pad

/**
 * ربط شاشتي المواريث بالمحرك المعتمد (`com.zad.mawarith`).
 *
 * القاعدة (قرار الوكيل 2026-12-20): **الشاشة ما بتحسبش رقم**. بتجمع الورثة من المستخدم،
 * والمحرك هو اللي يحسب، والشاشة تعرض `MawarithScreens.b20` / `b8` كما هي — بالطبقات الأربع
 * (آية · حديث · مادة قانون · موقف الحنفية) وبالخلافات جنب بعضها.
 *
 * و`Status.NEEDS_REVIEW` **ما بيعرضش رقم**: بيعرض السبب وزر «انسخ طلب المراجعة» — التطبيق أوفلاين
 * ومفيهوش صلاحية إنترنت، فالزر بينسخ الحالة والمصادر للمراجع بدل ما يوعد بإرسال مش موجود.
 */
object MawarithUi {

    val IDS: Set<String> = setOf("b20Mawarith", "b8MirathTree")

    /** الورثة اللي بنسأل عنهم: كل الورثة في النموذج ما عدا الخنثى والحمل (لهم خياراتهم). */
    val ASKED: List<Heir> = Heir.values().filter { it != Heir.KHANTHA && it != Heir.UNBORN }

    private const val BLOCKED = "blocked:"
    private const val PREGNANCY = "pregnancy"
    private const val KHANTHA = "khantha"
    private const val MISSING = "missing:"

    /** حالة المدخل من المخزن: عدد كل وارث + الموانع + الحمل + الخنثى. */
    class Input(
        val counts: Map<Heir, Int>, val blocked: Set<Heir>, val pregnancy: Boolean, val khantha: Int,
        val missing: Heir? = null
    )

    fun read(id: String): Input {
        val saved = UserData.inputs(id)
        val flags = UserData.flags(id)
        val counts = LinkedHashMap<Heir, Int>()
        for (h in ASKED) {
            val n = (saved[h.name] ?: 0L).toInt()
            if (n > 0) counts[h] = n
        }
        val blocked = ASKED.filter { flags[BLOCKED + it.name] == true }.toSet()
        // المفقود واحد بس: أول وارث عليه علامة «مفقود». المحرك بيوقف نصيبه (م45) ومبيحسبهوش مفقودًا نهائيًا.
        val missing = ASKED.firstOrNull { flags[MISSING + it.name] == true }
        return Input(counts, blocked, flags[PREGNANCY] == true, (saved[KHANTHA] ?: 0L).toInt(), missing)
    }

    fun solve(id: String): Outcome {
        val i = read(id)
        val c = Case(
            id = id, title = "مسألة المستخدم",
            heirs = i.counts,
            options = Options(khantha = i.khantha, pregnancy = i.pregnancy, blocked = i.blocked, missing = i.missing),
            expected = emptyMap(), expectStatus = Status.OK, expectDivergence = false,
            refs = emptyList(), source = "شاشة المستخدم",
        )
        return MawarithEngine().solve(c)
    }

    /** الشاشة المشتركة: الورثة اللي المستخدم بيعدّهم، وبعدها زر الحساب. */
    @Composable
    private fun HeirPicker(id: String, onChanged: () -> Unit) {
        var tick by remember(id) { mutableIntStateOf(0) }
        val input = remember(id, tick) { read(id) }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp).testTag("mw_heirs")) {
            items(ASKED) { h ->
                val n = input.counts[h] ?: 0
                val blocked = h in input.blocked
                Row(Modifier.fillMaxWidth().padding(vertical = Pad.s3)) {
                    Text(h.ar + if (blocked) " (محروم)" else "", Modifier.fillMaxWidth(0.5f))
                    Text(
                        "− " + ar(n.toString()) + " +",
                        Modifier.fillMaxWidth().testTag("mw_count_" + h.name),
                    )
                }
                Row {
                    ZadTextButton({
                        UserData.setInput(id, h.name, (n - 1).coerceAtLeast(0).toLong())
                        tick++; onChanged()
                    }, Modifier.testTag("mw_minus_" + h.name)) { Text("−") }
                    ZadTextButton({
                        UserData.setInput(id, h.name, (n + 1).toLong())
                        tick++; onChanged()
                    }, Modifier.testTag("mw_plus_" + h.name)) { Text("+") }
                    ZadTextButton({
                        UserData.setFlag(id, BLOCKED + h.name, !blocked)
                        tick++; onChanged()
                    }, Modifier.testTag("mw_block_" + h.name)) { Text(if (blocked) "ارفع المنع" else "محروم") }
                    val missing = input.missing == h
                    ZadTextButton({
                        // المفقود واحد: العلامة بتتشال من الباقي (م45)
                        for (other in ASKED) if (other != h) UserData.setFlag(id, MISSING + other.name, false)
                        UserData.setFlag(id, MISSING + h.name, !missing)
                        tick++; onChanged()
                    }, Modifier.testTag("mw_missing_" + h.name)) { Text(if (missing) "ارفع الغياب" else "مفقود") }
                }
            }
            item {
                val preg = input.pregnancy
                ZadTextButton({
                    UserData.setFlag(id, PREGNANCY, !preg); tick++; onChanged()
                }, Modifier.testTag("mw_pregnancy")) { Text(if (preg) "✓ حمل موجود" else "✗ حمل موجود") }
            }
        }
    }

    /** نص طلب المراجعة: الحالة وأسبابها والمصادر — يتنسخ ويتبعت للمراجع، والمحرك ما بيبعتش بنفسه. */
    private fun reviewRequestText(st: MawarithScreens.CalculatorState): String {
        val sb = StringBuilder()
        sb.append("طلب مراجعة شرعية — حاسبة المواريث").append('\n')
        sb.append(st.statusLine).append('\n')
        sb.append(st.reason).append('\n')
        for (w in st.warnings) sb.append("تنبيه: ").append(w).append('\n')
        for (d in st.divergences) {
            sb.append("خلاف — ").append(d.topic).append(": القانون: ").append(d.law)
                .append(" · الحنفي: ").append(d.hanafi).append('\n')
        }
        sb.append(st.sourcesSummary)
        return sb.toString()
    }

    // ---------------------------- b20: الحاسبة ----------------------------

    @Composable
    fun CalculatorScreen(id: String) {
        var tick by remember(id) { mutableIntStateOf(0) }
        val out = remember(id, tick) { runCatching { solve(id) }.getOrNull() }
        val clipboard = LocalClipboardManager.current
        Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("mw_root_$id")) {
            Text("حاسبة المواريث", style = MaterialTheme.typography.titleLarge)
            Text(
                "قانون ٧٧/١٩٤٣ + الفقه الحنفي · المحرك بيعرض الطبقات الأربع والخلافات، ومفيش رقم من غير مصدر.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_intro"),
            )
            ZadTextButton({ tick++ }, Modifier.testTag("mw_calc")) { Text("احسب") }
            if (out == null) {
                Text("المحرك مش متاح دلوقتي.", Modifier.testTag("mw_status"))
                return@Column
            }
            val st = MawarithScreens.b20(out)
            // قاعدة العرض: مسألة فيها خلاف ⇒ سطر واضح للمستخدم، بلا رقم مخترع وبلا رسالة خطأ.
            Text(
                if (st.statusIsWarning) st.statusLine else st.statusText,
                Modifier.testTag("mw_status"),
            )
            if (st.statusIsWarning) {
                Text(st.reason, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_status_reason"))
            }
            if (!st.statusIsWarning) {
                Text(st.aslText, Modifier.testTag("mw_asl"))
                st.awlText?.let { Text(it, Modifier.testTag("mw_awl")) }
                if (st.raddApplied) Text("رُدّ الباقي على أصحاب الفروض (م٣٠).", Modifier.testTag("mw_radd"))
                if (st.arhamApplied) Text("المال لذوي الأرحام (م٣١–٣٨).", Modifier.testTag("mw_arham"))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp).testTag("mw_rows")) {
                    items(st.rows) { r ->
                        Text(
                            r.heirName + " — " + r.shareText + " (" + r.percent + "٪) · " + r.basisText +
                                if (r.count > 1) " · " + ar(r.count.toString()) + " لكل واحد " + r.perHeadText else "",
                            Modifier.testTag("mw_row_" + r.heirName),
                        )
                        // سطر الحكم ومصدره تحت كل نتيجة — الرقم لوحده بلا حجة مرفوض.
                        Text(
                            "الحكم ده من: " + r.layers.joinToString(" · ") { it.kind.ar + ": " + it.title },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("mw_source_" + r.heirName),
                        )
                        var open by remember(r.heirName) { mutableStateOf(false) }
                        ZadTextButton({ open = !open }, Modifier.testTag("mw_open_" + r.heirName)) {
                            Text(if (open) "اقفل النص" else "افتح النص")
                        }
                        if (open) {
                            r.layers.forEach { l ->
                                // الطبقة باسمها العربي ونصها كامل: «آية برقمها · حديث بكتابه ورقمه ·
                                // مادة القانون · موقف الحنفية». وكان هنا اسم الـenum الإنجليزي والعنوان بس.
                                Text(
                                    l.kind.ar + ": " + l.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("mw_layer_" + l.kind.name),
                                )
                                if (l.text.isNotBlank()) {
                                    Text(
                                        l.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.testTag("mw_layer_text_" + l.kind.name),
                                    )
                                }
                                // قناة الوصول تظهر كما هي: «من نصه المنشور» / «منقول عن ناقل يذكر تخريجه».
                                Text(
                                    "   (" + l.via + ")",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("mw_layer_via_" + l.kind.name),
                                )
                            }
                        }
                    }
                }
            }
            st.divergences.forEach { d ->
                Text(
                    "خلاف — " + d.topic + ": القانون: " + d.law + " · الحنفي: " + d.hanafi,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_divergence"),
                )
            }
            st.warnings.forEach { w -> Text("تنبيه: " + w, style = MaterialTheme.typography.bodySmall) }
            Text(st.sourcesSummary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_sources"))
            if (st.statusIsWarning) {
                // زر المراجعة: التطبيق أوفلاين ومفيهوش صلاحية إنترنت، فمش بيبعت بنفسه.
                // الفعل الحقيقي: ينسخ طلب المراجعة (الحالة + الأسباب + المصادر) للمراجع.
                var copied by remember(id, tick) { mutableStateOf(false) }
                ZadTextButton({
                    clipboard.setText(AnnotatedString(reviewRequestText(st)))
                    copied = true
                }, Modifier.testTag("mw_send_review")) { Text("انسخ طلب المراجعة") }
                if (copied) {
                    Text(
                        "اتنسخ طلب المراجعة — ابعته للمراجع اللى بتثق فيه.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("mw_review_copied"),
                    )
                }
            }
            HeirPicker(id, { tick++ })

            // الأحوال الخاصة: الوصية الواجبة · المناسخات · الغرقى (MawarithExtraUi).
            MawarithExtraUi.WasiyyaPanel(id) { tick++ }
            MawarithExtraUi.MunasakhatPanel(id) { tick++ }
            MawarithExtraUi.GharqaPanel(id) { tick++ }
        }
    }

    // ---------------------------- b8: الشجرة ----------------------------

    @Composable
    fun TreeScreen(id: String) {
        var tick by remember(id) { mutableIntStateOf(0) }
        val out = remember(id, tick) { runCatching { solve(id) }.getOrNull() }
        Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("mw_tree_root_$id")) {
            Text("شجرة المواريث المصوّرة", style = MaterialTheme.typography.titleLarge)
            ZadTextButton({ tick++ }, Modifier.testTag("mw_tree_calc")) { Text("اعرض الشجرة") }
            if (out == null) return@Column
            val t = MawarithScreens.b8(out)
            Text(
                if (t.statusIsWarning) t.statusLine else "الشجرة جاهزة",
                Modifier.testTag("mw_tree_status"),
            )
            if (t.statusIsWarning) {
                Text(t.reason, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_tree_status_reason"))
            }
            if (!t.statusIsWarning) {
                val groups = t.nodes.groupBy { it.group }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp).testTag("mw_tree_nodes")) {
                    for ((g, nodes) in groups) {
                        item { Text(g, style = MaterialTheme.typography.titleSmall) }
                        items(nodes) { n ->
                            Text(
                                n.label + " — " + n.state.ar + " · " + n.detail,
                                Modifier.testTag("mw_node_" + n.id),
                            )
                        }
                    }
                }
            }
            HeirPicker(id, { tick++ })
        }
    }
}
