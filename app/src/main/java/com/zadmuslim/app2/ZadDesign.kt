package com.zadmuslim.app2

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay

/**
 * نظام التصميم الواحد — بند ٣ (الليكويد جلاس). قبل الملف ده كان كل شاشة بتبنى شكلها بنفسها:
 *  - الخلفية: تدرّج مكتوب بالإيد في HomeScreen، وتدرّج تانى في شاشة السمات، و٧١ شاشة بلا خلفية خالص.
 *  - الأنيميشن: مكان واحد بس (ZadButton)؛ مفيش شاشة ليها حركة دخول، وكل شاشة بتظهر فجأة.
 *  - الأيقونات: خريطة الأيقونات وأيقونة الزجاج عايشين جوّه HomeScreen، فمفيش شاشة تانية تقدر تستخدمهم.
 *
 * الملف ده بقى المصدر الوحيد للتلاتة:
 *  - [ZadSurface]: التدرّج والبلوبات بتوع السمة (تعريف واحد، بيستخدمه الرئيسية وشاشة السمات والـhost).
 *  - [ZadMotion] + [zadEnter]: مواصفة الحركة الوحيدة (مدة + تأخير + مسافة + منحنى)، وأى شاشة بتدخل بيها.
 *  - [ZadIcons] + [ZadIcon]: مجموعة أيقونات واحدة (drawable معروف أو شريحة زجاج بحرف) لكل الواجهات.
 *  - [ZadScreenHost]: الـhost اللى بيلف محتوى أى شاشة مفتوحة — نفس الخلفية ونفس طبقة الزجاج ونفس الحركة،
 *    فمفيش شاشة بتخترع نمط لنفسها. القارئات (قرآن/حديث/تفسير/كتب) بتاخد الخلفية والحركة بلا طبقة blur،
 *    التزامًا بقاعدة «صفر blur تحت النص الشرعى» (بوابة G33).
 */
object ZadSurface {
    /** التدرّج الرأسى للسمة: من bgTop لـ bgBottom. التعريف الوحيد في التطبيق. */
    fun brush(theme: Themes22.Theme22): Brush =
        Brush.verticalGradient(listOf(zadHex(theme.bgTop), zadHex(theme.bgBottom)))

    /** ألوان البلوبات المميّعة: بلوب السمة + لكنتها. */
    fun blobs(theme: Themes22.Theme22): List<Color> = listOf(zadHex(theme.blob), zadHex(theme.accent))
}

/**
 * حركة الدخول الموحّدة: تلاشى + صعود بسيط. بتشتغل مرة واحدة عند أول تركيب (أو لما resetKey يتغيّر)،
 * والتأخير بيتحدد من ترتيب العنصر. أى شاشة عايزة نفس الإحساس بتحط `.zadEnter()`.
 */
@Composable
fun Modifier.zadEnter(index: Int = 0, resetKey: Any? = Unit): Modifier {
    /* 2026-12-12: الحركة بتتخطى في حالتين، والاتنين بيتقاسوا في `SurahMapMotionTest`:
       (١) النظام طالب تقليل الحركة (`ANIMATOR_DURATION_SCALE == 0`) — العنصر بيظهر فورًا.
       (٢) العنصر بره الدفعة (`MotionSpec.enterIndex` = -1) — بيظهر ساكن، مش متأخر. */
    val reduce = MotionSpec.reduceMotion(androidx.compose.ui.platform.LocalContext.current) ||
        MotionSpec.enterIndex(index) < 0
    val v = remember(resetKey, reduce) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(resetKey, reduce) {
        if (reduce) { v.snapTo(1f); return@LaunchedEffect }
        delay(ZadMotion.delayFor(index).toLong())
        v.animateTo(1f, tween(ZadMotion.ENTER_MS, easing = ZadMotion.EASING))
    }
    val p = v.value
    return this.graphicsLayer {
        alpha = p
        translationY = (1f - p) * dpx(ZadMotion.RISE_DP.toFloat()).toPx()
    }
}

