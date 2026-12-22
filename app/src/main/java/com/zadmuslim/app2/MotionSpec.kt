/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.alpha

/**
 * جدول الانتقالات — المكان الوحيد اللي بيقول إيه الانتقالات الموجودة وإيه سقف زمن الإطار لكل واحد.
 *
 * **ليه ملف تاني غير [ZadMotion]:** [ZadMotion] فيه الأرقام (مدتين ومنحنى ومسافات). الملف ده فيه
 * **الأنواع**: كل انتقال اسمه إيه، بيستخدم أنهي مواصفة، وسقفه كام. البوابة G99 بتقرا [ALL] من هنا
 * وبتطلب لكل اسم قياس في `RESULTS/motion.json` تحت سقفه — فمفيش انتقال جديد من غير قياس.
 *
 * **الحد:** [FRAME_BUDGET_MS] = ١٦٫٦٧ms = إطار واحد على ٦٠Hz. نفس السقف لكل الانتقالات، والفرق بينهم
 * في المواصفة مش في الحد. أي انتقال p95 فوق السقف = البوابة حمرا، ومكتوب فيها اسمه ورقمه.
 */
object MotionSpec {

    /** إطار واحد على ٦٠Hz. أي انتقال p95 فوق الرقم ده = تقطيع مرئي. */
    const val FRAME_BUDGET_MS = 16.67

    /** سقف الإطارات الساقطة من كل انتقال: صفر. إطار واحد ساقط = البوابة حمرا. */
    const val DROPPED_MAX = 0

    /** كل انتقال معلن، بسقفه وبوصفه. البوابة بتقرا [ALL] — إضافة انتقال هنا بتطلب قياس. */
    enum class T(val id: String, val budgetMs: Double, val ar: String) {
        SCREEN("screen", FRAME_BUDGET_MS, "شاشة → شاشة"),
        SHARED("shared", FRAME_BUDGET_MS, "عنصر مشترك بين شاشتين"),
        MUSHAF("mushaf", FRAME_BUDGET_MS, "قلب صفحة المصحف"),
        ENTER("enter", FRAME_BUDGET_MS, "دخول عناصر الشاشة"),
        PRESS("press", FRAME_BUDGET_MS, "رد فعل اللمس"),
        STATE("state", FRAME_BUDGET_MS, "حالات: مضغوط/معطل/محمّل"),
        BACK("back", FRAME_BUDGET_MS, "الرجوع التنبؤي"),
    }

    val ALL: List<T> = T.values().toList()

