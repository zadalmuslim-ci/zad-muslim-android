/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/** قرار 2026-12-06: الملفان المصدران DESIGN_RULES_FINAL.json و THEMES_SPEC.md غير موجودين في الشجرة،
 *  فـDesignSpec.kt هو المصدر بذاته، والتعديل اليدوي مسموح ومحكوم بالبوابات (G30 للزجاج).
 *  كل رقم هنا مقيس ومستخدم؛ الرقم غير المستخدم عيب، مش زينة. */
object DesignTokens {
    /** Any radius outside this list is a gate failure (DESIGN_RULES_FINAL.radius_scale_dp.gate). */
    val RADIUS_ALLOWED = intArrayOf(8, 12, 16, 20, 24, 28, 999)
    fun radiusOk(dp: Int): Boolean = RADIUS_ALLOWED.any { it == dp }

    /** One glass level. blurDp is the number the glass gate reads: it must be > 0 for glass to exist. */
    class Glass(val level: String, val blurDp: Int, val saturation: Float, val tintAlpha: Float,
                val specularAlpha: Float, val rimAlpha: Float, val innerGlowAlpha: Float)
    val GLASS = listOf(
        Glass("surface", 12, 1.3f, 0.10f, 0.18f, 0.28f, 0.10f),
        Glass("raised", 20, 1.4f, 0.16f, 0.26f, 0.38f, 0.14f),
        Glass("floating", 28, 1.5f, 0.22f, 0.34f, 0.48f, 0.18f),
    )
    /** Battery gate: never more than this many blurred layers on one screen. */
    const val MAX_BLUR_LAYERS = 3

    /**
     * صبغة البلوب المموّه وراء المحتوى. كانت ٠٫٥٥ مكتوبة بالإيد جوه Glass.kt.
     * مقيسة على الـ٢٢ سمة (GlassCardContrastTest): بالصبغة دي مع أرضية البطاقة اللي تحت،
     * الفرق بين «بطاقة فوق بلوب» و«بطاقة فوق خلفية» نزل من ٠٫٨٢ لـ٠٫٢٠.
     */
    const val BLOB_ALPHA_BLURRED = 0.10f
    /** نفس البلوب لما التمويه مش متاح (أقل من ٣١ أو توفير طاقة): أهدى، لأن مفيش blur بيخففه. */
    const val BLOB_ALPHA_FLAT = 0.08f
    /**
     * أدنى صبغة لأرضية البطاقة فوق البلوب. بالرقم ده أسوأ تباين نص على أى سمة من الـ٢٢ بقى ٩٫٠٠:١
     * (كان ٧٫٠١:١)، وحبر السمة بيتغمّق تلقائيًا لو لونه لوحده مش كفاية على الأرضية دي.
     */
    // ٠٫٤٢ كانت بتسيب ٥٨٪ من البلوب يبان من ورا الكارت والنص بيتبلّع. ٠٫٦٨ بيسيب عمق البلوب على
    // حواف الكارت وبيخلي أرضية النص صلبة على أى سمة.
    const val CARD_TINT_MIN = 0.68f
    /** ارتفاع الدوك السفلى الثابت (الهامش + الأيقونة + هامش الصف) بلا سطر النص. */
    const val DOCK_FIXED_DP = 48f
    /** هامش بيتساب بين آخر سطر في أى قائمة والدوك. */
    const val DOCK_GAP_DP = 8f
    /** حجم أيقونة صغيرة جوه إشعار أو شريط (مش أيقونة قسم). */
    const val ICON_INLINE_DP = 16f
    /** حجم أيقونة صف في الإعدادات أو أى قائمة صفوف. */
    const val ROW_ICON_DP = 22f
    /** سُمك الفاصل بين صفين. */
    const val DIVIDER_DP = 1f
    /**
     * صبغة النص الثانوى (سطر الشرح تحت العنوان وعنوان المجموعة). ٠٫٧٢ مقيسة على الـ٢٢ سمة:
     * أسوأ تباين ٦٫٠٣:١، فوق حد النص الصغير ٤٫٥.
     */
    const val MUTED_INK_ALPHA = 0.72f
    /** صبغة الفاصل: خط رفيع بيبان ومش بيقسّم الصفحة. */
    const val DIVIDER_ALPHA = 0.12f