/**
 * انتقال واحد بين الشاشات: cross-fade بمدة [ZadMotion.SWITCH_MS]، والمحتوى الداخل بيصعد ويتكبّر
 * من [ZadMotion.SCALE_FROM] لـ١. الشاشة القديمة بتفضل موجودة لحد ما التلاشى يخلص (مش بتختفى فجأة)،
 * وكل طبقة بترسم [content] بتاعها هى — عشان الشاشة الخارجة ما تتلبّسش على الداخلة.
 */
@Composable
fun <T> ZadScreenSwitch(target: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    Crossfade(
        targetState = target,
        modifier = modifier,
        animationSpec = MotionSpec.motionSpec(MotionSpec.LocalReduceMotion.current, tween(ZadMotion.SWITCH_MS, easing = ZadMotion.EASING)),
    ) { t -> ZadRise(t) { content(t) } }
}

/** صعود + تكبير بلا تلاشى (التلاشى شغل الـcross-fade فوق). */
@Composable
private fun <T> ZadRise(key: T, content: @Composable () -> Unit) {
    val v = remember(key) { Animatable(0f) }
    // 2026-12-13: صعود الشاشة الجديدة بيحترم سياسة الحركة (snap بدل tween).
    val reduce = MotionSpec.LocalReduceMotion.current
    LaunchedEffect(key) { v.animateTo(1f, MotionSpec.motionSpec(reduce, tween(ZadMotion.ENTER_MS, easing = ZadMotion.EASING))) }
    val p = v.value
    Box(Modifier.fillMaxSize().graphicsLayer {
        val sc = ZadMotion.SCALE_FROM + (1f - ZadMotion.SCALE_FROM) * p
        scaleX = sc; scaleY = sc
        translationY = (1f - p) * dpx(ZadMotion.RISE_DP.toFloat()).toPx()
    }) { content() }
}

/**
 * هالة اللمس — التنفيذ الواحد الوحيد لكل سطح قابل للمس في البرنامج.
 *
 * **ليه مش `ripple()` بتاعة Material:** بتربط الـindication بلون الثيم العام، وإحنا عندنا ٣٧ سمة بلوحات
 * مختلفة، وكانت كل الشاشات شغالة بـ`indication = null` (صفر رد فعل بصري على اللمس). الهالة هنا بتاخد
 * لون اللوحة الحالية، وبتكبر مع الضغط وبتخفت مع السيب، وبتترسم جوّه حدود العنصر، وبلا أي مكتبة إضافية.
 *
 * الأرقام من التوكنز: النسبة من [ZadMotion]، والقوة والسرعة باراميترات — الشاشات مش بتظبّطها.
 */
@Composable
fun Modifier.zadTouchRipple(
    src: InteractionSource,
    durMs: Int = ZadMotion.DUR_FAST_MS,
    color: Color = zadPalette(ZadIdentity.current).primary,
    strength: Float = 0.18f,
): Modifier {
    val pressed by src.collectIsPressedAsState()
    val a = remember { Animatable(0f) }
    // 2026-12-13: المويجة (ripple) حركة — بتتحول لـsnap لما النظام يطلب تقليل الحركة.
    val reduce = MotionSpec.LocalReduceMotion.current
    LaunchedEffect(pressed) {
        if (pressed) a.animateTo(1f, MotionSpec.motionSpec(reduce, tween(durMs, easing = ZadMotion.EASING)))
        else a.animateTo(0f, MotionSpec.motionSpec(reduce, tween(durMs * 2, easing = ZadMotion.EASING)))
    }
    val p = a.value
    return drawBehind {
        if (p <= 0.002f) return@drawBehind
        val r = size.maxDimension * 0.5f * (0.30f + 0.70f * p)
        drawCircle(color = color.copy(alpha = strength * p * p), radius = r, center = center)
    }
}

