package com.zadmuslim.app2


import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import zadcore.Mushaf
import kotlinx.coroutines.launch
// 2026-12-12 (خطأ ترجمة 70): `drop` امتداد في kotlinx.coroutines.flow — من غير الاستيراد الصريح
// بتبقى `Unresolved reference`، والأخطاء اللي بعده (٧١ و٧٢) كانت متسلسلة منه.
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.layout.PaddingValues

/** Same as ar() in app.js: Western digits to Arabic-Indic digits. */
fun ar(n: Int): String = ar(n.toString())
/** The same for a number already formatted as text: «12.34» becomes «١٢.٣٤», so a formatted value never puts Latin digits on an Arabic screen. */
fun ar(s: String): String = s.map { if (it in '0'..'9') "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"[it - '0'] else it }.joinToString("")
/** Same as plural() in app.js. */
fun plural(n: Int, one: String, two: String, few: String): String { val m = Math.abs(n); return if (m == 1) one else if (m == 2) two else if (m in 3..10) few else one }

object Nav {
    var target by mutableStateOf<String?>(null)
    var arg by mutableIntStateOf(1)
    // SAFE-MAIN: go() بيتنادى من معالِجات النقر والشاشات بس (onClick/LaunchedEffect) — على الـmain
    fun go(id: String, a: Int) { arg = a; target = id }
}

/**
 * الآية اللي القارئ يفتح عليها — **حالة صريحة**، مش مزوّقة في `Nav.arg`.
 *
 * `Nav.arg` القارئ بياخده **رقم سورة** (`QuranScreens.kt:54`)، فحشر «سورة+آية» فيه كان هيكسر كل
 * نداء `Nav.go("surah", n)` في الشجرة. [request] بيتحط قبل التنقّل، و[consume] بيقراه القارئ مرة
 * واحدة ويفضّيه — ففتحة عادية بعدها بتبدأ من أول السورة زي ما كانت.
 */
object QuranOpen {
    @Volatile private var pending: Int = 0
    @Volatile private var pendingSurah: Int = 0

    fun request(ayah: Int, surah: Int = 0) {
        pending = if (ayah > 0) ayah else 0
        pendingSurah = if (ayah > 0) surah else 0
    }

    /**
     * بيقرا الطلب مرة واحدة ويفضّيه — **ويفضّيه في كل المسارات**، مش لما يلاقي سورة مطابقة بس.
     * طلب لسورة تانية = طلب قديم: بيترمي، ما بينطّش لآية في سورة غلط.
     */
    fun consume(surah: Int = 0): Int {
        val v = pending
        val s = pendingSurah
        pending = 0
        pendingSurah = 0
        if (v <= 0) return 0
        return if (s != 0 && surah != 0 && s != surah) 0 else v
    }
}

/**
 * فهرس أول آية ظاهرة في قايمة السورة: العنصر ٠ هو الترويسة، فالآية ١ عند الفهرس ١.
 *
 * **بلا طلب (٠) ⇒ ٠** = أول السورة، يعني السلوك القديم. والطلب بيتقصّ على عدد الآيات عشان
 * `initialFirstVisibleItemIndex` ما يطلعش بره القايمة (كان بيقع عند فتح سورة بسورة محفوظة غلط).
 */
fun initialAyahIndex(requested: Int, verseCount: Int): Int =
    if (verseCount <= 0) 0 else requested.coerceIn(0, verseCount)

/**
 * شاشة السورة — قارئة: أرضية مصمتة، صفر blur تحت النص (G33)، والخلفية والحركة من الـhost.
 *
 * اللي اتغيّر بالهوية: الترويسة بقت عنوان كبير بدور HEADLINE من سلّم الاتجاه، وسطر البيانات بدور CAPTION
 * بحبر باهت مقيس، والفواصل والمسافات من السلّم. **نص الآية نفسه ما اتغيّرش** — لا حجم ولا ارتفاع سطر:
 * ارتفاع صف الآية ٢٨dp قرار مالك، وأي تغيير في الخط بيكسره (اختبار AyahTapSlopTest بيقيسه).
 * اللي اتغيّر في الصف: لونه بقى حبر السمة المقيس بدل اللون الافتراضي.
 */
