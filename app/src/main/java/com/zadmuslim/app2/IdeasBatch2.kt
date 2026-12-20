/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * آخر أربع أفكار من الـ٦٠٠ كانت **ضايعة** (قرار main 2026-12-21):
 * ٢٣٧ مستشار الورد · ٢٦٣ كاشف الأحاديث غير الموثّقة · ٥٦٧ ماسح الأذونات · ٥٦٨ ماسح الاتصال.
 *
 * كلهم **قياس مش تأليف**: مستشار الورد بيحسب من آخر موضع قراءة والوقت المتاح، وكاشف الأحاديث بيدوّر
 * في الفهرس المشحون وبيقلك «موجود في كذا» أو «لم أجده» **بلا حكم شرعي**، وماسحا الأذونات والاتصال
 * بيقروا مانيفست التطبيق نفسه وقت التشغيل (`PackageManager`) — مش قايمة مكتوبة بالإيد.
 */

// ---------------------------- ٢٣٧ مستشار الورد ----------------------------

/** أرقام الورد: صفحة كل [MIN_PER_PAGE] دقائق قراءة، والبداية من آخر موضع. حساب فقط، مفيش نص. */
object WirdAdvice {
    const val MIN_PER_PAGE = 4

    class Advice(val fromPage: Int, val toPage: Int, val pages: Int, val minutes: Int)

    fun advise(lastPage: Int, minutes: Int, totalPages: Int = 604): Advice? {
        if (minutes <= 0 || totalPages <= 0) return null
        val pages = (minutes / MIN_PER_PAGE).coerceAtLeast(1)
        val from = lastPage.coerceIn(1, totalPages)
        val to = (from + pages - 1).coerceAtMost(totalPages)
        return Advice(from, to, to - from + 1, minutes)
    }
}

@Composable
fun WirdAdvisorScreen() {
    val last = remember { runCatching { Store.lastRead }.getOrDefault(1) }
    var minutes by remember { mutableIntStateOf(15) }
    val adv = remember(last, minutes) { WirdAdvice.advise(last, minutes) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("wird_root")) {
        Text("مستشار الورد", style = MaterialTheme.typography.titleLarge)
        Text("بيحسب من آخر صفحة وقفت عندها (" + ar(last.toString()) + ") ومن وقتك المتاح — مفيش نص من عنده.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("wird_rule"))
        OutlinedTextField(
            value = ar(minutes.toString()), onValueChange = { minutes = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 },
            label = { Text("دقايقك النهاردة") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("wird_minutes"),
        )
        Text(
            adv?.let { "ورد النهاردة: من صفحة " + ar(it.fromPage.toString()) + " إلى " + ar(it.toPage.toString()) +
                " · " + ar(it.pages.toString()) + " صفحة" } ?: "اكتب دقايق أكبر من صفر",
            Modifier.testTag("wird_out"),
        )
        Text("الحساب: صفحة كل " + ar(WirdAdvice.MIN_PER_PAGE.toString()) + " دقايق.", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("wird_math"))
    }
}

// ---------------------------- ٢٦٣ كاشف الأحاديث ----------------------------

/** نص واحد: موجود في الفهرس أو لم أجده — **بلا حكم على صحة الحديث**، ده مش عملنا. */
fun hadithVerdict(found: Boolean, book: String): String =
    if (found && book.isNotBlank()) "موجود في: " + book else "لم أجده في الأحاديث المشحونة"

@Composable
fun HadithFinderScreen() {
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<List<String>>(emptyList()) }
    var ready by remember { mutableStateOf<Boolean?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        ready = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { CorpusSearchIndex.state is CorpusSearchIndex.State.Ready }.getOrDefault(false)
        }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("finder_root")) {
        Text("كاشف الأحاديث غير الموثّقة", style = MaterialTheme.typography.titleLarge)
        Text("تلصق نصًا متداولًا، والتطبيق بيدوّر في الأحاديث المشحونة ويقول «موجود في كذا» أو «لم أجده». " +
            "**مفيش حكم على الصحة** — لا تصحيح ولا تضعيف من عندنا.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("finder_rule"))
        OutlinedTextField(
            value = q, onValueChange = { q = it }, label = { Text("النص المتداول") },
            modifier = Modifier.fillMaxWidth().testTag("finder_input"),
        )
        ZadTextButton({
            val text = q.trim()
            if (text.length >= 4 && ready == true) {
                busy = true
                // البحث في الفهرس المشحون — نفس محرك البحث الموحّد، مش نسخة تانية.
                val r = runCatching { CorpusSearchIndex.search(text) }.getOrNull()
                result = r?.hits?.take(5)?.map { h -> "كتاب #" + h.book + " · مقطع " + h.line } ?: emptyList()
                busy = false
            }
        }, Modifier.testTag("finder_search")) { Text("دوّر") }
        when {
            ready == null -> Text("بجهّز الفهرس…", Modifier.testTag("finder_loading"))
            ready == false -> Text("فهرس الأحاديث مش جاهز على الجهاز — بيتحمّل مع حزمة المحتوى.", Modifier.testTag("finder_not_ready"))
            busy -> Text("بدوّر…", Modifier.testTag("finder_busy"))
            q.trim().length >= 4 -> Text(hadithVerdict(result.isNotEmpty(), result.firstOrNull() ?: ""), Modifier.testTag("finder_verdict"))
        }
        LazyColumn(Modifier.fillMaxWidth().testTag("finder_list")) {
            items(result) { t -> Text("• " + t, Modifier.padding(vertical = Pad.s3)) }
        }
    }
}

// ---------------------------- ٥٦٧ ماسح الأذونات ----------------------------

/** الأذونات المطلوبة فعلًا في هذه النسخة — من `PackageManager` وقت التشغيل، مش من قايمة مكتوبة. */
fun requestedPermissions(ctx: Context): List<String> = runCatching {
    val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
    (info.requestedPermissions ?: emptyArray()).toList()
}.getOrDefault(emptyList())

/** سبب كل إذن بالعربي — أي إذن مش في الخريطة بيتعرض «بلا سبب مسجّل» ويبقى لافتة. */
val PERMISSION_REASONS: Map<String, String> = mapOf(
    "android.permission.POST_NOTIFICATIONS" to "إشعار الأذان والتذكيرات",
    "android.permission.USE_EXACT_ALARM" to "منبّه الصلاة في وقته",
    "android.permission.SCHEDULE_EXACT_ALARM" to "منبّه الصلاة على أندرويد ١٢ وأقدم",
    "android.permission.RECEIVE_BOOT_COMPLETED" to "إعادة تسليح المنبّهات بعد إعادة التشغيل",
    "android.permission.ACCESS_NOTIFICATION_POLICY" to "الكتم التلقائي وقت الصلاة",
    "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" to "منع قتل المنبّهات في الخلفية",
    "android.permission.FOREGROUND_SERVICE" to "خدمة أمامية للتلاوة/الأذان",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" to "نوع الخدمة الأمامية لتشغيل الصوت",
)

@Composable
fun PermissionScanScreen() {
    val ctx = LocalContext.current
    val perms = remember { requestedPermissions(ctx) }
    val unexplained = remember(perms) { perms.filter { it !in PERMISSION_REASONS } }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("permscan_root")) {
        Text("ماسح الأذونات", style = MaterialTheme.typography.titleLarge)
        Text(ar(perms.size.toString()) + " إذن مطلوب في النسخة دي · " + ar(unexplained.size.toString()) + " بلا سبب مسجّل",
            Modifier.testTag("permscan_out"))
        LazyColumn(Modifier.fillMaxWidth().testTag("permscan_list")) {
            items(perms) { p ->
                Text("• " + p.replace("android.permission.", "") + " — " + (PERMISSION_REASONS[p] ?: "بلا سبب مسجّل"),
                    Modifier.padding(vertical = Pad.s3).testTag("perm_row"))
            }
        }
    }
}

