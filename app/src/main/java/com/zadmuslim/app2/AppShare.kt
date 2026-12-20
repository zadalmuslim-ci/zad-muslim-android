/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * مشاركة التطبيق: نص دعوة قصير + رابط التطبيق، بيتفتح في قائمة مشاركة النظام
 * (`createChooser`، نفس نمط الشاشات التانية) فيختار المستخدم الطريقة بنفسه.
 *
 * **مفيش مشاركة للـAPK نفسه** — النص والرابط بس.
 * الرابط ثابت واحد ([LINK]) بيتغيّر مع كل إصدار: مفيش رابط مبني جوّه الكود، ولو مش متظبط
 * النص بيتشارك من غير رابط بدل ما يبعت رابط غلط.
 */
object AppShare {

    /** رابط التطبيق المعلن. فاضي = مفيش رابط منشور، والنص بيتشارك من غيره. */
    const val LINK = ""

    const val INVITE = "«زاد المسلم» — تطبيق إسلامي كامل يعمل بلا إنترنت: مصحف وتفسير وحديث وفقه وأذكار وحفظ، عربي بالكامل، بلا إعلانات وبلا حسابات."

    /** النص اللي بيتشارك فعلًا. دالة نقية عشان تتقاس على JVM. */
    fun shareText(link: String = LINK): String =
        if (link.isBlank()) INVITE else INVITE + "\n" + link

    /** هل فيه رابط معلن؟ الشاشة بتقولها بالنص بدل ما توعد برابط مش موجود. */
    fun hasLink(link: String = LINK): Boolean = link.isNotBlank()

    /** بيفتح قائمة مشاركة النظام. `false` لو مفيش تطبيق بيستقبل — الشاشة بتقول للمستخدم مش بتقع. */
    fun share(ctx: Context, link: String = LINK): Boolean {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText(link))
        }
        return try {
            ctx.startActivity(Intent.createChooser(i, "مشاركة التطبيق").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: android.content.ActivityNotFoundException) {
            // الشاشة بتقول «فشلت المشاركة» — والسبب (مفيش تطبيق / رفض أمني) بيتسجّل بدل ما يضيع.
            ErrLog.log("SHARE", "no activity for share: " + e.javaClass.simpleName)
            false
        } catch (e: SecurityException) {
            ErrLog.log("SHARE", "share blocked: " + e.javaClass.simpleName)
            false
        }
    }
}

/** شاشة «شارك التطبيق»: النص اللي هيتشارك ظاهر قبل الضغط، والزرار بيفتح قائمة مشاركة النظام. */
@Composable
fun ShareAppScreen() {
    val ctx = LocalContext.current
    var fail by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = Pad.s16)) {
        Text(
            "شارك التطبيق",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s12).testTag("share_title"),
        )
        Text(
            AppShare.shareText(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s8).testTag("share_text"),
        )
        if (!AppShare.hasLink()) {
            Text(
                "الرابط مش متظبط في هذه النسخة، فالنص بيتشارك من غير رابط.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("share_no_link"),
            )
        }
        if (fail) {
            Text(
                "مفيش تطبيق على الجهاز بيقدر يستقبل المشاركة.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("share_fail"),
            )
        }
        ZadBottomAction(Modifier.padding(bottom = dockReserve())) {
            ZadFilledButton(
                { fail = !AppShare.share(ctx) },
                Modifier.fillMaxWidth().padding(vertical = Pad.s8).testTag("share_go"),
            ) { Text("مشاركة") }
        }
    }
}