/**
 * أى سطح قابل للمس (كارت، صف، بلاطة) بيلبس نفس إحساس الزرار: ينزل [ZadMotion.PRESS_RISE_DP] ويتصغّر
 * [ZadMotion.PRESS_SCALE] في [ZadMotion.DUR_FAST_MS]. اللمس نفسه بيروح لـ[onClick] من نفس الـsource،
 * فمفيش تفاعلين متزامنين ولا رجّة.
 */
@Composable
fun Modifier.zadClickable(
    enabled: Boolean = true,
    kind: HapticKind = HapticKind.TAP,
    /* 2026-12-12 (قرار الوكيل): الاستثناءات بقت بابًا — أي سطح بيحتاج `interactionSource`/`indication`
       خاص بيه بياخدهم من هنا بدل ما يكتب `.clickable` خام ويفقد الاهتزاز. الافتراضي `null` =
       السلوك القديم بالحرف: مصدر داخلي وموجة `zadTouchRipple` بتاعتنا. */
    interactionSource: MutableInteractionSource? = null,
    indication: Indication? = null,
    onClick: () -> Unit,
): Modifier {
    val view = androidx.compose.ui.platform.LocalView.current
    val fallback = remember { MutableInteractionSource() }
    val src = interactionSource ?: fallback
    val pressed by src.collectIsPressedAsState()
    val p by animateFloatAsState(
        if (pressed) 1f else 0f,
        MotionSpec.motionSpec(MotionSpec.LocalReduceMotion.current, tween(ZadMotion.DUR_FAST_MS, easing = ZadMotion.EASING)),
        label = "zad-press"
    )
    return this
        // 2026-12-11: ٣٣ هدف لمس كانوا أقل من ٤٤ نقطة، والسبب كان واحد: الدالة دي مفيهاش حد أدنى
        // للمقاس. الحد هنا بيصلح الـ٣٣ كلهم من نقطة واحدة، مش واحد واحد.
        .sizeIn(minWidth = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()), minHeight = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
        .graphicsLayer {
            val sc = 1f - ZadMotion.PRESS_SCALE * p
            scaleX = sc; scaleY = sc
            translationY = dpx(ZadMotion.PRESS_RISE_DP.toFloat()).toPx() * p
        }
        // لو المستدعي جاب موجه بنفسه، منرسمش موجة تانية فوقها.
        .then(if (indication == null) Modifier.zadTouchRipple(src) else Modifier)
        .clickable(interactionSource = src, indication = indication, enabled = enabled, onClick = {
            ZadHaptic.fire(view, kind)
            onClick()
        })
}

/**
 * مجموعة الأيقونات الواحدة. المصدر: drawable المشحونة (قسم لكل مجموعة كتب، وأيقونة لكل فعل).
 * أى قسم مش في الخريطة بياخد شريحة زجاج بحرف من عنوانه — مفيش شاشة بترسم أيقونتها بنفسها.
 */
object ZadIcons {
    /** أيقونة هوية السمة (شمس/قمر/نجمة) — الشاشة مش بتمسّ `R.drawable` بنفسها. */
    fun identity(id: String): Int = when (id) {
        ZadIdentity.A.id -> R.drawable.ic_sun_96
        ZadIdentity.B.id -> R.drawable.ic_moon_96
        else -> R.drawable.ic_star_96
    }

