package com.zadmuslim.app2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * المعاينات الأربع لتصميم (ج) — شاشات حقيقية لكن **خارج سجل الشاشات**: مش في `Registry.all()`،
 * فمش بتتعد في عدّاد التغطية ولا في G46 ولا بتظهر في قائمة الشاشات للمستخدم.
 * الحادثة: الأب قرّر إنها معاينات، مش شاشات مسجّلة. ولمّا كانت جوه Screens.kt، G46 كانت بتقرا
 * `ScreenDef("...")` من الملف كله (مش من `val hand`) فكانت بتحسبها شاشات يدوية بلا تغطية.
 * الـhelpers هنا نسخة مطابقة لـ`need`/`quranFirst` الخاصّين بـRegistry، لأنهم private جواه.
 */
private fun previewQuranFirst(): String = Data.quran.firstOrNull()?.name ?: "—"

private fun previewNeed(what: String, n: Int): String {
    if (n <= 0) throw IllegalStateException("no data for $what")
    return what + " " + n
}

val SkinCPreviews: List<ScreenDef> = listOf(
            ScreenDef("skinCHome", "معاينة (ج) — الرئيسية", { "معاينة تصميم (ج) · الرئيسية" }) {
                val dark = Theme22Material.active().mode == "dark"
                val fonts = rememberSkinCFonts()
                SkinC.SkinCHome(
                    dark = dark,
                    fonts = fonts,
                    date = "معاينة تصميم (ج)",
                    title = "اليوم",
                    subtitle = "بيانات تجريبية — مش الرئيسية",
                    nextLabel = "الصلاة القادمة",
                    nextName = "العصر",
                    nextTime = "٣:٤٢",
                    nextRemaining = "بعد ١ س ٢٠ د",
                    prayers = listOf(
                        "الفجر" to "٥:١٢", "الشروق" to "٦:٣٨", "الظهر" to "١١:٥٦",
                        "العصر" to "٣:٤٢", "المغرب" to "٥:٥٠", "العشاء" to "٧:١٤",
                    ),
                    prayersTitle = "مواقيت اليوم",
                    continueTitle = "متابعة القراءة",
                    continueBook = "سورة البقرة · الآية ١٦",
                    continueMeta = "ورد أمس: ٤ صفحات · ١٨٠ آية",
                    azkarTitle = "أذكار",
                    azkar = listOf(
                        "أذكار الصباح" to "١٢ ذكر · ٣ دقائق",
                        "أذكار المساء" to "١٢ ذكر · ٣ دقائق",
                        "الرقية الشرعية" to "٧ أذكار · ٢ دقائق",
                    ),
                    wirdTitle = "ورد اليوم",
                    wirdDone = 3,
                    wirdTotal = 10,
                    dockLabels = SKIN_C_DOCK_LABELS,
                    dockIcons = SKIN_C_DOCK_ICONS,
                    dockActive = 0,
                )
            },
            ScreenDef("skinCLibrary", "معاينة (ج) — المكتبة", {
                val n = Oi.load(Assets.oi)?.books?.size ?: 0
                previewNeed("كتب الفهرس", n)
            }) {
                val dark = Theme22Material.active().mode == "dark"
                val fonts = rememberSkinCFonts()
                val lib = remember { Oi.load(Assets.oi) }
                SkinC.SkinCLibrary(
                    dark = dark,
                    fonts = fonts,
                    title = "المكتبة",
                    countLabel = ar(lib?.books?.size ?: 0) + " كتابًا · " + ar(lib?.cats?.size ?: 0) + " قسمًا",
                    searchHint = "ابحث في المكتبة",
                    chips = (lib?.cats ?: emptyList()).take(4).map { it.first },
                    chipActive = 0,
                    listTitle = "كل الكتب",
                    books = (lib?.books ?: emptyList()).take(7).map { Triple(it.name, it.note, ar(it.n) + " ص") },
                    dockLabels = SKIN_C_DOCK_LABELS,
                    dockIcons = SKIN_C_DOCK_ICONS,
                    dockActive = 3,
                )
            },
            ScreenDef("skinCSettings", "معاينة (ج) — الإعدادات", { "معاينة تصميم (ج) · الإعدادات" }) {
                val dark = Theme22Material.active().mode == "dark"
                val fonts = rememberSkinCFonts()
                SkinC.SkinCSettings(
                    dark = dark,
                    fonts = fonts,
                    title = "الإعدادات",
                    caption = "معاينة تصميم (ج)",
                    readingTitle = "القراءة",
                    sample = "نموذج نص للقراءة — الحجم ده هو اللي هيقعد عليه القارئ",
                    explain = "المعاينة عرض شكل بس؛ الإعدادات الحقيقية في شاشة الإعدادات.",
                    modes = listOf(
                        "مزدوج" to SkinC.Preview.DUAL,
                        "سمة" to SkinC.Preview.THEME,
                        "حجم" to SkinC.Preview.SIZE,
                    ),
                    groups = listOf(
                        Triple("القراءة", "حجم الخط والمصحف", VIcon.READING),
                        Triple("الصلاة", "الأذان والتنبيه", VIcon.BELL),
                        Triple("البيانات", "نسخ احتياطي", VIcon.DATA),
                    ),
                    dockLabels = SKIN_C_DOCK_LABELS,
                    dockIcons = SKIN_C_DOCK_ICONS,
                    dockActive = 4,
                )
            },
            ScreenDef("skinCMushaf", "معاينة (ج) — المصحف", { "1. " + previewQuranFirst() }) {
                val dark = Theme22Material.active().mode == "dark"
                val fonts = rememberSkinCFonts()
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val source = remember { openMushafPack(ctx) }
                // صفحة مطبوعة حقيقية من باك المصحف لو متسطّب؛ وإلا الكروم لوحده.
                val page = remember(source) {
                    source?.let { decodeMushafPage(it, 1)?.asImageBitmap() }
                }
                SkinC.SkinCMushafImage(
                    dark = dark,
                    fonts = fonts,
                    surahName = previewQuranFirst(),
                    juzLabel = "الجزء ١",
                    pageNo = 1,
                    page = page,
                    progress = 1f / 604f,
                )
            },
    )


/**
 * مدخل «معاينات التصميم» في الإعدادات. **صادق عن نفسه:** السطر الأول بيقول للمالك إن ده تصميم
 * مقترح مش شاشة شغّالة، قبل ما يفتح أي واحدة. ضغطة الصف بتفتح المعاينة نفسها بالـid.
 */
@Composable
fun SkinCPreviewsList() {
    Column(Modifier.fillMaxSize().padding(16.dp).testTag("skin_previews_list")) {
        Text(
            "أربع معاينات لتصميم (ج). دي أشكال مقترحة للتصميم — مش شاشات شغّالة، ومش بتقرا بياناتك.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SkinCPreviews.forEach { p ->
            Text(
                p.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth()
                    .testTag("preview_" + p.id)
                    .clickable { Nav.go(p.id, 1) }
                    .padding(vertical = 12.dp),
            )
        }
    }
}
