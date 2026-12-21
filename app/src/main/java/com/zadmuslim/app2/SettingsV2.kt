/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * شاشة الإعدادات — قائمة مجموعات واحدة (شكل قوائم النظام، مش صناديق).
 *
 * اللي اتغيّر في الجولة دي، وهو اللي كان باين في البكسلات:
 *  ١. «كل صف كارت لوحده» ⇒ [ZadGroup]: كارت واحد لكل مجموعة، والصفوف جواه، وعنوان المجموعة برّه الكارت.
 *     وكمان التجميع نفسه كان غلط: ستة صفوف على خمس مجموعات، يعني أربع كروت فيهم صف واحد. بقوا تلات
 *     مجموعات كل واحدة صفين.
 *  ٢. «ارتفاع الصف ~١٠٠dp» ⇒ الارتفاع بقى من التوكنز: صف بعنوان وسطر شرح ٦٠dp، وصف بعنوان بس ٤٨dp
 *     ([DesignTokens.ROW_MIN_DP] · [DesignTokens.ROW_TWO_LINE_MIN_DP] · [DesignTokens.ROW_V_PAD_DP]).
 *  ٣. «آخر صف بيتقطع ورا الدوك» ⇒ [dockReserve] بقى بيحسب ارتفاع الدوك الحقيقي ٧٢dp + سطر الإهداء + هامش.
 *  ٤. المسافة بين المجموعات [DesignTokens.GROUP_GAP_DP] (٢٤dp)، وجوّه المجموعة صفر.
 *
 * التاجات محفوظة: settings_hub · settings_title · settings_<id> · settings_group_<id> (+_title)
 * وكذلك settings_<id>_icon/_label/_sub/_chevron/_divider. مجموعات التجميع القديمة اللي كان فيها صف
 * واحد بس (themes22 · about) اختفت كأسماء مجموعات، وصفوفها موجودة زي ما هي.
 */
/**
 * صف في شاشة الإعدادات. [go] = شاشة السجل اللي بيتفتح (افتراضيًا نفس [id]).
 * الحقل اسمه `go` عن قصد: بوابة NavTargetsTest بتقرا `go = "…"` من كل الشجرة، فأي معرّف غلط بيتلقط.
 */
private class ZadSetting(
    val id: String,
    val group: String,
    val title: String,
    val sub: String,
    val go: String = id,
    /** صف أداة تجريب: بيظهر في نسخ التطوير بس (قرار الوكيل ٥ ديسمبر — «فحص شامل» مش في المنتج). */
    val devOnly: Boolean = false,
)

/** صف «سجلاتي» في الإعدادات: المعرّف والعنوان والعدد وآخر قيد. */
private class SettingsRecord(val id: String, val title: String, val count: Int, val lastTitle: String?)

private val ZAD_SETTINGS_GROUPS = listOf(
    "الأذان والمواقيت",
    "المظهر والقراءة",
    "المكتبة والمحتوى",
    "الحماية والحجب",
    "الصيانة والنسخ",
    "عن التطبيق والمساعدة",
)

