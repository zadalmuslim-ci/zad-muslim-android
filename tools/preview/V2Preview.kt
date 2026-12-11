/* معاينة فقط — مش جزء من التطبيق.
 * بترسم شاشات v2 بالمكوّنات المشحونة نفسها (V2 · GlassV2 · IconV2) على Compose/JVM،
 * وبتكتب PNG في /downloads/render. اللي بيتقاس هنا هو الطبقة والبدائيات؛ الشاشات الحقيقية
 * محتاجة رندر Robolectric جوه التطبيق (ZadShotsTest) لأنها بتقرا Data/Nav.
 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.asComposeFontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

// ---------------------------------------------------------------- الخطوط

private val KUFI: FontFamily = awt("Noto Kufi Arabic", true)
private val SANS: FontFamily = awt("Noto Sans Arabic", false)
private val SANS_BOLD: FontFamily = awt("Noto Sans Arabic", true)
private val NASKH: FontFamily = awt("Noto Naskh Arabic", false)

private fun awt(name: String, bold: Boolean): FontFamily =
    java.awt.Font(name, if (bold) java.awt.Font.BOLD else java.awt.Font.PLAIN, 16).asComposeFontFamily()

private fun fam(f: V2.Family, weight: Int): FontFamily = when (f) {
    V2.Family.KUFI -> KUFI
    V2.Family.NASKH -> NASKH
    V2.Family.SANS -> if (weight >= 600) SANS_BOLD else SANS
}

// ---------------------------------------------------------------- أدوات

@Composable
private fun V2Text(
    text: String,
    role: V2.Role,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign? = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        modifier = modifier,
        style = V2.textStyle(role, color, fam(role.family, role.weight)),
        textAlign = align,
        maxLines = maxLines,
    )
}

@Composable
private fun ScreenBg(p: V2.Palette, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalV2 provides p) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(*p.backgroundStops().toTypedArray())
            )
        ) { content() }
    }
}

private fun pill(color: Color, alpha: Float = 1f) =
    color.copy(alpha = alpha)

// ---------------------------------------------------------------- الشريط السفلي

private val DOCK_ITEMS = listOf(
    V2Icon.HOME to "الرئيسية",
    V2Icon.MUSHAF to "المصحف",
    V2Icon.AZKAR to "الأذكار",
    V2Icon.BOOKS to "الكتب",
    V2Icon.SETTINGS to "الإعدادات",
)

@Composable
private fun Dock(p: V2.Palette, active: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        GlassV2(
            modifier = Modifier.fillMaxWidth().padding(horizontal = V2.Rules.DOCK_MARGIN.dp).padding(bottom = V2.Insets.NAV_DP.dp),
            shape = V2.Shape.pill(),
            innerPadding = 0.dp,
            backdrop = null,
        ) {
            Row(
                Modifier.fillMaxWidth().height(V2.Rules.DOCK_HEIGHT.dp).padding(horizontal = V2.Space.S1.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DOCK_ITEMS.forEachIndexed { i, (icon, _) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconV2(icon, if (i == active) p.gold2 else p.mint, sizeDp = V2.Rules.DOCK_ICON_DP)
                        Box(
                            Modifier.padding(top = 4.dp)
                                .width(V2.Rules.DOCK_INDICATOR_W.dp)
                                .height(V2.Rules.DOCK_INDICATOR_H.dp)
                                .background(
                                    if (i == active) p.gold else Color.Transparent,
                                    RoundedCornerShape(2.dp),
                                )
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- الرئيسية

@Composable
private fun HomeScreen(p: V2.Palette, night: Boolean) {
    ScreenBg(p) {
        Column(Modifier.fillMaxSize().padding(horizontal = V2.Space.S3.dp)) {
            Spacer(Modifier.height(V2.Insets.STATUS_DP.dp))
            V2Text("السلام عليكم ورحمة الله وبركاته", V2.Role.H1, p.ink)
            V2Text("الجمعة ١١ ديسمبر · ٢١ جمادى الآخرة", V2.Role.CAPTION, p.ink3, modifier = Modifier.padding(top = 2.dp))
            V2Text("اسم تجريبي · مدينة تجريبية", V2.Role.CAPTION, p.ink3)

            Spacer(Modifier.height(V2.Space.S2.dp))
            PrayerCard(p)

            Spacer(Modifier.height(V2.Space.S2.dp))
            TilesGrid(p)
            Spacer(Modifier.height((V2.Rules.DOCK_HEIGHT + V2.Insets.NAV_DP + V2.Space.S2).dp))
        }
        Dock(p, active = 0)
    }
}

@Composable
private fun PrayerCard(p: V2.Palette) {
    GlassV2(modifier = Modifier.fillMaxWidth(), innerPadding = V2.Space.S3.dp) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                V2Text("الصلاة القادمة", V2.Role.LABEL, p.ink3)
                Spacer(Modifier.width(V2.Space.S1.dp))
                // ذهبي #١: حبة «أذان مغلق» — ٦dp رأسي عشان ذيل القاف ميتقصّش
                Box(
                    Modifier.clip(V2.Shape.pill()).background(p.gold)
                        .padding(horizontal = V2.Rules.CHIP_H_DP.dp, vertical = V2.Rules.CHIP_V_DP.dp)
                ) { V2Text("أذان مغلق", V2.Role.CAPTION, p.goldInk) }
            }
            Row(Modifier.fillMaxWidth().padding(top = V2.Space.S1.dp)) {
                V2Text("٤٧", V2.Role.DISPLAY, p.ink, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(V2.Space.S1.dp))
                V2Text("دقيقة", V2.Role.LABEL, p.ink2, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.weight(1f))
                // ذهبي #٢: اسم الصلاة القادمة
                V2Text("العصر", V2.Role.H1, p.gold, modifier = Modifier.alignByBaseline())
            }
            Row(
                Modifier.fillMaxWidth().padding(top = V2.Space.S2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf(
                    "الفجر" to "٥:١٤", "الظهر" to "١١:٥٨", "العصر" to "٢:١٨",
                    "المغرب" to "٤:٤٧", "العشاء" to "٦:٣٤",
                ).forEach { (name, time) ->
                    val active = name == "العصر"
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) p.bg2 else Color.Transparent)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        V2Text(name, V2.Role.CAPTION, if (active) p.ink else p.ink3)
                        V2Text(time, V2.Role.CAPTION, if (active) p.ink else p.ink2)
                    }
                }
            }
        }
    }
}

@Composable
private fun TilesGrid(p: V2.Palette) {
    val tiles = listOf(
        V2Icon.MUSHAF to "المصحف", V2Icon.CLOCK to "المواقيت", V2Icon.AZKAR to "الأذكار",
        V2Icon.CALENDAR to "التقويم", V2Icon.BOOKS to "الكتب", V2Icon.QIBLA to "القبلة",
        V2Icon.HEART to "الفوائد", V2Icon.SEARCH to "بحث", V2Icon.BELL to "الأدعية",
        V2Icon.INFO to "التسبيح", V2Icon.MOON to "الجمعة", V2Icon.SETTINGS to "الإعدادات",
    )
    Column(verticalArrangement = Arrangement.spacedBy(V2.Rules.GRID_GAP_DP.dp)) {
        tiles.chunked(V2.Rules.GRID_COLS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(V2.Rules.GRID_GAP_DP.dp)) {
                row.forEach { (icon, label) ->
                    GlassV2(
                        modifier = Modifier.weight(1f),
                        shape = V2.Shape.card(),
                        innerPadding = V2.Space.S1.dp,
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            IconV2(icon, p.mint, sizeDp = V2.Icon.SIZE_DP)
                            Spacer(Modifier.height(V2.Space.S1.dp))
                            V2Text(label, V2.Role.CAPTION, p.ink2, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- المصحف

/**
 * نص صفحة المصحف: الكهف ١–٦ بخط quran-uthmani من api.alquran.cloud، منقول حرفيًا
 * بلا أي تعديل (البسملة اتفصلت من أول آية زي ما هي في الطبعة).
 */
