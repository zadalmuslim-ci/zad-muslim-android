/* رندر فقط — مش جزء من التطبيق. بيرسم شاشات اتجاه ج بنفس الكود اللي بيتبني في التطبيق. */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import org.jetbrains.skia.Image as SkImage

private const val W = 720
private const val H = 1560
private const val OUT = "/downloads/skinsC"

/** نفس ملفات `assets/fonts` اللي التطبيق بيقراها، مثبّتة على الأوزان اللي [AppFont] بيطلبها (٤٠٠/٧٠٠). */
private fun fam(path: String, w: FontWeight): FontFamily? = runCatching {
    FontFamily(Font(File(path), w))
}.getOrNull()

private val FONTS = SkinCFonts(
    regular = fam("/tmp/fonts/ReadexPro-400.ttf", FontWeight.W400),
    bold = fam("/tmp/fonts/ReadexPro-700.ttf", FontWeight.W700),
    quran = fam("/tmp/fonts/Naskh-400.ttf", FontWeight.W400),
)

private fun page(path: String) = runCatching {
    SkImage.makeFromEncoded(File(path).readBytes()).toComposeImageBitmap()
}.getOrNull()

private fun shot(name: String, c: @Composable () -> Unit) {
    val scene = ImageComposeScene(W, H, Density(2f)) {
        // التطبيق عربي: التخطيط كله من اليمين للشمال. الرندر لازم يقولها، لأن الافتراضي LTR.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(Modifier.fillMaxSize()) { c() }
        }
    }
    val shot = scene.render(0L).encodeToData(EncodedImageFormat.PNG)
        ?: error("render returned no PNG for $name — the rig is broken, not the screen")
    File(OUT, "$name.png").writeBytes(shot.bytes)
    println("IMAGE $name.png")
    scene.close()
}

private val DOCK_LABELS = listOf("الرئيسية", "المصحف", "الأذكار", "المكتبة", "الإعدادات")
private val DOCK_ICONS = listOf(VIcon.HOME, VIcon.MUSHAF, VIcon.AZKAR, VIcon.LIBRARY, VIcon.SETTINGS)

@Composable
private fun Home(dark: Boolean) = SkinC.SkinCHome(
    dark = dark,
    fonts = FONTS,
    date = "الجمعة ١١ ديسمبر · ٢١ جمادى الآخرة",
    title = "اليوم",
    subtitle = "القاهرة · ٢٢° · صافية",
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
    dockLabels = DOCK_LABELS,
    dockIcons = DOCK_ICONS,
    dockActive = 0,
)

@Composable
private fun Library(dark: Boolean) = SkinC.SkinCLibrary(
    dark = dark,
    fonts = FONTS,
    title = "المكتبة",
    countLabel = "١٢٤ كتابًا · ٦ أقسام",
    searchHint = "ابحث في المكتبة",
    chips = listOf("الكل", "التفسير", "الحديث", "الفقه"),
    chipActive = 0,
    listTitle = "كل الكتب",
    books = listOf(
        Triple("رياض الصالحين", "النووي", "٣٢٠ ص"),
        Triple("تفسير السعدي", "السعدي", "٥٤٠ ص"),
        Triple("الأربعون النووية", "النووي", "٤٨ ص"),
        Triple("فقه السنة", "سيد سابق", "٤١٢ ص"),
        Triple("الرحيق المختوم", "المباركفوري", "٣٦٨ ص"),
        Triple("حصن المسلم", "القحطاني", "١٢٠ ص"),
        Triple("مختصر صحيح البخاري", "الزبيدي", "٦٤٠ ص"),
    ),
    dockLabels = DOCK_LABELS,
    dockIcons = DOCK_ICONS,
    dockActive = 3,
)

/** سطر قرآني حقيقي من verses.json — مفيش نص قرآني مكتوب في الكود. */
private fun sampleVerse(): String {
    val t = File("/downloads/skinsC/verses.json").readText()
    val arr = t.substringAfter("\"verses\"", "").substringAfter('[', "").substringBefore(']')
    return Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(arr).map { it.groupValues[1] }
        .firstOrNull { it.length > 24 } ?: ""
}

@Composable
private fun Settings(dark: Boolean) = SkinC.SkinCSettings(
    dark = dark,
    fonts = FONTS,
    title = "الإعدادات",
    caption = "٥ مجموعات · ٧ طرق قراءة",
    readingTitle = "طرق القراءة",
    sample = sampleVerse(),
    explain = "تفسير ميسّر: الحمد لله رب العالمين، خالصًا له الحمد",
    modes = listOf(
        "القراءة المزدوجة" to SkinC.Preview.DUAL,
        "الوضع" to SkinC.Preview.THEME,
        "حجم الخط" to SkinC.Preview.SIZE,
        "المسطرة" to SkinC.Preview.RULER,
        "القراءة الصوتية بتتبع الكلمة" to SkinC.Preview.AUDIO,
        "الملاحظات" to SkinC.Preview.NOTE,
        "الحفظ بالتبصير" to SkinC.Preview.HIFZ,
    ),
    groups = listOf(
        Triple("الصلاة والأذان", "الأذان · القبلة · التنبيهات", VIcon.BELL),
        Triple("المظهر", "السمة · الخط · الأيقونة", VIcon.MOON),
        Triple("البيانات والحزمة", "١٫٢ جيجا · آخر تحديث اليوم", VIcon.DATA),
        Triple("عن التطبيق", "الإصدار ٢٫٠ · الترخيص", VIcon.INFO),
    ),
    dockLabels = DOCK_LABELS,
    dockIcons = DOCK_ICONS,
    dockActive = 4,
)

@Composable
private fun Mushaf(dark: Boolean, surah: String, juz: String, no: Int, path: String, progress: Float) =
    SkinC.SkinCMushafImage(
        dark = dark,
        fonts = FONTS,
        surahName = surah,
        juzLabel = juz,
        pageNo = no,
        page = page(path),
        progress = progress,
    )

fun main() {
    File(OUT).mkdirs()
    println("FONTS regular=" + (FONTS.regular != null) + " bold=" + (FONTS.bold != null) + " quran=" + (FONTS.quran != null))

    shot("C_home") { Home(false) }
    shot("C_home_night") { Home(true) }
    shot("C_library") { Library(false) }
    shot("C_library_night") { Library(true) }
    shot("C_settings") { Settings(false) }
    shot("C_settings_night") { Settings(true) }
    shot("C_mushaf_p1") { Mushaf(false, "الفاتحة", "الجزء ١", 1, "/downloads/msp_001-9671bcef.webp", 1f / 604f) }
    shot("C_mushaf_p2") { Mushaf(false, "البقرة", "الجزء ١", 2, "/downloads/msp_002-f99ffb8d.webp", 2f / 604f) }
    shot("C_mushaf_p604") { Mushaf(false, "الناس", "الجزء ٣٠", 604, "/downloads/msp_604-45a78283.webp", 1f) }
    shot("C_mushaf_night") { Mushaf(true, "الفاتحة", "الجزء ١", 1, "/downloads/msp_001-9671bcef.webp", 1f / 604f) }
    println("DONE")
}