// نصوص الصفوف بتوصف **اللي الشاشة بتعمله فعلًا**، ومفيش رقم ثابت بيتقادم:
//  · «اختيار السمة» كان مكتوب «اثنتان وعشرون سمة» والشاشة بتعرض ٣٧ (Themes41.all())، فالرقم اتشال.
//  · «التفاسير» كان بيوعد بخمس تفاسير والشاشة بتفتح السعدي وحده، فالعنوان بقى اسم اللي بيتفتح.
//  · «صحيح البخاري» كان بيوعد بـ«وكتب الحديث الباقية» ومش موجودة في الشاشة، فالنص بقى اسم النسخة اللي بتتفتح.
private val ZAD_SETTINGS: List<ZadSetting> = listOf(
    // ١ الأذان والمواقيت
    ZadSetting("muezzin", "الأذان والمواقيت", "المدينة والأذان", "المواقيت وصوت الأذان والإشعارات"),
    ZadSetting("prayer", "الأذان والمواقيت", "مواقيت الصلاة", "الوقت الحالي، والصلاة الجاية، والعدّاد"),
    ZadSetting("clockdate", "الأذان والمواقيت", "الساعة والتاريخ", "تعديل يدوي للساعة، ولليوم الهجري والميلادي"),
    ZadSetting("calendars", "الأذان والمواقيت", "التقويمات", "هجري وميلادي وقبطي، والعطلات الرسمية"),
    ZadSetting("hijri", "الأذان والمواقيت", "التاريخ", "تاريخ اليوم بكل التقاويم وتحويل بينها"),

    // ٢ المظهر والقراءة
    // مدخل المعاينات: معرض واحد، ومكتوب عليه إنه معاينة مش شاشة شغّالة.
    ZadSetting("themes22", "المظهر والقراءة", "اختيار السمة", "لكل سمة خطها وشكلها ولونها"),
    ZadSetting("digits", "المظهر والقراءة", "الأرقام", "عربي أو لاتيني في كل الشاشات"),
    ZadSetting("appIcons", "المظهر والقراءة", "أيقونة التطبيق", "الأصلية و١٠ بدائل، بتتغيّر على شاشة التطبيقات"),
    ZadSetting("mushaf", "المظهر والقراءة", "المصحف بالصفحات", "٦٠٤ صفحة بخط المصحف، ١٥ سطرًا ثابتًا"),
    ZadSetting("mushafPack", "المظهر والقراءة", "حزمة صفحات المصحف", "استيراد صفحات المدينة الملوّنة ٦٠٤ مرة واحدة"),
    ZadSetting("quran", "المظهر والقراءة", "المصحف بالسور", "تصفح بالجزء والحزب والصفحة"),
    ZadSetting("bookmarks", "المظهر والقراءة", "علاماتي في المصحف", "مواضعك المحفوظة وآخر ما وقفت عليه"),
    ZadSetting("ayahNow", "المظهر والقراءة", "آية اللحظة", "قول حالك بكلمة، تطلع لك آية واحدة وتفسيرها"),

    // ٣ المكتبة والمحتوى
    ZadSetting("library", "المكتبة والمحتوى", "المكتبة", "١٠٠٠+ كتاب مصنّف بالمصدر والترخيص"),
    ZadSetting("tafsirSadi", "المكتبة والمحتوى", "التفاسير", "الجلالين · البغوي · السعدي · الميسر · المختصر", go = "tafsirList"),
    ZadSetting("kbank", "المكتبة والمحتوى", "بنك المعرفة", "بحث في كل المحتوى المشحون مرة واحدة"),
    ZadSetting("azkar", "المكتبة والمحتوى", "الأذكار", "أذكار الصباح والمساء والنوم والسفر"),
    ZadSetting("duaJami", "المكتبة والمحتوى", "الأدعية", "أدعية جامعة مصنّفة بالموضوع"),
    ZadSetting("bukhari", "المكتبة والمحتوى", "كتب الحديث", "البخاري ومسلم والسنن وكتب الحديث الباقية", go = "hadithBooks"),

    // ٢٫٥ الحماية والحجب
    // 2026-12-21 (بند «حاجب الإعلانات والإباحية» من مواصفات محمد): الشاشة إرشاد لإعداد Private DNS
    // في أندرويد نفسه. مفيش صلاحية جديدة في المانيفست، ومفيش VpnService، ومفيش Accessibility:
    // الإعداد بيتظبط من إعدادات النظام، والتطبيق بيوصّل له وبس (التفاصيل في `BlockingScreen.kt`).
    ZadSetting("blocking", "الحماية والحجب", "الحجب", "إعداد أندرويد يمنع الإعلانات والمواقع الإباحية، بلا صلاحيات"),

    // ٤ الصيانة والنسخ
    // 2026-12-13 (قرار الوكيل: «ايوه الزرار ده موجود أساسي»): الصف بقى ظاهر في نسخة التسليم.
    // ده بيلغي قرار ٥ ديسمبر ٢٠٢٦ اللي كان بيخفيه — القرار القديم مسجَّل في تاريخه مش ممسوح.
    // التكلفة صفر على الإقلاع: `Startup.auto = false` في Guard.kt، فمفيش دورات فحص عند الفتح.
    ZadSetting("selfcheck", "الصيانة والنسخ", "الفحص الشامل والأعطال", "فحص الملفات والمفاتيح، وتقارير الأعطال", devOnly = false),
    // الإصلاح المعزّز + الإنعاش في شاشة واحدة. الصف اللي فوقه («إصلاح») مسحة سريعة بدورة واحدة.
    ZadSetting("repair", "الصيانة والنسخ", "الإصلاح والإنعاش", "إصلاح معزّز على كل الملفات، وبعده إنعاش سبع خطوات"),
    ZadSetting("autostart", "الصيانة والنسخ", "التشغيل التلقائي", "خلي أندرويد ما يقفلش التطبيق — خطوات رومك بالاسم"),
    ZadSetting("corpusImport", "الصيانة والنسخ", "استيراد المكتبة", "حزمة المحتوى الكاملة، اختيارية"),
    ZadSetting("changelog", "الصيانة والنسخ", "سجل التغييرات", "كل ما اتغيّر في كل إصدار"),
    ZadSetting("sources", "الصيانة والنسخ", "المراجع والمصادر", "من أين جاء كل نص في التطبيق"),

    // ٥ عن التطبيق والمساعدة
    ZadSetting("about", "عن التطبيق والمساعدة", "صلاحيات التطبيق", "ما يحتاجه التطبيق من صلاحيات وما لا يحتاجه"),
    ZadSetting("guide", "عن التطبيق والمساعدة", "دليل الاستخدام", "شرح كل شاشة وأدوات القارئ"),
    ZadSetting("licenses", "عن التطبيق والمساعدة", "التراخيص", "رخصة كل كتاب ونص مشحون"),
    ZadSetting("dedication", "عن التطبيق والمساعدة", "الإهداء", "صدقة جارية لصديقه يوسف عادل فؤاد"),
    ZadSetting("emergency", "عن التطبيق والمساعدة", "الطوارئ", "أرقام وأدعية للحالات الحرجة"),
)

