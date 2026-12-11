/* © زاد المسلم — ٢٠٢٦
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

/**
 * وضع التلقين: منطق نقي، بلا أندرويد وبلا ملفات وبلا شبكة.
 *
 * الفكرة: آية واحدة على الشاشة، بخط كبير، وزرار واحد. كل ضغطة على الزرار بتحسب «تكرار» للآية الحالية،
 * ولما التكرارات تكمّل هدفها ([State.repeatTarget]) الآية اللي بعدها بتيجي لوحدها. يعني الطفل ما
 * محتاجش يختار بين «كرّر» و«التالي»: ضغطة واحدة، والوضع بيمشي.
 *
 * الحساب هنا كله أرقام وحالات، فبيتختبر على الـJVM من غير جهاز. الشاشة بتعرض وبتنقل الضغطة بس.
 *
 * حجم الخط: [fitScale] بيختار أكبر درجة من [SCALES] تخلي الآية تدخل الشاشة، من واقع عدد حروفها
 * وعرض الشاشة وارتفاعها. الرقم ده تقديري ومقصود: [AVG_ADVANCE] متوسط عرض الحرف عند خط النسخ،
 * والشاشة كمان بتمرير رأسي فمفيش نص بيضيع لو التقدير قصّر.
 */
object Talqeen {

    const val MIN_SURAH = 1
    const val MAX_SURAH = 114

    /** تلات تكرارات: اللي بيحفظ بيلاقيها كفاية، واللي عايز أكتر بيكبّرها من [MAX_REPEAT] بس. */
    const val DEFAULT_REPEAT = 3

    const val MAX_REPEAT = 9

    /**
     * سلّم التكبير من الأكبر للأصغر، والشاشة بتاخد أول درجة تدخل. أقصى درجة ٤٫٠ = ٧٢sp عند خط
     * الآية ١٨sp: آية قصيرة بتطلع حرف كبير جدًا يملأ الشاشة، والطويلة بتنزل درجة لدرجة.
     */
    val SCALES = floatArrayOf(4.0f, 3.2f, 2.6f, 2.1f, 1.7f, 1.35f, 1.1f, 1.0f)

    /**
     * متوسط عرض الحرف كنسبة من حجم الخط. **مقيس** على Noto Naskh Arabic: «الحمد لله رب العالمين»
     * عرضها ٧٤٦٫٣px عند حجم ١٠٠px لـ١٨ حرفًا ظاهرًا = ٠٫٤١٤٦. الرقم هنا ٠٫٤٥ (أعلى شوية عشان
     * تفضل مساحة للآيات اللي حروفها أعرض)، مش تقدير من الهوا.
     */
    const val AVG_ADVANCE = 0.45f

    /**
     * حالة الجلسة: سورة، آية، عدد آيات السورة، هدف التكرار، التكرارات اللي خلصت للآية الحالية،
     * عدد الآيات اللي خلصت في الجلسة، وهل خلصت السورة.
     */
    data class State(
        val surah: Int,
        val ayah: Int,
        val ayahCount: Int,
        val repeatTarget: Int,
        val repeats: Int,
        val rounds: Int,
        val finished: Boolean
    )

    /** بداية جلسة: أول آية، صفر تكرارات. */
    fun start(surah: Int, ayahCount: Int, repeatTarget: Int = DEFAULT_REPEAT): State = State(
        surah.coerceIn(MIN_SURAH, MAX_SURAH),
        1,
        ayahCount.coerceAtLeast(1),
        repeatTarget.coerceIn(1, MAX_REPEAT),
        0,
        0,
        false
    )

    /** الضغطة الوحيدة: تكرار، ولما يكمّل عدده الآية اللي بعدها، وآخر آية بتقفل السورة. */
    fun tap(s: State): State {
        if (s.finished) return s
        if (s.repeats + 1 < s.repeatTarget) return s.copy(repeats = s.repeats + 1)
        return if (s.ayah < s.ayahCount) {
            s.copy(ayah = s.ayah + 1, repeats = 0, rounds = s.rounds + 1)
        } else {
            s.copy(repeats = s.repeatTarget, rounds = s.rounds + 1, finished = true)
        }
    }