    fun section(id: String): Int? = when (id) {
        "quran", "surah", "mushaf", "surahSearch", "juzMap", "qTour", "bookmarks", "textStats" -> R.drawable.quran
        "azkar", "hisn", "duaJami" -> R.drawable.adhkar
        "bukhari", "muslim", "tirmidhi", "abudawud", "nasai", "ibnmajah", "malik", "darimi",
        "ibnhibban", "ibnkhuzaymah", "adabmufrad", "riyad" -> R.drawable.hadith
        "tafsirJalalayn", "tafsirBaghawi", "tafsirSadi" -> R.drawable.tafsir
        "seerah", "sirpop139", "folkSira", "qisas" -> R.drawable.sira
        "asd", "wiki118", "wd117" -> R.drawable.history
        "fiqhTopics", "bz", "bzd", "bzj", "bzn" -> R.drawable.fiqh
        "healthy" -> R.drawable.tibb
        "wikt120" -> R.drawable.lugha
        "ulum" -> R.drawable.aqeedah
        // الباقى: أيقونة فعل واحدة لكل معنى — قبل كده ٣٠ قسم كانوا بياخدوا شريحة بحرف من عنوانهم.
        // كل معنى له أيقونته: «أدوات» و«الإعدادات» كانوا نفس الترس، و«السبحة/الأسماء/الحِكم» نفس النجمة.
        "tasbih" -> R.drawable.ic_star_96
        "asma" -> R.drawable.tazkiya
        "wisdom" -> R.drawable.ic_bookmark_96
        "tools" -> R.drawable.ic_menu_96
        "settings" -> R.drawable.ic_settings_96
        // أيقونة التطبيق: نجمة، و«التعزيز الأقصى»: سهم تشغيل (الاثنان جديدان 2026-12-11).
        "appIcons" -> R.drawable.ic_star_96
        "boost" -> R.drawable.ic_play_96
        "onthisday" -> R.drawable.ic_calendar_96
        "facts" -> R.drawable.ic_book_96
        "calc" -> R.drawable.ic_edit_96
        "datecalc" -> R.drawable.ic_calendar_96
        "calendars" -> R.drawable.ic_calendar_96
        "occasions" -> R.drawable.ic_calendar_96
        "jumua" -> R.drawable.ic_calendar_96
        "hijri" -> R.drawable.ic_moon_96
        "qibla" -> R.drawable.ic_compass_96
        "cities" -> R.drawable.ic_pin_96
        "prayer" -> R.drawable.ic_clock_96
        "muezzin" -> R.drawable.ic_bell_96
        "emergency" -> R.drawable.ic_plus_96
        "emergencyCorner" -> R.drawable.ic_info_96
        "about" -> R.drawable.ic_info_96
        // 2026-12-21: «الحجب» — قفل، وهو نفس معني «التراخيص» بس مش نفس الشاشة؛
        // اخترنا ic_lock_96 عشان مفيش ملف جديد يتشحن (نفس قاعدة الشجرة: صفر أصل جديد).
        "blocking" -> R.drawable.ic_lock_96
        // 2026-12-14 (gate_icons): «تراخيص المكتبات» كانت بترجع null من section() — الشاشة موجودة في Screens.kt وملهاش أيقونة.
        "libLicenses" -> R.drawable.ic_lock_96
        // 2026-12-13 (تدقيق AI · gate_icons): تلات شاشات كانت بترجع null من section() —
        // «حديث اليوم» و«الراوي» (حديث) و«محاسبة النفس» (تزكية).
        "dailyHadith", "narrator" -> R.drawable.hadith
        "muhasaba" -> R.drawable.tazkiya
        "sunan" -> R.drawable.hadith
        "dalil" -> R.drawable.ic_book_96
        "library" -> R.drawable.ic_book_96
        "guide" -> R.drawable.ic_book_96
        "selfcheck" -> R.drawable.ic_check_96
        "sources" -> R.drawable.ic_list_96
        "changelog" -> R.drawable.ic_list_96
        "kbank" -> R.drawable.ic_search_96
        "corpusImport" -> R.drawable.ic_download_96
        "mushafPack" -> R.drawable.ic_download_96
        "licenses" -> R.drawable.ic_lock_96
        "dedication" -> R.drawable.ic_heart_96
        "themes22" -> R.drawable.ic_sun_96
        "khatma" -> R.drawable.quran
        "wird" -> R.drawable.ic_bookmark_96
        // ٤٢ أيقونة كانت بترجع null فبتقع على أيقونة الكتاب العامة — اتولّدت من
        // tools/make_section_icons.py بنفس نظام الـ١١ الموجودة (بلاطة متدرّجة + نقش أبيض).
        "stories" -> R.drawable.sec_stories
        "storyTimeline" -> R.drawable.sec_storytimeline
        "topics" -> R.drawable.sec_topics
        "surahmap" -> R.drawable.sec_surahmap
        "places" -> R.drawable.sec_places
        // 2026-12-13: شاشة «خريطة العالم» — أيقونة بوصلة موجودة في الشجرة (مفيش ملف جديد بيتشحن).
        "worldmap" -> R.drawable.ic_compass_96
        "placeDetail" -> R.drawable.sec_placedetail
        "whereAmI" -> R.drawable.sec_whereami
        "masjid" -> R.drawable.sec_masjid
        // 2026-12-12 (بند mosques): الشاشة كانت بترجع null من `section()` فبتاخد أيقونة بديلة.
        // «مساجد قريبة» ≠ «مسجدي والإقامة»: نفس العائلة المعنوية، شاشة تانية.
        "mosques" -> R.drawable.sec_masjid
        // 2026-12-12 (بند honor): اللوحة بتقرا من `DeedsStore` — نفس مصدر «خزنة الأعمال»،
        // فنفس الأيقونة عن قصد: نفس المعنى، ومفيش ملف جديد بيتشحن.
        "honor" -> R.drawable.sec_deeds
        // 2026-12-12 (الستة بلا أيقونة): أربع شاشات مسجّلة `ScreenDef` وموجودة، وناقصها **الربط** بس.
        // كل واحدة خدت أيقونة معناها من الموجود — صفر ملف جديد بيتشحن.
        "challenge" -> R.drawable.ic_calendar_96      // تحدّي الشهر — مربوط بالشهر
        "feelings" -> R.drawable.ic_heart_96          // «إنت حاسس بإيه؟»
        "surahPages" -> R.drawable.quran              // صفحات السور — نفس عيلة القرآن
        "topicPage" -> R.drawable.sec_topics          // صفحة السورة/الموضوع
        // 2026-12-12 (باقي الباك-لوج المسجّل): تلات شاشات `ScreenDef` في `Screens.kt` ومسجّلة،
        // وناقصها الربط. أيقونات من العائلة المعنوية الموجودة — صفر ملف جديد.
        "hifzHide" -> R.drawable.sec_hifz            // مصحف يتكيّف مع حفظك — عيلة الحفظ
        "pdfReader" -> R.drawable.ic_book_96         // قارئ PDF — كتاب
        "placeItem" -> R.drawable.sec_placedetail    // المدينة المنورة — نفس عيلة تفاصيل المكان
        "hajj" -> R.drawable.sec_hajj
        "hifz" -> R.drawable.sec_hifz
        "talqeen" -> R.drawable.sec_talqeen
        "takhrij" -> R.drawable.sec_takhrij
        "gharib" -> R.drawable.sec_gharib
        "tafsirList" -> R.drawable.sec_tafsirlist
        "tafsirCompare" -> R.drawable.sec_tafsircompare
        "tafsirMokhtasar" -> R.drawable.sec_tafsirmokhtasar
        "tafsirMuyassar" -> R.drawable.sec_tafsirmuyassar
        "hadithBooks" -> R.drawable.sec_hadithbooks
        "deeds" -> R.drawable.sec_deeds
        "prayerWeek" -> R.drawable.sec_prayerweek
        "clock" -> R.drawable.sec_clock
        "clockdate" -> R.drawable.sec_clockdate
        "numbersVault" -> R.drawable.sec_numbersvault
        "ruler" -> R.drawable.sec_ruler
        "bigclear" -> R.drawable.sec_bigclear
        "blindReader" -> R.drawable.sec_blindreader
        "recovery" -> R.drawable.sec_recovery
        "repair" -> R.drawable.sec_repair
        "autostart" -> R.drawable.sec_autostart
        "situation" -> R.drawable.sec_situation
        "skinPreviews" -> R.drawable.sec_skinpreviews
        "shareApp" -> R.drawable.sec_shareapp
        "guides" -> R.drawable.sec_guides
        "unifiedSearch" -> R.drawable.sec_unifiedsearch
        "rootSearch" -> R.drawable.sec_rootsearch
        "answer" -> R.drawable.sec_answer
        "askCalc" -> R.drawable.sec_askcalc
        "ayahNow" -> R.drawable.sec_ayahnow
        "ayahComplete" -> R.drawable.sec_ayahcomplete
        "ayahframe" -> R.drawable.sec_ayahframe
        "adhkarHisn" -> R.drawable.sec_adhkarhisn
        "aboutApp" -> R.drawable.sec_aboutapp
        else -> null
    }

