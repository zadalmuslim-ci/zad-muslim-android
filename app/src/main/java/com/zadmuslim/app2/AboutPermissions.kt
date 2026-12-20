/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource

/**
 * The About page's permission block. The list itself lives in [AppPermissions] (single source, 2026-12-11);
 * this object only shapes it for the screen, so a permission added or dropped there can never leave this
 * page telling the user a different number.
 */
object AboutPermissions {
    class Item(val permission: String, val title: String, val reason: String)

    /** مشتقّة من [AppPermissions.declared] — مفيش نسخة تانية من القائمة هنا. */
    val items: List<Item>
        get() = AppPermissions.declared.map { Item(it.name, it.title, it.reason) }

    /** بلا رقم مكتوب: العدد بيتغيّر من القائمة نفسها، فالنص ما بيكدبش لو صلاحية اتزادت أو اتشالت. */
    val intro: String = "التطبيق لا يطلب أي صلاحية غير المذكورة هنا، وكلها لخدمة الأذان فقط: " +
        "لا إنترنت، ولا وصول لملفاتك، ولا ميكروفون، ولا موقع."
}

@Composable
fun AboutPermissionsScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Pad.s16)) {
        Text("الصلاحيات", style = MaterialTheme.typography.titleLarge)
        Text(AboutPermissions.intro, style = MaterialTheme.typography.bodyMedium)
        // 2026-12-11: إسناد ODbL في «عن التطبيق» نفسه، مش في صفحة التراخيص بس — الشرط ده على عرض البيانات.
        Text("بيانات المساجد: © OpenStreetMap contributors — رخصة ODbL 1.0",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = Pad.s8).testTag("about_osm_credit"))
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