    /** وضع الليلى للقراءة: زوج واحد لكل الشاشات بدل ٤ ألوان خامة في ٣ ملفات.
     *  القياس: تباين EDEFEF على 14181C = 15.46:1 (حد النص الصغير 4.5). الزوج القديم في قارئ
     *  المحتوى (E6E6E6 على 0E1216) كان 15.07 — اتوحّد على الأعلى تباينًا. */
    val NIGHT_INK: Long = 0xFFEDEFEF
    val NIGHT_BG: Long = 0xFF14181C

    /** حدّ مربّع السمة: رمادى داكن شفاف ٢٠٪ — محايد على أى لوحة، فمش بيتلوّن مع السمة. */
    val SWATCH_RIM: Long = 0x33141A18

    const val TEXT_CAPTION = 12; const val TEXT_LABEL = 13; const val TEXT_BODY = 14
    const val TEXT_TITLE = 17; const val TEXT_HEADLINE = 24
    const val MIN_TEXT_SP = 12
    /**
     * سقف تكبير الخط لكل دور، بترتيب [ZadIdentity.Role] (CAPTION · LABEL · BODY · TITLE · HEADLINE · DISPLAY · QURAN).
     *
     * النص الصغير بيكبر مع إعدادات النظام لحد ١٫٨، والعنوان الكبير بيقف عند ١٫١٥: لو كله كبر بنفس
     * النسبة، العنوان بيبلع الشاشة والنص اللي تحت بيخرج منها. وQURAN مثبّت عند ١٫٣ لأن ارتفاع صف
     * الآية في المصحف عقد ثابت، وتكبيره بيكسر الـ١٥ سطر.
     */
    val TYPE_SCALE_CAP = floatArrayOf(1.80f, 1.70f, 1.60f, 1.40f, 1.25f, 1.15f, 1.30f)
    const val LINE_HEIGHT = 1.35f

    const val TOUCH_TARGET_DP = 48
    /**
     * الحد الأدنى القانوني لهدف اللمس (HIG: ٤٤×٤٤ نقطة). [TOUCH_TARGET_DP] = ٤٨ يفضل توكن
     * الأزرار الأساسية الجديدة؛ ٤٤ هي الأرضية اللي ممنوع أي هدف ينزل تحتها — وأقل فرق ممكن عن
     * ارتفاع Material الافتراضي (٤٠dp)، فالزحزحة اللي بيدفعها التطبيق +٤dp مش +٨.
     */
    const val TOUCH_MIN_DP = 44
    // الوضع الكبير: خط ضخم وهدف لمس ضعف الحد العام — لكبير السن واللي إيده مش متظبطة.
    const val BIG_VALUE_SP = 64
    const val BIG_LABEL_SP = 28
    const val BIG_HEADLINE_SP = 40
    const val BIG_TOUCH_DP = 96
    const val SCREEN_MARGIN = 14; const val PANEL_INNER_X = 20; const val NAV_PILL_HEIGHT = 48

    const val PRESS_DOWN_MS = 120; const val PRESS_RELEASE_MS = 240; const val STAGGER_STEP_MS = 40
    const val DAY_OPEN_MS = 300; const val BOOK_OPEN_MS = 300; const val THEME_REVEAL_MS = 300
    const val REDUCE_MOTION_MAX_MS = 100
    val EASING = floatArrayOf(0.2f, 0.0f, 0.0f, 1.0f)

    const val CONTRAST_TEXT_SMALL_MIN = 4.5f; const val CONTRAST_LARGE_MIN = 3.0f

    // ===================== الهوية البصرية: اتجاهان من نظام واحد (ZadIdentity) =====================
    // كل رقم هنا مقروء من ZadIdentity؛ رقم مش مقروء عيب. الملف ده هو المكان الوحيد المسموح فيه برقم
    // مقاس، وباقى الشاشات بتقرا بالأدوار والدرجات، فبوابة handWrittenDpSpDoNotGrow ما بتزيدش.

    /**
     * سلّم الخطوط — سبعة أدوار، كل دور (حجم، ارتفاع سطر) والوزن في مصفوفة تانية.
     * أ «ورق»: ارتفاع سطر واسع (١٫٣٥–١٫٥٤) — قارئ عربي مريح.
     */
    val TYPE_A = floatArrayOf(
        12f, 18f, // CAPTION
        13f, 20f, // LABEL
        16f, 24f, // BODY
        18f, 26f, // TITLE
        24f, 34f, // HEADLINE
        34f, 46f, // DISPLAY
        18f, 28f, // QURAN — مثبّت: ارتفاع صف الآية ٢٨dp قرار مالك، فأي تغيير هنا بيكسره
    )
    val TYPE_WEIGHT_A = intArrayOf(400, 600, 400, 600, 700, 700, 400)