private val MUSHAF_BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

private val MUSHAF_PAGE_AYAHS = listOf(
        "ٱلْحَمْدُ لِلَّهِ ٱلَّذِىٓ أَنزَلَ عَلَىٰ عَبْدِهِ ٱلْكِتَٰبَ وَلَمْ يَجْعَل لَّهُۥ عِوَجَا ۜ ﴿١﴾",
        "قَيِّمًۭا لِّيُنذِرَ بَأْسًۭا شَدِيدًۭا مِّن لَّدُنْهُ وَيُبَشِّرَ ٱلْمُؤْمِنِينَ ٱلَّذِينَ يَعْمَلُونَ ٱلصَّٰلِحَٰتِ أَنَّ لَهُمْ أَجْرًا حَسَنًۭا ﴿٢﴾",
        "مَّٰكِثِينَ فِيهِ أَبَدًۭا ﴿٣﴾",
        "وَيُنذِرَ ٱلَّذِينَ قَالُوا۟ ٱتَّخَذَ ٱللَّهُ وَلَدًۭا ﴿٤﴾",
        "مَّا لَهُم بِهِۦ مِنْ عِلْمٍۢ وَلَا لِءَابَآئِهِمْ ۚ كَبُرَتْ كَلِمَةًۭ تَخْرُجُ مِنْ أَفْوَٰهِهِمْ ۚ إِن يَقُولُونَ إِلَّا كَذِبًۭا ﴿٥﴾",
        "فَلَعَلَّكَ بَٰخِعٌۭ نَّفْسَكَ عَلَىٰٓ ءَاثَٰرِهِمْ إِن لَّمْ يُؤْمِنُوا۟ بِهَٰذَا ٱلْحَدِيثِ أَسَفًا ﴿٦﴾",
        "إِنَّا جَعَلْنَا مَا عَلَى ٱلْأَرْضِ زِينَةًۭ لَّهَا لِنَبْلُوَهُمْ أَيُّهُمْ أَحْسَنُ عَمَلًۭا ﴿٧﴾",
        "وَإِنَّا لَجَٰعِلُونَ مَا عَلَيْهَا صَعِيدًۭا جُرُزًا ﴿٨﴾",
        "أَمْ حَسِبْتَ أَنَّ أَصْحَٰبَ ٱلْكَهْفِ وَٱلرَّقِيمِ كَانُوا۟ مِنْ ءَايَٰتِنَا عَجَبًا ﴿٩﴾",
        "إِذْ أَوَى ٱلْفِتْيَةُ إِلَى ٱلْكَهْفِ فَقَالُوا۟ رَبَّنَآ ءَاتِنَا مِن لَّدُنكَ رَحْمَةًۭ وَهَيِّئْ لَنَا مِنْ أَمْرِنَا رَشَدًۭا ﴿١٠﴾",
        "فَضَرَبْنَا عَلَىٰٓ ءَاذَانِهِمْ فِى ٱلْكَهْفِ سِنِينَ عَدَدًۭا ﴿١١﴾",
        "ثُمَّ بَعَثْنَٰهُمْ لِنَعْلَمَ أَىُّ ٱلْحِزْبَيْنِ أَحْصَىٰ لِمَا لَبِثُوٓا۟ أَمَدًۭا ﴿١٢﴾",
)

