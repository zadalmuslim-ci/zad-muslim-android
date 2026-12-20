/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

/**
 * الهوية البصرية — اتجاهان (أ و ب) من نظام واحد، لا نظامان.
 *
 * المشكلة اللي الملف ده بيحلها: قبل كده كل شاشة كانت بتاخد أرقامها بنفسها (خط من `typography` الافتراضي،
 * لون من `colorScheme`، استدارة من `theme.cardRadiusDp`، مسافة من `Pad`)، فمفيش «هوية» — فيه شاشات.
 * صاحب التطبيق شاف ده وقال «مش ده اللي أنا طلبته». الحل مش باتش على شاشة، الحل إن الشاشات تقرا من مكان واحد.
 *
 * الطبقات، من تحت لفوق:
 *  ١. [DesignTokens] — الأرقام الخام: سلّم الخطوط، سلّم المسافات، الأيقونات، الحركة، الكارت. مفيش رقم هنا.
 *  ٢. [Direction] — قرار واحد لكل اتجاه: أي سلّم خطوط، أي إيقاع حركة، أي مقاس أيقونة، وأي عتبة تباين.
 *  ٣. [roles] — أدوار الألوان للـ٢٢ سمة × الاتجاه: سطح، سطح مرفوع، حبر، حبر باهت، رئيسي، حدود.
 *     كل دور **محسوب ومقيس** من حقول السمة نفسها، مش مختار بالإيد لسمة بعينه.
 *  ٤. الشاشات (HomeScreen / SettingsV2 / ReadersV2 / LibraryV2 / OiLib) بتقرا من [current] بس.
 *
 * الاتجاهان مختلفان في المزاج مش في التفاصيل:
 *  - أ «ورق»: ورق دافئ هادي. خط بارتفاع سطر واسع (١٫٥–١٫٦)، كارت مصمت بحد شعرة، استدارة صغيرة،
 *    حبر عند ٧:١، حركة بطيئة ناعمة (٣٢٠ms وصعود ١٠dp بلا تصغير)، صفوف بفواصل مش بلاطات.
 *  - ب «عمق»: عمق حديث بتباين عالي. خط بارتفاع سطر ضيق (١٫٢–١٫٣)، كارت مرفوع بلمعة علوية، استدارة كبيرة،
 *    حبر عند ١٠:١، حركة سريعة (٢٢٠ms وصعود ١٦dp وتصغير ٦٪)، بلاطات في شبكة.
 *
 * كل عتبة تباين هنا مقيسة على السمات الـ٢٢ في `ZadIdentityTest`، وأسوأ رقم مطبوع في التقرير.
 */
object ZadIdentity {

    /** أدوار النص السبعة. الترتيب هو ترتيب السلّم في [DesignTokens.TYPE_A] و[TYPE_B]، والتست بيقيس الترتيب. */
    enum class Role { CAPTION, LABEL, BODY, TITLE, HEADLINE, DISPLAY, QURAN }

    /** درجة واحدة في سلّم الخطوط: الحجم، ارتفاع السطر، الوزن. */
    class Step(val size: Float, val line: Float, val weight: Int) {
        /** نسبة ارتفاع السطر للحجم — الرقم اللي بيفرّق «ورق» عن «عمق» من أول نظرة. */
        val leading: Float get() = line / size
    }

    class TypeScale(val steps: List<Step>) {
        init {
            require(steps.size == Role.values().size) { "the type scale must have one step per role" }
        }
        fun of(r: Role): Step = steps[r.ordinal]

        /** سقف تكبير النظام لهذا الدور. الرقم في [DesignTokens.TYPE_SCALE_CAP] مش هنا. */
        fun capOf(r: Role): Float =
            DesignTokens.TYPE_SCALE_CAP.getOrElse(r.ordinal) { 1f }
    }

