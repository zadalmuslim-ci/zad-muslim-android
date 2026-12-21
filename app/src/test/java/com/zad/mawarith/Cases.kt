package com.zad.mawarith

/**
 * الحالات المرجعية — كل حالة بناتجها المتوقع (محسوباً يدوياً من نص القانون والسراجية،
 * لا من مخرجات المحرك) وبمصدرها. هذه هي المرجعية التي يُقاس عليها المحرك.
 */
object Cases {

    private val list = ArrayList<Case>()

    private fun c(
        id: String, title: String, heirs: Map<Heir, Int>, expected: Map<Heir, String>,
        refs: List<String>, source: String,
        status: Status = Status.OK, div: Boolean = false, opt: Options = Options()
    ) {
        list.add(Case(id, title, heirs, opt, expected, status, div, refs, source))
    }

    init {
        c("C01", "زوج + أم + أخ شقيق",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/3", Heir.FULL_BROTHER to "1/6"),
            listOf(Sources.Q4_12, Sources.Q4_11, Sources.H_ASABA, Sources.A_11, Sources.A_14),
            "DERIVED: فرض الزوج النصف (م11)، الأم الثلث لعدم الفرع وتعدد الإخوة (م14)، والباقي للأخ تعصيباً (م16).")

        c("C02", "زوجة + أخت شقيقة",
            mapOf(Heir.WIFE to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.FULL_SISTER to "3/4"),
            listOf(Sources.Q4_12, Sources.Q4_176, Sources.A_11, Sources.A_13, Sources.A_30),
            "DERIVED: الزوجة الربع (م11)، الأخت النصف فرضاً (م13)، والباقي ردًّا عليها لأنها صاحبة فرض نسبي (م30).")

        c("C03", "زوج + أخت شقيقة",
            mapOf(Heir.HUSBAND to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.FULL_SISTER to "1/2"),
            listOf(Sources.Q4_12, Sources.Q4_176, Sources.A_11, Sources.A_13),
            "DERIVED: الزوج النصف (م11)، والأخت النصف (م13) — استغرقت الفروض التركة فلا رد.")

        c("C04", "بنتان + أم + أب",
            mapOf(Heir.DAUGHTER to 2, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.DAUGHTER to "2/3", Heir.MOTHER to "1/6", Heir.FATHER to "1/6"),
            listOf(Sources.Q4_11, Sources.A_12, Sources.A_14, Sources.A_9),
            "DERIVED: البنتان الثلثان (م12)، الأم السدس لوجود الفرع (م14)، والأب السدس فرضاً (م9).")

        c("C05", "بنت واحدة + أم + أب",
            mapOf(Heir.DAUGHTER to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.MOTHER to "1/6", Heir.FATHER to "1/3"),
            listOf(Sources.Q4_11, Sources.A_12, Sources.A_14, Sources.A_21),
            "DERIVED: البنت النصف، الأم السدس، والأب السدس فرضاً والباقي تعصيباً (م21).")

        c("C06", "زوج + بنت",
            mapOf(Heir.HUSBAND to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.DAUGHTER to "3/4"),
            listOf(Sources.Q4_11, Sources.Q4_12, Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوج الربع لوجود الفرع، والبنت النصف فرضاً والباقي ردًّا (م30).")

        c("C07", "زوج + أم + أختان شقيقتان (عول 6→8)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.FULL_SISTER to 2),
            mapOf(Heir.HUSBAND to "3/8", Heir.MOTHER to "1/8", Heir.FULL_SISTER to "1/2"),
            listOf(Sources.Q4_12, Sources.Q4_176, Sources.A_15, Sources.S_AWL),
            "DERIVED: 1/2 + 1/6 + 2/3 = 8/6 فعالت المسألة من 6 إلى 8 وقسمت بنسبة الأنصباء (م15).")

        c("C08", "زوج + أبوان (العمرية الأولى)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.FATHER to "1/3"),
            listOf(Sources.Q4_11, Sources.A_14, Sources.A_16),
            "PUBLISHED: للأم ثلث الباقي بعد فرض الزوج = 1/6 (م14)، والباقي للأب تعصيباً.")

        c("C09", "زوجة + أبوان (العمرية الثانية)",
            mapOf(Heir.WIFE to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.MOTHER to "1/4", Heir.FATHER to "1/2"),
            listOf(Sources.Q4_12, Sources.A_14, Sources.A_16),
            "PUBLISHED: الزوجة الربع، وللأم ثلث الباقي (3/4 ÷ 3 = 1/4)، والباقي للأب (م14).")

        c("C10", "أم + جدة + أخ لأم",
            mapOf(Heir.MOTHER to 1, Heir.GRANDMOTHER_MAT to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.MOTHER to "2/3", Heir.MAT_BROTHER to "1/3"),
            listOf(Sources.A_25, Sources.A_14, Sources.Q4_12, Sources.A_30),
            "DERIVED: الأم تحجب الجدة (م25)، الأم الثلث والأخ لأم السدس، والباقي ردًّا بنسبة الفروض (م30).")

        c("C11", "أخ لأم + أخت لأم + أم",
            mapOf(Heir.MAT_BROTHER to 1, Heir.MAT_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.MOTHER to "1/3", Heir.MAT_BROTHER to "1/3", Heir.MAT_SISTER to "1/3"),
            listOf(Sources.Q4_12, Sources.A_10, Sources.A_14, Sources.A_30),
            "DERIVED: أولاد الأم الثلث بينهم سواء (م10)، الأم السدس لتعدد الإخوة (م14)، والباقي ردًّا (م30).")

        c("C12", "جد + أخ شقيق (القانون: مقاسمة / الحنفي: حجب)",
            mapOf(Heir.GRANDFATHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.GRANDFATHER to "1/2", Heir.FULL_BROTHER to "1/2"),
            listOf(Sources.A_22, Sources.S_JADD, Sources.SH_JADD),
            "DERIVED: م22: يقاسم الجد الأخ كأخ فيأخذ النصف. ومذهب أبي حنيفة: يحجب الإخوة ويأخذ الكل — يُعرضان معاً.",
            div = true)

        c("C13", "جد + أخت شقيقة (الباقي تعصيباً)",
            mapOf(Heir.GRANDFATHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.GRANDFATHER to "1/2", Heir.FULL_SISTER to "1/2"),
            listOf(Sources.Q4_176, Sources.A_13, Sources.A_22, Sources.S_JADD),
            "DERIVED: الأخت النصف فرضاً، والجد يأخذ الباقي تعصيباً لأنه مع أخت لم تُعصب بذكر (م22 الحالة الثانية).",
            div = true)

        c("C14", "زوج + أم + جد + أخ شقيق (الجد لا ينقص عن السدس)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.GRANDFATHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/3", Heir.GRANDFATHER to "1/6"),
            listOf(Sources.A_22, Sources.S_JADD, Sources.A_14),
            "DERIVED: الباقي بعد الفروض 1/6، والمقاسمة تعطي الجد 1/12 فاعتبر صاحب فرض بالسدس (م22).",
            div = true)

        c("C15", "خنثى مشكل + أم + عم شقيق",
            mapOf(Heir.MOTHER to 1, Heir.FULL_UNCLE to 1),
            mapOf(Heir.KHANTHA to "1/2", Heir.MOTHER to "1/6", Heir.FULL_UNCLE to "1/3"),
            listOf(Sources.A_46, Sources.S_KHANTHA, Sources.A_12),
            "DERIVED: لو ذكراً: 5/6؛ لو أنثى: 1/2 — فيأخذ أقل النصيبين (م46).",
            opt = Options(khantha = 1))

        c("C16", "أم + أخت شقيقة + أخ شقيق قاتل",
            mapOf(Heir.MOTHER to 1, Heir.FULL_SISTER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.MOTHER to "2/5", Heir.FULL_SISTER to "3/5"),
            listOf(Sources.H_QATIL, Sources.A_5, Sources.A_24, Sources.A_30),
            "DERIVED: القاتل محروم ولا يحجب غيره (م24)، فالأم ثلث والأخت نصف، والباقي ردًّا.",
            opt = Options(blocked = setOf(Heir.FULL_BROTHER)))

        c("C17", "أم + أخ مخالف في الدين",
            mapOf(Heir.MOTHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.MOTHER to "1"),
            listOf(Sources.H_KAFIR, Sources.A_6, Sources.A_24),
            "DERIVED: لا توارث بين مسلم وغير مسلم (م6)، والمحروم لا يحجب (م24) فترث الأم وحدها.",
            opt = Options(blocked = setOf(Heir.FULL_BROTHER)))

        c("C18", "زوجة + ابن مفقود + بنت (يوقف نصيب المفقود)",
            mapOf(Heir.WIFE to 1, Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.SON to "7/12", Heir.DAUGHTER to "7/24"),
            listOf(Sources.A_45, Sources.S_MAPQUD, Sources.A_11, Sources.A_19),
            "DERIVED: الزوجة الثمن، والباقي 7/8 بين الابن والبنت للذكر مثل حظ الأنثيين، ويوقف نصيب الابن (م45).",
            opt = Options(missing = Heir.SON))

        c("C19", "زوجة + أم + حمل (يوقف أوفر النصيبين)",
            mapOf(Heir.WIFE to 1, Heir.MOTHER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.MOTHER to "1/6", Heir.UNBORN to "17/24"),
            listOf(Sources.A_42, Sources.S_HAML, Sources.A_11),
            "DERIVED: لو كان ذكراً: 17/24؛ لو أنثى: 21/32 — فيوقف الأوفر وهو 17/24 (م42).",
            opt = Options(pregnancy = true))

        c("C20", "بنت بنت + ابن بنت (ذوو الأرحام — الصنف الأول)",
            mapOf(Heir.DAUGHTER_SON to 1, Heir.DAUGHTER_DAUGHTER to 1),
            mapOf(Heir.DAUGHTER_SON to "2/3", Heir.DAUGHTER_DAUGHTER to "1/3"),
            listOf(Sources.A_31, Sources.A_38, Sources.S_ARHAM),
            "DERIVED: لا عاصب ولا صاحب فرض نسبي، فالتركة لأولاد البنات للذكر مثل حظ الأنثيين (م31/م38).")

        c("C21", "جد غير صحيح + جدة غير صحيحة (الصنف الثاني)",
            mapOf(Heir.FALSE_GRANDFATHER to 1, Heir.FALSE_GRANDMOTHER to 1),
            mapOf(Heir.FALSE_GRANDFATHER to "2/3", Heir.FALSE_GRANDMOTHER to "1/3"),
            listOf(Sources.A_31, Sources.A_38, Sources.S_ARHAM),
            "DERIVED: الصنف الثاني من ذوي الأرحام، للذكر مثل حظ الأنثيين (م31/م38).")

        c("C22", "ابن أخت + بنت أخ (الصنف الثالث: ولد العاصب أولى)",
            mapOf(Heir.SISTER_SON to 1, Heir.BROTHER_DAUGHTER to 1),
            mapOf(Heir.BROTHER_DAUGHTER to "1", Heir.SISTER_SON to "0"),
            listOf(Sources.A_31, Sources.A_34, Sources.A_38),
            "DERIVED: DERIVED: بنت الأخ ولد عاصب فتُقدَّم على ابن الأخت (ولد ذي رحم) — م34، وللذكر مثل حظ الأنثيين م38.")

        c("C23", "بنتان + بنت ابن + أم",
            mapOf(Heir.DAUGHTER to 2, Heir.SON_DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.DAUGHTER to "4/5", Heir.MOTHER to "1/5"),
            listOf(Sources.A_12, Sources.A_27, Sources.A_14, Sources.A_30),
            "DERIVED: بنت الابن محجوبة بالبنتين (م27)، والباقي ردًّا على البنات والأم بنسبة فروضهم (م30).")

        c("C24", "بنت + بنت ابن + أم",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.DAUGHTER to "3/5", Heir.SON_DAUGHTER to "1/5", Heir.MOTHER to "1/5"),
            listOf(Sources.Q4_11, Sources.A_12, Sources.A_14, Sources.A_30),
            "DERIVED: البنت النصف وبنت الابن السدس تكملة الثلثين والأم السدس، والباقي ردًّا (م12/م30).")

        c("C25", "زوج + أم + أخ لأم + أخت لأم + أخ شقيق (المشتركة)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_BROTHER to 1, Heir.MAT_SISTER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "1/12",
                Heir.MAT_SISTER to "1/12", Heir.FULL_BROTHER to "1/6"),
            listOf(Sources.A_10, Sources.S_FURUD, Sources.A_11, Sources.A_14),
            "PUBLISHED: استغرقت الفروض التركة فشورك الأشقاء أولاد الأم في الثلث (م10). وأبو حنيفة: لا تشريك.",
            div = true)