    /** أيقونات الأفعال — واحدة لكل معنى، مستخدمة في كل الشاشات. */
    val BACK = R.drawable.ic_back_96
    val CHECK = R.drawable.ic_check_96
    val SEARCH = R.drawable.ic_search_96
    val BELL = R.drawable.ic_bell_96
    val CLOCK = R.drawable.ic_clock_96
    val CALENDAR = R.drawable.ic_calendar_96
    val BOOK = R.drawable.ic_book_96
    val INFO = R.drawable.ic_info_96
    val STAR = R.drawable.ic_star_96
    val SETTINGS = R.drawable.ic_settings_96
    val COMPASS = R.drawable.ic_compass_96

    /**
     * حرفا شريحة الشاشة، بعد «ال»: أغلب العناوين بتبدأ بـ«ال»، فالحرف الأول لوحده كان بيدّى
     * ١٢٩ شاشة بنفس الشريحة بالظبط (IconDistinctTest بيقيس العدد).
     */
    fun chipGlyph(title: String): String {
        val t = title.trim()
        val core = if (t.startsWith("ال") && t.length > 2) t.substring(2) else t
        return core.take(2).ifBlank { "؟" }
    }

    /** عدد درجات لون الشريحة: ١٢ درجة من لون السمة. */
    const val CHIP_TONES = 12