    private fun scale(sizes: FloatArray, weights: IntArray): TypeScale {
        require(sizes.size % 2 == 0) { "type scale must be size/line pairs" }
        val out = ArrayList<Step>(sizes.size / 2)
        var i = 0
        while (i < sizes.size) {
            out.add(Step(sizes[i], sizes[i + 1], weights.getOrElse(i / 2) { 400 }))
            i += 2
        }
        return TypeScale(out)
    }

    /**
     * اتجاه واحد. كل حقل هنا مقروء في الشاشات؛ حقل مش مقروء عيب مش زينة (نفس قاعدة DesignTokens).
     */
    class Direction(
        val id: String,
        val name: String,
        val note: String,
        val type: TypeScale,
        val pressMs: Int,
        val enterMs: Int,
        val switchMs: Int,
        val staggerMs: Int,
        val riseDp: Float,
        val scaleFrom: Float,
        val iconInlineDp: Float,
        val iconRowDp: Float,
        val iconTileDp: Float,
        val iconHeroDp: Float,
        val radiusCapDp: Int,
        val borderDp: Float,
        val specularAlpha: Float,
        val cardPadDp: Float,
        val inkMin: Double,
        val mutedCap: Float,
        /** التباين اللي الحبر الباهت بيستهدفه. أ عند الحد القانونى، ب أعلى بكتير — وده فرق مزاج مقيس. */
        val mutedTarget: Double,
        val borderAlpha: Float,
        val raiseMix: Float,
        val rowPadDp: Float,
        val sectionGapDp: Float,
        /** بلاطات في شبكة بدل صفوف. */
        val grid: Boolean,
        /** زاوية قوس من فوق (ج): استدارة علوية أكبر من السفلية، بلا أي زخرفة مرسومة. */
        val arch: Boolean,
    ) {
        /** هل الكارت مصمت (ورق) ولا مرفوع بلمعة (عمق)؟ */
        val paper: Boolean get() = specularAlpha <= 0f
    }

    /** أ «ورق». */
    val A: Direction = Direction(
        id = "A",
        name = "ورق",
        note = "ورق دافئ هادي: ارتفاع سطر واسع، كارت مصمت بحد شعرة، حركة بطيئة ناعمة، صفوف بفواصل.",
        type = scale(DesignTokens.TYPE_A, DesignTokens.TYPE_WEIGHT_A),
        pressMs = DesignTokens.PRESS_A_MS,
        enterMs = DesignTokens.ENTER_A_MS,
        switchMs = DesignTokens.SWITCH_A_MS,
        staggerMs = DesignTokens.STAGGER_A_MS,
        riseDp = DesignTokens.RISE_A_DP,
        scaleFrom = DesignTokens.SCALE_A_FROM,
        iconInlineDp = DesignTokens.ICON_A[0],
        iconRowDp = DesignTokens.ICON_A[1],
        iconTileDp = DesignTokens.ICON_A[2],
        iconHeroDp = DesignTokens.ICON_A[3],
        radiusCapDp = DesignTokens.RADIUS_CAP_A,
        borderDp = DesignTokens.BORDER_A_DP,
        specularAlpha = DesignTokens.SPECULAR_A_ALPHA,
        cardPadDp = DesignTokens.CARD_PAD_A_DP,
        inkMin = DesignTokens.INK_MIN_A.toDouble(),
        mutedCap = DesignTokens.MUTED_CAP_A,
        mutedTarget = DesignTokens.MUTED_TARGET_A.toDouble(),
        borderAlpha = DesignTokens.BORDER_ALPHA_A,
        raiseMix = DesignTokens.RAISE_A_MIX,
        rowPadDp = DesignTokens.ROW_PAD_A_DP,
        sectionGapDp = DesignTokens.SECTION_GAP_A_DP,
        grid = false,
        arch = false,
    )