        c("C26", "أب + أم + ابن",
            mapOf(Heir.FATHER to 1, Heir.MOTHER to 1, Heir.SON to 1),
            mapOf(Heir.FATHER to "1/6", Heir.MOTHER to "1/6", Heir.SON to "2/3"),
            listOf(Sources.Q4_11, Sources.A_9, Sources.A_14, Sources.H_ASABA),
            "DERIVED: الأب والأم السدس فرضاً، والباقي للابن تعصيباً (م9/م14/م16).")

        c("C27", "عم شقيق فقط",
            mapOf(Heir.FULL_UNCLE to 1),
            mapOf(Heir.FULL_UNCLE to "1"),
            listOf(Sources.A_17, Sources.H_ASABA),
            "DERIVED: العمومة الجهة الرابعة من العصبة بالنفس، فيأخذ الكل عند الانفراد (م17).")

        c("C28", "ابن أخ شقيق + عم شقيق",
            mapOf(Heir.FULL_NEPHEW to 1, Heir.FULL_UNCLE to 1),
            mapOf(Heir.FULL_NEPHEW to "1"),
            listOf(Sources.A_17, Sources.A_18),
            "DERIVED: ابن الأخ أقرب درجة من العم فيُقدم عليه (م18).")

        c("C29", "زوج + أب + ابن",
            mapOf(Heir.HUSBAND to 1, Heir.FATHER to 1, Heir.SON to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.FATHER to "1/6", Heir.SON to "7/12"),
            listOf(Sources.Q4_12, Sources.A_11, Sources.A_9, Sources.A_16),
            "DERIVED: الزوج الربع لوجود الفرع، والأب السدس، والباقي للابن تعصيباً.")