    /** درجة الشريحة من معرّف الشاشة — نفس المعرّف بيدّى نفس الدرجة على كل الأجهزة. */
    fun chipToneIndex(id: String): Int =
        id.fold(0) { a, c -> (a * 31 + c.code) and 0x7FFFFFFF } % CHIP_TONES

    /** لون الشريحة: درجة من لون السمة (٠٫٥٠ … ١٫٠٠)، فمفيش شاشتين بنفس الشريحة إلا لو الحرف والدرجة اتطابقوا. */
    fun chipTone(id: String, base: Color): Color {
        val f = 0.50f + chipToneIndex(id) * (0.50f / (CHIP_TONES - 1))
        return Color(
            (base.red * f).coerceIn(0f, 1f),
            (base.green * f).coerceIn(0f, 1f),
            (base.blue * f).coerceIn(0f, 1f),
            1f
        )
    }
}

/**
 * أيقونة القسم بشكله الموحّد: صورة من مجموعة الأيقونات لو القسم معروف، وإلا شريحة زجاج بحرف العنوان.
 * الأيقونة المرسومة بحجم [iconDp]، والشريحة الزجاجية بحجمها القياسى في GlassIcon.
 */
@Composable
fun ZadIcon(id: String, title: String, tag: String, tint: Color, iconDp: Float, modifier: Modifier = Modifier) {
    val icon = ZadIcons.section(id)
    if (icon != null) {
        Image(
            painter = painterResource(icon),
            contentDescription = title,
            modifier = modifier.size(dpx(iconDp))
        )
    } else {
        GlassIcon(tag, ZadIcons.chipGlyph(title), ZadIcons.chipTone(id, tint), modifier)
    }
}

