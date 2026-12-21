/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zad.mawarith.Case
import com.zad.mawarith.Gharqa
import com.zad.mawarith.Heir
import com.zad.mawarith.IncidentPerson
import com.zad.mawarith.Munasakhat
import com.zad.mawarith.MunasakhatStage
import com.zad.mawarith.Options
import com.zad.mawarith.REVIEW_LINE
import com.zad.mawarith.Status
import com.zad.mawarith.Wasiyya
import com.zad.mawarith.WasiyyaBranch
import com.zadmuslim.app2.ui.Pad

/**
 * شاشات الإدخال للأحوال الخاصة: **الوصية الواجبة · المناسخات · الغرقى**.
 *
 * القاعدة نفسها المتبعة في `MawarithUi`: الشاشة **ما بتحسبش رقم**. بتجمع المدخلات، والمحرك
 * (`Wasiyya` / `Munasakhat` / `Gharqa`) هو اللي يحسب، والشاشة تعرض مخرجاته بمصادره.
 * والحالة اللي ترجع «تحتاج مراجعة» تُعرض بسببها **بلا رقم**.
 */
object MawarithExtraUi {

    // ===================== مفاتيح التخزين =====================
    private const val W_BRANCHES = "wasiyya_branches"
    private fun wKey(i: Int, k: String) = "w_${k}_$i"
    private const val MN_DEAD = "mn_dead"
    private fun ghKey(h: Heir) = "gh_" + h.name

    private fun caseOf(id: String): Case {
        val i = MawarithUi.read(id)
        return Case(
            id = id, title = "مسألة المستخدم", heirs = i.counts,
            options = Options(khantha = i.khantha, pregnancy = i.pregnancy, blocked = i.blocked, missing = i.missing),
            expected = emptyMap(), expectStatus = Status.OK, expectDivergence = false,
            refs = emptyList(), source = "شاشة المستخدم",
        )
    }

    private fun n(id: String, key: String): Int = (UserData.inputs(id)[key] ?: 0L).toInt()

    // ===================== الوصية الواجبة =====================