        c("C30", "أخت شقيقة + أخت لأب + أم",
            mapOf(Heir.FULL_SISTER to 1, Heir.PAT_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.FULL_SISTER to "3/5", Heir.PAT_SISTER to "1/5", Heir.MOTHER to "1/5"),
            listOf(Sources.Q4_176, Sources.A_13, Sources.A_14, Sources.A_30),
            "DERIVED: الشقيقة النصف، وللأخت لأب السدس تكملة الثلثين، والأم السدس، والباقي ردًّا (م13/م30).")

        c("C31", "بنت + أخت شقيقة (عصبة مع الغير)",
            mapOf(Heir.DAUGHTER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_SISTER to "1/2"),
            listOf(Sources.Q4_11, Sources.A_20, Sources.H_SISTERS),
            "DERIVED: البنت النصف فرضاً، والأخت الشقيقة تأخذ الباقي عصبة مع الغير (م20).")

        c("C32", "بنتان + أخت لأب (عصبة مع الغير)",
            mapOf(Heir.DAUGHTER to 2, Heir.PAT_SISTER to 1),
            mapOf(Heir.DAUGHTER to "2/3", Heir.PAT_SISTER to "1/3"),
            listOf(Sources.A_12, Sources.A_20),
            "DERIVED: البنتان الثلثان، والأخت لأب الباقي عصبة مع الغير (م20).")