    /** ب «عمق». */
    val B: Direction = Direction(
        id = "B",
        name = "عمق",
        note = "عمق حديث: ارتفاع سطر ضيق، كارت مرفوع بلمعة علوية، تباين أعلى، حركة أسرع، بلاطات في شبكة.",
        type = scale(DesignTokens.TYPE_B, DesignTokens.TYPE_WEIGHT_B),
        pressMs = DesignTokens.PRESS_B_MS,
        enterMs = DesignTokens.ENTER_B_MS,
        switchMs = DesignTokens.SWITCH_B_MS,
        staggerMs = DesignTokens.STAGGER_B_MS,
        riseDp = DesignTokens.RISE_B_DP,
        scaleFrom = DesignTokens.SCALE_B_FROM,
        iconInlineDp = DesignTokens.ICON_B[0],
        iconRowDp = DesignTokens.ICON_B[1],
        iconTileDp = DesignTokens.ICON_B[2],
        iconHeroDp = DesignTokens.ICON_B[3],
        radiusCapDp = DesignTokens.RADIUS_CAP_B,
        borderDp = DesignTokens.BORDER_B_DP,
        specularAlpha = DesignTokens.SPECULAR_B_ALPHA,
        cardPadDp = DesignTokens.CARD_PAD_B_DP,
        inkMin = DesignTokens.INK_MIN_B.toDouble(),
        mutedCap = DesignTokens.MUTED_CAP_B,
        mutedTarget = DesignTokens.MUTED_TARGET_B.toDouble(),
        borderAlpha = DesignTokens.BORDER_ALPHA_B,
        raiseMix = DesignTokens.RAISE_B_MIX,
        rowPadDp = DesignTokens.ROW_PAD_B_DP,
        sectionGapDp = DesignTokens.SECTION_GAP_B_DP,
        grid = true,
        arch = false,
    )

    /**
     * ج «قوس» — الاتجاه الثالث اللي أقترحه أنا (مش من صاحب التطبيق).
     * الفكرة: أقرب اتجاه لروح آيفون في **الانضباط** (شبكة بلاطات، صفوف موحّدة) مع لمسة إسلامية واحدة
     * غير مرسومة: زاوية الكارت العلوية بتبقى ضعف السفلية، فالصفوف والبلاطات بيبان لها «قوس» من فوق
     * من غير أي زخرفة أو صورة. الحبر الباهت أقوى من «ورق» (٥٫٥:١ بدل ٤٫٥) وأهدأ من «عمق» (٧).
     * ليه أقترحه: «أ» و«ب» بيتنافسوا على نفس المحور (هادي/حاد). «ج» بيضيف محور تالت — شكل هندسي
     * عربي في نفس الوقت اللي هو فيه شبكة حديثة — وده اللي يخلي الشاشة تبان «زاد» مش «آيفون مترجم».
     */
    val C: Direction = Direction(
        id = "C",
        name = "قوس",
        note = "قوس إسلامي هادي: زاوية علوية بضعف السفلية، شبكة بلاطات، حبر باهت أقوى من «ورق».",
        type = scale(DesignTokens.TYPE_C, DesignTokens.TYPE_WEIGHT_C),
        pressMs = DesignTokens.PRESS_C_MS,
        enterMs = DesignTokens.ENTER_C_MS,
        switchMs = DesignTokens.SWITCH_C_MS,
        staggerMs = DesignTokens.STAGGER_C_MS,
        riseDp = DesignTokens.RISE_C_DP,
        scaleFrom = DesignTokens.SCALE_C_FROM,
        iconInlineDp = DesignTokens.ICON_C[0],
        iconRowDp = DesignTokens.ICON_C[1],
        iconTileDp = DesignTokens.ICON_C[2],
        iconHeroDp = DesignTokens.ICON_C[3],
        radiusCapDp = DesignTokens.RADIUS_CAP_C,
        borderDp = DesignTokens.BORDER_C_DP,
        specularAlpha = DesignTokens.SPECULAR_C_ALPHA,
        cardPadDp = DesignTokens.CARD_PAD_C_DP,
        inkMin = DesignTokens.INK_MIN_C.toDouble(),
        mutedCap = DesignTokens.MUTED_CAP_C,
        mutedTarget = DesignTokens.MUTED_TARGET_C.toDouble(),
        borderAlpha = DesignTokens.BORDER_ALPHA_C,
        raiseMix = DesignTokens.RAISE_C_MIX,
        rowPadDp = DesignTokens.ROW_PAD_C_DP,
        sectionGapDp = DesignTokens.SECTION_GAP_C_DP,
        grid = true,
        arch = true,
    )

