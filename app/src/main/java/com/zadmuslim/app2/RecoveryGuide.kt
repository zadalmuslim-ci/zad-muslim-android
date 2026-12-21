/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * ركن التعافي والأدلة خطوة بخطوة — المحتوى المشحون موجود في `content2.js`
 * (`DB.content.recovery`) و`content3.js` (`DB.recoveryFull` و`DB.guides`)، وكان بيتقرا
 * ويترمي: مفيش شاشة بتعرضه.
 *
 * **القراءة:** `Data.content` فيه `recovery` بس (البوت بيحط `content["content"]`)، أما
 * `guides` و`recoveryFull` فجذور في الملف الخارجي، فبيتقروا من الأصل مرة واحدة وبيتكاشوا هنا.
 *
 * **الخصوصية:** مفيش كتابة ولا شبكة ولا إذن جديد. الركن بيقرا ويعرض، مش بيسجّل.
 */
data class RgRow(val title: String, val body: String)

data class RgGuide(val id: String, val title: String, val sub: String, val steps: List<RgRow>, val note: String)

object RgData {

    /** أجسام `{t,b}` من قائمة: أي عنصر مش خريطة أو بلا عنوان بيتخطّى، مفيش رمي. */
    fun rows(v: Any?): List<RgRow> {
        val l = Casts.listOr(v) ?: return emptyList()
        val out = ArrayList<RgRow>(l.size)
        for (x in l) {
            val m = Casts.mapOr(x) ?: continue
            val t = Casts.strOr(m["t"]) ?: continue
            if (t.isBlank()) continue
            out.add(RgRow(t, Casts.strOr(m["b"]) ?: ""))
        }
        return out
    }

    fun recovery(): Map<*, *>? = Casts.mapOr(Data.content["recovery"])

    fun intro(): String = Casts.strOr(recovery()?.get("intro")) ?: ""

    fun recoverySteps(): List<RgRow> = rows(recovery()?.get("steps"))

    /** أدعية الركن: قائمة نصوص مشحونة كما هي، بلا تعديل. */
    fun duas(): List<String> {
        val l = Casts.listOr(recovery()?.get("duas")) ?: return emptyList()
        val out = ArrayList<String>(l.size)
        for (x in l) {
            val s = Casts.strOr(x) ?: continue
            if (s.isNotBlank()) out.add(s)
        }
        return out
    }

    fun disclaimer(): String = Casts.strOr(recoveryFull()?.get("disclaimer")) ?: ""

    fun privacy(): String = Casts.strOr(recoveryFull()?.get("privacy")) ?: ""

    fun recoveryFull(): Map<*, *>? = Casts.mapOr(C3.map()["recoveryFull"])

    /** مسارات التعافي: عنوانها `t` ووصفها `sub`. */
    fun tracks(): List<RgRow> {
        val l = Casts.listOr(recoveryFull()?.get("tracks")) ?: return emptyList()
        val out = ArrayList<RgRow>(l.size)
        for (x in l) {
            val m = Casts.mapOr(x) ?: continue
            val t = Casts.strOr(m["t"]) ?: continue
            if (t.isBlank()) continue
            out.add(RgRow(t, Casts.strOr(m["sub"]) ?: ""))
        }
        return out
    }

    fun guides(): List<RgGuide> {
        val l = Casts.listOr(C3.map()["guides"]) ?: return emptyList()
        val out = ArrayList<RgGuide>(l.size)
        for (x in l) {
            val m = Casts.mapOr(x) ?: continue
            val id = Casts.strOr(m["id"]) ?: continue
            val t = Casts.strOr(m["t"]) ?: continue
            out.add(
                RgGuide(
                    id = id,
                    title = t,
                    sub = Casts.strOr(m["sub"]) ?: "",
                    steps = rows(m["steps"]),
                    note = Casts.strOr(m["note"]) ?: "",
                )
            )
        }
        return out
    }

    fun guide(id: String): RgGuide? = guides().firstOrNull { it.id == id }
}

/** `content3.js` مقروء مرة واحدة ومحفوظ: نفس الملف اللي البوت بيقراه، بلا نسخة تانية من المحتوى. */
private object C3 {
    @Volatile private var cached: Map<*, *>? = null

    fun map(): Map<*, *> {
        cached?.let { return it }
        // 2026-12-14: جذور الملف اللي الإقلاع حلّلها بالفعل ([Data.contentRoots]) الأول — نفس الملف ونفس البارس،
        // بلا قراءة تانية عند فتح «الأدلة»/«ركن التعافي». مسار DataStore بيفضل للمسارات اللي ما عدّتش على `loadAll`.
        Data.contentRoots?.let { cached = it; return it }
        val js = Guard.safe("c3-read", "") { DataStore.txtG("content3.js") ?: "" }
        val m = Guard.safe("c3-parse", emptyMap<Any?, Any?>()) { zadcore.DataAll.parse(js) }
        cached = m
        return m
    }
}

