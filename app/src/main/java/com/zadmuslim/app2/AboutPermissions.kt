/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/**
 * The About page's permission block (user decision 2026-12-05): the app asks for exactly three
 * permissions, all of them for the adhan, and this page says why in Arabic.
 */
object AboutPermissions {
    class Item(val permission: String, val title: String, val reason: String)

    val items: List<Item> = listOf(
        Item(
            "POST_NOTIFICATIONS",
            "الإشعارات",
            "لإظهار تنبيه الأذان في وقته. لو رفضتها يفضل التطبيق شغالًا ويعرض المواقيت، لكن بلا تنبيه صوتي."
        ),
        Item(
            "SCHEDULE_EXACT_ALARM",
            "المنبّهات الدقيقة",
            "لضبط وقت الأذان بالثانية. لو منعتها يضبط التطبيق الأذان على أقرب وقت تقريبي بدلًا من الوقت الدقيق."
        ),
        Item(
            "RECEIVE_BOOT_COMPLETED",
            "إعادة التسليح بعد التشغيل",
            "لإعادة ضبط منبّهات الأذان بعد إعادة تشغيل الهاتف أو تغيّر المنطقة الزمنية. بدونها تتوقف المنبّهات بصمت بعد أول إعادة تشغيل."
        )
    )

    val intro: String = "التطبيق لا يطلب أي إذن غير هذه الثلاثة، وكلها لخدمة الأذان فقط: لا إنترنت، ولا وصول لملفاتك، ولا ميكروفون، ولا موقع."
}

@Composable
fun AboutPermissionsScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Pad.s16)) {
        Text("الصلاحيات", style = MaterialTheme.typography.titleLarge)
        Text(AboutPermissions.intro, style = MaterialTheme.typography.bodyMedium)
        for (it in AboutPermissions.items) {
            Text(it.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Pad.s12))
            Text(it.permission, style = MaterialTheme.typography.bodySmall)
            Text(it.reason, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            stringResource(R.string.sources_notice_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = Pad.s16)
        )
        Text(stringResource(R.string.sources_notice_body), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.sources_notice_missing), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.sources_notice_ui), style = MaterialTheme.typography.bodyMedium)
    }
}
