/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import zadcore.HifzHide

/**
 * «مصحف يتكيّف مع حفظك» — الآيات اللي المستخدم علّم إنه حفظها بتظهر، والباقي بيتخفي وراء صندوق
 * بيتفتح بضغطة.
 *
 * **التعليم بيتخزّن في نفس المخزن المشفّر** اللي بيخزّن جدول المراجعة، بمفتاح لكل سورة
 * (`hifz.hide.<رقم السورة>`). صفر شبكة، صفر صلاحية، صفر ملف برّه `filesDir/enc`.
 *
 * **مش بيقرا من جدول المراجعة** عن قصد: `Hifz.Item.ref` حقل حر بيكتبه المستخدم، فمفيش طريقة
 * مضمونة تربطه برقم آية. التخمين هنا معناه إن الشاشة تخفي آية غلط.
 */

const val HIFZ_HIDE_TITLE = "مصحف يتكيّف مع حفظك"
const val HIFZ_HIDE_EMPTY = "مفيش آية معلّمة في السورة دي — علّم اللي حفظته، والشاشة تخفي الباقي."

/**
 * الشاشة بتقول الحقيقة عن نفسها: **التعليم يدوي**، مش متابعة تلقائية.
 * «بيتكيّف مع حفظك» توحي إنه بيتابع لوحده — واللي بيفتحها ويلاقي إن مفيش حاجة بتتعلّم لوحدها
 * هيفتكرها بايظة. السطر ده تحت العنوان دائمًا، مش في الحالة الفاضية بس.
 */
const val HIFZ_HIDE_HOW = "علّم الآيات اللي حفظتها — دي اللي تفضل ظاهرة، والباقي بيتخفي وراء ضغطة."

/**
 * الجملة اللي بتفرّق بين «ميزة بتشتغل» و«ميزة المستخدم فاكرها عطل»: أول مرة يفتح، هيلاقي أغلب
 * السورة مخفية، ومش عارف إن المخفي بيتفتح بالضغط. من غير السطر ده الشاشة شكلها بايظة.
 */
const val HIFZ_HIDE_IF_LOST = "مش شايف آية؟ دوس على المكان الفاضي وهتظهر."
const val HIFZ_HIDE_REVEAL = "مخفية · اضغط تتفتح"
const val HIFZ_HIDE_NO_SURAH = "نص السورة مش متاح على الجهاز."

/** مفتاح التخزين لكل سورة. */
fun hifzHideKey(surah: Int): String = "hifz.hide." + surah

object HifzHideStore {
    fun load(surah: Int): Set<Int> {
        val raw = Guard.safe("hifzhide-read", null as ByteArray?) { CryptoStore.read(hifzHideKey(surah)) }
            ?: return emptySet()
        return HifzHide.parse(String(raw, Charsets.UTF_8))
    }

    /** `false` = الحفظ فشل. الشاشة بتقرا من المخزن بعد الكتابة، فالفاشل ما بيظهرش كأنه اتحفظ. */
    fun save(surah: Int, set: Set<Int>): Boolean {
        val ok = Guard.safe("hifzhide-write", false) {
            CryptoStore.writeNow(hifzHideKey(surah), HifzHide.format(set).toByteArray(Charsets.UTF_8))
        }
        if (!ok) WriteFaults.fail("hifzhide")
        return ok
    }
}

/**
 * جسم الشاشة: حالة للداخل، وأفعال للخارج — بيتقاس في تست JVM من غير مخزن مشفّر.
 * [revealed] الآيات اللي المستخدم فتحها في الجلسة دي بس؛ مش بتتخزّن.
 */