@Composable
fun ZadSettingsScreen(d: ZadIdentity.Direction = ZadIdentity.current) {
    val p = v2Palette(d)
    // 2026-12-13: سطر واحد بيغطي **كل** مسارات الكتابة — حتى اللي بتكتب على خيط في الخلفية
    // (`writeAsync`) واللي مالهاش شاشة تخصها. القاعدة: رسالة على الشاشة للحاجة اللي المستخدم
    // بيعتمد عليها، وتسجيل ظاهر للباقي. مفيش حوار، ومفيش كتابة بتفشل من غير ما تتقال.
    val writeFault = WriteFaults.lineOrNull()?.trim()
    // 2026-12-14: القراءة اللي فشلت لها سطر هنا زي الكتابة اللي فشلت — العدّاد بالاسم، مش رقم بس.
    val readFault = ReadFail.lineOrNull()?.trim()
    val dirFault = ZadIdentity.fault
    LazyColumn(
        Modifier.fillMaxSize().testTag("settings_hub"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                "الإعدادات",
                d,
                p,
                tag = "settings_title",
                sub = "الصلاحيات والنسخ الاحتياطي والمصادر، كل واحدة في مجموعتها",
            )
        }
        if (writeFault != null) {
            item(key = "write_faults") {
                ZadType(
                    writeFault + " — أعد المحاولة",
                    ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    tag = "settings_write_faults",
                )
            }
        }
        if (readFault != null) {
            item(key = "read_faults") {
                ZadType(
                    readFault + " — بيانات مش مقروءة، والشاشة اللي بتعتمد عليها بتقول كده",
                    ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    tag = "settings_read_faults",
                )
            }
        }
        if (dirFault != null) {
            item(key = "dir_fault") {
                ZadType(
                    "اتجاه الواجهة المحفوظ مش مقروء — رجع للافتراضي (" + dirFault + ")",
                    ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    tag = "settings_dir_fault",
                )
            }
        }
        item(key = "big_clear") {
            Box(Modifier.zadEnterD(d, 0)) {
                ZadGroup(d = d, p = p, tag = "settings_group_big_clear") {
                    val on = BigClearPrefs.isOn()
                    Box(
                        Modifier.fillMaxWidth()
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .zadClickable { BigClearPrefs.set(!on) }
                            .padding(dpx(ZadIdentity.space(4)))
                            .testTag("settings_big_clear"),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Column {
                            ZadType("كبير وواضح", ZadIdentity.Role.TITLE, d, p.ink, tag = "settings_big_clear_title")
                            ZadType(
                                if (on) "مفتوح — اضغط عشان تقفله" else "مقفول — اضغط عشان تفتحه",
                                ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "settings_big_clear_state",
                            )
                        }
                    }
                }
            }
        }
        item(key = "reading") {
            Box(Modifier.zadEnterD(d, 0)) {
                ZadGroup(d = d, p = p, tag = "settings_group_reading") {
                    Box(Modifier.padding(dpx(ZadIdentity.space(4)))) {
                        ZadReadingSection(
                            dark = Theme22Material.active().mode == "dark",
                            fonts = rememberSkinCFonts(),
                            title = "طرق القراءة",
                            sample = Basmala.text,
                            prose = "تفسير ميسر: الحمد لله رب العالمين",
                            modes = DisplayModes.ALL,
                        )
                    }
                }
            }
        }
        item(key = "adhan_notify") {
            Box(Modifier.zadEnterD(d, 0)) {
                ZadGroup(d = d, p = p, tag = "settings_group_adhan_notify") {
                    Box(Modifier.padding(dpx(ZadIdentity.space(4)))) {
                        ZadAdhanSection(
                            dark = Theme22Material.active().mode == "dark",
                            fonts = rememberSkinCFonts(),
                            title = "إشعارات الصلاة",
                        )
                    }
                }
            }
        }
        // 2026-12-13 (توصيل — الموجة ١): المصاريف · الديون · دفتر الأرقام. كانوا بيتخزنوا ومحدش بيقراهم.
        // القارئ هنا في الإعدادات: عدد وآخر قيد لكل واحد، والضغط يفتح السجل نفسه.
        item(key = "settings_group_records") {
            Box(Modifier.zadEnterD(d, 1)) {
                ZadGroup(d, p, title = "سجلاتي", tag = "settings_group_records") {
                    val records = listOf(
                        SettingsRecord("expenses", "دفتر المصاريف", UserDataDigest.count("expenses"), UserDataDigest.last("expenses")?.title),
                        SettingsRecord("debts", "الديون والسلف", UserDataDigest.count("debts"), UserDataDigest.last("debts")?.title),
                        SettingsRecord("contacts", "دفتر الأرقام والأسماء", UserDataDigest.count("contacts"), UserDataDigest.last("contacts")?.title),
                        SettingsRecord("timetrack", "ساعة المشاريع", UserDataDigest.count("timetrack"), UserDataDigest.last("timetrack")?.title),
                        SettingsRecord("b20Shop", "قائمة المشتريات", UserDataDigest.count("b20Shop"), UserDataDigest.last("b20Shop")?.title),
                        SettingsRecord("fontarch", "أرشيف الخطوط", UserDataDigest.count("fontarch"), UserDataDigest.last("fontarch")?.title),
                        SettingsRecord("sharecodes", "مجتمع التجارب — رموز بلا خادم", UserDataDigest.count("sharecodes"), UserDataDigest.last("sharecodes")?.title),
                    )
                    records.forEachIndexed { i, r ->
                        ZadRow(
                            d = d, p = p,
                            icon = ZadIcons.section(r.id) ?: ZadIcons.INFO,
                            title = r.title,
                            sub = if (r.count == 0) "مفيش قيود بعد" else ar(r.count) + " قيد" + (r.lastTitle?.let { " · آخر: " + it } ?: ""),
                            tag = "settings_" + r.id,
                            onClick = { Nav.go(r.id, 1) },
                            showDivider = i < records.lastIndex,
                        )
                    }
                }
            }
        }
        ZAD_SETTINGS_GROUPS.forEachIndexed { gi, group ->
            // صفوف أدوات التجريب بتتشال من الإصدار: الصف بيوعد بشاشة مش موجودة، فمايظهرش أصلًا.
            val list = ZAD_SETTINGS.filter { it.group == group && (!it.devOnly || DevTools.enabled) }
            if (list.isEmpty()) return@forEachIndexed
            val groupTag = "settings_group_" + list[0].id
            item(key = groupTag) {
                Box(Modifier.zadEnterD(d, gi)) {
                    ZadGroup(d, p, title = group, tag = groupTag) {
                        list.forEachIndexed { i, s ->
                            ZadRow(
                                d = d,
                                p = p,
                                icon = ZadIcons.section(s.id) ?: ZadIcons.INFO,
                                title = s.title,
                                sub = s.sub,
                                tag = "settings_" + s.id,
                                onClick = { Nav.go(s.go, 1) },
                                // الفاصل بين آخر صف و«التعزيز الأقصى» بيتحسب هنا: الصف الأخير في مجموعة
                                // الصيانة بياخد فاصل لأن اللي بعده صف تنفيذ، مش آخر صف في المجموعة.
                                showDivider = i < list.size - 1 || group == "الصيانة والنسخ",
                            )
                        }
                        // صفوف التنفيذ في «الصيانة والنسخ» — التلاتة بره فلتر devOnly عن قصد:
                        //   · «إصلاح»: مسحة سريعة بدورة واحدة (كان مربوط بصف «الفحص الشامل» الـdevOnly،
                        //     فكان بيختفي من نسخة التسليم مع إنه مش أداة تجريب — ١٢ ديسمبر).
                        //   · الزراير التلاتة (اختبار كامل · نسخ التقرير · مشاركة البرنامج).
                        //   · «التعزيز الأقصى»: كل تحسينات الأداء المتاحة، والسطر تحته تقرير الضغطة.
                        if (group == "الصيانة والنسخ") {
                            ZadRepairRow(d, p)
                            ZadTrialButtons(d, p)
                            ZadBoostRow(d, p)
                        }
                    }
                }
            }
        }
        item(key = "direction") {
            Box(Modifier.zadEnterD(d, ZAD_SETTINGS_GROUPS.size)) { ZadDirectionSwitch(d, p) }
        }
    }
}