    /** ب «عمق»: ارتفاع سطر ضيق (١٫١٨–١٫٣٧) وأوزان أعلى — حدّة وتباين. */
    val TYPE_B = floatArrayOf(
        12f, 16f, // CAPTION
        14f, 19f, // LABEL
        16f, 22f, // BODY
        20f, 26f, // TITLE
        26f, 32f, // HEADLINE
        34f, 40f, // DISPLAY
        18f, 28f, // QURAN
    )
    val TYPE_WEIGHT_B = intArrayOf(400, 600, 400, 700, 700, 800, 500)

    /** ج «قوس»: ارتفاع سطر متوسط (١٫٣٥–١٫٤٢) ووزن أثقل في العناوين — قوس إسلامي بلا زخرفة. */
    val TYPE_C = floatArrayOf(
        12f, 17f, // CAPTION
        14f, 20f, // LABEL
        16f, 23f, // BODY
        19f, 27f, // TITLE
        25f, 33f, // HEADLINE
        34f, 42f, // DISPLAY
        18f, 28f, // QURAN
    )
    val TYPE_WEIGHT_C = intArrayOf(400, 600, 400, 700, 800, 800, 400)

    /** سلّم المسافات — إحدى عشرة درجة، واحد للبرنامج كله. الاتجاه بيغيّر أي درجة بتتستخدم، مش قيم السلّم. */
    val SPACE = intArrayOf(2, 4, 6, 8, 12, 16, 20, 24, 32, 40, 48)

    /** إيقاع الحركة: ضغط، دخول، انتقال، تتابع (مللي)، وصعود الدخول (dp)، ونسبة الحجم اللي الدخول يبدأ منها. */
    const val PRESS_A_MS = 140; const val ENTER_A_MS = 300; const val SWITCH_A_MS = 280; const val STAGGER_A_MS = 50
    const val RISE_A_DP = 10f; const val SCALE_A_FROM = 1.00f
    const val PRESS_B_MS = 100; const val ENTER_B_MS = 220; const val SWITCH_B_MS = 200; const val STAGGER_B_MS = 30
    const val RISE_B_DP = 16f; const val SCALE_B_FROM = 0.94f
    const val PRESS_C_MS = 120; const val ENTER_C_MS = 280; const val SWITCH_C_MS = 240; const val STAGGER_C_MS = 40
    const val RISE_C_DP = 14f; const val SCALE_C_FROM = 0.97f

    /** مقاسات الأيقونات: سطرية، صف، بلاطة، بطل. */
    val ICON_A = floatArrayOf(16f, 22f, 28f, 40f)
    val ICON_B = floatArrayOf(18f, 24f, 32f, 44f)
    val ICON_C = floatArrayOf(18f, 24f, 30f, 42f)

    /** الكارت: أقصى استدارة، سُمك الحد، صبغة اللمعة العلوية، هامش الداخل. */
    const val RADIUS_CAP_A = 16; const val RADIUS_CAP_B = 28; const val RADIUS_CAP_C = 24
    const val BORDER_A_DP = 1f; const val BORDER_B_DP = 1f; const val BORDER_C_DP = 1f
    const val SPECULAR_A_ALPHA = 0.00f; const val SPECULAR_B_ALPHA = 0.16f; const val SPECULAR_C_ALPHA = 0.10f
    const val SPECULAR_DP = 2f
    const val CARD_PAD_A_DP = 16f; const val CARD_PAD_B_DP = 14f; const val CARD_PAD_C_DP = 16f

    /** عتبات الألوان: أدنى تباين للحبر، أقصى صبغة للحبر الباهت، صبغة الحد، ومزج رفع السطح. */
    const val INK_MIN_A = 7.0f; const val INK_MIN_B = 10.0f; const val INK_MIN_C = 8.0f
    const val MUTED_CAP_A = 0.70f; const val MUTED_CAP_B = 0.84f; const val MUTED_CAP_C = 0.80f
    const val BORDER_ALPHA_A = 0.16f; const val BORDER_ALPHA_B = 0.10f; const val BORDER_ALPHA_C = 0.14f
    const val RAISE_A_MIX = 0.00f; const val RAISE_B_MIX = 0.06f; const val RAISE_C_MIX = 0.04f
    /** هدف الحبر الباهت لكل اتجاه: أ عند الحد القانونى (٤٫٥)، ب أقوى (٧)، ج بينهما (٥٫٥). */
    const val MUTED_TARGET_A = 4.5f; const val MUTED_TARGET_B = 7.0f; const val MUTED_TARGET_C = 5.5f