        c("C33", "زوجة + ابن + بنت + أم",
            mapOf(Heir.WIFE to 1, Heir.SON to 1, Heir.DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.MOTHER to "1/6", Heir.SON to "17/36", Heir.DAUGHTER to "17/72"),
            listOf(Sources.Q4_11, Sources.A_11, Sources.A_14, Sources.A_19),
            "DERIVED: الزوجة الثمن والأم السدس، والباقي 17/24 بين الابن والبنت للذكر مثل حظ الأنثيين (م19).")

        c("C34", "جد + أخوان شقيقان (مقاسمة)",
            mapOf(Heir.GRANDFATHER to 1, Heir.FULL_BROTHER to 2),
            mapOf(Heir.GRANDFATHER to "1/3", Heir.FULL_BROTHER to "2/3"),
            listOf(Sources.A_22, Sources.S_JADD, Sources.SH_JADD),
            "DERIVED: يقاسمهم كأخ: أصل المقاسمة 6 (الجد سهمان والأخوان أربعة) — م22.",
            div = true)

        c("C35", "أخ لأم + عم شقيق",
            mapOf(Heir.MAT_BROTHER to 1, Heir.FULL_UNCLE to 1),
            mapOf(Heir.MAT_BROTHER to "1/6", Heir.FULL_UNCLE to "5/6"),
            listOf(Sources.Q4_12, Sources.A_10, Sources.A_17),
            "DERIVED: الأخ لأم السدس فرضاً، والباقي للعم تعصيباً (م10/م17).")