/**
 * مفتاح الاتجاه — مؤقت، للاختيار بين «ورق» و«عمق» و«قوس» على الجهاز نفسه.
 * الاختيار بيتحفظ في المخزن المشفّر ([ZadIdentity.select])، فبيفضل بعد إعادة الفتح.
 */
@Composable
private fun ZadDirectionSwitch(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val now = ZadIdentity.current
    val list = listOf(
        ZadIdentity.A to "دافئ وهادي: مسافات واسعة، صفوف بفواصل، حركة ناعمة",
        ZadIdentity.B to "حديث وعميق: تباين أعلى، حركة أسرع",
        ZadIdentity.C to "قوس إسلامي: زاوية علوية بضعف السفلية، بلا زخرفة",
    )
    Column(Modifier.fillMaxWidth()) {
        ZadGroup(d, p, title = "اتجاه الواجهة", tag = "settings_group_direction") {
            list.forEachIndexed { i, pair ->
                val dir = pair.first
                val active = dir.id == now.id
                ZadRow(
                    d = d,
                    p = p,
                    icon = ZadIcons.identity(dir.id),
                    title = dir.name,
                    sub = if (active) pair.second + " — المختار الآن" else pair.second,
                    tag = "settings_dir_" + dir.id,
                    // 2026-12-13: الاختيار بيرجع Boolean — اللي ما اتحفظش على القرص ما بيعرضش «المختار الآن».
                    onClick = { ZadIdentity.select(dir.id) },
                    showDivider = i < list.size - 1,
                    trailing = false,
                )
            }
        }
    }
}