    /** بحث صبغة الحبر الباهت: من أين يبدأ، وبأي خطوة، لحد ما التباين يعدّي ٤٫٥:١ على الأرضية. */
    const val MUTED_ALPHA_START = 0.30f; const val MUTED_ALPHA_STEP = 0.02f

    /** إيقاع الصفوف: الهامش الأفقي للصف، ونسبة الهامش الرأسي منه، والفاصل بين المجموعات. */
    const val ROW_PAD_A_DP = 16f; const val ROW_PAD_B_DP = 12f; const val ROW_PAD_C_DP = 14f
    const val SECTION_GAP_A_DP = 32f; const val SECTION_GAP_B_DP = 24f; const val SECTION_GAP_C_DP = 28f

    /** مساحة الصغط حول سطر الآية: اللمسة بتتحسب على أقرب آية بسماحية ١٠dp فوق وتحت (قرار مالك). */
    const val AYAH_TAP_SLOP_DP = 10f

    /** شعرة الفاصل: سُمك الخط الواحد اللي بيفصل صفين. */
    const val HAIRLINE_DP = 1f

    /**
     * الصف داخل مجموعة: ارتفاع أدنى محسوب من الشجرة.
     * صف بعنوان بس ٤٨dp (أقل من كده بيبقى هدف لمس أصغر من ٤٨)، وصف بعنوان وسطر شرح ٦٠dp.
     * الحشو الرأسي ٦dp × ٢ + ٢٦ سطر العنوان = ٣٨ (بيوصله الحد الأدنى)، و+٤ فاصل +١٨ سطر الشرح = ٦٠.
     */
    const val ROW_MIN_DP = 48f
    const val ROW_TWO_LINE_MIN_DP = 60f
    const val ROW_V_PAD_DP = 6f
    /** المسافة بين مجموعة والتانية: من آخر كارت لحد عنوان المجموعة اللي بعده. */
    const val GROUP_GAP_DP = 24f
    /** ارتفاع الدوك الحقيقي: حشو ٦ + ٢ + عنصر ٤+٤٨+٤ + ٢ + ٦. */
    const val DOCK_HEIGHT_DP = 72f

    /** صفحة المصحف: استدارة صغيرة زي الورق، إطار مزدوج (خارجى + داخلى)، وهامش الورقة. */
    const val PAGE_RADIUS_DP = 8f
    const val PAGE_INSET_DP = 6f
    const val PAGE_PAD_DP = 14f
    /** سُمك خط تقدّم القراءة أسفل الصفحة. */
    const val PAGE_PROGRESS_DP = 3f
    /** عرض مربع «اذهب لصفحة» المضغوط في شريط التنقّل برّه الورقة. */
    const val PAGE_JUMP_W_DP = 72f

    /** زخرفة الصفحة: سُمك الإطار الخارجي، وسُمك خط الزخرفة، ونصف قطر وردة الركن. */
    const val PAGE_ORNA_STROKE_DP = 1f
    /** قطر وردة رقم الصفحة في التذييل. */
    const val PAGE_FOOT_ORNA_DP = 36f
    const val PAGE_PROGRESS_TRACK = 0.30f
    /** شريط النقشة المتشابكة في الإطار: عرضه والمسافة بين دوائره. */
    const val PAGE_BAND_DP = 18f
    const val PAGE_GUILLOCHE_STEP_DP = 10f
    /** شريط اسم السورة: ارتفاعه وصبغة خلفيته من الذهبي. */
    const val PAGE_BAND_H_DP = 46f
    /** نصف قطر المعين الذهبي في نص شريط الإطار. */
    const val PAGE_LOZENGE_DP = 3f

    // ——— مقاسات لها اسم، مش مسافات على الشبكة (2026-12-12) ———
    /** عرض لوحة خريطة المعرفة: لوحة كبيرة مش مسافة — شبكة SPACE سقفها ٤٨ فمستحيل تنزل عليها. */
    const val KNOWLEDGE_BOARD_H_DP = 260f
    /** عرض لوحة بنك المعرفة (KBank): نفس السبب. */
    const val KBANK_PANEL_H_DP = 300f
    /** خط رفيع تاني: ١٫٥dp للحالات اللي محتاجة أوضح من الهيرلاين، ومن غير ما تبقى إطار. */
    const val HAIRLINE_THICK_DP = 1.5f