    @Composable
    fun WasiyyaPanel(id: String, onChanged: () -> Unit) {
        var tick by remember(id) { mutableIntStateOf(0) }
        val branches = n(id, W_BRANCHES)
        Column(Modifier.fillMaxWidth().padding(Pad.s3).testTag("mw_wasiyya")) {
            Text("الوصية الواجبة — قانون الوصية ٧١/١٩٤٦ م٧٦–٧٩", style = MaterialTheme.typography.titleSmall)
            Text(
                "لكل ولد مات في حياة الميت: أولاده الأحياء. الوصية = نصيبه لو كان حياً، في حدود الثلث.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_wasiyya_hint"),
            )
            Row {
                ZadTextButton({
                    UserData.setInput(id, W_BRANCHES, (branches - 1).coerceAtLeast(0).toLong()); tick++; onChanged()
                }, Modifier.testTag("mw_wasiyya_minus")) { Text("−") }
                Text("فروع متوفاة: " + branches, Modifier.testTag("mw_wasiyya_count"))
                ZadTextButton({
                    UserData.setInput(id, W_BRANCHES, (branches + 1).coerceAtMost(2).toLong()); tick++; onChanged()
                }, Modifier.testTag("mw_wasiyya_plus")) { Text("+") }
            }
            for (i in 0 until branches) {
                val isSon = UserData.flags(id)[wKey(i, "parent_son")] == true
                val sons = n(id, wKey(i, "sons"))
                val daughters = n(id, wKey(i, "daughters"))
                val given = UserData.flags(id)[wKey(i, "given")] == true
                Text("الفرع " + (i + 1) + ":", style = MaterialTheme.typography.bodySmall)
                Row {
                    ZadTextButton({
                        UserData.setFlag(id, wKey(i, "parent_son"), !isSon); tick++; onChanged()
                    }, Modifier.testTag("mw_wasiyya_type_$i")) { Text(if (isSon) "الولد المتوفى: ابن" else "الولد المتوفى: بنت") }
                }
                Row {
                    ZadTextButton({
                        UserData.setInput(id, wKey(i, "sons"), (sons + 1).toLong()); tick++; onChanged()
                    }, Modifier.testTag("mw_wasiyya_sons_$i")) { Text("أبناء: " + sons + " +") }
                    ZadTextButton({
                        UserData.setInput(id, wKey(i, "sons"), (sons - 1).coerceAtLeast(0).toLong()); tick++; onChanged()
                    }) { Text("−") }
                }
                Row {
                    ZadTextButton({
                        UserData.setInput(id, wKey(i, "daughters"), (daughters + 1).toLong()); tick++; onChanged()
                    }, Modifier.testTag("mw_wasiyya_daughters_$i")) { Text("بنات: " + daughters + " +") }
                    ZadTextButton({
                        UserData.setInput(id, wKey(i, "daughters"), (daughters - 1).coerceAtLeast(0).toLong()); tick++; onChanged()
                    }) { Text("−") }
                }
                ZadTextButton({
                    UserData.setFlag(id, wKey(i, "given"), !given); tick++; onChanged()
                }, Modifier.testTag("mw_wasiyya_given_$i")) { Text(if (given) "✓ الميت أعطاه بغير عوض" else "✗ الميت أعطاه بغير عوض") }
            }
            if (branches > 0) {
                val list = ArrayList<WasiyyaBranch>()
                for (i in 0 until branches) {
                    list.add(
                        WasiyyaBranch(
                            parentIsSon = UserData.flags(id)[wKey(i, "parent_son")] == true,
                            sons = n(id, wKey(i, "sons")),
                            daughters = n(id, wKey(i, "daughters")),
                            alreadyGiven = UserData.flags(id)[wKey(i, "given")] == true,
                        )
                    )
                }
                val r = runCatching { Wasiyya.solve(caseOf(id), list) }.getOrNull()
                if (r == null) {
                    Text("الوصية مش متاحة دلوقتي.", Modifier.testTag("mw_wasiyya_status"))
                } else if (r.status == Status.NEEDS_REVIEW) {
                    Text(REVIEW_LINE, Modifier.testTag("mw_wasiyya_status"))
                    Text(r.reason, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        "مجموع الوصية الواجبة: " + r.wajibaTotal +
                            if (r.cappedToThird) " (حُدّت بالثلث — م٧٦)" else "",
                        Modifier.testTag("mw_wasiyya_total"),
                    )
                    for (b in r.branches) {
                        if (b.skipped) {
                            Text("الفرع " + (b.index + 1) + ": لا وصية — " + b.skipReason, style = MaterialTheme.typography.bodySmall)
                        } else {
                            // جمع صريح بلا استنتاج أنواع من لامدا: أقل عرضة لخطأ ترجمة في ملف ما بيترجمش عندي.
                            val parts = ArrayList<String>()
                            for (pair in b.perChild) {
                                val who: Heir = pair.key
                                val amount = pair.value
                                parts.add(if (who == Heir.SON) "لكل ابن " + amount else "لكل بنت " + amount)
                            }
                            Text("الفرع " + (b.index + 1) + ": " + b.awarded + " — " + parts, Modifier.testTag("mw_wasiyya_branch_" + b.index))
                        }
                    }
                    val after = ArrayList<String>()
                    for (pair in r.heirsAfter) {
                        val who: Heir = pair.key
                        val amount = pair.value
                        after.add(who.ar + " " + amount)
                    }
                    val heirs = after.joinToString(" · ")
                    if (heirs.isNotBlank()) Text("بعد خصم الوصية: " + heirs, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_wasiyya_heirs"))
                    r.notes.forEach { note -> Text(note, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }

    // ===================== المناسخات =====================

    @Composable
    fun MunasakhatPanel(id: String, onChanged: () -> Unit) {
        var tick by remember(id) { mutableIntStateOf(0) }
        val asked = MawarithUi.ASKED
        val deadIdx = n(id, MN_DEAD)
        val dead = if (deadIdx in 1..asked.size) asked[deadIdx - 1] else null
        Column(Modifier.fillMaxWidth().padding(Pad.s3).testTag("mw_munasakhat")) {
            Text("المناسخات — وارث مات قبل القسمة", style = MaterialTheme.typography.titleSmall)
            Text(
                "اختر الوارث الذي مات قبل القسمة، ثم أدخل ورثته في المرحلة الثانية. سهمه ينتقل إليهم بنسبة أنصبائهم (الرحبية ١٥٤–١٦١).",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_munasakhat_hint"),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 140.dp).testTag("mw_mn_dead_list")) {
                items(asked) { h ->
                    val isDead = dead == h
                    ZadTextButton({
                        UserData.setInput(id, MN_DEAD, if (isDead) 0L else (asked.indexOf(h) + 1).toLong())
                        tick++; onChanged()
                    }, Modifier.testTag("mw_mn_dead_" + h.name)) { Text((if (isDead) "✓ " else "") + h.ar) }
                }
            }
            if (dead != null) {
                Text("ورثة " + dead.ar + " (المرحلة الثانية):", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp).testTag("mw_mn_stage2")) {
                    items(asked) { h ->
                        val key = "mn2_" + h.name
                        val c = n(id, key)
                        Row(Modifier.fillMaxWidth().padding(vertical = Pad.s3)) {
                            Text(h.ar, Modifier.fillMaxWidth(0.5f))
                            ZadTextButton({ UserData.setInput(id, key, (c + 1).toLong()); tick++; onChanged() },
                                Modifier.testTag("mw_mn2_plus_" + h.name)) { Text("+ " + c) }
                            ZadTextButton({ UserData.setInput(id, key, (c - 1).coerceAtLeast(0).toLong()); tick++; onChanged() },
                                Modifier.testTag("mw_mn2_minus_" + h.name)) { Text("−") }
                        }
                    }
                }
                val stage2 = LinkedHashMap<Heir, Int>()
                for (h in asked) {
                    val c = n(id, "mn2_" + h.name)
                    if (c > 0) stage2[h] = c
                }
                if (stage2.isNotEmpty()) {
                    val first = caseOf(id)
                    val r = runCatching {
                        Munasakhat.solve(
                            listOf(
                                MunasakhatStage(first.heirs, first.options),
                                MunasakhatStage(stage2),
                            ),
                            listOf(dead),
                        )
                    }.getOrNull()
                    if (r == null) {
                        Text("المناسخة مش متاحة دلوقتي.", Modifier.testTag("mw_mn_status"))
                    } else if (r.status == Status.NEEDS_REVIEW) {
                        Text(REVIEW_LINE, Modifier.testTag("mw_mn_status"))
                        Text(r.reason, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    } else {
                        Text("أصل التصحيح: " + r.tashihDenominator, Modifier.testTag("mw_mn_tashih"))
                        for ((h, v) in r.finalShares) {
                            Text(h.ar + " — " + v, Modifier.testTag("mw_mn_share_" + h.name))
                        }
                        r.notes.forEach { note -> Text(note, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }

    // ===================== الغرقى =====================

    @Composable
    fun GharqaPanel(id: String, onChanged: () -> Unit) {
        var tick by remember(id) { mutableIntStateOf(0) }
        val heirs = MawarithUi.read(id).counts.keys.toList()
        Column(Modifier.fillMaxWidth().padding(Pad.s3).testTag("mw_gharqa")) {
            Text("الغرقى والهدمى — من ماتوا في حادث واحد", style = MaterialTheme.typography.titleSmall)
            Text(
                "علّم الوارث الذي مات مع الميت في الحادث نفسه. لا استحقاق لأحدهما في تركة الآخر (م٣ والرحبية ١٦٦–١٦٨).",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_gharqa_hint"),
            )
            if (heirs.isEmpty()) {
                Text("أدخل الورثة الأول من القائمة تحت.", style = MaterialTheme.typography.bodySmall)
            } else {
                val marked = ArrayList<Heir>()
                for (h in heirs) {
                    val on = UserData.flags(id)[ghKey(h)] == true
                    if (on) marked.add(h)
                    ZadTextButton({
                        UserData.setFlag(id, ghKey(h), !on); tick++; onChanged()
                    }, Modifier.testTag("mw_gh_" + h.name)) { Text((if (on) "✓ " else "") + h.ar + " مات معه") }
                }
                if (marked.isNotEmpty()) {
                    val first = caseOf(id)
                    val r = runCatching {
                        Gharqa.solve(
                            listOf(IncidentPerson("الميت", first.heirs, first.options)),
                            mapOf("الميت" to marked),
                        )
                    }.getOrNull()
                    val o = r?.firstOrNull()
                    if (o == null) {
                        Text("الغرقى مش متاحة دلوقتي.", Modifier.testTag("mw_gh_status"))
                    } else if (o.outcome.status == Status.NEEDS_REVIEW) {
                        Text(REVIEW_LINE, Modifier.testTag("mw_gh_status"))
                        Text(o.outcome.reason, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    } else {
                        Text(o.note, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mw_gh_note"))
                        for (s in o.outcome.shares) {
                            Text(s.heir.ar + " — " + s.frac + " · " + s.basis.ar, Modifier.testTag("mw_gh_share_" + s.heir.name))
                        }
                    }
                }
            }
        }
    }
}