        c("C36", "أم + أخ شقيق + أخت شقيقة",
            mapOf(Heir.MOTHER to 1, Heir.FULL_BROTHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.FULL_BROTHER to "5/9", Heir.FULL_SISTER to "5/18"),
            listOf(Sources.Q4_11, Sources.A_14, Sources.A_19, Sources.H_ASABA),
            "DERIVED: الأم السدس لتعدد الإخوة، والباقي 5/6 بين الأخ والأخت للذكر مثل حظ الأنثيين (م19).")

        c("C37", "زوج + أخ لأم + أخت لأم + أم",
            mapOf(Heir.HUSBAND to 1, Heir.MAT_BROTHER to 1, Heir.MAT_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MAT_BROTHER to "1/6", Heir.MAT_SISTER to "1/6", Heir.MOTHER to "1/6"),
            listOf(Sources.Q4_12, Sources.A_10, Sources.A_11, Sources.A_14),
            "DERIVED: الزوج النصف، وأولاد الأم الثلث بينهم سواء، والأم السدس — استغرقت الفروض التركة.")

        c("C38", "زوجة + أختان لأم + أختان شقيقتان (عول 12→15)",
            mapOf(Heir.WIFE to 1, Heir.MAT_SISTER to 2, Heir.FULL_SISTER to 2),
            mapOf(Heir.WIFE to "1/5", Heir.MAT_SISTER to "4/15", Heir.FULL_SISTER to "8/15"),
            listOf(Sources.A_15, Sources.S_AWL, Sources.A_13, Sources.A_10),
            "DERIVED: 1/4 + 1/3 + 2/3 = 15/12 فعالت من 12 إلى 15 (م15).")

        c("C42", "زوج + أب + أم + بنت (عول 12→13)",
            mapOf(Heir.HUSBAND to 1, Heir.FATHER to 1, Heir.MOTHER to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.HUSBAND to "3/13", Heir.FATHER to "2/13", Heir.MOTHER to "2/13", Heir.DAUGHTER to "6/13"),
            listOf(Sources.A_15, Sources.S_AWL, Sources.Q4_11, Sources.Q4_12),
            "DERIVED: 1/4 + 1/6 + 1/6 + 1/2 = 13/12 فعالت من 12 إلى 13 (م15).")

        c("C43", "زوج + أم + أخ لأم + أخ شقيق",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_BROTHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "1/6", Heir.FULL_BROTHER to "1/6"),
            listOf(Sources.A_10, Sources.A_11, Sources.A_14, Sources.H_ASABA),
            "DERIVED: لا تشريك هنا لأن الفروض لم تستغرق التركة: الباقي 1/6 للأخ الشقيق تعصيباً (م16).")

        c("C40", "زوجة فقط (الرد على الزوجة)",
            mapOf(Heir.WIFE to 1),
            mapOf(Heir.WIFE to "1"),
            listOf(Sources.A_30, Sources.S_RADD, Sources.A_11),
            "DERIVED: م30: يرد الباقي إلى الزوجة عند عدم وجود عصبة ولا صاحب فرض نسبي ولا ذوي أرحام. والحنفية: الباقي لبيت المال.",
            div = true)

        c("C41", "أم + زوجة + ابن قاتل (فرع محروم لا يحجب)",
            mapOf(Heir.MOTHER to 1, Heir.WIFE to 1, Heir.SON to 1),
            mapOf(Heir.WIFE to "1/4", Heir.MOTHER to "3/4"),
            listOf(Sources.H_QATIL, Sources.A_5, Sources.A_24),
            "DERIVED: القاتل محروم (حديث «لا يرث القاتل شيئاً»)، وم24 «المحروم… لا يحجب أحداً» ⇒ لا يُحسب فرعاً وارثاً: الزوجة الربع والأم الثلث رداً (م30).",
            opt = Options(blocked = setOf(Heir.SON)))

        c("C39", "لا وارث",
            mapOf(),
            mapOf(),
            listOf(Sources.A_4),
            "DERIVED: لا وارث ⇒ لا أنصبة تُعرض؛ م4: «آلت التركة أو ما بقي منها إلى الخزانة العامة».",
            status = Status.NEEDS_REVIEW)
    }

    fun all(): List<Case> = list
}