    val ALL: List<Direction> = listOf(A, B, C)

    fun byId(id: String): Direction = ALL.firstOrNull { it.id == id } ?: A

    // ------------------------------------------------------------------ الاختيار

    /**
     * الاتجاه المختار. في الذاكرة كحالة، ومحفوظ في المخزن المشفّر زى السمة. القراءة الأولى بتحمّل المحفوظ،
     * فمفيش داعي لأي نداء في MainActivity (يعني مفيش باتش على ملف البداية).
     */
    private val picked = mutableStateOf(A.id)
    private var loaded = false
    /** سبب عدم قراءة الاتجاه المحفوظ، أو `null`. الشاشة بتعرضه بدل ما الاتجاه يتغيّر من نفسه. */
    @Volatile var fault: String? = null
        private set

    private fun load() {
        loaded = true
        if (!CryptoStore.ready) return
        // 2026-12-14 (فقدان بيانات): القراءة بترجّع `null` في حالتين — «مفيش اتجاه محفوظ» و«البلوب مش بيفكّ».
        // الفرق بيتقاس بعدّاد الفكّ: لو العدّاد زاد، المحفوظ موجود ومش مقروء — وده لازم يتقال.
        val faultsBefore = CryptoFault.count
        val saved = try {
            CryptoStore.read("uiDir")?.let { String(it) }
        } catch (e: Throwable) {
            // اتجاه الواجهة المحفوظ مش مقروء ⇒ بترجع للافتراضي. السبب مسجّل عشان ما يبانش «المستخدم غيّر رأيه».
            ErrLog.log("IDENTITY", "saved uiDir unreadable: " + e.javaClass.simpleName)
            fault = ReadFail.fail("identity.dir", "uiDir", e.javaClass.simpleName)
            null
        }
        if (saved == null && CryptoFault.count > faultsBefore) {
            fault = ReadFail.fail("identity.dir", "uiDir", "البلوب موجود ومش بيفكّ: " + (CryptoFault.last ?: ""))
        }
        // SAFE-MAIN: load() بتتنادى من الـgetter جوه التركيب (composition) — على الـmain
        if (saved != null && ALL.any { it.id == saved }) picked.value = saved
    }

    val current: Direction
        get() {
            if (!loaded) load()
            return byId(picked.value)
        }

    fun select(id: String): Boolean {
        if (ALL.none { it.id == id }) return false
        // SAFE-MAIN: select() من شاشة الإعدادات على الـmain
        picked.value = id
        loaded = true
        // الحفظ على القرص اختيارى: لو المخزن المشفّر لسه ما اتهيّأش (بداية العملية، أو تست)،
        // الاختيار بيفضل شغّال في الذاكرة ومش بيرمي.
        if (!CryptoStore.ready) return true   // المخزن لسه ما اتهيّأش: الاختيار في الذاكرة، مش وعد بحفظ
        val saved = runCatching { CryptoStore.write("uiDir", id.toByteArray()) }
            .getOrElse { ErrLog.log("STATE", "uiDir write rejected: " + (it.message ?: it.javaClass.simpleName)); false }
        if (!saved) WriteFaults.fail("ui-dir")
        return saved
    }

    // ------------------------------------------------------------------ أدوار الألوان