    /**
     * نابض الدخول: بلا مدة مكتوبة (النابض بيتحدد بالصلابة والتخميد)، فمش بنضيف مدة تالتة للمواصفة.
     * التخميد ٠٫٨٦ بيدي استقرار سريع بلا ارتداد مرئي، والصلابة متوسطة-منخفضة عشان الإحساس يبقى هادي.
     */
    fun enterSpring(): SpringSpec<Float> =
        spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)

    /**
     * نفس نابض الدخول لكن بنوع الإزاحة اللي `slideInHorizontally` بيطلبه.
     * `slideInHorizontally` بياخد `FiniteAnimationSpec<IntOffset>` مش `<Float>`، فالنابض بيتكرر بنوعه هنا
     * بدل ما نمرّر `tween` ثابت ونخسر الإحساس.
     */
    fun enterOffsetSpring(): FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)

    /** نابض الرجوع: أسرع شوية، لأن الرجوع لازم يبان فوري. */
    fun backSpring(): SpringSpec<Float> =
        spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)

    /** اتجاه قلب المصحف: لقدام ولا لورا. */
    enum class Dir { FORWARD, BACKWARD }

    /**
     * أقصى عدد عناصر بتتحرّك في الدفعة الواحدة (2026-12-12). اللي بعدهم بيظهر ساكن.
     * السبب: ٤٦ كارت بأنيميشن في نفس اللحظة = تقطيع على أي جهاز ضعيف.
     */
    const val ENTER_BATCH = 8

    /** ترتيب الحركة لعنصر: رقمه جوه الدفعة، أو `-1` يعني **بلا حركة** (بره الدفعة). */
    fun enterIndex(index: Int): Int = if (index in 0 until ENTER_BATCH) index else -1

    /**
     * «تقليل الحركة» من إعدادات النظام: `ANIMATOR_DURATION_SCALE == 0` (المطور/إمكانية الوصول).
     * **دي مش اختيارية** — ناس كتير بتقفلها، والحركة عندهم بتبقى دوخة.
     * الافتراضي عند الفشل `false` (حركة شغالة) لأن غياب القراءة مش دليل على إن المستخدم قفلها.
     */
    /**
     * 2026-12-13: سياسة الحركة بقت **CompositionLocal** — أي موديفاير حركة بيقراها من هنا، مش من
     * الإعداد مباشرة. السبب: `reduceMotion` كانت مستخدمة في ٤ مواضع بس من ٢٢، والباقي (١٨) كان
     * بيتجاهل إعداد المستخدم — يعني «تقليل الحركة» كان مكتوب في مواصفة مش مفعّل في التطبيق.
     * القيمة الافتراضية `false` (حركة شغالة): غياب المزوّد مش دليل إن المستخدم قفلها.
     */
    val LocalReduceMotion = androidx.compose.runtime.compositionLocalOf { false }

    /** `snap()` لما النظام يطلب تقليل الحركة، و[spec] غير كده — سطر واحد لكل موضع حركة. */
    // 2026-12-13 (إصلاح ترجمة): Crossfade وanimateFloatAsState بيطلبوا FiniteAnimationSpec<T>،
    // والرجوع AnimationSpec<T> كان بيرفض عند نقطة الاستخدام (ZadDesign.kt:89). كل الـ18 مستدعي
    // بيمرّروا tween() أو backSpring() — الاتنين FiniteAnimationSpec — فالتضييق مش كاسر.
    fun <T> motionSpec(reduce: Boolean, spec: androidx.compose.animation.core.FiniteAnimationSpec<T>):
        androidx.compose.animation.core.FiniteAnimationSpec<T> =
        if (reduce) androidx.compose.animation.core.snap() else spec

    /** نفس الفكرة لانتقالات الدخول/الخروج: `None` لما الحركة مقفولة. */
    fun motionEnter(reduce: Boolean, t: androidx.compose.animation.EnterTransition) =
        if (reduce) androidx.compose.animation.EnterTransition.None else t

    fun motionExit(reduce: Boolean, t: androidx.compose.animation.ExitTransition) =
        if (reduce) androidx.compose.animation.ExitTransition.None else t

    fun reduceMotion(context: android.content.Context): Boolean = Guard.safe("motion-reduce", false) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }

    /**
     * 2026-12-22 (عيب مقاس): كل مستدعى كان بينادى [reduceMotion] **جوه التركيب**، فكل frame
     * بيعمل قراءة `Settings.Global` — نداء نظام لكل frame على مدار عمر الشاشة. ده تمنه على
     * جهاز المستخدم (بطارية/سلاسة) مش على التست بس.
     *
     * النسخة دى بتقرا **مرة واحدة** وبعدين بتتحدّث لما الإعداد يتغيّر فعلًا: `ContentObserver`
     * مسجّل على `ANIMATOR_DURATION_SCALE`، وبيتشال لما الشاشة تسيب التركيب. **مفيش تجميد**:
     * لو المستخدم شال «تقليل الحركة» أثناء التشغيل، القيمة بتتغيّر في نفس اللحظة.
     */
    @androidx.compose.runtime.Composable
    fun rememberReduceMotion(): Boolean {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val state = androidx.compose.runtime.remember(ctx) { androidx.compose.runtime.mutableStateOf(reduceMotion(ctx)) }
        androidx.compose.runtime.DisposableEffect(ctx) {
            val cr = ctx.contentResolver
            val obs = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    state.value = reduceMotion(ctx)
                }
            }
            Guard.safe("motion-observe", Unit) {
                cr.registerContentObserver(
                    android.provider.Settings.Global.getUriFor(android.provider.Settings.Global.ANIMATOR_DURATION_SCALE),
                    false,
                    obs,
                )
            }
            onDispose { Guard.safe("motion-unobserve", Unit) { cr.unregisterContentObserver(obs) } }
        }
        return state.value
    }
}

/**
 * انتقال الشاشات بإحساس اتجاه: الجديدة تزحف من ناحية حركة المستخدم، والقديمة تخرج للجهة التانية
 * وتتلاشى. الاتجاه معكوس في RTL لأن القراءة من اليمين للشمال.
 *
 * [ZadScreenSwitch] (cross-fade) فضل مكانه في المسار الحالي؛ ده المسار الجديد للشاشات اللي تعرف
 * اتجاهها (الشاشة اللي جاية من بلاطة أو من قائمة).
 *
 * 2026-12-11: الـ`content` بقى بياخد `AnimatedContentScope` — عشان المحتوى يقدر يستخدم
 * [ZadSharedBounds] (محتاج `AnimatedVisibilityScope` من نفس الـAnimatedContent). أول مستهلك:
 * `AyahNowScreen` — كارت الآية عنصر مشترك بين حالتي الحالة المزاجية.
 */
@Composable
fun <S> ZadDirectedSwitch(
    target: S,
    forward: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedContentScope.(S) -> Unit,
) {
    val sign = if (forward) 1 else -1
    val reduce = MotionSpec.LocalReduceMotion.current
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        transitionSpec = {
            // 2026-12-13: انتقال الشاشات حركة — لما النظام يطلب تقليلها، الدخول والخروج بيبقوا None.
            if (reduce) {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            } else {
                (slideInHorizontally(MotionSpec.enterOffsetSpring()) { it / 6 * sign } +
                    fadeIn(tween(ZadMotion.DUR_SLOW_MS)))
                    .togetherWith(
                        slideOutHorizontally(tween(ZadMotion.DUR_FAST_MS)) { -it / 6 * sign } +
                            fadeOut(tween(ZadMotion.DUR_FAST_MS))
                    )
            }
        },
        label = "zad-directed-switch",
    ) { t -> content(t) }
}

