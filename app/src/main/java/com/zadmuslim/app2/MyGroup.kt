/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * «مجموعتي» — خطط الحفظ الجماعية، **محليًا على الجهاز**.
 *
 * قرار main (2026-12-13): التطبيق أوفلاين بالكامل، فالمجموعة مش مشاركة ولا حسابات ولا مزامنة —
 * المستخدم بيضيف أسماء (نفسه، أخوه، صاحبه)، بيحدد لكل واحد هدف، وبيعلّم اللي خلّصه. البيانات كلها
 * في مخزن [UserData] تحت `b3Group`، والشاشة بتقرا منه مباشرة.
 *
 * المعرّف `b3Group` كان في `GEN_ENTRIES` بلا نص لقطة وبلا مسار، فما كانش بيتعرض خالص — ميزة في
 * السجل ومش في التطبيق.
 *
 * التخزين: كل عضو صف واحد — `title` الاسم، `text` الهدف، `day` عدد اللي خلّصه (مش يوم تاريخ).
 */
object MyGroup {
    const val STORE = "b3Group"
    const val DEFAULT_TARGET = 5
    const val MAX_MEMBERS = 12

    data class Member(val name: String, val target: Int, val done: Int) {
        /** نسبة التقدّم ٠–١٠٠. */
        val pct: Int get() = if (target <= 0) 0 else ((done * 100) / target).coerceIn(0, 100)
        val finished: Boolean get() = target > 0 && done >= target
    }

    fun members(): List<Member> = Guard.safe("grp:list", emptyList()) {
        UserData.rows(STORE).map {
            Member(
                it.title.trim(),
                (it.text.trim().toIntOrNull() ?: DEFAULT_TARGET).coerceIn(1, 100),
                it.day.coerceAtLeast(0).toInt(),
            )
        }.filter { it.name.isNotEmpty() }
    }

    /** `false` = المجموعة مش محفوظة. */
    private fun save(list: List<Member>): Boolean =
        UserData.put(STORE, UserData.encodeRows(list.map { UDRow(it.name, it.target.toString(), it.done.toLong()) }))

    /** إضافة عضو. `null` = اتضاف، ونص = السبب (والشاشة بتعرضه). */
    fun add(name: String, target: Int = DEFAULT_TARGET): String? {
        val n = name.trim()
        if (n.isEmpty()) return "اكتب الاسم الأول"
        val list = members()
        if (list.size >= MAX_MEMBERS) return "المجموعة وصلت الحد (" + MAX_MEMBERS + ") — احذف واحد الأول"
        if (list.any { it.name == n }) return "«" + n + "» موجود في مجموعتك خلاص"
        // 2026-12-13: العضو بيظهر في القايمة بس لما يتكتب على القرص.
        if (!save(list + Member(n, target.coerceIn(1, 100), 0))) return SaveNote.FAILED
        return null
    }

    /** +١ لعضو. `null` = اتحفظ، ونص = السبب. */
    fun bump(index: Int): String? {
        val l = members().toMutableList()
        val m = l.getOrNull(index) ?: return null
        l[index] = m.copy(done = m.done + 1)
        return if (save(l)) null else SaveNote.FAILED
    }

    fun remove(index: Int): String? {
        val l = members().toMutableList()
        if (index !in l.indices) return null
        l.removeAt(index)
        return if (save(l)) null else SaveNote.FAILED
    }

    /** «يوم جديد»: التقدّم بيبدأ من صفر والهدف بيفضل. */
    fun resetDay(): String? {
        val next = members().map { it.copy(done = 0) }
        return if (save(next)) null else SaveNote.FAILED
    }

    /** سطر واحد يلخّص المجموعة — للبروب والاختبار. */
    fun summary(): String {
        val l = members()
        if (l.isEmpty()) return "مفيش حد في مجموعتك بعد"
        val done = l.count { it.finished }
        return l.size.toString() + " أعضاء · " + done + " خلّصوا هدفهم"
    }
}

/** شاشة «مجموعتي». بتقرا من [MyGroup] وبتكتب فيه — مفيش حالة ثانية في الذاكرة. */
@Composable
fun MyGroupScreen() {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(MyGroup.DEFAULT_TARGET.toString()) }
    var note by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val members = remember(tick) { MyGroup.members() }

    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("group_root")) {
        Text("مجموعتي", style = MaterialTheme.typography.titleLarge)
        Text(
            "خطط حفظ ليك ولأهلك — على الجهاز، بلا حسابات وبلا مشاركة.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("group_hint"),
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("الاسم") },
            modifier = Modifier.fillMaxWidth().testTag("group_name"),
        )
        OutlinedTextField(
            value = target, onValueChange = { s -> target = s.filter { it.isDigit() }.take(3) },
            label = { Text("الهدف اليومي") },
            modifier = Modifier.fillMaxWidth().testTag("group_target"),
        )
        ZadTextButton({
            val msg = MyGroup.add(name, target.toIntOrNull() ?: MyGroup.DEFAULT_TARGET)
            note = msg
            if (msg == null) { name = ""; tick++ }
        }, Modifier.testTag("group_add")) { Text("أضف للمجموعة") }
        val n = note
        if (n != null) Text(n, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("group_note"))
        if (members.isEmpty()) {
            Text("مفيش حد في مجموعتك بعد — ابدأ بنفسك.", modifier = Modifier.testTag("group_empty"))
        } else {
            Text(MyGroup.summary(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("group_summary"))
            LazyColumn(Modifier.fillMaxWidth().testTag("group_list")) {
                itemsIndexed(members) { i, m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
                        Column(Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                m.done.toString() + " / " + m.target + " · " + m.pct + "%",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("group_progress_" + i),
                            )
                        }
                        ZadTextButton({ note = MyGroup.bump(i); tick++ }, Modifier.testTag("group_bump_" + i)) { Text("+1") }
                        ZadTextButton({ note = MyGroup.remove(i); tick++ }, Modifier.testTag("group_del_" + i)) { Text("احذف") }
                    }
                }
            }
            ZadTextButton({ note = MyGroup.resetDay(); tick++ }, Modifier.testTag("group_reset")) { Text("يوم جديد") }
        }
    }
}