    /**
     * هندسة إطار الورقة وصندوق السورة وكتلة النص: كسور من مقاس الورقة نفسها، مقيسة بالبكسل من رندر المرجع (٩٩٦×١٥٢٧).
     * الشريط ٠٫٠٢٠٩ من العرض · الخط ٠٫٠٠٤٠١٦ (٤px على ٩٩٦) · وردة الركن نصف قطرها ٠٫٠١٣٨٨٩ ·
     * الصندوق ٠٫٠٥٦٢٢..٠٫٩٤٤٧٧ عرضًا و٠٫٠٣٦٦٧..٠٫١١٦٥٧ ارتفاعًا (٥٦..١٧٧ من ١٥٢٧) · كتلة النص ٠٫٨٦ متمركزة.
     * الخطوط مقيسة من رندر المرجع بالبكسل: الحد ٤px بلون (150,110,50)، وحد الصندوق ٢px بلون (180,140,70).
     */
    const val PAGE_BAND_F = 0.0209f
    const val PAGE_LINE_F = 0.004016f
    const val PAGE_CORNER_R_F = 0.013889f
    const val PAGE_BOX_X_F = 0.0562f
    const val PAGE_BOX_W_F = 0.88855f
    const val PAGE_BOX_Y_F = 0.03667f
    const val PAGE_BOX_H_F = 0.0799f
    const val PAGE_BOX_RADIUS_F = 0.01296f
    const val PAGE_BOX_BORDER_F = 0.002008f
    /** لون حد صندوق السورة مقيس من رندر المرجع: (180,140,70) في ٤ مواضع. */
    val PAGE_BOX_BORDER_ARGB: Long = 0xFFB48C46
    const val PAGE_SURA_FS_F = 0.040f
    const val PAGE_META_FS_F = 0.026f
    const val PAGE_META_INSET_F = 0.055f
    const val PAGE_DIAMOND_R_F = 0.0072f
    const val PAGE_DIAMOND_GAP_F = 0.0188f
    /** كتلة النص: ٠٫٨٤ من عرض الورقة بالظبط (كانت ٠٫٨٦ لحد V45: حبر الحرف كان بيعدّي الإطار على ص٤٤٣)، متمركزة، وأول سطر على ٠٫١٣١١ من الطول. */
    const val PAGE_TEXT_W_F = 0.84f
    const val PAGE_TEXT_TOP_F = 0.1311f

    /**
     * نسبة عرض الورقة لطولها — صفحة المصحف ٣٧٩:٥٨١ = ٠٫٦٥٢٣٢.
     * الورقة بتتقفل على النسبة دي في الاتجاهين، فالإطار والنص ما بيتمطّوش مع نسبة الشاشة.
     */
    const val PAGE_PAPER_RATIO = 379f / 581f

    /** حاوية الأيقونة في «عمق» (مربع مستدير بلون السمة الشفاف)، وأدنى ارتفاع للبلاطة، وشريحة العدد. */
    const val ICON_SLOT_RADIUS_DP = 12f; const val ICON_SLOT_TINT_ALPHA = 0.12f
    const val TILE_MIN_DP = 96f

    /**
     * الخط الزمني في الرئيسية (تخطيط `TIMELINE`): عرض عمود النقطة والخط، وقطر النقطة، ونقطة صفحة
     * الكاروسيل. الأرقام هنا مش في الشاشة، زي باقي النظام.
     */
    const val HOME_DOT_COL_DP = 28f
    const val HOME_DOT_DP = 8f
    const val HOME_PAGE_DOT_DP = 6f

    // ===================== أيقونات vector (قرار 2026-12-11) =====================
    /**
     * كل أيقونة في التطبيق `ImageVector` على شبكة ٢٤، سماكة ١٫٥ عند ٢٤dp، طرف وزاوية مستديرين،
     * ومسار واحد بلا تعبئة. [ICON_SAFE_DP] هو مربّع الحماية: أي إحداثي برّه ٢..٢٢ بيترسب في G115
     * لأن الأيقونة بتتقص على حدود الـCanvas في الدوك. أيقونات PNG ممنوعة من دلوقتي (نفس البوابة).
     */
    const val ICON_GRID_DP = 24
    const val ICON_STROKE_DP = 1.5f
    const val ICON_SAFE_DP = 2f