/** عدد الآيات اللي بتملا الصفحة — اتظبط بالقياس (آخر سطر عند ٩٦% من ارتفاع الصفحة). */
private const val MUSHAF_FIT = 8

private val MUSHAF_AYAHS: String = MUSHAF_PAGE_AYAHS.take(MUSHAF_FIT).joinToString(" ")

@Composable
private fun MushafScreen(p: V2.Palette) {
    Box(Modifier.fillMaxSize().background(p.bg0).padding(top = V2.Insets.STATUS_DP.dp)) {
        Box(
            Modifier.align(Alignment.Center)
                .fillMaxWidth(0.94f)
                .aspectRatio(379f / 581f)
                .shadow(4.dp, RoundedCornerShape(8.dp), ambientColor = Color.Black.copy(alpha = p.shadowAlpha), spotColor = Color.Black.copy(alpha = p.shadowAlpha))
                .clip(RoundedCornerShape(8.dp))
                .background(p.paper)
                .border(1.dp, p.gold.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = V2.Space.S2.dp, vertical = V2.Space.S2.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    V2Text("الجزء ١٥", V2.Role.CAPTION, p.ink3)
                    Spacer(Modifier.weight(1f))
                    V2Text("الكهف · مكية · ١١٠ آيات", V2.Role.CAPTION, p.ink3)
                }
                Spacer(Modifier.height(V2.Space.S1.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .border(1.dp, p.gold.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) { V2Text("سُورَةُ الكَهْف", V2.Role.H2, p.ink) }
                Spacer(Modifier.height(V2.Space.S1.dp))
                V2Text(
                    MUSHAF_BASMALA,
                    V2.Role.QURAN,
                    p.paperInk,
                    align = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                V2Text(
                    MUSHAF_AYAHS,
                    V2.Role.QURAN,
                    p.paperInk,
                    align = TextAlign.Justify,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(V2.Space.S1.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    V2Text("٢٩٦", V2.Role.CAPTION, p.ink3)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- الأذكار

@Composable
private fun AzkarScreen(p: V2.Palette) {
    ScreenBg(p) {
        Column(Modifier.fillMaxSize().padding(horizontal = V2.Space.S3.dp)) {
            Spacer(Modifier.height(V2.Insets.STATUS_DP.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                V2Text("أذكار الصباح", V2.Role.H1, p.ink)
                Spacer(Modifier.weight(1f))
                Box(Modifier.clip(V2.Shape.pill()).background(p.bg2).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    V2Text("١٣ / ٧", V2.Role.CAPTION, p.ink2)
                }
            }
            Spacer(Modifier.height(V2.Space.S2.dp))
            AzkarCard(
                p, "الذكر الثالث",
                "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، " +
                    "لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
                "مرة واحدة", done = false,
            )
            Spacer(Modifier.height(V2.Space.S2.dp))
            AzkarCard(
                p, "الذكر الرابع",
                "اللَّهُمَّ بِكَ أَصْبَحْنَا، وَبِكَ أَمْسَيْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ النُّشُورُ",
                "٣ من ٣", done = true,
            )
            Spacer(Modifier.height(V2.Space.S2.dp))
            GlassV2(modifier = Modifier.fillMaxWidth(), innerPadding = V2.Space.S2.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconV2(V2Icon.AZKAR, p.mint, sizeDp = 20)
                    Spacer(Modifier.width(V2.Space.S1.dp))
                    V2Text("أضف ذكرًا إلى وردك اليومي", V2.Role.BODY, p.ink2)
                    Spacer(Modifier.weight(1f))
                    V2Text("+", V2.Role.H2, p.mint)
                }
            }
            Spacer(Modifier.height((V2.Rules.DOCK_HEIGHT + V2.Insets.NAV_DP + V2.Space.S2).dp))
        }
        Dock(p, active = 2)
    }
}

@Composable
private fun AzkarCard(p: V2.Palette, title: String, body: String, count: String, done: Boolean) {
    GlassV2(modifier = Modifier.fillMaxWidth(), innerPadding = V2.Space.S3.dp) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                V2Text(title, V2.Role.LABEL, p.ink3)
                Spacer(Modifier.weight(1f))
                V2Text(count, V2.Role.CAPTION, p.ink3)
            }
            Spacer(Modifier.height(V2.Space.S1.dp))
            V2Text(body, V2.Role.QURAN, p.ink, align = TextAlign.Start)
            Spacer(Modifier.height(V2.Space.S2.dp))
            Box(
                Modifier.clip(V2.Shape.pill())
                    .background(if (done) p.mint else p.bg2)
                    .padding(horizontal = V2.Space.S2.dp, vertical = 6.dp)
            ) {
                V2Text("تم", V2.Role.CAPTION, if (done) p.bg0 else p.ink2)
            }
        }
    }
}

// ---------------------------------------------------------------- السمات (نهار)

@Composable
private fun ThemesScreen(p: V2.Palette) {
    ScreenBg(p) {
        Column(Modifier.fillMaxSize().padding(horizontal = V2.Space.S3.dp)) {
            Spacer(Modifier.height(V2.Insets.STATUS_DP.dp))
            V2Text("السمات", V2.Role.H1, p.ink)
            V2Text("٢٢ سمة · كلها متحققة تباينها", V2.Role.CAPTION, p.ink3)
            Spacer(Modifier.height(V2.Space.S3.dp))
            val swatches = listOf(
                "#EDD79A" to true, "#1B3B2F" to false, "#8A5A22" to false, "#2F5D45" to false,
                "#D9CFB4" to false, "#B9D4CE" to false, "#E8E2D2" to false, "#C9A227" to false,
            )
            Column(verticalArrangement = Arrangement.spacedBy(V2.Space.S2.dp)) {
                swatches.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(V2.Space.S2.dp)) {
                        row.forEach { (hex, selected) ->
                            Box(
                                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(V2.Shape.CARD.dp))
                                    .background(V2.hex(hex))
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) p.gold else p.cardEdge,
                                        RoundedCornerShape(V2.Shape.CARD.dp),
                                    )
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(V2.Space.S4.dp))
            GlassV2(modifier = Modifier.fillMaxWidth(), innerPadding = V2.Space.S3.dp) {
                Column {
                    V2Text("حجم الخط", V2.Role.LABEL, p.ink3)
                    Spacer(Modifier.height(V2.Space.S1.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(V2.Space.S1.dp)) {
                        listOf(
                            V2.Role.CAPTION to false, V2.Role.BODY to true, V2.Role.H2 to false,
                        ).forEach { (role, on) ->
                            Box(
                                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (on) p.gold else p.bg2),
                                contentAlignment = Alignment.Center,
                            ) { V2Text("أ", role, if (on) p.goldInk else p.ink2) }
                        }
                    }
                    Spacer(Modifier.height(V2.Space.S2.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        V2Text("الوضع الليلي التلقائي", V2.Role.BODY, p.ink)
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.width(44.dp).height(24.dp).clip(V2.Shape.pill()).background(p.mint),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                Modifier.padding(start = 3.dp).size(18.dp).clip(V2.Shape.pill())
                                    .background(p.paper)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height((V2.Rules.DOCK_HEIGHT + V2.Insets.NAV_DP + V2.Space.S2).dp))
        }
        Dock(p, active = 4)
    }
}

// ---------------------------------------------------------------- التشغيل

@OptIn(ExperimentalComposeUiApi::class)
private fun render(name: String, w: Int = 720, h: Int = 1560, content: @Composable () -> Unit) {
    val scene = ImageComposeScene(w, h, Density(2f)) { content() }
    val img = scene.render()
    val out = File("/downloads/render/$name.png")
    out.parentFile?.mkdirs()
    val data = img.encodeToData(EncodedImageFormat.PNG) ?: error("PNG encode failed for $name")
    out.writeBytes(data.bytes)
    println("RENDER $name ${w}x${h} bytes=${out.length()}")
    scene.close()
}

fun main() {
    val n = V2.NIGHT
    val d = V2.DAY
    render("01_night_home") { ZadThemeV2(n) { HomeScreen(n, true) } }
    render("02_night_mushaf") { ZadThemeV2(n) { MushafScreen(n) } }
    render("03_night_azkar") { ZadThemeV2(n) { AzkarScreen(n) } }
    render("04_day_themes") { ZadThemeV2(d) { ThemesScreen(d) } }
    render("05_day_mushaf") { ZadThemeV2(d) { MushafScreen(d) } }
    render("06_day_home") { ZadThemeV2(d) { HomeScreen(d, false) } }
    println("GLASS rendered=${V2GlassProbe.rendered} flattened=${V2GlassProbe.flattened} maxDepth=${V2GlassProbe.maxDepthSeen}")
}
