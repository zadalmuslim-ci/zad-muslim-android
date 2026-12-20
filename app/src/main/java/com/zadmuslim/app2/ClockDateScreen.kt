/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/**
 * «الساعة والتاريخ» — أمر محمد ٤ ديسمبر ٢٠٢٦:
 *  ١٠:٣٦ م: «المستخدم يقدر يزود ساعة او يقلل ساعة لو حصل اي اختلافات في الساعة ... في دول بتقدم وفي دول بترجع».
 *  ١٠:٣٧ م: «عشان لو شهر جه ناقص أو شهر جه زايد في الأشهر الميلادية أو الأشهر الهجرية».
 *
 * الشاشة بتعمل تلات حاجات، كل واحدة محفوظة في [CryptoStore] وبتبان في نفس اللحظة:
 *  · فارق الساعة بالدقايق ([AppClock]) — بيزحزح ساعة التطبيق والمواقيت، مش ساعة النظام.
 *  · تصحيح اليوم الميلادي ([CalSettings.getGregorian]) — ±يومين، على الميلادي المعروض بس.
 *  · تصحيح اليوم الهجري ([CalSettings.get]) — ±يومين، على الهجري المعروض بس.
 *
 * التصحيحين منفصلين عن قصد: شهر ميلادي ناقص يوم مش معناه إن الهجري ناقص يوم، وده اللي أمر بيه.
 * مفيش حاجة هنا بتقول «تصحيح تلقائي»: السطر بيقول «تعديل يدوي» وبيشرح إيه اللي بيتأثر.
 */
@Composable
fun ClockDateScreen(tag: String = "clockdate") {
    val ctx = LocalContext.current
    val d = ZadIdentity.current
    val p = v2Palette(d)
    var off by remember { mutableIntStateOf(AppClock.get(ctx)) }
    var hij by remember { mutableIntStateOf(CalSettings.get(ctx)) }
    var greg by remember { mutableIntStateOf(CalSettings.getGregorian(ctx)) }
    // الساعة المعروضة بتتحسب من الفارق الحالي، فأي ضغطة بتتحرك في الشاشة فورًا.
    val nowLabel = remember(off) { AppClock.clockLabel(AppClock.nowMillis(ctx)) }
    val deviceLabel = remember(off) { AppClock.clockLabel(System.currentTimeMillis()) }
    val gregToday = remember(off, greg) { AppClock.gregorianToday(ctx) }
    val hijriLine = remember(off, hij) {
        val l = Calendars.hijriLabel(Assets.hijri, AppClock.hijriToday(ctx), Calendars.HijriOffset.DEFAULT)
        if (l.isEmpty()) "التاريخ الهجري غير متاح" else l
    }
    val rowPad = dpx(d.rowPadDp)
    val rowV = dpx(DesignTokens.ROW_V_PAD_DP)

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag(tag)) {
        ZadLargeTitle(
            "الساعة والتاريخ",
            d,
            p,
            tag = tag + "_title",
            sub = "تعديل يدوي تحفظه أنت — مش تصحيح تلقائي",
        )

        ZadGroup(d, p, title = "الساعة الآن", tag = tag + "_group_now") {
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Text("ساعة التطبيق", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(nowLabel, Modifier.weight(1f, fill = false).testTag(tag + "_now"), style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Text("ساعة الجهاز", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(deviceLabel, Modifier.weight(1f, fill = false).testTag(tag + "_device"), style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            }
        }

        ZadGroup(d, p, title = "تعديل الساعة يدويًا", tag = tag + "_group_clock") {
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الفارق", style = MaterialTheme.typography.bodyLarge)
                    Text(AppClock.label(off), Modifier.testTag(tag + "_value"), style = MaterialTheme.typography.titleMedium)
                }
                ZadTextButton({ off = AppClock.clamp(off - 60); AppClock.save(ctx, off) }, Modifier.testTag(tag + "_minus60")) { Text("−٦٠") }
                ZadTextButton({ off = AppClock.clamp(off - 15); AppClock.save(ctx, off) }, Modifier.testTag(tag + "_minus15")) { Text("−١٥") }
                ZadTextButton({ off = AppClock.clamp(off + 15); AppClock.save(ctx, off) }, Modifier.testTag(tag + "_plus15")) { Text("+١٥") }
                ZadTextButton({ off = AppClock.clamp(off + 60); AppClock.save(ctx, off) }, Modifier.testTag(tag + "_plus60")) { Text("+٦٠") }
                ZadTextButton({ off = AppClock.DEFAULT; AppClock.save(ctx, off) }, Modifier.testTag(tag + "_reset")) { Text("صفر") }
            }
        }

        ZadGroup(d, p, title = "تصحيح اليوم (ناقص أو زايد يوم)", tag = tag + "_group_days") {
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الميلادي", style = MaterialTheme.typography.bodyLarge)
                    Text(AppClock.dayLabel(greg), Modifier.testTag(tag + "_greg_value"), style = MaterialTheme.typography.titleMedium)
                }
                ZadTextButton({ greg = Calendars.GregorianOffset.clamp(greg - 1); CalSettings.saveGregorian(ctx, greg) }, Modifier.testTag(tag + "_greg_minus")) { Text("−") }
                ZadTextButton({ greg = Calendars.GregorianOffset.clamp(greg + 1); CalSettings.saveGregorian(ctx, greg) }, Modifier.testTag(tag + "_greg_plus")) { Text("+") }
                ZadTextButton({ greg = Calendars.GregorianOffset.DEFAULT; CalSettings.saveGregorian(ctx, greg) }, Modifier.testTag(tag + "_greg_reset")) { Text("صفر") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الهجري", style = MaterialTheme.typography.bodyLarge)
                    Text(AppClock.dayLabel(hij), Modifier.testTag(tag + "_hijri_value"), style = MaterialTheme.typography.titleMedium)
                }
                ZadTextButton({ hij = Calendars.HijriOffset.clamp(hij - 1); CalSettings.save(ctx, hij) }, Modifier.testTag(tag + "_hijri_minus")) { Text("−") }
                ZadTextButton({ hij = Calendars.HijriOffset.clamp(hij + 1); CalSettings.save(ctx, hij) }, Modifier.testTag(tag + "_hijri_plus")) { Text("+") }
                ZadTextButton({ hij = Calendars.HijriOffset.DEFAULT; CalSettings.save(ctx, hij) }, Modifier.testTag(tag + "_hijri_reset")) { Text("صفر") }
            }
        }

        ZadGroup(d, p, title = "التاريخ المعروض بعد التعديل", tag = tag + "_group_shown") {
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Text("ميلادي", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(ar("${gregToday.dayOfMonth}/${gregToday.monthValue}/${gregToday.year}"),
                Modifier.weight(1f, fill = false).testTag(tag + "_today"),
                style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = rowPad, vertical = rowV), verticalAlignment = Alignment.CenterVertically) {
                Text("هجري", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(hijriLine, Modifier.weight(1f, fill = false).testTag(tag + "_hijri"),
                style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            }
        }

        Text(
            "اللي بيتأثر: ساعة التطبيق، ومواقيت الصلاة وتنبيهات الأذان، والتاريخ الميلادي والهجري في التقويمات والودجت. " +
                "ساعة الجهاز نفسها ما بتتغيّرش، وأي تعديل هنا بترجعه «صفر».",
            Modifier.padding(horizontal = rowPad, vertical = dpx(DesignTokens.GROUP_GAP_DP)).testTag(tag + "_note"),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
