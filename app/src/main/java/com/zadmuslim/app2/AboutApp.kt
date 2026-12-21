/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * Item 42: صفحة «عن التطبيق» — الإصدار والمصادر والإهداء في صفحة واحدة، ومنها مدخل لسجل التغييرات
 * والتراخيص والصلاحيات والدليل.
 *
 * كل نص في الصفحة بيتقرا من اللي بيملكه (BuildConfig · Licences · Changelog · Dedication)، مفيش نسخة
 * تانية من نفس الرقم هنا، فالصفحة ما تقدرش تكدب لو أي واحد فيهم اتغيّر.
 */
object AboutApp {
    const val ID = "aboutApp"

    val versionLine: String get() = "الإصدار " + BuildConfig.VERSION_NAME

    fun sourcesLine(): String = ar(Licences.rows(Assets.oi).size) + " كتابًا، كل واحد بترخيصه ومصدره"

    val changesLine: String
        get() = Changelog.entries.first().let { "آخر ما اتسجل: " + it.version + " — " + it.date }

    // 2026-12-13: الرقم اتشال من الواجهة (قرار المالك: لا بيانات شخصية في الشاشات).
    // السطر بقى الإهداء بس — الاسم والتليفون مكانهمش هنا ولا في أي شاشة.
    val dedicationLine: String get() = Dedication.LINE

    /** 2026-12-13 (قرار main): إسناد إلزامي — رخصة MIT بتطلب ذكر المؤلف والمصدر. */
    val creditsLine: String get() = "Zain Mahmood — arabic-diacritizer-public-release (MIT)"

    /** نص البروب: من مصدر حقيقي (BuildConfig)، مش ثابت مكتوب في الشاشة. */
    fun probe(): String = versionLine

    /** المداخل: معرّف الشاشة ← عنوانها. */
    val doors: List<Pair<String, String>> = listOf(
        "changelog" to "سجل التغييرات",
        "licenses" to "التراخيص والمصادر",
        "about" to "الصلاحيات",
        "guide" to "دليل الاستخدام",
    )
}

@Composable
fun AboutAppScreen(onOpen: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Pad.s16).testTag("aboutapp_page")
    ) {
        Text("عن التطبيق", style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("aboutapp_head"))
        Text(AboutApp.versionLine, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("aboutapp_version"))
        Text(
            Dedication.DEDICATEE + " — " + Dedication.PHRASE,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Pad.s6),
        )
        Text(AboutApp.dedicationLine, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("aboutapp_dedication"))
        Text(
            AboutApp.creditsLine,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = Pad.s12).testTag("aboutapp_credits"),
        )
        Text(
            AboutApp.sourcesLine(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Pad.s12).testTag("aboutapp_sources"),
        )
        Text(AboutApp.changesLine, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("aboutapp_changes"))
        for ((id, label) in AboutApp.doors) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                // 2026-12-21: عقدة واحدة بتاج واحد. كان عليها `testTag` مرتين ("aboutApp_open" وبعدين
                // "aboutapp_open_" + id)، والتاج التاني هو اللي التستات بتدور عليه — واحد بس هو الصح.
                modifier = Modifier.fillMaxWidth().zadClickable { onOpen(id) }.padding(top = Pad.s12).testTag("aboutapp_open_" + id),
            )
        }
    }
}
