package com.zadmuslim.app2

import androidx.compose.ui.text.style.TextAlign
import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow

/**
 * ركن الطوارئ — the numbers exactly as they were published, with the source on every row.
 *
 * Three rules are structural, not cosmetic:
 *  1. A number that does not fit the Egyptian dial plan gets NO call button. It is shown as text with a warning,
 *     because dialling it would ring someone else. The two published numbers that are 6 and 11 digits are kept
 *     verbatim and flagged; they are never "fixed" by guesswork.
 *  2. A governorate whose utility company is not documented is never guessed. coverage_map holds null for those,
 *     and the screen says «اختر شركتك من القائمة» instead of showing a number that may serve another governorate.
 *  3. Zero permissions. Dialling goes through ACTION_DIAL, which opens the dialler with the number filled in and
 *     the user presses call. No CALL_PHONE, no INTERNET, no network anywhere in this screen.
 */
object EmergencyCorner {
    class Row(val entity: String, val number: String, val kind: String, val scope: String, val source: String, val flagged: Boolean, val email: String = "", val verifiedHow: String = "", val dialSafe: Boolean = false,
              /** 2026-12-21 (قرار الوكيل): رقم مصدره صورة/دليل مطبوع أو حالته «يحتاج تأكيد» — **مش رقم رسمي**. */
              val unverified: Boolean = false)
    class EmailRow(val entity: String, val email: String, val section: String, val source: String)
    class Section(val id: String, val title: String, val level: String, val rows: List<Row>)
    class Entry(val name: String, val address: String, val phone: String, val email: String, val website: String, val source: String)
    class Model(val title: String, val sections: List<Section>, val directories: List<Entry>, val unconfirmed: List<Row>,
                val conflicts: List<Pair<String, String>>, val coverage: Map<String, String?>, val emails: List<EmailRow> = emptyList())

    @Volatile private var cached: Model? = null
    @Volatile var lastError: String = ""

    /** Digits only: the dialler takes them without spaces or dashes. */
    fun digits(n: String): String = n.filter { it.isDigit() }

    /**
     * Egyptian dial plan, checked against the number itself:
     *  · 3–5 digits: a short service code (122, 121, 16528 is 5).
     *  · 0 + 2-digit area code (02, 03) + 7 digits = 9 digits.
     *  · 0 + 3-digit area code (05x, 06x, 09x) + 7 digits = 10 digits.
     *  · mobile 01 + 9 digits = 11 digits.
     * Anything else has no call button: it is a number published in a shape that cannot be dialled as printed.
     */
    fun dialable(n: String): Boolean {
        val d = digits(n)
        if (d.length in 3..5) return true
        if (d.length == 11) return d.startsWith("01")
        if (d.length == 10) return d.startsWith("0")
        if (d.length == 9) return d.startsWith("02") || d.startsWith("03")
        return false
    }

    fun count(): Int = App.ctx?.let { count(it) } ?: 0

    /** Real numbers only: a row that carries an email and no number is not counted as a number. */
    fun count(context: android.content.Context): Int = load(context)?.sections?.sumOf { s -> s.rows.count { it.number.isNotBlank() } } ?: 0

