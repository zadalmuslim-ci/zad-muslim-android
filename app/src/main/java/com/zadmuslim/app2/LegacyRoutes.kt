package com.zadmuslim.app2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Only equivalent destinations. A route is navigation, never a claim that an old feature was rebuilt. */
object LegacyRoutes {
    val destinations: Map<String, String> = mapOf(
        "ilmHome" to "library", "ilm" to "library", "mylib" to "library", "libCat" to "library",
        "libAll" to "library", "shelves" to "library", "hadithHome" to "library", "b20Hadith" to "library",
        "fiqhLib" to "fiqhTopics", "fiqhTopic" to "fiqhTopics", "fiqhBook" to "library", "fiqhSec" to "library",
        "bzList" to "bz", "bzjList" to "bzj", "bznList" to "bzn", "bzdList" to "bzd",
        "riyadCh" to "riyad", "kb" to "kbank", "kbArt" to "kbank", "kbLic" to "sources",
        "usageGuide" to "guide", "srcbrowser148" to "sources", "srcInfo" to "sources", "srcCards" to "sources",
        "licenseGate393" to "licenses", "oiAbout" to "sources", "reports" to "selfcheck",
        "deviceCheck" to "selfcheck", "devicecheck149" to "selfcheck", "appHealth" to "selfcheck",
        "packCenter" to "selfcheck", "securityCenter" to "selfcheck", "qmetrics145" to "selfcheck",
        "b18Adhan" to "muezzin", "prayerGuard" to "muezzin", "b3Profile" to "settings",
        "adhkar" to "azkar", "ibadah" to "azkar", "adhkarCat" to "azkar", "duaIndex" to "duaJami",
        "duas14" to "duaJami", "hisn106" to "hisn", "b8Sit" to "azkar", "b8Cat" to "azkar",
        "calendar" to "calendars", "holidays" to "calendars", "hday" to "hijri",
        "changeLog" to "changelog", "sirpop139Item" to "sirpop139", "siyarQisas" to "sirpop139",
        // 2026-12-13 (عيب مقيس): تلات معرّفات في GEN_ENTRIES كانوا ميتين — مفيش نص لقطة ولا مسار،
        // فمش بيتعرضوا خالص. الميزة نفسها موجودة ومعاها تست تحت معرّف تاني، فالوصلة بتودّي عليها
        // بدل ما نبني شاشة تانية بنفس المحتوى (صفر تكرار).
        "honorBoard" to "honor",          // اللوحة الشرفية: ScreenDef("honor") + DeedsHonorsTest
        "monthChallenge" to "challenge",  // تحدّي الشهر: ScreenDef("challenge") + MonthChallengeTest
        "asmaOrder" to "asma",            // ترتيب الأسماء: SpecRegistry "asma" + AsmaSortTest
        "lastread" to "quran",
        "qisa" to "qisas",
        "prophet" to "stories",
        "qstory" to "stories",
        "ptreeItem" to "stories",
        "sadaqaCounter" to "b20Sadaqa",
        "assistant" to "answer",
        "protect" to "selfcheck",
        "hadithBook" to "hadithBooks",
        "hadithKit" to "hadithBooks",
        "hadithPage" to "hadithBooks",
        "hadithCmp" to "takhrij",
        "tdPage" to "tadabburLog",
        "rawiItem" to "narrator",
        "haram190One" to "places",
        "khilafBab" to "fiqhTopics",
        "dalil47Bab" to "dalil",
        "darkRead202" to "quran",
        "b8Seg" to "library",
        "b7AlamItem" to "asd",
        "b7AsbabCards" to "topicPage",
        "b15Read" to "library",
        "harammonths" to "calendars",
        "b20Tools" to "tools",
        "qnItem" to "quran"
    )
}

@Composable
fun RoutedLegacyScreen(id: String, destination: String, title: String = id) {
    var archive by remember(id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(dpx(ZadIdentity.space(4))))
        Text("هذا المدخل يفتح القسم الحالي. النص المحفوظ القديم متاح منفصلًا، وقد لا يطابق حالة التطبيق الآن.", modifier = Modifier.padding(dpx(ZadIdentity.space(4))))
        ZadTextButton({ Nav.go(destination, 1) }, modifier = Modifier.testTag("route_open_$id")) { Text("افتح القسم") }
        // 2026-12-11 (قرار المالك): زر الأرشيف يظهر بس لو فيه أرشيف فعلًا — شاشة أرشيفها فاضي
        // بتفتح على صندوق فاضي، والزر بيوعد بحاجة مش موجودة.
        val hasArchive = Snaps.map.containsKey(id)
        if (hasArchive) {
            ZadTextButton({ archive = !archive }, modifier = Modifier.testTag("route_archive_$id")) { Text(if (archive) "إخفاء النص القديم" else "عرض النص القديم") }
            if (archive) Box(Modifier.weight(1f)) { ContentScreen(id) }
        }
    }
}