/**
 * صف «التعزيز الأقصى»: ضغطة واحدة = كل تحسينات الأداء المتاحة ([ZadBoost.run]) على خيط خلفي،
 * بلمسة اهتزاز تأكيد ([HapticKind.COMMIT]) عند الضغط، والسطر التحتي بيبقى أرقام الضغطة نفسها
 * (خطوات · مللي · بحث بارد ← دافئ · رام اتحرّرت). مفيش تنقّل ولا صلاحية ولا شبكة.
 */
@Composable
private fun ZadBoostRow(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var line by remember { mutableStateOf(ZadBoost.last?.line() ?: run { ZadBoost.loadSaved(); ZadBoost.savedLine }) }
    var busy by remember { mutableStateOf(false) }
    val sub = when {
        busy -> "جارٍ التشغيل… بيقيس كل خطوة"
        line != null -> "آخر تشغيل: " + ar(line ?: "")
        else -> "ضغطة واحدة تشغّل كل تحسينات الأداء المتاحة وتقيسها"
    }
    ZadRow(
        d = d,
        p = p,
        icon = ZadIcons.section("boost") ?: ZadIcons.INFO,
        title = "التعزيز الأقصى",
        sub = sub,
        tag = "settings_boost",
        onClick = {
            if (!busy) {
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.Default) { ZadBoost.run(ctx) }
                    line = r.line()
                    busy = false
                }
            }
        },
        showDivider = false,
        trailing = false,
        haptic = HapticKind.COMMIT,
        enabled = !busy,
    )
}