    // ===================== الظل الواحد =====================
    /**
     * ظل واحد في التطبيق كله: ارتفاع ٤ ساكن، ١ وقت الضغط، والضغط بينزّل العنصر ٢dp.
     * ٣ هالات = عيب، والفرق بين الحالات في الارتفاع مش في لون الظل.
     */
    const val SHADOW_ELEVATION_IDLE = 4
    const val SHADOW_ELEVATION_PRESSED = 1
    const val PRESS_DROP_DP = 2f

    // ===================== الشبكة =====================
    /** هامش الشاشة رقم واحد (١٤) لكل الشاشات، وبين المجموعتين ٢٤، وجوّه المجموعة صفر والفاصل بيفصل. */
    const val SPACE_GUTTER = SCREEN_MARGIN
    const val SPACE_GROUP = GROUP_GAP_DP
    const val SPACE_IN_GROUP = 0
    /** سقف ارتفاع نص التفسير في القارئ قبل ما يبدأ السكرول. */
    const val TAFSIR_TEXT_MAX_H_DP = 360f
    /** حشو سطر ملاحظة الحزمة أسفل شاشة القرآن. */
    const val PACK_NOTE_PAD_DP = 4f
    /** ارتفاع قائمة الكتب المفقودة في فهرس المكتبة. */
    const val MISSING_LIST_H_DP = 220f
    /** حشو صف واحد في قائمة المفقود. */
    const val MISSING_ROW_PAD_DP = 2f
    // ===================== أغلفة الكتب (BookCover.kt) =====================
    // الغلاف بيتولّد من بيانات الكتاب: مفيش صورة، مفيش ملف، مفيش حقوق. كل رقم هنا هو الرقم الوحيد
    // اللي بيحدد شكل الغلاف؛ الشاشة بتقرا توكن ومش بتكتب مقاس.

