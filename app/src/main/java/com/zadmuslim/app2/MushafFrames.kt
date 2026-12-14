/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign

/**
 * إطارات مشاركة الآية كصورة — ١٠ نماذج، نفس العشرة اللي اتعملوا لصفحة المصحف.
 *
 * كل إطار صورة PNG شفافة ١٠٨٠×١٣٥٠ في assets/mushaf_frames/dNN.png، والنص بيتحط فوقها
 * في الكارت — صفر اعتماديات جديدة، صفر صلاحيات، صفر شبكة.
 *
 * **الحد المقاس:** الصور دي اتولّدت من نفس مولّد زخرفة المصحف، والاختيار محفوظ في [AyahFrameStore].
 * الإطار بيتختار من الإعدادات؛ الشاشة بتقرا الاختيار وترسم الكارت.
 */
object MushafFrames {
    /** مسار الأصل لكل إطار. */
    fun assetPath(id: Int): String = "mushaf_frames/d%02d.png".format(id)

    /** الأسماء اللي المستخدم بيشوفها في قائمة الاختيار. */
    val names: List<Pair<Int, String>> = listOf(
        1 to "نجوم ثمانية",
        2 to "أرابيسك متصل",
        3 to "مقرنص",
        4 to "شبكة مثمنات",
        5 to "لازورد وفضة",
        6 to "زخرفة بحرية",
        7 to "وردي وذهبي",
        8 to "زيتوني هادئ",
        9 to "تذهيب عثماني",
        10 to "عاجي ورمادي",
    )

    const val COUNT = 10

    fun name(id: Int): String = names.firstOrNull { it.first == id }?.second ?: names[0].second

    fun valid(id: Int): Boolean = id in 1..COUNT
}

/**
 * اختيار الإطار محفوظ بنفس نمط [Themes22]: [CryptoStore] بمفتاح ثابت، وقيمة مقروءة مرة عند
 * الإقلاع، وكل اختيار بيتكتب async. مش نمط جديد — نفس اللي السمات بتعمله.
 */
object AyahFrameStore {
    private const val KEY = "ayahframe"

    /** الإطار المختار حاليًا (١..١٠). الافتراضي ٩ «تذهيب عثماني» — اللي محمد اختاره للمصحف. */
    object Chosen {
        var id: Int = 9
    }

    fun load() {
        val saved = CryptoStore.read(KEY)?.let { String(it).trim().toIntOrNull() }
        Chosen.id = if (saved != null && MushafFrames.valid(saved)) saved else 9
    }

    fun select(id: Int): Boolean {
        if (!MushafFrames.valid(id)) return false
        if (!CryptoStore.writeWait(KEY, id.toString().toByteArray())) { WriteFaults.fail("mushaf-frame"); return false }
        Chosen.id = id
        return true
    }
}

/**
 * شاشة اختيار إطار مشاركة الآية. تتسجّل في [Screens] بسطر واحد:
 * `ScreenDef("ayahframe", "إطار مشاركة الآية", { need("إطار", MushafFrames.COUNT) }) { ZadGlassPage { AyahFrameScreen() } }`
 */
@Composable
fun AyahFrameScreen(tag: String = "ayahframe") {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pal = zadPalette(ZadIdentity.current)
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(5))),
    ) {
        V2Type("اختار إطار صورة الآية", V2.Role.H1, pal.ink, tag = "${tag}_title")
        androidx.compose.foundation.layout.Spacer(Modifier.height(dpx(ZadIdentity.space(4))))
        MushafFrames.names.forEach { (id, name) ->
            val on = AyahFrameStore.Chosen.id == id
            ZadTextButton(
                onClick = { AyahFrameStore.select(id) },
                modifier = Modifier.testTag("${tag}_$id"),
            ) {
                Text(
                    (if (on) "✓ " else "· ") + name,
                    color = if (on) pal.primary else pal.ink,
                )
            }
        }
    }
}