// ---------------------------- ٥٦٨ ماسح الاتصال ----------------------------

/** الحقيقة المقيسة: هل التطبيق بيطلب إذن إنترنت؟ وهل النسخ الاحتياطي مفتوح؟ — من نظام التشغيل. */
class NetFacts(val hasInternet: Boolean, val hasNetworkState: Boolean, val allowBackup: Boolean)

fun netFacts(ctx: Context): NetFacts {
    val perms = requestedPermissions(ctx)
    val backup = runCatching {
        (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
    }.getOrDefault(false)
    return NetFacts(
        perms.any { it == "android.permission.INTERNET" },
        perms.any { it == "android.permission.ACCESS_NETWORK_STATE" },
        backup,
    )
}

@Composable
fun NetworkScanScreen() {
    val ctx = LocalContext.current
    val f = remember { netFacts(ctx) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("netscan_root")) {
        Text("ماسح الاتصال", style = MaterialTheme.typography.titleLarge)
        Text(
            if (!f.hasInternet) "مفيش إذن INTERNET — نظام التشغيل نفسه بيمنع أي طلب شبكة من التطبيق."
            else "فيه إذن INTERNET — راجع قبل التسليم.",
            Modifier.testTag("netscan_internet"),
        )
        Text(
            if (!f.hasNetworkState) "مفيش ACCESS_NETWORK_STATE — التطبيق ما بيسألش عن حالة الشبكة."
            else "فيه ACCESS_NETWORK_STATE.",
            Modifier.testTag("netscan_state"),
        )
        Text(
            if (!f.allowBackup) "allowBackup = false — مفيش نسخ احتياطي تلقائي لبيانات المستخدم."
            else "allowBackup = true — النسخ الاحتياطي مفتوح.",
            Modifier.testTag("netscan_backup"),
        )
        Text("القياس من مانيفست النسخة المشغّلة عبر PackageManager، مش من قايمة في الكود.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("netscan_how"))
    }
}