/**
 * 2026-12-13 (جرد الميزات): المدخل القديم بيفتح **الشاشة الحقيقية على طول**، مش صفحة تحويل بزرار
 * «افتح القسم». الخمسين اسم في [LegacyRoutes.destinations] كانوا كلهم بيقفوا على صفحة تحويل.
 * لو الهدف نفسه مدخل قديم (حلقة) أو مش مسجّل، بنرجع لصفحة التحويل — قفزة واحدة بس، مفيش استدعاء لا نهائي.
 */
@Composable
fun LegacyForward(id: String, destination: String, title: String = id) {
    val target = remember(destination) { Registry.byId(destination) }
    val loop = destination == id || LegacyRoutes.destinations.containsKey(destination)
    if (target == null || loop) RoutedLegacyScreen(id, destination, title) else target.content()
}

/**
 * عدّاد السبحة كدالة نقية: لا واجهة ولا حالة، فالتست بيقيسه على JVM عادي.
 * نفس القواعد اللي كانت جوّه الأزرار: الزيادة ما تعديش Int.MAX_VALUE، والتراجع ما ينزلش تحت الصفر.
 */
fun tasbihStep(count: Int, delta: Int): Int =
    if (delta >= 0) (if (count > Int.MAX_VALUE - delta) Int.MAX_VALUE else count + delta) else maxOf(0, count + delta)

@Composable
fun TasbihCounterScreen() {
    var count by rememberSaveable { mutableIntStateOf(0) }
    // هدف اختياري يختاره المستخدم بنفسه (صفر = بلا هدف). سقف للعدّ، مش عدد شرعي.
    var target by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(5))), verticalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(4)))) {
        Text("السبحة الإلكترونية", style = MaterialTheme.typography.headlineSmall)
        // 2026-12-20: العدّاد ٥٧sp — فوق ٢٤ بكسل، فأرقام لاتينية. الصفر العربي «٠» بيتقرى نقطة،
        // فعدّاد التسبيح على صفر كان بيبان فاضي (صفر المحتوى مش صفر الرقم).
        Text(Digits.at(count, MaterialTheme.typography.displayLarge.fontSize.value), style = MaterialTheme.typography.displayLarge, modifier = Modifier.testTag("tasbih_count"))
        Text(
            when {
                target <= 0 -> "بلا هدف محدد"
                count >= target -> "بلغت الهدف: " + ar(target)
                else -> "من " + ar(target) + " — باقي " + ar(target - count)
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("tasbih_progress")
        )
        Text("هدف اختياري", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)))) {
            listOf(0, 33, 99, 100).forEach { t ->
                val on = target == t
                val label = if (t == 0) "بلا هدف" else ar(t)
                val tag = if (t == 0) "tasbih_target_none" else "tasbih_target_" + t
                if (on) ZadFilledButton({ target = t }, Modifier.weight(1f).testTag(tag)) { Text(label) }
                else ZadTextButton({ target = t }, modifier = Modifier.weight(1f).testTag(tag)) { Text(label) }
            }
        }
        ZadFilledButton({ count = tasbihStep(count, +1) }, Modifier.fillMaxWidth().height(dpx(ZadIdentity.TASBIH_H_DP.toFloat())).testTag("tasbih_add")) { Text("زيادة واحدة") }
        ZadTextButton({ count = tasbihStep(count, -1) }, modifier = Modifier.testTag("tasbih_less")) { Text("تراجع عن واحدة") }
        ZadTextButton({ count = 0 }, modifier = Modifier.testTag("tasbih_reset")) { Text("تصفير العداد") }
        Text("لا يُربط العداد بعدد شرعي محدد. يحتفظ بالقيمة عند تدوير الشاشة فقط؛ لا يدّعي حفظًا دائمًا بعد إغلاق التطبيق.")
    }
}