    /** نسبة عرض الغلاف لارتفاعه — ٢:٣ هي نسبة الكتاب المطبوع. */
    const val COVER_ASPECT = 0.66f
    /** أصغر عرض للغلاف في الشبكة: ١٤٨ بيدي عمودين على شاشة ٣٦٠ والكتاب فيها مقروء. */
    const val COVER_MIN_W_DP = 148f
    /** استدارة الغلاف — من مقياس الاستدارة المسموح ([RADIUS_ALLOWED]). */
    const val COVER_RADIUS_DP = 12
    /** سُمك إطار الغلاف الشعري. */
    const val COVER_RIM_DP = 1f
    /** سُمك خط الزخرفة الواحد. */
    const val COVER_MOTIF_STROKE_DP = 1f
    /** المسافة بين إطار الغلاف الداخلي وحرفه — الزخرفة بتحترم منطقة الكعب وما بتترسمش تحته. */
    const val COVER_RIM_INSET_DP = 0f
    /** حشو الغلاف الداخلي كنسبة من عرضه (مش رقم مطلق، عشان يفضل صح على أى مقاس). */
    const val COVER_PAD_FRAC = 0.085f
    /** كعب الكتاب على اليمين كنسبة من العرض. */
    const val COVER_SPINE_FRAC = 0.075f
    /** صبغة الزخرفة في الوضع الفاتح. */
    const val COVER_MOTIF_ALPHA = 0.15f
    /** صبغة الزخرفة في الوضع الغامق — أعلى شوية لأن الأرضية أغمق. */
    const val COVER_MOTIF_ALPHA_DARK = 0.20f
    /** أقصى سطور للعنوان على غلاف صغير. */
    const val COVER_TITLE_LINES = 3
    /** أقصى سطور للعنوان على غلاف مكبّر (صفحة الكتاب). */
    const val COVER_TITLE_LINES_BIG = 4
    /** الفجوة بين أغطية الشبكة — درجة من سلّم المسافات. */
    const val COVER_GRID_GAP_STEP = 3
    /** عدد خانات لون الغلاف: كل كتاب بياخد خانة، والتوزيع بخطوة أولية مع ٥١٢ بيمنع أي تكرار. */
    const val COVER_SLOTS = 512
    /** خطوة التوزيع على الخانات (١٩٧ أولى مع ٥١٢) — بتخلي كل كتابين متجاورين لونين متباعدين. */
    const val COVER_STRIDE = 197
    /** عدد الزخارف المرسومة. */
    const val COVER_MOTIFS = 6
    /**
     * وزن كل زخرفة (سُمك خطها نسبةً لـ[COVER_MOTIF_STROKE_DP])، بنفس ترتيب الرسم في BookCover.kt.
     * النجوم والمحراب والزجزاج خطوط قصيرة، والمعينات خطوط طويلة بتمتد الغلاف كله فبتحتاج سُمك أكبر،
     * والنقط معبّاة فبتحتاج أصغر. من غير الأرقام دي الستة أشكال بتطلع بأوزان مختلفة والغلاف بيبان فاضي.
     */
    val COVER_MOTIF_WEIGHT = floatArrayOf(1.6f, 1.3f, 1.2f, 2.2f, 1.6f, 1.0f)
    /** نصف قطر النقطة في زخرفة النقط — نسبةً لسُمك الخط (معبّاة، فبتتقري أتقل من خط). */
    const val COVER_DOT_RADIUS_X = 1.5f
    /** عنوان أطول من كده بينزل درجة خط واحدة على الغلاف الصغير، عشان يدخل في ٣ سطور بلا قطع كلمة. */
    const val COVER_LONG_TITLE_CHARS = 34
    /** المقاس اللي الزخرفة بتوصل عنده لقوتها الكاملة: أصغر منه بتخف، عشان تفضل أثر مش بقع. */
    const val COVER_MOTIF_FULL_W_DP = 240f
    /** أدنى تباين مقبول بين حبر الغلاف وأرضيته — حد النص الصغير، ومقيس في BookCoverTest. */
    const val COVER_INK_MIN_CONTRAST = 4.5f
    /** الوضع الفاتح: تشبع وإضاءة أعلى/أسفل التدرّج، والحبر والزخرفة. كل زوج (تشبع، إضاءة). */
    val COVER_LIGHT_TOP = floatArrayOf(0.52f, 0.94f)
    val COVER_LIGHT_BOTTOM = floatArrayOf(0.62f, 0.79f)
    val COVER_LIGHT_INK = floatArrayOf(0.62f, 0.16f)
    val COVER_LIGHT_ACCENT = floatArrayOf(0.66f, 0.40f)
    /** الوضع الغامق: نفس الأزواج، والأرضية بتبدأ غامقة والحبر فاتح. */
    val COVER_DARK_TOP = floatArrayOf(0.30f, 0.24f)
    val COVER_DARK_BOTTOM = floatArrayOf(0.36f, 0.10f)
    val COVER_DARK_INK = floatArrayOf(0.12f, 0.97f)
    val COVER_DARK_ACCENT = floatArrayOf(0.52f, 0.64f)
}

/** One theme is a palette AND a font AND a button shape AND a card shape AND a layout.
 *  A theme that differs in colour alone is not a theme (صاحب المشروع, six times). */

object ScreenTokens {
    // ——— مسافات مش على شبكة SPACE (٢·٤·٦·٨·١٢·١٦·٢٠·٢٤·٣٢·٤٠·٤٨) ———
    /** ٥dp: حشو رأسي لشريحة صغيرة (chip) — أصغر من أول درجة في الشبكة بعد ٤. */
    const val PAD_5_DP = 5f
    /** ١٠dp: حشو رأسي بين صفين نصّيين — بين ٨ و١٢ على الشبكة، والشكل الحالي عليه. */
    const val PAD_10_DP = 10f
    /** ١٤dp: حشو أفقي/رأسي لكارت نتيجة — بين ١٢ و١٦، والقيمة دي هي المقاسة في الشاشة. */
    const val PAD_14_DP = 14f
    /** ١٨dp: حشو الشاشة الأفقي في البحث الشامل والحاسبة — مش على الشبكة، و١٨ هو اللي مرسوم. */
    const val PAD_18_DP = 18f

    // ——— أحجام نص مش على سلّم TYPE في التلات اتجاهات ———
    /** ١١sp: سطر تنبيه صغير (سقف النتائج). */
    const val SEARCH_HINT_SP = 11f
    /** ١٣sp: تسمية/حالة (مصدر، حالة الفهرس، عنوان موضع). */
    const val SEARCH_LABEL_SP = 13f
    /** ١٥sp: نص نتيجة عادية. */
    const val SEARCH_RESULT_SP = 15f
    /** ١٧sp: السطر اللي جه عليه البحث (مميّز عن العادي). */
    const val SEARCH_TARGET_SP = 17f
    /** ٢٨sp: ارتفاع سطر الحديث في نتيجة البحث. */
    const val SEARCH_HADITH_LINE_SP = 28f
    /** ٣٠sp: ارتفاع سطر متن البحث. */
    const val SEARCH_BODY_LINE_SP = 30f