/**
 * ركن التعافي: مقدمة، خطوات عامة تُفتح بالنقر، ومسارات (التدخين وغيره) بوصف كل مسار.
 * مفيش تسجيل ولا إدخال — عرض محتوى مشحون فقط.
 */
@Composable
fun RecoveryScreen() {
    var openStep by remember { mutableIntStateOf(-1) }
    val intro = remember { RgData.intro() }
    val steps = remember { RgData.recoverySteps() }
    val tracks = remember { RgData.tracks() }
    val privacy = remember { RgData.privacy() }
    val duas = remember { RgData.duas() }
    val disclaimer = remember { RgData.disclaimer() }

    LazyColumn(
        Modifier.fillMaxSize().testTag("recovery_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            Text(
                "ركن التعافي",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s12)
                    .testTag("recovery_title"),
            )
        }
        if (intro.isNotBlank()) {
            item(key = "intro") {
                Text(
                    intro,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16).testTag("recovery_intro"),
                )
            }
        }
        item(key = "steps_head") {
            Text(
                "خطوات التعافي",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s8)
                    .testTag("recovery_steps_head"),
            )
        }
        itemsIndexed(steps) { i, s ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .testTag("recovery_step").zadClickable { openStep = if (openStep == i) -1 else i }
                    .padding(horizontal = Pad.s16, vertical = Pad.s8),
            ) {
                Text(s.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("recovery_step_$i"))
                if (openStep == i && s.body.isNotBlank()) {
                    Text(
                        s.body,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("recovery_body_$i"),
                    )
                }
            }
        }
        if (tracks.isNotEmpty()) {
            item(key = "tracks_head") {
                Text(
                    "مسارات مخصوصة",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s8)
                        .testTag("recovery_tracks_head"),
                )
            }
            itemsIndexed(tracks) { i, t ->
                Column(Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s6)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("recovery_track_$i"))
                    if (t.body.isNotBlank()) Text(t.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (duas.isNotEmpty()) {
            item(key = "duas_head") {
                Text(
                    "أدعية التعافي",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s8)
                        .testTag("recovery_duas_head"),
                )
            }
            itemsIndexed(duas) { i, s ->
                Text(
                    s,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s4)
                        .testTag("recovery_dua_$i"),
                )
            }
        }
        if (privacy.isNotBlank()) {
            item(key = "privacy") {
                Text(
                    privacy,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s8)
                        .testTag("recovery_privacy"),
                )
            }
        }
        if (disclaimer.isNotBlank()) {
            item(key = "disclaimer") {
                Text(
                    disclaimer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s8)
                        .testTag("recovery_disclaimer"),
                )
            }
        }
    }
}

/** الأدلة خطوة بخطوة: كل دليل صف، وبالنقر بتظهر خطواته المرقّمة وملاحظته. */
@Composable
fun GuidesScreen() {
    var open by remember { mutableIntStateOf(-1) }
    val guides = remember { RgData.guides() }

    LazyColumn(
        Modifier.fillMaxSize().testTag("guides_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            Text(
                "الأدلة خطوة بخطوة",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s12)
                    .testTag("guides_title"),
            )
        }
        itemsIndexed(guides) { i, g ->
            Column(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .testTag("guides_step").zadClickable { open = if (open == i) -1 else i }
                        .padding(horizontal = Pad.s16, vertical = Pad.s8),
                ) {
                    Text(g.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("guide_open_${Digits.num(g.id)}"))
                    if (g.sub.isNotBlank()) Text(g.sub, style = MaterialTheme.typography.bodySmall)
                }
                if (open == i) {
                    g.steps.forEachIndexed { k, st ->
                        Column(Modifier.fillMaxWidth().padding(start = dpx(DesignTokens.GROUP_GAP_DP), end = Pad.s16, top = Pad.s4, bottom = Pad.s4)) {
                            Text(st.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("guide_step_${Digits.num(g.id)}_$k"))
                            if (st.body.isNotBlank()) Text(st.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (g.note.isNotBlank()) {
                        Text(
                            g.note,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(DesignTokens.GROUP_GAP_DP), vertical = Pad.s6)
                                .testTag("guide_note_${g.id}"),
                        )
                    }
                }
            }
        }
    }
}
