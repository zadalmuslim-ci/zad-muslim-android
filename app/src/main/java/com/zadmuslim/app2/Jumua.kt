package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** بند ١٣٠: شاشة تذكير الجمعة — تعرض أقرب جمعة من الحساب، وتسلّح المنبّه بضغطة، وتقول ما الذي يحدث فعلًا. */
object Jumua {
    private fun fmt(): SimpleDateFormat = SimpleDateFormat("EEEE d MMMM yyyy - HH:mm", Locale("ar"))

    fun nextLabel(nowMillis: Long): String = ar(fmt().format(Date(FridayScheduler.nextAt(nowMillis))))
}

@Composable
fun JumuaScreen() {
    val ctx = LocalContext.current
    val label = remember { Jumua.nextLabel(System.currentTimeMillis()) }
    var armed by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Pad.s16)) {
        Text("تذكير الجمعة", style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("jumua_next"))
        Text(
            "يصل تنبيه واحد في الوقت أعلاه: سورة الكهف وسنن الجمعة. المنبّه يُعاد تسليحه تلقائيًا بعد وصوله وبعد إعادة تشغيل الهاتف أو تغيّر المنطقة الزمنية.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Pad.s8)
        )
        ZadTextButton({ armed = FridayScheduler.armNext(ctx) }, Modifier.testTag("jumua_arm")) { Text("تسليح المنبّه الآن") }
        val a = armed
        if (a != null) Text(
            when (a) {
                "exact" -> "سُجّل المنبّه بالوقت الدقيق"
                // 2026-12-11: التذكير بقى غير دقيق عن قصد، فالنص مابقاش يتكلم عن إذن مرفوض.
                "inexact" -> "سُجّل التذكير على أقرب وقت تقريبي — تذكير يوم كامل، مش محتاج دقة الثانية"
                else -> "تعذّر تسجيل المنبّه على هذا الجهاز"
            },
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("jumua_mode")
        )
        // 2026-12-13 (توصيل): «صلة الرحم وتذكير الجمعة» كان بيتخزن ومحدش بيقراه.
        // شاشة الجمعة هي مكانه الطبيعي: تذكير أسبوعي واحد، والقراءة من الدفتر نفسه.
        val silatTotal = remember { UserDataDigest.count("silat") }
        val silatWeek = remember { UserDataDigest.sinceDays("silat", 7, UserDataDigest.todayEpochDay(ctx)) }
        val silatLast = remember { UserDataDigest.last("silat") }
        Text(
            if (silatTotal == 0) "دفتر صلة الرحم فاضي — سجّل أول تواصل من «صلة الرحم وتذكير الجمعة»."
            else "صلة الرحم: تواصلت مع " + ar(silatWeek) + " من " + ar(silatTotal) + " خلال ٧ أيام" +
                (silatLast?.let { " · آخر: " + it.title } ?: ""),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = Pad.s12).testTag("jumua_silat"),
        )
        Text(
            "سنن الجمعة وأحاديثها تُقرأ من كتب الحديث المشحونة داخل التطبيق (البخاري · مسلم · أبو داود)، ولا يُكتب نص حديث من الذاكرة.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s12)
        )
    }
}