    /**
     * الأدوار الستة لسمة واحدة في اتجاه واحد، بصيغة hex، ومعاها التباين المقيس لكل دور على أرضيته.
     *
     * «الأرضية» هي الأسوأ بين سطح السمة والسطح المرفوع: النص ممكن يتقري على الاتنين، فالحبر لازم يعدّي
     * على الأسوأ. الرقم اللي في [inkContrast] هو اللي بيتطبع في التقرير، ومفيش رقم مخمّن.
     */
    class Roles(
        val page: String,
        val surface: String,
        val raised: String,
        val ink: String,
        val inkMuted: String,
        val primary: String,
        val onPrimary: String,
        val border: String,
        val ground: String,
        val inkContrast: Double,
        val mutedContrast: Double,
        val primaryContrast: Double,
        val borderContrast: Double,
        val mutedAlpha: Float,
        val raiseContrast: Double,
    )

    fun roles(t: Themes22.Theme22, d: Direction): Roles {
        val surface = t.surface
        val raised = if (d.raiseMix <= 0f) surface else CardGround.blend(ThemeTokens.WHITE, d.raiseMix, surface)
        val cSurface = Themes22.contrast(t.text, surface)
        val cRaised = Themes22.contrast(t.text, raised)
        val ground = if (cSurface <= cRaised) surface else raised

        val ink = Themes22.inkOn(t.text, ground, d.inkMin)
        val primary = Themes22.inkOn(t.primary, ground, 3.0)

        // أقل صبغة للحبر الباهت بتعدّي ٤٫٥:١ على الأرضية، وبسقف الاتجاه. الزيادة عن السقف مش مسموحة
        // حتى لو التباين طلبها، لأن السقف هو اللي بيمنع الحبر الباهت إنه يبان زي الحبر العادي.
        var a = DesignTokens.MUTED_ALPHA_START
        while (a < d.mutedCap && Themes22.contrast(CardGround.blend(ink, a, ground), ground) < d.mutedTarget) {
            a += DesignTokens.MUTED_ALPHA_STEP
        }
        val muted = if (a >= d.mutedCap) d.mutedCap else a
        val mutedHex = CardGround.blend(ink, muted, ground)
        val borderHex = CardGround.blend(ink, d.borderAlpha, ground)

        return Roles(
            page = t.bgTop,
            surface = surface,
            raised = raised,
            ink = ink,
            inkMuted = mutedHex,
            primary = primary,
            onPrimary = Themes22.onPrimary(t),
            border = borderHex,
            ground = ground,
            inkContrast = Themes22.contrast(ink, ground),
            mutedContrast = Themes22.contrast(mutedHex, ground),
            primaryContrast = Themes22.contrast(primary, ground),
            borderContrast = Themes22.contrast(borderHex, ground),
            mutedAlpha = muted,
            raiseContrast = Themes22.contrast(raised, surface),
        )
    }

    /** نفس الأدوار كألوان جاهزة للرسم. */
    class Palette(val roles: Roles) {
        val page: Color = zadHex(roles.page)
        val surface: Color = zadHex(roles.surface)
        val raised: Color = zadHex(roles.raised)
        val ink: Color = zadHex(roles.ink)
        val inkMuted: Color = zadHex(roles.inkMuted)
        val primary: Color = zadHex(roles.primary)
        /**
         * حبر التمييز لما يتلوّن بيه **نص صغير**: ٤٫٥:١ على الأرضية، مش ٣٫٠.
         * [primary] مضمون ٣٫٠ بس لأنه بيترسم كتلة وأيقونة ورقم كبير؛ استخدامه في LABEL ١٣sp
         * بيحطّ النص الصغير على ٣٫٠:١، وده تحت حد النص الصغير في أي مرجع قراءة.
         */
        val primaryInk: Color = zadHex(
            Themes22.inkOn(
                roles.primary, roles.ground,
                DesignTokens.CONTRAST_TEXT_SMALL_MIN.toDouble(),
            )
        )
        val onPrimary: Color = zadHex(roles.onPrimary)
        val border: Color = zadHex(roles.border)
    }

    fun palette(t: Themes22.Theme22, d: Direction): Palette = Palette(roles(t, d))