    /** تخطّي الآية من غير ما تكمّل تكراراتها — للكبير اللي بيسمع، أو لما الطفل يزهق من آية سهلة. */
    fun skip(s: State): State = if (s.ayah < s.ayahCount) {
        s.copy(ayah = s.ayah + 1, repeats = 0, rounds = s.rounds + 1, finished = false)
    } else {
        s.copy(repeats = 0, rounds = s.rounds + 1, finished = true)
    }

    /** رجوع آية لورا، والعدّاد بيبدأ من صفر للآية اللي رجع لها. */
    fun back(s: State): State =
        if (s.ayah > 1) s.copy(ayah = s.ayah - 1, repeats = 0, finished = false)
        else s.copy(repeats = 0, finished = false)

    /** من الأول: نفس السورة ونفس هدف التكرار. */
    fun restart(s: State): State = start(s.surah, s.ayahCount, s.repeatTarget)

    /** نسبة التكرار للآية الحالية، من صفر لواحد، للشريط الرفيع تحت العدّاد. */
    fun progress(s: State): Float =
        if (s.repeatTarget <= 0) 0f else (s.repeats.toFloat() / s.repeatTarget).coerceIn(0f, 1f)

    /**
     * نص الآية رقم [ayah] من السورة، أو `null` لو مفيش نص.
     *
     * الفرق بين `null` ونص فاضي مقصود: الشاشة كانت بتعرض آية فاضية مع عدّاد «آية ١ من ١»،
     * فالطفل يشوف شاشة بيضا وزرار بيكرّر حاجة مش موجودة. `null` معناها «مفيش نص» فالشاشة تقول السبب.
     */
    fun textAt(verses: List<String>, ayah: Int): String? =
        verses.getOrNull(ayah - 1)?.trim()?.takeIf { it.isNotEmpty() }

    /** سبب مكتوب بدل آية فاضية — بأرقام عربية وبلا لوم. */
    fun emptyReason(surah: Int): String =
        "مفيش نص للسورة " + ar(surah.coerceIn(MIN_SURAH, MAX_SURAH)) + " فى النسخة دى. جرّب سورة تانية."

    /** «آية ٣ من ٧» — بأرقام عربية. */
    fun counterLabel(s: State): String = "آية " + ar(s.ayah) + " من " + ar(s.ayahCount)

    /** «تكرار ٢ من ٣»، و«خلصت السورة» في الآخر. */
    fun repeatLabel(s: State): String =
        if (s.finished) "خلصت السورة" else "تكرار " + ar(s.repeats) + " من " + ar(s.repeatTarget)

    /** نص الزرار الواحد: بيقول الضغطة دي هتعمل إيه، فمافيش تخمين. */
    fun buttonLabel(s: State): String = when {
        s.finished -> "من الأول"
        s.repeats + 1 < s.repeatTarget -> "كرّر"
        s.ayah < s.ayahCount -> "الآية اللي بعدها"
        else -> "خلصت السورة"
    }

    /**
     * عدد الحروف الظاهرة: من غير تشكيل ولا تطويل ولا علامات. الطول الخام بيحسب الحركات حروفًا
     * فبيصغّر الخط من غير داعي — «الْحَمْدُ» ٨ محارف و٥ حروف.
     */
    fun letters(text: String): Int = text.count { c ->
        c in '\u0621'..'\u064A' && c != '\u0640'
    }

    /**
     * أكبر درجة تكبير تخلي [letters] حرف تدخل مستطيل [widthDp] × [heightDp] عند خط بحجم [baseSize]
     * وارتفاع سطر [baseLine]. لو ولا درجة دخلت، بترجع أصغر درجة (والشاشة بتمرّر).
     */
    fun fitScale(letters: Int, widthDp: Float, heightDp: Float, baseSize: Float, baseLine: Float): Float {
        if (widthDp <= 0f || heightDp <= 0f || baseSize <= 0f || baseLine <= 0f) return 1.0f
        if (letters <= 0) return SCALES[0]
        for (sc in SCALES) {
            val perLine = (widthDp / (baseSize * sc * AVG_ADVANCE)).toInt()
            val lines = (heightDp / (baseLine * sc)).toInt()
            if (perLine <= 0 || lines <= 0) continue
            if (perLine * lines >= letters) return sc
        }
        return SCALES[SCALES.size - 1]
    }
}
