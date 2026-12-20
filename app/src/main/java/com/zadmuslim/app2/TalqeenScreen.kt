/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign

/** سورة الملك: أشهر سورة بيبدأ بيها الأطفال، وصفحة واحدة تقريبًا. */
internal const val TALQEEN_DEFAULT_SURAH = 67

/**
 * وضع التلقين: آية واحدة على الشاشة بخط كبير جدًا، وزرار واحد كبير.
 *
 * مفيش إعدادات هنا عن قصد: لا سرعة، لا حجم، لا أصوات. الضغطة بتكرّر الآية، ولما التكرارات تكمّل
 * هدفها ([Talqeen.State.repeatTarget]) الآية اللي بعدها بتيجي لوحدها. الحساب كله في [Talqeen]
 * (منطق نقي متختبر على الـJVM)، والشاشة بتعرض وبتنقل الضغطة بس.
 *
 * حجم الخط: [Talqeen.fitScale] بيختار أكبر درجة تدخل الشاشة من واقع عدد حروف الآية، والمستطيل
 * المتاح بيتمرّر رأسيًا فمفيش نص بيضيع لو التقدير قصّر.
 *
 * أوفلاين بالكامل: نص من [Data.quran] اللي جوه الـAPK، وخط من [zadQuranFamily] اللي جوه الـAPK،
 * وصفر صلاحيات جديدة وصفر أصوات مشحونة.
 */
@Composable
fun TalqeenScreen(surah: Int = TALQEEN_DEFAULT_SURAH) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val verses = remember(surah) { Data.quran.getOrNull(surah - 1)?.verses ?: emptyList() }
    var st by remember(surah) { mutableStateOf(Talqeen.start(surah, verses.size)) }
    val verse = Talqeen.textAt(verses, st.ayah)
    val quran = d.type.of(ZadIdentity.Role.QURAN)

    // 2026-12-11: قبل كده السورة الفاضية كانت بتطلع آية فاضية مع عدّاد «آية ١ من ١» وزرار بيكرّر
    // حاجة مش موجودة. دلوقتى الشاشة بتقول السبب، وما بتوعدش بحاجة مش هناك.
    if (verse == null) {
        Column(Modifier.fillMaxSize()) {
            ZadLargeTitle(
                "التلقين",
                d, p,
                tag = "talqeen_title",
                sub = "آية واحدة، خط كبير، وزرار واحد. اضغط، كرّر، واللي بعدها بتيجي لوحدها",
            )
            ZadType(
                Talqeen.emptyReason(surah),
                ZadIdentity.Role.LABEL, d, p.ink,
                tag = "talqeen_empty",
            )
            Spacer(Modifier.height(dockReserve()))
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        ZadLargeTitle(
            "التلقين",
            d, p,
            tag = "talqeen_title",
            sub = "آية واحدة، خط كبير، وزرار واحد. اضغط، كرّر، واللي بعدها بتيجي لوحدها",
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ZadType(Talqeen.counterLabel(st), ZadIdentity.Role.LABEL, d, p.inkMuted, tag = "talqeen_counter")
            ZadType(Talqeen.repeatLabel(st), ZadIdentity.Role.LABEL, d, p.primaryInk, tag = "talqeen_repeat")
        }
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).testTag("talqeen_box"),
        ) {
            val sc = Talqeen.fitScale(Talqeen.letters(verse), maxWidth.value, maxHeight.value, quran.size, quran.line)
            androidx.compose.material3.Text(
                text = ayahLine(verse, st.ayah),
                color = p.ink,
                fontFamily = zadQuranFamily(),
                fontSize = spx(quran.size * sc),
                lineHeight = spx(quran.line * sc),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2)))
                    .testTag("talqeen_ayah"),
            )
        }
        ZadFilledButton(
            onClick = { st = if (st.finished) Talqeen.restart(st) else Talqeen.tap(st) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dpx(d.rowPadDp))
                .height(dpx(ZadIdentity.space(10) * 1.4f))
                .testTag("talqeen_tap"),
            kind = HapticKind.COMMIT,
        ) {
            ZadType(Talqeen.buttonLabel(st), ZadIdentity.Role.TITLE, d, p.onPrimary, tag = "talqeen_tap_label")
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ZadTextButton(onClick = { st = Talqeen.back(st) }, modifier = Modifier.testTag("talqeen_back")) {
                ZadType("اللي قبلها", ZadIdentity.Role.CAPTION, d, p.inkMuted)
            }
            ZadTextButton(onClick = { st = Talqeen.skip(st) }, modifier = Modifier.testTag("talqeen_skip")) {
                ZadType("اللي بعدها", ZadIdentity.Role.CAPTION, d, p.inkMuted)
            }
        }
        Spacer(Modifier.height(dockReserve()))
    }
}