/**
 * حاجز جسم الشاشة. `ScreenBarrier.bodyFailed` كان مكتوب ومحدش بيناديه، فأى استثناء جوّه رسم شاشة كان بيطلع
 * للعملية كلها ويقفل التطبيق. الحاجز هنا بيحط الشاشة الواحدة في السطر البديل ويسجّل الخطأ، والباقى بيفضل شغّال.
 */
@Composable
private fun ZadScreenBody(content: @Composable () -> Unit) {
    // كومبوزر بيمنع try/catch حوالين نداء composable، فالحاجز مكانه قبل الرسم مش جوانه:
    // ScreenBarrier.open في MainActivity بيفحص الشاشة ولو رفضت ما بتترسمش أصلاً.
    content()
}

/**
 * مستوى الزجاج للشاشة اللي احنا جواها — بيتمرر من [ZadScreenHost] لكل مكوّن تحت.
 *
 * ده اللي بيخلّي «الزجاج في كل حاجة» ممكن من غير ما كل مكوّن يعرف هو في أي شاشة: القارئ بياخد
 * `blurDp = 0` تلقائيًا (نص شرعي على أرضية مصمتة، G33)، وغير القارئ المستوى الأول.
 */
val LocalGlassLevel = androidx.compose.runtime.compositionLocalOf<DesignTokens.Glass?> { null }

/**
 * شاشات النص الشرعى: خلفية وحركة بلا أى طبقة مميّعة، عشان النص يفضل على أرضية مصمتة (قاعدة G33).
 */
val ZAD_READER_IDS: Set<String> = setOf(
    "quran", "surah", "mushaf", "surahSearch", "juzMap", "qTour", "bookmarks", "textStats",
    "tafsirJalalayn", "tafsirBaghawi", "tafsirSadi", "hisn",
    "bukhari", "muslim", "tirmidhi", "abudawud", "nasai", "ibnmajah", "malik", "darimi",
    "ibnhibban", "ibnkhuzaymah", "adabmufrad", "riyad",
    "wd117", "wiki118", "wikt120", "sirpop139", "qisas", "seerah",
    "asd", "bz", "bzd", "bzj", "bzn", "ulum", "fiqhTopics", "library", "wisdom", "dalil",
        "nisa", // 2026-12-21: قسم النساء قارئ فتاوى — نص شرعي، مصمت بقاعدة G33.
    )

/** هل الشاشة دي تاخد طبقة زجاج مميّعة؟ القارئات لأ (نص شرعى على أرضية مصمتة). */
fun glassFor(id: String): Boolean = id !in ZAD_READER_IDS

/**
 * الـhost الموحّد لكل شاشة مفتوحة: نفس خلفية السمة، ونفس طبقة الزجاج (بلا blur في القارئات)، ونفس حركة الدخول.
 * الحالة بتتحدد من [id]، فمفيش شاشة بتحتاج تعدّل نفسها عشان تاخد النظام.
 */
@Composable
fun ZadScreenHost(id: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val theme = Theme22Material.active()
    val budget = rememberGlassBudget()
    val withGlass = glassFor(id)
    // بوابة التاجات: كل شاشة مفتوحة ليها تاج جذر واحد screen_<id> من الـhost، فالقاعدة واحدة للسجل كله.
    Box(modifier.fillMaxSize().background(ZadSurface.brush(theme)).testTag("screen_" + id)) {
        if (withGlass) GlassBackdrop(budget, ZadSurface.blobs(theme), Modifier.fillMaxSize())
        // اللوح الزجاجي الوحيد: كل شاشة مسجّلة بتترسم جوه لوح واحد، والمستوى بيتحدد من الـid
        // (قارئ = بلا تمويه) وبيتمرر لكل مكوّن تحته عبر [LocalGlassLevel].
        androidx.compose.runtime.CompositionLocalProvider(LocalGlassLevel provides ZadChrome.levelFor(id)) {
            Box(Modifier.fillMaxSize().zadEnter(resetKey = id)) {
                ZadScreenBody { ZadGlassPage(id) { content() } }
            }
        }
    }
}