    fun load(context: android.content.Context): Model? {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val text = try {
                AssetIo.open(context.applicationContext, "emergency_v3.json").use { String(readCapped(it, MAX_ASSET_BYTES), Charsets.UTF_8) }
            } catch (e: Exception) { lastError = "assets: " + e.javaClass.simpleName; ErrLog.log("EMERG", "open failed: " + e.message); return null }
            val m = try { zadcore.Jx.map(zadcore.Json(text).parse()) } catch (e: Exception) { lastError = "json: " + e.javaClass.simpleName; ErrLog.log("EMERG", "parse failed: " + e.message); return null }
            if (m == null) { lastError = "json: not an object"; return null }
            val sections = ArrayList<Section>()
            for (s in (m["sections"] as? List<*>) ?: emptyList<Any?>()) {
                val sm = zadcore.Jx.map(s) ?: continue
                val rows = ArrayList<Row>()
                for (r in (sm["rows"] as? List<*>) ?: emptyList<Any?>()) {
                    val rm = zadcore.Jx.map(r) ?: continue
                    val num = zadcore.Jx.str(rm["number"]) ?: ""
                    val ds = rm["dial_safe"] == true
                    // «مصدر رسمي» = رابط نصّي + حالة رسمية. غير كده رقم من دليل مطبوع ⇒ غير مؤكد.
                    val st = zadcore.Jx.str(rm["status"]) ?: ""
                    val imgOnly = rm["source_is_image_only"] == true
                    val unverified = imgOnly || st == "يحتاج تأكيد" || st == "من دليل المستخدم"
                    val flag = !ds || !dialable(num) || unverified
                    rows.add(Row(zadcore.Jx.str(rm["entity"]) ?: "", num, zadcore.Jx.str(rm["kind"]) ?: "",
                        zadcore.Jx.str(rm["scope"]) ?: "", zadcore.Jx.str(rm["source_url"]) ?: (zadcore.Jx.str(rm["source"]) ?: ""), flag,
                        zadcore.Jx.str(rm["email"]) ?: "", zadcore.Jx.str(rm["verified_how"]) ?: "", ds, unverified))
                }
                sections.add(Section(zadcore.Jx.str(sm["id"]) ?: "", zadcore.Jx.str(sm["title"]) ?: "",
                    zadcore.Jx.str(sm["level"]) ?: "", rows))
            }
            val dirs = ArrayList<Entry>()
            for (d in (m["directories"] as? List<*>) ?: emptyList<Any?>()) {
                val dm = zadcore.Jx.map(d) ?: continue
                for (r in (dm["rows"] as? List<*>) ?: emptyList<Any?>()) {
                    val rm = zadcore.Jx.map(r) ?: continue
                    dirs.add(Entry(zadcore.Jx.str(rm["name"]) ?: "", zadcore.Jx.str(rm["address"]) ?: "",
                        zadcore.Jx.str(rm["phone"]) ?: "", zadcore.Jx.str(rm["email"]) ?: "",
                        zadcore.Jx.str(rm["website"]) ?: "", zadcore.Jx.str(rm["source"]) ?: ""))
                }
            }
            val unc = ArrayList<Row>()
            for (r in (m["needs_confirmation"] as? List<*>) ?: emptyList<Any?>()) {
                val rm = zadcore.Jx.map(r) ?: continue
                val num = zadcore.Jx.str(rm["number"]) ?: ""
                unc.add(Row(zadcore.Jx.str(rm["entity"]) ?: "جهة غير مسمّاة", num, "غير مؤكد", zadcore.Jx.str(rm["scope"]) ?: "",
                    zadcore.Jx.str(rm["reason"]) ?: "", !dialable(num)))
            }
            val conf = ArrayList<Pair<String, String>>()
            for (c in (m["conflicts"] as? List<*>) ?: emptyList<Any?>()) {
                val cm = zadcore.Jx.map(c) ?: continue
                val vals = (cm["values"] as? List<*>)?.joinToString(" / ") { it.toString() } ?: ""
                conf.add(Pair(zadcore.Jx.str(cm["topic"]) ?: "", vals))
            }
            val mails = ArrayList<EmailRow>()
            for (e in (m["emails"] as? List<*>) ?: emptyList<Any?>()) {
                val em = zadcore.Jx.map(e) ?: continue
                mails.add(EmailRow(zadcore.Jx.str(em["entity"]) ?: "جهة غير مسمّاة", zadcore.Jx.str(em["email"]) ?: "بلا بريد مسجّل",
                    zadcore.Jx.str(em["section"]) ?: "", zadcore.Jx.str(em["source_url"]) ?: ""))
            }
            val cov = LinkedHashMap<String, String?>()
            val covm = zadcore.Jx.map(m["coverage_map"])
            if (covm != null) for (k in covm.keys) {
                val key = k ?: continue
                if (key == "note") continue
                val v = covm[key]
                cov[key.toString()] = if (v is Map<*, *>) zadcore.Jx.str(v["company"]) else zadcore.Jx.str(v)
            }
            val model = Model(zadcore.Jx.str(m["title"]) ?: "ركن الطوارئ", sections, dirs, unc, conf, cov, mails)
            if (sections.isEmpty()) { lastError = "no sections"; return null }
            cached = model
            return model
        }
    }
}