@Composable
fun SurahScreen() {
    val d = ZadIdentity.current
    val p = v2Palette(d)
    var n by remember { mutableIntStateOf(if (Nav.target == "surah") Nav.arg else 1) }
    // A screen opened from a saved position with no loaded Quran used to index out of bounds (V81).
    val s = Data.quran.getOrNull(n - 1) ?: run {
        Text("السورة غير متاحة الآن", Modifier.padding(dpx(d.rowPadDp)).testTag("surah_missing"))
        return
    }
    var menu by remember { mutableStateOf<Int?>(null) }
    // الآية اللي هتتشارك كصورة — null = مفيش شاشة مشاركة مفتوحة.
    var shareAyah by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var toast by remember { mutableStateOf("") }
    // الكلمة اللي المستخدم ضغط عليها — null معناها مفيش نافذة مفتوحة.
    var word by remember { mutableStateOf<String?>(null) }
    var wordAyah by remember { mutableIntStateOf(0) }
    LaunchedEffect(n) { Store.saveLastRead(n) }
    // 2026-12-14: اللي بيحفظ الموضع **قبل** الفتح (AskComputed.openPos) مالوش شاشة يعرض فيها الفشل،
    // فبيسجّله في Store.lastRefusal — والقارئ بياخده ويعرضه مرة واحدة بدل ما يضيع.
    LaunchedEffect(n) { Store.takeRefusal()?.let { toast = it } }
    // مساحة الصغط: اللمسة بتتحسب على أقرب آية بسماحية ١٠dp من التوكن، والصف بيفضل بارتفاعه المرئى (٢٨dp).
    // **الفتح على آية محددة:** الخريطة وشاشة الأماكن بيحطوا الطلب في [QuranOpen] قبل `Nav.go`.
    // من غير الطلب (٠) القارئ بيفتح من أول السورة زي ما كان — السلوك القديم ما اتغيّرش.
    val startAyah = remember { QuranOpen.consume(n) }
    // الانتقال لآية والبحث جوه السورة: الصف بيدّي الرقم/النتايج، والشاشة هي اللي بتمرّر وتلوّن.
    val anScope = rememberCoroutineScope()
    // الآية اللي اتقفز لها (من نفس طلب QuranOpen اللي فتح الشاشة) بتفضل ملوّنة ٣ ثواني وبعدها ترجع عادي.
    var jumpAyah by remember { mutableIntStateOf(startAyah) }
    var hitAyahs by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(jumpAyah) {
        if (jumpAyah > 0) { kotlinx.coroutines.delay(3000); jumpAyah = 0 }
    }
    val ayahList = rememberLazyListState(
        initialFirstVisibleItemIndex = initialAyahIndex(startAyah, s.verses.size),
    )
    // أول آية ظاهرة → Store.lastAyah. drop(1): أول انبعاث هو الموضع الابتدائي مش قراءة، فالسورة
    // اللي بتتفتح وبتتقفل على طول تفضل «مفيش آية» بدل ما تكتب «آية ١».
    LaunchedEffect(n, ayahList) {
        snapshotFlow { ayahList.layoutInfo.visibleItemsInfo.firstOrNull()?.key }
            .drop(1)
            .collect { k ->
                (k as? String)?.removePrefix("ay_")?.toIntOrNull()?.let { Store.saveLastAyah(n, it + 1) }
            }
    }
    val slop = with(LocalDensity.current) { dpx(DesignTokens.AYAH_TAP_SLOP_DP).toPx() }
    // ورقة مصمتة: أرضية السمة بدل التدرّج، صفر blur تحت النص (G33)، والآيات في وسط الصفحة زي المصحف.
    Box(Modifier.fillMaxSize().background(p.surface)) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = dpx(d.rowPadDp))
                .nearestItemTap(ayahList, slop) { key ->
                    (key as? String)?.removePrefix("ay_")?.toIntOrNull()?.let { menu = it + 1 }
                },
            state = ayahList,
            contentPadding = PaddingValues(bottom = dockReserve()),
        ) {
            item(key = "head") {
                Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4)))) {
                    ZadType(
                        "﴿ سورة ${s.name} ﴾",
                        ZadIdentity.Role.HEADLINE,
                        d,
                        p.ink,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2,
                        tag = "sname",
                        textAlign = TextAlign.Center,
                    )
                    ZadType(
                        "${s.type} • ${ar(s.total)} ${plural(s.total, "آية", "آيتان", "آيات")}",
                        ZadIdentity.Role.CAPTION,
                        d,
                        p.inkMuted,
                        modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))),
                        tag = "surah_meta",
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2))),
                        horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)), Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ZadTextButton({ toast = Store.addBookmark(n) }, Modifier.testTag("bm_btn")) { Text("حفظ علامة") }
                        ZadTextButton({ Nav.go("mushaf", Mushaf.pageOfAyah(Data.quran, Data.pages, n, 1)) }, Modifier.testTag("to_mushaf")) { Text("صفحة المصحف") }
                        // قرار الوكيل: الزرار بيختفي في السور اللي معندهاش خريطة — «زرار بيقول مفيش أسوأ من زرار مش موجود».
                        if (SurahMap.has(n)) {
                            ZadTextButton({ Nav.go("surahmap", n) }, Modifier.testTag("to_surahmap")) { Text("خريطة السورة") }
                        }
                        // صفحة السورة (2026-12-12): آياتها وتفسيرها بمصدره وأفرعها. موجودة لكل سورة،
                        // فمفيش شرط هنا — الزرار اللي بيختفي أسوأ من زرار مش موجود.
                        ZadTextButton({ Nav.go("topicPage", n) }, Modifier.testTag("to_topicpage")) { Text("صفحة السورة") }
                        // 2026-12-13 (قرار main): البند «هذه الميزة تعمل عبر «مصحف يراعي حالتك»» كان شاشة
                        // مستقلة نصّها إحالة. الإحالة بقت زرار حقيقي هنا، والنص مش ضايع — الشاشة اللي كان
                        // بيفتحها هي `hifzHide` نفسها، والضغط بيفتحها على السورة المفتوحة.
                        ZadTextButton({ Nav.go("hifzHide", n) }, Modifier.testTag("to_hifzhide")) { Text("مصحف يراعي حالتك") }
                    }
                    // الزرارين بيمروا على الطريق الموجود: QuranOpen.request + Nav.go (القفزة)،
                    // وSnapReader.hits + initialAyahIndex (البحث). مفيش مسار تالت.
                    AyahNavRow(
                        verses = s.verses,
                        surah = n,
                        tint = p.ink,
                        onJump = { ayah -> AyahNav.goTo(ayah, n) },
                        onSearch = { h ->
                            hitAyahs = h
                            if (h.isNotEmpty()) {
                                anScope.launch { ayahList.animateScrollToItem(initialAyahIndex(h[0] + 1, s.verses.size)) }
                            }
                        },
                    )
                    if (toast.isNotEmpty()) {
                        ZadType(toast, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "toast")
                    }
                    ZadRule(d, p, insetStartDp = 0f, tag = "surah_rule")
                    if (n != 9) {
                        // البسملة سطر مستقل في وسط الورقة، من غير صندوق — زي المصحف.
                        ZadType(
                            Basmala.text,
                            ZadIdentity.Role.QURAN,
                            d,
                            p.ink,
                            modifier = Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(3))),
                            tag = "basmala",
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            // المفتاح بقى رقم الآية مش نصها: النص بيتكرر حرفيًا في سور (الرحمن: «فبأي آلاء ربكما تكذبان» ٣١ مرة)،
            // ومفتاح LazyColumn لازم يكون فريد — نص مكرر = استثناء يوقف الشاشة. والرقم كمان هو اللى بيوصّل اللمسة للآية.
            items(s.verses.size, key = { i -> "ay_$i" }) { i ->
                // الملوّن: الآية اللي المستخدم قفز لها (٣ ثواني) أو آية فيها نتيجة بحث جوه السورة.
                val hi = (i + 1) == jumpAyah || hitAyahs.contains(i)
                ZadPageAyah(s.verses[i], i + 1, d, if (hi) p.primary else p.ink, tag = "ay_${i + 1}", onWord = { w -> word = w; wordAyah = i + 1 })
            }
            item(key = "nav") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(3))),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ZadTextButton({ n-- }, enabled = n > 1, modifier = Modifier.testTag("prev")) { Text("‹ السورة السابقة") }
                    ZadTextButton({ n++ }, enabled = n < 114, modifier = Modifier.testTag("next")) { Text("السورة التالية ›") }
                }
            }
        }
        // مشاركة الآية كصورة: شاشة كاملة فوق السورة — أوفلاين، بلا صلاحيات، وبلا شبكة.
        val sa = shareAyah
        if (sa != null) {
            Box(Modifier.fillMaxSize().background(p.surface)) {
                AyahShareScreen(surah = sa.first, ayah = sa.second, tag = "surah_share_sheet")
                // مخرج واضح: `AyahShareScreen` ملهاش زرار إغلاق، ومن غير ده المستخدم بيتحبس جوّاها.
                ZadTextButton({ shareAyah = null },
                    Modifier.align(Alignment.TopEnd).padding(dpx(ZadIdentity.space(4)))
                        .testTag("surah_share_close")) { Text("إغلاق") }
            }
        }
    }
    // التفسير بيتقرأ من الباك. قبل كده كان نص ثابت «غير منقول» بيظهر حتى لو النص موجود.
    val tafsirBody = remember(menu, n) { menu?.let { Tafsir.dialogBody("jalalayn", n, it) } }
    val m = menu
    if (m != null) AlertDialog(
        onDismissRequest = { menu = null },
        // قرار الوكيل 2026-12-11: الزجاج في كل حاجة — الحوار بياخد نفس زجاج الحقول (بلا blur،
        // لأن تحته نص)، والـcontainer شفاف عشان التعبئة تبان من طبقة الزجاج مش من لون Material الافتراضي.
        modifier = Modifier.zadFieldGlass(radiusDp = 22),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        title = { Text("آية ${ar(m)} · ${Tafsir.title("jalalayn")}") },
        text = {
            Column {
                val body = tafsirBody
                if (body.isNullOrBlank()) Text(Tafsir.NO_TAFSIR, Modifier.testTag("tafsir_none"))
                else Text(body, Modifier.heightIn(max = dpx(DesignTokens.TAFSIR_TEXT_MAX_H_DP)).verticalScroll(rememberScrollState()).testTag("tafsir_text"))
                // مشاركة الآية **كصورة** (2026-12-12): من الآية اللي اتضغط عليها نفسها، مش من نص القسم.
                // الرسم والتوليد في `AyahCardGenerator`، والشاشة في `AyahShareScreen`.
                ZadTextButton({ shareAyah = n to m; menu = null },
                    Modifier.testTag("ayah_share_image")) { Text("مشاركة الآية كصورة") }
            }
        },
        confirmButton = {
            ZadTextButton({
                toast = Store.setResume(n, m) ?: "حُفظت العلامة عند الآية ${ar(m)}"
                menu = null
            }, Modifier.testTag("save_resume")) { Text("حفظ علامة عند هذه الآية") }
        },
        dismissButton = { ZadTextButton({ menu = null }) { Text("إلغاء") } },
    )
    val w = word
    if (w != null) WordMeaningDialog(
        word = w,
        onDismiss = { word = null },
        surah = n,
        ayah = wordAyah,
        extraLabel = if (wordAyah > 0) "حفظ علامة عند الآية " + ar(wordAyah) else null,
        onExtra = {
            if (wordAyah > 0) toast = Store.setResume(n, wordAyah) ?: "حُفظت العلامة عند الآية " + ar(wordAyah)
            word = null
        },
    )
}