/**
 * العنصر المشترك بين شاشتين (بلاطة → شاشة، بطاقة → تفاصيل): نطاقه بيتحوّل بدل ما يختفي ويظهر.
 *
 * لازم يتلف في `SharedTransitionLayout` (في `App()`)، والطرفين بيلبسوا نفس الـ[key]، وكل طرف بيبعت
 * الـ[visibilityScope] بتاعه (من `AnimatedContent`/`AnimatedVisibility`) عشان النطاق يعرف يشتغل.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.ZadSharedBounds(
    key: String,
    visibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibilityScope,
        )
    ) { content() }
}

/** قلب صفحة المصحف: الصفحة الجديدة تزحف من ناحية القلب وتظهر، والقديمة تخرج للجهة التانية. */
@Composable
fun ZadMushafPage(
    page: Int,
    dir: MotionSpec.Dir,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    val sign = if (dir == MotionSpec.Dir.FORWARD) 1 else -1
    val reduce = MotionSpec.LocalReduceMotion.current
    AnimatedContent(
        targetState = page,
        modifier = modifier,
        transitionSpec = {
            // 2026-12-13: تقليب صفحة المصحف حركة — `None` لما النظام يطلب تقليل الحركة.
            if (reduce) {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            } else {
                (slideInHorizontally(MotionSpec.enterOffsetSpring()) { it * sign } +
                    fadeIn(tween(ZadMotion.DUR_FAST_MS)))
                    .togetherWith(
                        slideOutHorizontally(tween(ZadMotion.DUR_SLOW_MS)) { -it * sign } +
                            fadeOut(tween(ZadMotion.DUR_FAST_MS))
                    )
            }
        },
        label = "zad-mushaf-page",
    ) { p -> content(p) }
}

/**
 * حالات العنصر التفاعلي: معطّل / محمّل — على نفس الطبقة وبلا حركة لا نهائية.
 *
 * المعطّل بيخفّ للـ٤٦٪، والمحمّل بيحط مؤشر على الطبقة العليا بس (مش بيغيّر مقاس العنصر، فمفيش إعادة
 * تخطيط أثناء التحميل). المضغوط شغل [zadClickable] نفسه (نزول + تصغير)، مش طبقة تانية.
 */
@Composable
fun ZadStateLayer(
    enabled: Boolean,
    loading: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier) {
        Box(Modifier.alpha(if (enabled) 1f else 0.46f)) { content() }
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize(0.28f),
                    strokeWidth = dpx(ZadIdentity.space(0)),
                    color = zadPalette(ZadIdentity.current).primary,
                )
            }
        }
    }
}

/**
 * الرجوع التنبؤي: نسبة تقدّم ٠..١ بتتحرك بنفس سحب المستخدم من حرف الشاشة.
 *
 * الشاشة بتحرّك بيها الانتقال (إزاحة/تلاشى)، ولما السحب يخلص بترجع ١. الرجوع العادي (زر) بيوصل ١
 * فورًا عبر [complete]. مفيش أنيميشن لا نهائي: النابض بيستقر.
 */
class BackProgress internal constructor(
    private val a: Animatable<Float, AnimationVector1D>,
    /** سياسة الحركة وقت الإنشاء — الافتراضي لأي complete/cancel، فمفيش مكان ينسى يمرّرها. */
    val reduce: Boolean = false,
) {
    val value: Float get() = a.value

    /** السحب بيمشي بالنسبة اللي المستخدم سحبها — بلا نابض، عشان الصباع هو اللي بيقود. */
    suspend fun drag(fraction: Float) = a.snapTo(fraction.coerceIn(0f, 1f))

    /** السحب خلص (اتقفل الشاشة): النابض بيكمّل لـ١ — و`snap` لما النظام يطلب تقليل الحركة. */
    suspend fun complete(reduce: Boolean = this.reduce) = a.animateTo(1f, MotionSpec.motionSpec(reduce, MotionSpec.backSpring()))

    /** المستخدم ساب السحب (رجع): النابض بيرجع لـ٠ (نفس سياسة الحركة). */
    suspend fun cancel(reduce: Boolean = this.reduce) = a.animateTo(0f, MotionSpec.motionSpec(reduce, MotionSpec.backSpring()))
}

@Composable
fun rememberBackProgress(): BackProgress {
    // 2026-12-13: النابض بتاع الرجوع بياخد السياسة هنا — كل مستدعي بيتصرف عليها تلقائيًا.
    // 2026-12-13 (إصلاح ترجمة): الدالة top-level وLocalReduceMotion عضو في object MotionSpec ⇒ لازم التأهيل.
    val reduce = MotionSpec.LocalReduceMotion.current
    val a = remember { Animatable(0f) }
    return remember(a, reduce) { BackProgress(a, reduce) }
}