@Composable
fun EmergencyCornerScreen() {
    val ctx = LocalContext.current
    val model = remember { EmergencyCorner.load(ctx) }
    if (model == null) {
        Column(Modifier.fillMaxSize().padding(Pad.s16)) {
            Text("تعذّر تحميل ركن الطوارئ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("emergency_missing"))
            Text(EmergencyCorner.lastError, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val dial = { n: String ->
        val d = EmergencyCorner.digits(n)
        if (EmergencyCorner.dialable(d)) {
            try {
                val i = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + d))
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            } catch (e: Exception) { ErrLog.log("EMERG", "dial failed: " + e.javaClass.simpleName) }
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(Pad.s8).testTag("emergency_corner")) {
        item {
            Column(Modifier.padding(bottom = Pad.s12)) {
                Text(model.title.ifBlank { "ركن الطوارئ" }, style = MaterialTheme.typography.titleLarge)
                Text("${Digits.num(model.sections.size)} قسم · ${model.sections.sumOf { s -> s.rows.count { it.number.isNotBlank() } }} رقم · ${Digits.num(model.emails.size)} بريد · ${Digits.num(model.directories.size)} جهة · ${Digits.num(model.unconfirmed.size)} غير مؤكد",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        // 2026-12-21 (قرار الوكيل): رقم بلا مصدر رسمي ما يظهرش كرقم رسمي. الصفوف اللي مصدرها
        // صورة/دليل مطبوع أو حالتها «يحتاج تأكيد» بتخرج من الأقسام وتتحط في بلوك لوحده موسوم، وبلا اتصال.
        val official = model.sections.map { s -> s to s.rows.filter { !it.unverified } }
        val printed = model.sections.flatMap { s -> s.rows.filter { it.unverified }.map { s.title to it } }
        for ((s, srows) in official) {
            if (srows.isEmpty()) continue
            item {
                Text(s.title.ifBlank { "قسم ${Digits.num(s.id)}" }, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = Pad.s12, bottom = Pad.s4).testTag("sec_" + s.id))
            }
            for (r in srows) {
                item {
                    CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                        Column(Modifier.padding(Pad.s12)) {
                            Text(r.entity, style = MaterialTheme.typography.bodyMedium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(r.number, style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f, fill = false).testTag("em_number"),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!r.flagged) ZadTextButton(onClick = { dial(r.number) }) { Text("اتصال") }
                                else Text(if (!r.dialSafe) "تأكد قبل الاتصال" else "رقم كما ورد — بلا اتصال",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f, fill = false).testTag("em_dial_note"),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                            }
                            if (r.email.isNotEmpty()) Text(r.email, style = MaterialTheme.typography.bodySmall)
                            if (r.kind.isNotEmpty() || r.scope.isNotEmpty())
                                Text(listOf(r.kind, r.scope).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            if (r.verifiedHow.isNotEmpty()) Text(when (r.verifiedHow) { "آلي" -> "متحقق"; "صورة المصدر" -> "من الدليل"; else -> r.verifiedHow }, style = MaterialTheme.typography.bodySmall)
                            if (r.source.isNotEmpty()) Text(r.source, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (printed.isNotEmpty()) {
            item {
                Text(
                    "من دليل مطبوع — غير مؤكد رسميًا (" + printed.size + " رقم): مش رقم رسمي، واتأكد من الدليل قبل الاتصال.",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = Pad.s16, bottom = Pad.s4).testTag("emergency_printed_guide"),
                )
            }
            for ((sec, r) in printed) item {
                CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                    Column(Modifier.padding(Pad.s12)) {
                        Text(r.entity, style = MaterialTheme.typography.bodyMedium)
                        Text(r.number + " · " + sec, style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.testTag("em_printed_number"))
                        Text(
                            if (!r.dialSafe) "مش للاتصال المباشر · من الدليل المطبوع" else "من الدليل المطبوع — غير مؤكد رسميًا",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (r.source.isNotEmpty()) Text(r.source, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (model.emails.isNotEmpty()) {
            item { Text("البريد الإلكتروني", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Pad.s12).testTag("emails")) }
            for (e in model.emails) item {
                CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                    Column(Modifier.padding(Pad.s12)) {
                        Text(e.entity, style = MaterialTheme.typography.bodyMedium)
                        Text(e.email, style = MaterialTheme.typography.titleSmall)
                        if (e.section.isNotEmpty()) Text(e.section, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (model.coverage.isNotEmpty()) {
            item { Text("شركات المرافق", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Pad.s12)) }
            for ((k, v) in model.coverage) item {
                CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                    Column(Modifier.padding(Pad.s12)) {
                        Text(k, style = MaterialTheme.typography.bodyMedium)
                        Text(v ?: "اختر شركتك من القائمة", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (model.unconfirmed.isNotEmpty()) {
            item { Text("أرقام متداولة بلا مصدر رسمي", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Pad.s12)) }
            for (r in model.unconfirmed) item {
                CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                    Column(Modifier.padding(Pad.s12)) {
                        Text(r.entity + " — " + r.number, style = MaterialTheme.typography.bodyMedium)
                        Text(r.source, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (model.conflicts.isNotEmpty()) {
            item { Text("تعارضات بلا ترجيح", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Pad.s12)) }
            for (c in model.conflicts) item {
                CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                    Column(Modifier.padding(Pad.s12)) {
                        Text(c.first, style = MaterialTheme.typography.bodyMedium)
                        Text(c.second, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        if (model.directories.isNotEmpty()) {
            item { Text("دليل الجهات", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Pad.s12)) }
            for (e in model.directories) item {
                CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s4)) {
                    Column(Modifier.padding(Pad.s12)) {
                        Text(e.name, style = MaterialTheme.typography.bodyMedium)
                        if (e.address.isNotEmpty()) Text(e.address, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(e.phone, style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f, fill = false).testTag("em_phone"),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (EmergencyCorner.dialable(e.phone)) ZadTextButton(onClick = { dial(e.phone) }) { Text("اتصال") }
                        }
                        if (e.email.isNotEmpty()) Text(e.email, style = MaterialTheme.typography.bodySmall)
                        if (e.website.isNotEmpty()) Text(e.website, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