/**
 * شاشة المصحف بالصفحات — قارئة (صفر blur). الصفحة بقت ورقة واحدة بإطار مزدوج: ترويسة باسم السورة،
 * تنقّل وانتقال فوق، آيات في وسط الورقة بعلامة ﴿رقم﴾، وتحت رقم الصفحة وخط تقدّم القراءة.
 * الورقة مرسومة كطبقة ثابتة تحت المحتوى، فالإطار ما بيتحركش مع السكرول.
 */
@Composable
fun MushafScreen() {
    val d = ZadIdentity.current
    var p0 by remember { mutableIntStateOf(if (Nav.target == "mushaf") Nav.arg.coerceIn(1, 604) else 1) }
    // كل نداء تنقّل جديد لازم يفتح الصفحة اللي اتطلب، مش يفضل على أول صفحة اتفتحت.
    androidx.compose.runtime.LaunchedEffect(Nav.target) {
        if (Nav.target == "mushaf") p0 = Nav.arg.coerceIn(1, 604)
    }
    val q = Data.quran
    val g = Mushaf.page(q, Data.pages, Data.juz, p0)
    var jump by remember { mutableStateOf("") }
    // فهارس الآيات بتتحسب مرة لكل صفحة، مش كل بناء.
    val idxs = remember(p0) { (g.i0 until g.i1).toList() }
    val pageLabel = "${ar(p0)} من ${ar(604)}"
    // لوحة الصفحة: الفاتحة فيروزي، وبعدها العشر لوحات بتتبدّل صفحة بصفحة، وليل/نهار حسب الوضع.
    val dark = mushafDark()
    val skin = mushafSkin(p0, dark)
    Box(Modifier.fillMaxSize().background(skin.paperColor)) {
        Column(Modifier.fillMaxSize()) {
            // شريط التنقّل **برّه الورقة**: على ورق الصفحة، فوقها. جوه الورقة مفيش غير اسم السورة
            // والآيات وتذييل الصفحة — زي المصحف المطبوع.
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(V2.Space.S1.toFloat())),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZadTextButton({ p0-- }, enabled = p0 > 1, modifier = Modifier.testTag("mprev")) { Text("‹", color = skin.inkColor) }
                // وزن على العمود الأوسط: العنوان الطويل مايزقّش الأزرار ولا يتراكب معاها.
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    V2Type(
                        "المصحف — صفحة $pageLabel",
                        V2.Role.CAPTION,
                        skin.inkColor,
                        maxLines = 1,
                        tag = "mtitle",
                    )
                    if (g.jz > 0) {
                        V2Type(
                            "الجزء ${ar(g.jz)}",
                            V2.Role.CAPTION,
                            skin.goldColor,
                            maxLines = 1,
                            tag = "mjuz",
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // «اذهل لصفحة» مربع مضغوط جنب رقم الصفحة، مش صندوق بعرض الورقة.
                    // BasicTextField مش OutlinedTextField: ارتفاعه ٤٨dp بالظبط، ومابيضيفش إجراء تمرير
                    // للشجرة (والشاشة فيها LazyColumn واحد، وonNode(hasScrollAction()) لازم يلاقي واحد).
                    val jumpShape =
                        androidx.compose.foundation.shape.RoundedCornerShape(dpx(DesignTokens.PAGE_RADIUS_DP))
                    Box(
                        Modifier
                            .width(dpx(DesignTokens.PAGE_JUMP_W_DP))
                            .height(dpx(DesignTokens.ROW_MIN_DP))
                            .clip(jumpShape)
                            .background(skin.paperColor)
                            .border(dpx(DesignTokens.PAGE_ORNA_STROKE_DP), skin.goldColor, jumpShape)
                            .padding(horizontal = dpx(V2.Space.S1.toFloat())),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicTextField(
                            value = jump,
                            onValueChange = { jump = it; p0 = (it.trim().toIntOrNull() ?: 1).coerceIn(1, 604) },
                            singleLine = true,
                            textStyle = AppFont.fieldTextStyle().copy(color = skin.inkColor, textAlign = TextAlign.Center),
                            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("mjump"),
                            decorationBox = { inner ->
                                if (jump.isEmpty()) {
                                    Text("صفحة", style = MaterialTheme.typography.labelMedium, color = skin.goldColor)
                                }
                                inner()
                            },
                        )
                    }
                    ZadTextButton({ p0++ }, enabled = p0 < 604, modifier = Modifier.testTag("mnext")) { Text("›", color = skin.inkColor) }
                }
            }
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(V2.Space.S1.toFloat())),
                contentAlignment = Alignment.Center,
            ) {
                // الورقة بنسبة صفحة المصحف ٣٧٩:٥٨١ ومتمركزة. لو خدت مقاس الحاوية، الإطار والنص
                // بيتمطّوا مع نسبة كل شاشة، ومسافة السطر بتتغيّر من جهاز لجهاز.
                val paperW = minOf(maxWidth, maxHeight * MushafFlow.PAPER_RATIO)
                val paper = Modifier.width(paperW).height(paperW / MushafFlow.PAPER_RATIO)
                // الورقة طبقة ثابتة تحت المحتوى: الإطار ما بيتحركش مع السكرول.
                ZadPaperFrame(d, skin, paper)
                // الصندوق وكتلة النص على كسور الورقة نفسها، زي gen_v24.py بالبكسل.
                BoxWithConstraints(paper) {
                    val pw = maxWidth
                    val ph = maxHeight
                    val head = q.getOrNull(g.v0[0] - 1)
                    // الصفحة اللي فيها آخر سورة وبداية اللي بعدها: الشريط لازم يسمّي كل سور الصفحة،
                    // مش أول سورة بس — زي المطبوع.
                    val pageSurahs = remember(idxs) {
                        idxs.mapNotNull { i -> Mushaf.verseAt(q, i)?.getOrNull(0) }.distinct()
                    }
                    val bandName = remember(pageSurahs) {
                        pageSurahs.mapNotNull { s -> q.getOrNull(s - 1)?.name }.joinToString(" · ")
                    }
                    ZadSurahBand(
                        name = bandName.ifEmpty { head?.name ?: "" },
                        kind = head?.type,
                        ayahCount = head?.total,
                        juz = g.jz,
                        d = d,
                        skin = skin,
                        tag = "mheader",
                        hizb = hizbOf(p0),
                        modifier = Modifier
                            .offset(x = pw * DesignTokens.PAGE_BOX_X_F, y = ph * DesignTokens.PAGE_BOX_Y_F)
                            .width(pw * DesignTokens.PAGE_BOX_W_F)
                            .height(ph * DesignTokens.PAGE_BOX_H_F),
                    )
                    // كتلة النص ٠٫٨٦ من عرض الورقة متمركزة، وأول سطر على ٠٫١٣١١ من الطول.
                    val side = pw * ((1f - DesignTokens.PAGE_TEXT_W_F) / 2f)
                    Column(
                        Modifier.fillMaxSize().padding(
                            start = side,
                            end = side,
                            top = ph * DesignTokens.PAGE_TEXT_TOP_F,
                            bottom = dpx(DesignTokens.PAGE_INSET_DP + DesignTokens.PAGE_PAD_DP),
                        )
                    ) {
                        // الصفحة من خريطة مصحف المدينة (٦٠٤ صفحة): كل آية بمكانها، والتخطيط بكسر سطور يدوي وكشيدة.
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        // 2026-12-11 (fix 12): the map is never parsed on the main thread. The loader preloads it;
                        // if this screen opens first, the read happens on a background thread and the page draws
                        // without the map until it lands, then redraws.
                        var mapReadyState = remember(ctx) { mutableStateOf(MushafMap.isLoaded()) }
                        LaunchedEffect(ctx) {
                            if (!mapReadyState.value) {
                                // A plain thread, so nothing here depends on a dispatcher: the state write is what
                                // wakes the composition when the map is in place.
                                val t = Thread {
                                    val ok = MushafMap.ensure(ctx).also { if (it) MushafMap.page(1) }
                                    mapReadyState.value = ok
                                }
                                t.isDaemon = true; t.start()
                            }
                        }
                        val mapReady = mapReadyState.value
                        val pageAyat = remember(p0, mapReady) {
                            if (!mapReady) emptyList() else MushafMap.page(p0).mapNotNull { r ->
                                val s = q.getOrNull(r.surah - 1) ?: return@mapNotNull null
                                val t = s.verses.getOrNull(r.ayah - 1) ?: return@mapNotNull null
                                PageAyah(r.surah, r.ayah, t)
                            }
                        }
                        val pageFlow = remember(idxs) {
                            buildString {
                                idxs.forEach { i ->
                                    val v = Mushaf.verseAt(q, i)
                                    val t = if (v == null) null else q.getOrNull(v[0] - 1)?.verses?.getOrNull(v[1] - 1)
                                    if (v != null && t != null) {
                                        if (isNotEmpty()) append(' ')
                                        append(t).append(' ').append(ayahMark(v[1]))
                                    }
                                }
                            }
                        }
                        val mushafPack = rememberMushafSource { openMushafPack(ctx) }
                        if (mushafPack != null) {
                            MushafPageScreen(
                                source = mushafPack,
                                savedPage = p0,
                                onPageChanged = { p0 = it },
                                paper = skin.paperColor,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (pageAyat.isNotEmpty()) {
                            MushafPageText(
                                verses = pageAyat,
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = zadQuranFamily(),
                                    fontSize = spx(d.type.of(ZadIdentity.Role.QURAN).size * 1.21f),
                                    lineHeight = spx(d.type.of(ZadIdentity.Role.QURAN).line * 1.28f),
                                ),
                                ink = skin.inkColor,
                                markColor = skin.goldColor,
                                paper = skin.paperColor,
                                modifier = Modifier.weight(1f),
                                tag = "mpage",
                                page = p0,
                            )
                        } else {
                            // الحزمة مش مستوردة: المستخدم لازم يعرف إن اللي قدامه نص مش صفحة مطبوعة.
                            Text(
                                text = "الحزمة مش مستوردة — عرض نصّي",
                                color = skin.goldColor,
                                fontSize = spx(d.type.of(ZadIdentity.Role.CAPTION).size),
                                modifier = Modifier.fillMaxWidth().padding(bottom = dpx(DesignTokens.PACK_NOTE_PAD_DP)).testTag("mpacknote"),
                            )
                            Text(
                                text = pageFlow,
                                color = skin.inkColor,
                                fontFamily = zadQuranFamily(),
                                fontSize = spx(d.type.of(ZadIdentity.Role.QURAN).size * 1.21f),
                                lineHeight = spx(d.type.of(ZadIdentity.Role.QURAN).line * 1.28f),
                                textAlign = TextAlign.Justify,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("mpage"),
                            )
                        }
                        // تذييل الورقة: رقم الصفحة في وردة في الوسط، واسم السورة في الهامش، وخط تقدّم تحته.
                        ZadPageFooter(ar(p0), p0 / 604f, head?.name ?: "", d, skin)
                    }
                }
            }
        }
    }
}

object Basmala { var text: String = "" }