/**
 * صف «إصلاح»: ضغطة واحدة تفحص بصمة كل ملف بيانات، وتصلّح التالف بـ[DataStore.repairOne] نفسه اللي
 * الفحص الشامل بيستعمله، والسطر تحت الصف بيبقى **أسماء الملفات اللي اتصلحت** أو «كل الملفات سليمة».
 *
 * ممنوع «تم» بلا تفصيل، وممنوع إصلاح في الخلفية بلا نتيجة: الشغل على [Dispatchers.Default]، والصف
 * بيستنى النتيجة قبل ما يكتب أي حاجة، والزرار بيتقفل وهو شغّال.
 */
@Composable
private fun ZadRepairRow(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var line by remember { mutableStateOf(RepairPass.lastLine()) }
    var busy by remember { mutableStateOf(false) }
    val sub = when {
        busy -> "جارٍ فحص البصمات وإصلاح التالف…"
        line != null -> "آخر إصلاح: " + ar(line ?: "")
        else -> "يفحص بصمة كل ملف، ويصلّح التالف، ويقول اسم كل ملف اتصلح"
    }
    ZadRow(
        d = d,
        p = p,
        icon = ZadIcons.section("repair") ?: ZadIcons.INFO,
        title = "إصلاح",
        sub = sub,
        tag = "settings_repair",
        onClick = {
            if (!busy) {
                busy = true
                scope.launch {
                    // دورة واحدة صريحة: الصف العادى مسحة سريعة. الإصلاح المعزّز (شاشته) هو اللي بيمشى ١٥٠ دورة.
                    val r = withContext(Dispatchers.Default) { RepairPass.run(cycles = 1, ctx = ctx) }
                    line = r.line()
                    busy = false
                }
            }
        },
        showDivider = true,
        trailing = false,
        haptic = HapticKind.COMMIT,
        enabled = !busy,
    )
}

/**
 * أحمر «اختبار كامل» — لون واحد ثابت ما بيتبعش السمة: الزرار معناه «فحص» مش «إعداد»، ولازم يتعرف
 * من نظرة واحدة في أي سمة من الـ٣٧. أبيض على الأحمر ده ٥٫٠:١ (حد النص الصغير ٤٫٥:١).
 */
private val FULLTEST_RED: Color = zadHex("#B3261E")

/**
 * الزراير التلاتة في الإعدادات — قاعدة المالك القايمة من ١ ديسمبر ٢٠٢٦، وأكّدها بنفسه
 * ١٢ ديسمبر ١٦:٠٢: «الزرار اللي أنا قلت لك تعمله لي بتاع المشاركة اوعى تنساه في الإعدادات».
 *
 *  ١. **«اختبار كامل» أحمر** — ضغطة = [SelfCheck.run] بـ[SELF_CHECK_CYCLES] دورة،
 *     والسطر تحته نتيجة الضغطة بأرقامها (دورات · فحوص · فاشلة · زمن). مش تنقّل، ومش تقرير «تم».
 *  ٢. **«نسخ التقرير»** — [StatusReport.fullReport] كامل على الحافظة، والسطر بيقول اتنسخ كام حرف.
 *  ٣. **«مشاركة البرنامج»** — الـAPK نفسه عن طريق [ApkShare] (مش التقرير)، في قائمة مشاركة النظام
 *     اللي فيها بلوتوث وNearby Share وSHAREit وتليجرام وواتساب.
 *
 * التلاتة ظاهرين للمستخدم في نسخة التسليم مش في نسخة المطوّر بس. «اختبار كامل» وحده مربوط
 * بـ[DevTools.TRIAL] لأن المالك قال (٥ ديسمبر ٢٢:٣٠) إنه بيتشال بعد ما تخلص النسخ التجريبية؛
 * والاتنين التانيين قاعدين في كل نسخة (نفس القاعدة: نسخ التقرير ومشاركة البرنامج مش أدوات تجريب).
 */
@Composable
private fun ZadTrialButtons(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    Column(
        Modifier.fillMaxWidth().padding(
            horizontal = dpx(ZadIdentity.space(4)),
            vertical = dpx(ZadIdentity.space(2)),
        )
    ) {
        if (DevTools.TRIAL) ZadFullTestButton(d, p)
        ZadReportButtons(d, p)
    }
}