    /** ١٣sp: تسمية في الحاسبة. */
    const val ASK_LABEL_SP = 13f
    /** ١٥sp: تفصيل/شرح الحساب. */
    const val ASK_DETAIL_SP = 15f
    /** ١٨sp: ملاحظة الحاسبة. */
    const val ASK_NOTE_SP = 18f
    /** ٣٠sp: الرقم المحسوب (بطل الكارت). */
    const val ASK_NUMBER_SP = 30f

    /** ١٣sp: سطر «سورة · آية». */
    const val CMP_LABEL_SP = 13f
    /** ١٤sp: عنوان كارت التفسير. */
    const val CMP_TITLE_SP = 14f
    /** ١٥sp: متن التفسير. */
    const val CMP_TEXT_SP = 15f
    /** ٢٧sp: ارتفاع سطر متن التفسير. */
    const val CMP_TEXT_LINE_SP = 27f
    /** ٣٠sp: ارتفاع سطر متن المقارنة. */
    const val CMP_BODY_LINE_SP = 30f
    /** ٢٣sp: نص الآية — **مثبّت بقرار المالك**، التوكن تسمية مش تغيير. */
    const val CMP_AYAH_SP = 23f
    /** ٤٤sp: ارتفاع سطر الآية — مثبّت مع [CMP_AYAH_SP]. */
    const val CMP_AYAH_LINE_SP = 44f

    /** ٢٠dp: حشو أفقي لسطر حالة في شاشة الأرقام — بين ١٨ و٢٤. */
    const val PAD_20_DP = 20f

    // ——— أحجام نص عامة ظهرت في شاشات دخلت بعد خط الأساس (٢٠٢٦-١٢-١١) ———
    /** ١٢sp: تسمية صغيرة. */
    const val TEXT_12_SP = 12f
    /** ١٣sp: سطر حالة أو تسمية. */
    const val TEXT_13_SP = 13f
    /** ١٥sp: نص عادي. */
    const val TEXT_15_SP = 15f
    /** ٢٨sp: ارتفاع سطر لنص متعدد الأسطر. */
    const val LINE_28_SP = 28f
    /** ٩٦dp: ارتفاع مسطرة القياس. */
    const val RULER_CANVAS_H_DP = 96f

    // ——— ٢٠٢٦-١٢-٢٠: ١٧ مقاس كان مكتوب بالإيد في ٥ شاشات (بوابة C3). نفس القيم بالحرف،
    // مصدرها بقى هنا — أي تعديل مستقبلي بيتعمل مرة واحدة بدل خمسة ملفات. ———
    /** ١١sp: تسمية صغيرة جدًا. */
    const val TEXT_11_SP = 11f
    /** ٢٢sp: نص آية في شاشة الجواب. */
    const val ANSWER_AYAH_SP = 22f
    /** ٤٢sp: ارتفاع سطر آية الجواب. */
    const val ANSWER_AYAH_LINE_SP = 42f
    /** ١٧sp: نص آية في شاشة الإتمام. */
    const val COMPLETE_AYAH_SP = 17f
    /** ٣٢sp: ارتفاع سطر آية الإتمام. */
    const val COMPLETE_AYAH_LINE_SP = 32f
    /** ٢٧sp: نص الآية في شاشة «آية الآن». */
    const val NOW_AYAH_SP = 27f
    /** ٥٢sp: ارتفاع سطر آية «آية الآن». */
    const val NOW_AYAH_LINE_SP = 52f
    /** ١٨dp: حشو أفقي لشريط الحالة في «فين وصلت». */
    const val WHERE_PAD_H_DP = 18f
    /** ١٤dp: فجوة بين عناصر سطر الحالة. */
    const val WHERE_GAP_DP = 14f
    /** ٣dp: حشو رأسي دقيق. */
    const val WHERE_PAD_V_DP = 3f
    /** ٣٤dp: أقل ارتفاع لصف قابل للضغط في «فين وصلت». */
    const val WHERE_ROW_MIN_DP = 34f

}