@Composable
fun HifzHideBody(
    surahName: String,
    verses: List<String>,
    memorized: Set<Int>,
    revealed: Set<Int>,
    onReveal: (Int) -> Unit,
    onToggle: (Int) -> Unit,
    tag: String = "hifzhide",
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val mask = HifzHide.hideMask(verses.size, memorized)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag(tag + "_root")) {
        Text(
            HIFZ_HIDE_TITLE, color = p.ink, style = ZadStyle(ZadIdentity.Role.HEADLINE, d),
            modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("hifzhide_title"),
        )
        Text(
            surahName + " · " + ar(HifzHide.summary(verses.size, memorized)),
            color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(2))).testTag("hifzhide_summary"),
        )
        Text(
            HIFZ_HIDE_HOW, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(2)))
                .padding(bottom = dpx(ZadIdentity.space(1))).testTag("hifzhide_how"),
        )
        Text(
            HIFZ_HIDE_IF_LOST, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(2)))
                .padding(bottom = dpx(ZadIdentity.space(2))).testTag("hifzhide_lost"),
        )
        if (verses.isEmpty()) {
            Text(
                HIFZ_HIDE_NO_SURAH, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("hifzhide_empty_surah"),
            )
            return@Column
        }
        if (memorized.isEmpty()) {
            Text(
                HIFZ_HIDE_EMPTY, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("hifzhide_note"),
            )
        }
        for (i in 1..verses.size) {
            val hidden = mask.getOrElse(i - 1) { false } && !revealed.contains(i)
            val known = memorized.contains(i)
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(1)))
                    .background(p.raised, zadShape(d, 12))
                    .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 12))
                    .padding(dpx(ZadIdentity.space(2)))
                    .testTag("hifzhide_ayah_" + i),
            ) {
                if (hidden) {
                    Text(
                        "آية " + ar(i) + " · " + HIFZ_HIDE_REVEAL,
                        color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        modifier = Modifier.fillMaxWidth().zadClickable { onReveal(i) }.testTag("hifzhide_hidden_" + i),
                    )
                } else {
                    Text(
                        // `getOrNull` مش `verses[i - 1]`: النطاق محسوب، ومصفوفة أقصر بآية كانت هتقع.
                        verses.getOrNull(i - 1) ?: "", color = p.ink, style = ZadStyle(ZadIdentity.Role.QURAN, d),
                        modifier = Modifier.fillMaxWidth().testTag("hifzhide_text_" + i),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1)))) {
                    Text(
                        "آية " + ar(i), color = p.inkMuted,
                        style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(dpx(ZadIdentity.space(1))))
                    ZadTextButton(
                        { onToggle(i) },
                        Modifier.testTag("hifzhide_toggle_" + i),
                    ) {
                        Text(if (known) "شيلها من المحفوظ" else "حفظتها", color = p.ink)
                    }
                }
            }
        }
    }
}

@Composable
fun HifzHideScreen(surah: Int = 67, tag: String = "hifzhide") {
    val s = remember(surah) { Data.quran.getOrNull(surah - 1) }
    val verses = remember(surah) { s?.verses ?: emptyList() }
    var memorized by remember(surah) { mutableStateOf(HifzHideStore.load(surah)) }
    var revealed by remember(surah) { mutableStateOf(setOf<Int>()) }
    var failed by remember(surah) { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
    HifzHideBody(
        surahName = s?.name ?: ("سورة " + ar(surah)),
        verses = verses,
        memorized = memorized,
        revealed = revealed,
        onReveal = { a -> revealed = revealed + a },
        onToggle = { a ->
            val next = HifzHide.toggle(memorized, a)
            // 2026-12-13: الحالة على الشاشة بتمشي على اللي **اتحفظ**. لو الحفظ فشل، الشاشة بترجع
            // للحالة المحفوظة وبتحط سطر «تعذّر الحفظ» بدل ما تعرض آية مخفية وهي مش على القرص.
            val ok = HifzHideStore.save(surah, next)
            memorized = if (ok) next else HifzHideStore.load(surah)
            if (!ok) failed = SaveNote.FAILED
            if (ok) { if (next.contains(a)) revealed = revealed + a else revealed = revealed - a }
        },
        tag = tag,
    )
    // 2026-12-13: سطر فشل الحفظ ظاهر على الشاشة — قبل كده الحفظ كان بيفشل بلا أثر.
    failed?.let { m ->
        Text(
            m,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(Alignment.BottomCenter).padding(SkinC.S.g12).testTag(tag + "_write_note"),
        )
    }
    }
}