/**
 * «اختبار كامل» — الزرار الأحمر. بينفّذ نفس [SelfCheck.run] اللي شاشة الفحص بتنفّذه، على خيط خلفي،
 * والزرار بيتقفل وهو شغّال (ضغطتين مش بيشغّلوا فحصين)، والنتيجة بتتكتب تحته بأرقام الضغطة نفسها.
 */
@Composable
private fun ZadFullTestButton(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf<String?>(null) }
    ZadFilledButton(
        onClick = {
            if (!busy) {
                busy = true
                line = "جارٍ الفحص: " + ar(SELF_CHECK_CYCLES) + " دورة على كل المحاور…"
                scope.launch {
                    var why: String? = null
                    val r = withContext(Dispatchers.Default) {
                        try {
                            SelfCheck.run(SELF_CHECK_CYCLES, ctx)
                        } catch (e: Throwable) {
                            ErrLog.log("SELFCHECK", "run failed: " + e.javaClass.simpleName)
                            // 2026-12-14: السطر كان بيقول «السبب في السجل الداخلي» والسجل مش مقروء للمستخدم.
                            // السبب بقى في السطر نفسه.
                            why = ReadFail.fail("selfcheck.run", "SelfCheck.run", e.javaClass.simpleName + (e.message?.let { m -> ": " + m.take(80) } ?: ""))
                            null
                        }
                    }
                    busy = false
                    line = if (r == null) "الفحص ما اشتغلش — دوس تاني (" + (why ?: "السبب مش معروف") + ")"
                    else "الدورات: " + ar(r.passedCycles) + " من " + ar(r.cycles) +
                        " · فحوص " + ar(r.checks) + " · فاشلة " + ar(r.failed) +
                        " · " + ar(r.ms.toString()) + " مللي"
                }
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("settings_fulltest"),
        enabled = !busy,
        kind = HapticKind.COMMIT,
        container = FULLTEST_RED,
    ) {
        Text(
            if (busy) "جارٍ الفحص…" else "اختبار كامل (" + ar(SELF_CHECK_CYCLES) + " دورة)",
            color = Color.White,
        )
    }
    line?.let { ZadType(it, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "settings_fulltest_line") }
}

/**
 * «نسخ التقرير» و«مشاركة البرنامج» جنب بعض. الاتنين في كل نسخة — مش أدوات تجريب.
 * كل واحد له سطره: النسخ بيقول اتنسخ كام حرف، والمشاركة بتقول القائمة اتفتحت أو السبب بالعربي.
 */
@Composable
private fun ZadReportButtons(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copyLine by remember { mutableStateOf<String?>(null) }
    var shareLine by remember { mutableStateOf<String?>(null) }
    var sharing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = Pad.s8)) {
        ZadOutlinedButton(
            onClick = {
                val text = StatusReport.fullReport(SelfCheck.last)
                clip.setText(AnnotatedString(text))
                copyLine = "التقرير اتنسخ (" + ar(text.length) + " حرف) — الصقه في المحادثة"
            },
            modifier = Modifier.weight(1f).testTag("settings_copy_report"),
        ) { Text("نسخ التقرير") }
        Spacer(Modifier.width(Pad.s8))
        ZadOutlinedButton(
            onClick = {
                // النسخ بيتنفّذ على خيط خلفي: الـAPK عشرات الميجابايت، ونسخه على خيط الواجهة بيجمّد الشاشة.
                if (!sharing) {
                    sharing = true
                    shareLine = ApkShareTexts.PREPARING
                    scope.launch {
                        val p = withContext(Dispatchers.IO) { ApkShare.prepare(ctx) }
                        sharing = false
                        shareLine = when (p) {
                            // الحجم في السطر: المستخدم يعرف إيه اللي اتبعت، مش بس إن القائمة اتفتحت.
                            is ApkShare.Prep.Ok -> ApkShare.open(ctx, p.uri)
                                ?: (ApkShareTexts.OPENED + " · " + ApkShare.sizeLabel(p.bytes))
                            is ApkShare.Prep.Fail -> p.why
                        }
                    }
                }
            },
            modifier = Modifier.weight(1f).testTag("settings_share_apk"),
            enabled = !sharing,
            kind = HapticKind.COMMIT,
        ) { Text(if (sharing) "بجهّز…" else "مشاركة البرنامج") }
    }
    copyLine?.let { ZadType(it, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "settings_copy_line") }
    shareLine?.let { ZadType(it, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "settings_share_line") }
}