    // ------------------------------------------------------------------ سلّم المسافات والاستدارة

    /**
     * درجة من سلّم المسافات (٠ أصغر … ١٠ أكبر). أي هامش في أي شاشة جديدة بياخد درجة، مش رقم.
     * الاتجاه بيغيّر **أي درجة** الشاشة بتستخدمها، مش قيم السلّم — فالسلّم واحد للبرنامج كله.
     */
    fun space(step: Int): Float = DesignTokens.SPACE[step.coerceIn(0, DesignTokens.SPACE.size - 1)].toFloat()

    /** استدارة الكارت: استدارة السمة، مقصوصة بسقف الاتجاه. ٩٩٩ (قرص) بتاخد السقف مش ٩٩٩. */
    fun radiusDp(t: Themes22.Theme22, d: Direction): Int =
        if (t.cardRadiusDp >= 999) d.radiusCapDp else minOf(t.cardRadiusDp, d.radiusCapDp)

    /**
     * «قوس»: الزاوية العلوية ضعف السفلية، والرقمين مقصوصين على مقياس الاستدارة المسموح
     * ([DesignTokens.RADIUS_ALLOWED]) — أي رقم برّه المقياس كان هيبقى عيب في النظام مش في الشاشة.
     */
    fun archTopDp(baseDp: Int): Int =
        DesignTokens.RADIUS_ALLOWED.filter { it < 999 && it <= baseDp * 2 }.maxOrNull() ?: baseDp

    fun archBottomDp(baseDp: Int): Int =
        DesignTokens.RADIUS_ALLOWED.filter { it < 999 && it * 2 <= baseDp }.maxOrNull() ?: baseDp

    // ------------------------------------------------------------------ أرقام مسماة
    // المقياس مالوش قيمة مطابقة لكل رقم، والرقم العريان ممنوع. كل رقم هنا مقيس على الشاشة اللي
    // بيستخدمها، والاسم بيقول هو بيعمل إيه.

    /** استدارة بطاقة الاقتباس. ٢٤ مسموحة في [DesignTokens.RADIUS_ALLOWED]. */
    const val QUOTE_RADIUS_DP = 24

    /** استدارة الشريط العلوي والدوك لما السمة بتطلب قرص كامل (cardRadiusDp = ٩٩٩). */
    const val DOCK_RADIUS_DP = 28

    /** ارتفاع صف خريطة الكتاب. أقل من [DesignTokens.ROW_MIN_DP] عن قصد: الصف جرافيك بيتفتح، مش هدف لمس. */
    const val MAP_ROW_DP = 26

    /**
     * ارتفاع خلية شبكة الشهر. محسوب مش مختار: سطر اليوم (خط LABEL ٢٠/١٩/٢٠) + ٣ سطور أرقام عند
     * حد الإتاحة ١٢sp (٣ × ١٨/١٦/١٧) = ٧٤ / ٦٧ / ٧١، فأكبرهم ٧٤. الخلية القديمة ٥٦ كانت بتقصّ النص.
     */
    const val CAL_CELL_H_DP = 74

    /** ارتفاع زرار التسبيح. ٧٢ مش في سلّم المسافات، والزرار جرافيك كبير مش هامش. */
    const val TASBIH_H_DP = 72

    /** قطر كرة الزجاج في الخلفية. */
    const val ORB_DP = 170

    /** صفر الحدّ: بيتحسب لما السمة بتطلب زرار بلا إطار، و٠ مش رقم بإيد. */
    const val NO_BORDER_DP = 0

    /** مقاس الخط بالـsp من سلّم الاتجاه الحالي — للنداءات اللي بتاخد مقاس لوحده مش TextStyle. */
    fun textSp(role: Role): Float = current.type.of(role).size

    /** ارتفاع السطر بالـsp لنفس الدور — الدور بيجي بمقاسه وارتفاعه مع بعض. */
    fun lineSp(role: Role): Float = current.type.of(role).line
}
