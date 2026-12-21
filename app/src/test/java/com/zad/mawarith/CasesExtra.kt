/* © زاد المسلم · 2026 */
package com.zad.mawarith

/**
 * الحالات الإضافية (C44 وما بعدها) + حالات الوصية الواجبة والمناسخات والغرقى.
 *
 * كل ناتج هنا محسوب باليد من نص المادة أو المتن قبل تشغيل المحرك، ومكتوب في الحالة نفسها.
 * والحالات التي حلّها منشور في المصدر معلَّمة `PUBLISHED` في `source`، وما عداها `DERIVED`
 * (تطبيق حرفي لنص المادة — لا تخمين).
 */
object CasesExtra {

    private val list = ArrayList<Case>()

    private fun c(
        id: String, title: String, heirs: Map<Heir, Int>, expected: Map<Heir, String>,
        refs: List<String>, source: String,
        status: Status = Status.OK, div: Boolean = false, opt: Options = Options()
    ) {
        list.add(Case(id, title, heirs, opt, expected, status, div, refs, source))
    }

    init {
        // ---- تعدد الزوجات + التصحيح ----
        c("C44", "٣ زوجات + ابن (الثمن بينهن، تصحيح 8×3=24)",
            mapOf(Heir.WIFE to 3, Heir.SON to 1),
            mapOf(Heir.WIFE to "1/8", Heir.SON to "7/8"),
            listOf(Sources.Q4_12, Sources.A_11, Sources.A_16, Sources.RH_TAFSIH),
            "DERIVED: الثمن للزوجات (م11)، والباقي للابن تعصيباً (م16). نصيب الزوجة الواحدة 1/24 بعد التصحيح (الرحبية 136–153).")

        // ---- العول 24 ← 27 ----
        c("C45", "زوجة + بنتان + أب + أم (عول 24→27)",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 2, Heir.FATHER to 1, Heir.MOTHER to 1),
            mapOf(Heir.WIFE to "3/27", Heir.DAUGHTER to "16/27", Heir.FATHER to "4/27", Heir.MOTHER to "4/27"),
            listOf(Sources.A_15, Sources.S_AWL, Sources.A_11, Sources.A_12, Sources.A_9, Sources.A_14),
            "DERIVED: 3/24 + 16/24 + 4/24 + 4/24 = 27/24، فعالت من 24 إلى 27 (م15؛ السراجية: «ومن أربعة وعشرين إلى سبعة وعشرين»).")

        // ---- حجب النقصان: الزوج والأم مع الفرع ----
        c("C46", "زوج + أم + بنت + ابن (حجب نقصان للزوج والأم)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.DAUGHTER to 1, Heir.SON to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.MOTHER to "1/6", Heir.DAUGHTER to "7/36", Heir.SON to "7/18"),
            listOf(Sources.Q4_12, Sources.Q4_11, Sources.A_11, Sources.A_14, Sources.A_19, Sources.A_23),
            "DERIVED: الزوج من النصف إلى الربع، والأم من الثلث إلى السدس بالفرع الوارث (م11/م14/م23)، والباقي 7/12 بين الابن والبنت 2:1 (م19).")

        // ---- تصحيح مع الرد ----
        c("C47", "زوجتان + أم + أخ لأم (رد + تصحيح 4×2=8)",
            mapOf(Heir.WIFE to 2, Heir.MOTHER to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.MOTHER to "1/2", Heir.MAT_BROTHER to "1/4"),
            listOf(Sources.A_30, Sources.A_14, Sources.A_10, Sources.RH_TAFSIH),
            "DERIVED: الربع للزوجتين (1/8 لكل واحدة)، والباقي 3/4 ردًّا على الأم وأخيها الأم بنسبة فروضهما 1/3 : 1/6 (م30).")

        // ---- الأكدرية (مسألة منشورة) ----
        c("C48", "زوج + أم + أخت شقيقة + جد (الأكدرية — القانون م22)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.FULL_SISTER to 1, Heir.GRANDFATHER to 1),
            mapOf(Heir.HUSBAND to "3/9", Heir.MOTHER to "2/9", Heir.FULL_SISTER to "3/9", Heir.GRANDFATHER to "1/9"),
            listOf(Sources.A_22, Sources.RH_AKDARIYYA, Sources.S_JADD, Sources.A_15),
            "PUBLISHED (الرحبية 115–119): «زوج وأم وهما تمامها… فيفترض النصف لها والسدس له حتى تعول بالفروض المجملة». " +
                "وبنص م22: الجد مع أخت لم تعصب بالذكور يأخذ الباقي، ولا ينقص عن السدس — 1/2+1/3+1/2+1/6 = 9/6 فعالت من 6 إلى 9.",
            div = true)

        // ---- ذوو الأرحام: الصنف الثالث (م34) ----
        c("C49", "بنت أخ + ابن أخ لأم (الصنف الثالث: ولد العاصب أولى)",
            mapOf(Heir.BROTHER_DAUGHTER to 1, Heir.MAT_NEPHEW to 1),
            mapOf(Heir.BROTHER_DAUGHTER to "1", Heir.MAT_NEPHEW to "0"),
            listOf(Sources.A_31, Sources.A_34, Sources.A_38),
            "DERIVED: بنت الأخ ولد عاصب، وابن الأخ لأم ولد ذي رحم — فولد العاصب أولى (م34).")

        c("C50", "ابن أخت + بنت أخت (الصنف الثالث: 2:1)",
            mapOf(Heir.SISTER_SON to 1, Heir.SISTER_DAUGHTER to 1),
            mapOf(Heir.SISTER_SON to "2/3", Heir.SISTER_DAUGHTER to "1/3"),
            listOf(Sources.A_31, Sources.A_34, Sources.A_38),
            "DERIVED: اتحدا في الدرجة وقوة القرابة فاشتركا، وللذكر مثل حظ الأنثيين (م34/م38).")

        // ---- حجب النقصان: الأخت لأب مع الشقيقة ----
        c("C51", "زوج + أخت شقيقة + أخت لأب (حجب نقصان + عول 6→7)",
            mapOf(Heir.HUSBAND to 1, Heir.FULL_SISTER to 1, Heir.PAT_SISTER to 1),
            mapOf(Heir.HUSBAND to "3/7", Heir.FULL_SISTER to "3/7", Heir.PAT_SISTER to "1/7"),
            listOf(Sources.Q4_12, Sources.Q4_176, Sources.A_11, Sources.A_13, Sources.A_29, Sources.A_15),
            "DERIVED: الأخت لأب من النصف إلى السدس مع الشقيقة (م13ب/م29)، والمجموع 1/2+1/2+1/6 = 7/6 فعالت من 6 إلى 7 (م15).")

        // ---- حجب النقصان: بنت الابن مع البنت ----
        c("C52", "بنت + بنت ابن + أم + أب (بنت الابن السدس)",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.SON_DAUGHTER to "1/6", Heir.MOTHER to "1/6", Heir.FATHER to "1/6"),
            listOf(Sources.A_12, Sources.A_27, Sources.A_14, Sources.A_9),
            "DERIVED: بنت الابن من النصف إلى السدس مع البنت (م12ب/م27)، والأم السدس للفرع، والأب السدس فرضاً — استغرقت الفروض التركة.")

        // ---- عصبة مع الغير + عاصب بالنفس ----
        c("C53", "أخت شقيقة + أخت لأب + أخ لأب (الأخ لأب يعصب أخته)",
            mapOf(Heir.FULL_SISTER to 1, Heir.PAT_SISTER to 1, Heir.PAT_BROTHER to 1),
            mapOf(Heir.FULL_SISTER to "1/2", Heir.PAT_BROTHER to "1/3", Heir.PAT_SISTER to "1/6"),
            listOf(Sources.Q4_176, Sources.A_13, Sources.A_19),
            "DERIVED: الشقيقة النصف (م13أ)، والباقي 1/2 بين الأخ لأب وأخته للذكر مثل حظ الأنثيين (م19).")

        // ---- الرد على صاحب فرض نسبي مع زوج ----
        c("C54", "زوجة + بنت + أم (رد بنسبة الفروض)",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "21/32", Heir.MOTHER to "7/32"),
            listOf(Sources.A_30, Sources.A_11, Sources.A_12, Sources.A_14),
            "DERIVED: 1/8+1/2+1/6 = 19/24، والباقي 5/24 ردًّا على البنت والأم بنسبة 3:1 (م30).")

        // ---- ولد الأم مع العم ----
        c("C55", "أم + أخ لأم + أخت لأم + عم شقيق",
            mapOf(Heir.MOTHER to 1, Heir.MAT_BROTHER to 1, Heir.MAT_SISTER to 1, Heir.FULL_UNCLE to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "1/6", Heir.MAT_SISTER to "1/6", Heir.FULL_UNCLE to "1/2"),
            listOf(Sources.A_14, Sources.A_10, Sources.A_16),
            "DERIVED: الأم السدس لتعدد الإخوة (م14)، وأولاد الأم الثلث بينهم بالسواء (م10)، والباقي للعم تعصيباً (م16).")

        // ---- ذوو الأرحام: الصنف الرابع، الطائفة الأولى (م35) ----
        c("C56", "عم لأم + عمة + خال + خالة (الثلثان لأب والثلث لأم)",
            mapOf(Heir.PAT_UNCLE_MAT to 1, Heir.PAT_AUNT to 1, Heir.MAT_UNCLE to 1, Heir.MAT_AUNT to 1),
            mapOf(Heir.PAT_UNCLE_MAT to "4/9", Heir.PAT_AUNT to "2/9", Heir.MAT_UNCLE to "2/9", Heir.MAT_AUNT to "1/9"),
            listOf(Sources.A_31, Sources.A_35, Sources.A_38),
            "DERIVED: عند اجتماع الفريقين الثلثان لقرابة الأب والثلث لقرابة الأم (م35)؛ وفريق الأب (عم لأم + عمة) ٢:١، وفريق الأم (خال + خالة) ٢:١ (م38).")

        c("C57", "خال + خالتان (فريق الأم وحده)",
            mapOf(Heir.MAT_UNCLE to 1, Heir.MAT_AUNT to 2),
            mapOf(Heir.MAT_UNCLE to "1/2", Heir.MAT_AUNT to "1/2"),
            listOf(Sources.A_31, Sources.A_35, Sources.A_38),
            "DERIVED: عند انفراد فريق الأم يأخذ التركة، ويُقسم ٢:١ — للخال 1/2 وللخالتين 1/2 (م35/م38).")

        // ---- ذوو الأرحام: الصنف الرابع، الطائفة الثانية (م36) ----
        c("C58", "ابن من الطائفة الأولى + بنت العم (ولد العاصب أولى)",
            mapOf(Heir.T2_MALE to 1, Heir.PAT_COUSIN_DAUGHTER to 1),
            mapOf(Heir.PAT_COUSIN_DAUGHTER to "1", Heir.T2_MALE to "0"),
            listOf(Sources.A_31, Sources.A_36),
            "DERIVED: بنت العم ولد عاصب فتُقدَّم على ولد ذي الرحم في الطائفة الثانية (م36).")

        // ---- فروع لم تكن مغطاة ----
        c("C59", "بنت + بنت ابن + ابن ابن (ابن الابن يعصب بنت الابن)",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.SON_SON to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.SON_SON to "1/3", Heir.SON_DAUGHTER to "1/6"),
            listOf(Sources.A_12, Sources.A_19),
            "DERIVED: البنت النصف (م12)، والباقي 1/2 بين ابن الابن وبنت الابن للذكر مثل حظ الأنثيين (م19).")

        c("C60", "جدة أم الأب + أخ شقيق (الجدة السدس)",
            mapOf(Heir.GRANDMOTHER_PAT to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.GRANDMOTHER_PAT to "1/6", Heir.FULL_BROTHER to "5/6"),
            listOf(Sources.A_14, Sources.H_JADDA, Sources.A_16),
            "DERIVED: الجدة السدس (م14، وحديث الجدة عند أبي داود)، والباقي للأخ الشقيق تعصيباً (م16).")

        c("C61", "جدة أم الأم + جدة أم الأب + ابن (الجدة السدس بينهن بالسواء)",
            mapOf(Heir.GRANDMOTHER_MAT to 1, Heir.GRANDMOTHER_PAT to 1, Heir.SON to 1),
            mapOf(Heir.GRANDMOTHER_MAT to "1/12", Heir.GRANDMOTHER_PAT to "1/12", Heir.SON to "5/6"),
            listOf(Sources.A_14, Sources.H_JADDA, Sources.A_16),
            "DERIVED: الجدات السدس يقسم بينهن على السواء (م14)، والباقي للابن تعصيباً.")

        c("C62", "زوج + أم + ثلاثة إخوة لأم (استغرقت الفروض التركة)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_BROTHER to 2, Heir.MAT_SISTER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "2/9", Heir.MAT_SISTER to "1/9"),
            listOf(Sources.Q4_12, Sources.Q4_11, Sources.A_11, Sources.A_14, Sources.A_10),
            "DERIVED: الزوج النصف، والأم السدس، وأولاد الأم الثلث بينهم بالسواء (لكل واحد 1/9) — 1/2+1/6+1/3 = 1.")

        c("C63", "ابن عم شقيق + ابن عم لأب (الأقوى قرابة)",
            mapOf(Heir.FULL_COUSIN to 1, Heir.PAT_COUSIN to 1),
            mapOf(Heir.FULL_COUSIN to "1", Heir.PAT_COUSIN to "0"),
            listOf(Sources.A_17, Sources.A_18),
            "DERIVED: اتحدا جهة ودرجة فالتقديم بالقوة — الشقيق أولى (م18).")

        c("C64", "أم + أخ لأم + ابن (الابن يحجب الأخ لأم)",
            mapOf(Heir.MOTHER to 1, Heir.MAT_BROTHER to 1, Heir.SON to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "0", Heir.SON to "5/6"),
            listOf(Sources.A_26, Sources.A_14, Sources.A_16),
            "DERIVED: الابن يحجب الأخ لأم (م26)، والأم السدس للفرع، والباقي للابن تعصيباً.")

        c("C65", "زوجة + أخت شقيقة + أخت لأب (حجب نقصان ثم رد)",
            mapOf(Heir.WIFE to 1, Heir.FULL_SISTER to 1, Heir.PAT_SISTER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.FULL_SISTER to "9/16", Heir.PAT_SISTER to "3/16"),
            listOf(Sources.A_13, Sources.A_29, Sources.A_30),
            "DERIVED: الشقيقة النصف، والأخت لأب السدس (م13ب/م29)، والمجموع 11/12 فيرد الباقي 1/12 على الأختين بنسبة 3:1 (م30).")

        c("C66", "بنت + أخت لأب (عصبة مع الغير)",
            mapOf(Heir.DAUGHTER to 1, Heir.PAT_SISTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.PAT_SISTER to "1/2"),
            listOf(Sources.Q4_11, Sources.A_20),
            "DERIVED: البنت النصف (م12)، والأخت لأب تأخذ الباقي عصبة مع الغير (م20).")

        // م23 «والمحجوب يحجب غيره» + م14: الإخوة المحجوبون بالأب يحجبون الأم إلى السدس.
        c("C67", "أم + أب + أخوان شقيقان (المحجوب يحجب غيره — م23)",
            mapOf(Heir.MOTHER to 1, Heir.FATHER to 1, Heir.FULL_BROTHER to 2),
            mapOf(Heir.MOTHER to "1/6", Heir.FATHER to "5/6"),
            listOf(Sources.A_14, Sources.A_23),
            "DERIVED: م23 «والمحجوب يحجب غيره» ⇒ الأخوان المحجوبان بالأب يحجبان الأم من الثلث إلى السدس (م14)، والأب الباقي تعصيباً.")

        // م30: ذوو الأرحام يُقدَّمون على الزوجين في الرد.
        c("C68", "زوجة + بنت بنت (ذوو الأرحام قبل الرد على الزوجة)",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER_DAUGHTER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.DAUGHTER_DAUGHTER to "3/4"),
            listOf(Sources.A_30, Sources.A_31, Sources.A_32),
            "DERIVED: الزوجة الربع، والباقي 3/4 لبنت البنت (ذوو الأرحام — الصنف الأول)، ولا يُرد على الزوجة مع وجود ذي رحم — م30/م31.")

        // م29: الأخت الشقيقة العصبة مع الغير تحجب الأخت لأب.
        c("C69", "بنت + أخت شقيقة + أخت لأب (الشقيقة عصبة مع الغير فتحجب الأخت لأب)",
            mapOf(Heir.DAUGHTER to 1, Heir.FULL_SISTER to 1, Heir.PAT_SISTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_SISTER to "1/2", Heir.PAT_SISTER to "0"),
            listOf(Sources.A_20, Sources.A_29),
            "DERIVED: البنت النصف، والشقيقة الباقي عصبة مع الغير (م20)، والأخت لأب محجوبة بالشقيقة العصبة مع الغير (م29).")

        // م25: الجد الصحيح يحجب الجدة التي هي أصله.
        c("C70", "جد + جدة أم الأب (الجد يحجب الجدة التي هي أصله)",
            mapOf(Heir.GRANDFATHER to 1, Heir.GRANDMOTHER_PAT to 1),
            mapOf(Heir.GRANDFATHER to "1", Heir.GRANDMOTHER_PAT to "0"),
            listOf(Sources.A_25, Sources.A_16),
            "DERIVED: الجد الصحيح يحجب الجدة التي هي أصله (م25)، والباقي له تعصيباً (م16).")

        // ذوو الأرحام — الصنف الرابع، الطوائف ٣ و٥ و٦
        c("C71", "الطائفة الثالثة: فريقا الأب والأم (الثلثان للأب والثلث للأم)",
            mapOf(Heir.T3_PAT_M_ABWYN to 1, Heir.T3_PAT_F_ABWYN to 1, Heir.T3_MAT_M_ABWYN to 1),
            mapOf(Heir.T3_PAT_M_ABWYN to "4/9", Heir.T3_PAT_F_ABWYN to "2/9", Heir.T3_MAT_M_ABWYN to "1/3"),
            listOf(Sources.A_31, Sources.A_35, Sources.A_38),
            "DERIVED: الثلثان لفريق الأب (وفيه للذكر مثل حظ الأنثيين) والثلث لفريق الأم — م35/م38.")

        c("C72", "الطائفة الخامسة قبل السادسة (الترتيب في م31)",
            mapOf(Heir.T5_MAT_M_ABWYN to 1, Heir.T6_PAT_M_ASB to 1),
            mapOf(Heir.T5_MAT_M_ABWYN to "1", Heir.T6_PAT_M_ASB to "0"),
            listOf(Sources.A_31, Sources.A_35),
            "DERIVED: طوائف الصنف الرابع مقدَّم بعضها على بعض بالترتيب — فالخامسة قبل السادسة (م31).")

        c("C73", "الطائفة السادسة: فريق الأب وحده (٢:١)",
            mapOf(Heir.T6_PAT_M_ASB to 1, Heir.T6_PAT_F_ASB to 1),
            mapOf(Heir.T6_PAT_M_ASB to "2/3", Heir.T6_PAT_F_ASB to "1/3"),
            listOf(Sources.A_31, Sources.A_36, Sources.A_38),
            "DERIVED: عند انفراد فريق يأخذ التركة، ويُقسم ٢:١ — م36/م38.")

        // جهة القرابة الصريحة — م33/م36
        c("C74", "الصنف الثاني بجهتين: جد غير صحيح (أب) + جدة غير صحيحة (أم)",
            mapOf(Heir.FALSE_GRANDFATHER_PAT to 1, Heir.FALSE_GRANDMOTHER_MAT to 1),
            mapOf(Heir.FALSE_GRANDFATHER_PAT to "2/3", Heir.FALSE_GRANDMOTHER_MAT to "1/3"),
            listOf(Sources.A_31, Sources.A_33),
            "DERIVED: اختلف الحيز → الثلثان لقرابة الأب والثلث لقرابة الأم — م33.")

        // م31 (تعريف الطائفة الرابعة) + م36 (حكمها): أولاد الطائفة الثالثة وبنات أعمام الأب.
        c("C76", "الطائفة الرابعة: ذكر وأنثى من فريق الأب (م31/م36)",
            mapOf(Heir.T4_PAT_M_ASB to 1, Heir.T4_PAT_F_ASB to 1),
            mapOf(Heir.T4_PAT_M_ASB to "2/3", Heir.T4_PAT_F_ASB to "1/3"),
            listOf(Sources.A_31, Sources.A_36, Sources.A_38),
            "DERIVED: الصنف الرابع — الطائفة الرابعة (م31)، وحكمها كالطائفة الثانية (م36): فريق الأب وحده، وداخل الفريق للذكر مثل حظ الأنثيين (م38) ⇒ ٢:١.")

        // م39/م40: العصبة السببية بالولاء — بعد العصبة بالنسب وقبل الرد.
        c("C77", "بنت + معتِق (العصبة السببية — م39/م40)",
            mapOf(Heir.DAUGHTER to 1, Heir.MOLA_MASTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.MOLA_MASTER to "1/2"),
            listOf(Sources.A_39, Sources.A_40, Sources.A_12),
            "DERIVED: البنت النصف فرضاً (م12)، والباقي للمعتِق تعصيباً بالولاء (م39/م40).")

        // م35: «فمن كان لأبوين فهو أولى ممن كان لأب» — الأقوى يحجب الأضعف، مش يقاسمه.
        c("C78", "عم الأب لأبوين + عم الأب لأب (القوة تحجب — م35)",
            mapOf(Heir.T3_PAT_M_ABWYN to 1, Heir.T3_PAT_M_AB to 1),
            mapOf(Heir.T3_PAT_M_ABWYN to "1"),
            listOf(Sources.A_31, Sources.A_35),
            "DERIVED: م35: لأبوين أولى من لأب ⇒ يأخذ الكل، والآخر محجوب بلا نصيب.")

        // م36: «فإن كانوا مختلفين قدم ولد العاصب على ولد ذي الرحم» — حجب لا مقاسمة.
        c("C79", "الطائفة الرابعة: ولد عاصب + ولد ذي رحم (م36)",
            mapOf(Heir.T4_PAT_M_ASB to 1, Heir.T4_PAT_F_RHM to 1),
            mapOf(Heir.T4_PAT_M_ASB to "1"),
            listOf(Sources.A_31, Sources.A_36),
            "DERIVED: م36: ولد العاصب أولى من ولد ذي الرحم ⇒ يأخذ الكل، والآخر محجوب بلا نصيب.")

        // م47: ولد الزنا واللعان يرث من الأم وقرابتها، وجهة الأب لا ترث ولا تحجب.
        c("C80", "ولد زنا: أم + عم (جهة الأب مسدودة — م47)",
            mapOf(Heir.MOTHER to 1, Heir.PAT_UNCLE to 1),
            mapOf(Heir.MOTHER to "1"),
            listOf(Sources.A_47),
            "DERIVED: م47 «يرث ولد الزنا وولد اللعان من الأم وقرابتها، وترثهما الأم وقرابتها» ⇒ العم من جهة الأب لا يرث؛ الأم تأخذ فرضها ويردّ إليها الباقي (م30).",
            opt = Options(illegitimate = true))

        c("C75", "الطائفة الثانية بجهتين (الثلثان للأب والثلث للأم)",
            mapOf(Heir.T2_PAT_M to 1, Heir.T2_MAT_F to 1),
            mapOf(Heir.T2_PAT_M to "2/3", Heir.T2_MAT_F to "1/3"),
            listOf(Sources.A_31, Sources.A_36),
            "DERIVED: عند اختلاف الحيز الثلثان لقرابة الأب والثلث لقرابة الأم — م36.")
    }

    fun all(): List<Case> = list
}

// ======================= الوصية الواجبة =======================

class WasiyyaCase(
    val id: String,
    val title: String,
    val base: Case,
    val branches: List<WasiyyaBranch>,
    /** مجموع الوصية الواجبة المتوقع. */
    val expectTotal: String,
    /** نصيب الفرد من كل فرع: (رقم الفرع، الوارث) → كسر. */
    val expectPerChild: Map<Pair<Int, Heir>, String>,
    val expectCapped: Boolean
)

object WasiyyaCases {
    private val list = ArrayList<WasiyyaCase>()
    private fun w(
        id: String, title: String, heirs: Map<Heir, Int>, branches: List<WasiyyaBranch>,
        total: String, perChild: Map<Pair<Int, Heir>, String>, capped: Boolean
    ) {
        list.add(WasiyyaCase(id, title,
            Case(id, title, heirs, Options(), emptyMap(), Status.OK, false, emptyList(), "وصية واجبة"),
            branches, total, perChild, capped))
    }

    init {
        w("W01", "زوجة + ابنان + فرع ابن متوفى (ابن وبنت)",
            mapOf(Heir.WIFE to 1, Heir.SON to 2),
            listOf(WasiyyaBranch(parentIsSon = true, sons = 1, daughters = 1)),
            "7/24",
            mapOf((0 to Heir.SON) to "7/36", (0 to Heir.DAUGHTER) to "7/72"), false)

        w("W02", "زوجة + بنت + فرع بنت متوفاة (ابن) — الوصية تُحدّ بالثلث",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1),
            listOf(WasiyyaBranch(parentIsSon = false, sons = 1, daughters = 0)),
            "1/3",
            mapOf((0 to Heir.SON) to "1/3"), true)

        w("W03", "أب + أم + فرع بنت متوفاة (بنت) — الوصية تُحدّ بالثلث",
            mapOf(Heir.FATHER to 1, Heir.MOTHER to 1),
            listOf(WasiyyaBranch(parentIsSon = false, sons = 0, daughters = 1)),
            "1/3",
            mapOf((0 to Heir.DAUGHTER) to "1/3"), true)

        w("W04", "فرع ابن متوفى أعطاه الميت بغير عوض (لا وصية — م76)",
            mapOf(Heir.WIFE to 1, Heir.SON to 1),
            listOf(WasiyyaBranch(parentIsSon = true, sons = 1, daughters = 0, alreadyGiven = true)),
            "0", emptyMap(), false)

        w("W05", "فرع الابن وارث بالفعل (أبناء الابن يرثون — لا وصية)",
            mapOf(Heir.WIFE to 1, Heir.SON_SON to 1),
            listOf(WasiyyaBranch(parentIsSon = true, sons = 1, daughters = 0)),
            "0", emptyMap(), false)

        // فرع البنت: نصيبها لو كانت حية = 5/18 (الأم 1/6 والباقي بين الابن والبنت 2:1 — م19)،
        // وفرع الابن = 5/12 (الأم 1/6 والباقي بين ابنين). مجموعهما 25/36 > الثلث، فمحاصة في الثلث.
        w("W06", "فرعان: بنت متوفاة (ابن) + ابن متوفى (بنت) — محاصة في الثلث",
            mapOf(Heir.MOTHER to 1, Heir.SON to 1),
            listOf(
                WasiyyaBranch(parentIsSon = false, sons = 1, daughters = 0),
                WasiyyaBranch(parentIsSon = true, sons = 0, daughters = 1)
            ),
            "1/3",
            mapOf((0 to Heir.SON) to "2/15", (1 to Heir.DAUGHTER) to "1/5"), true)
    }

    fun all(): List<WasiyyaCase> = list
}

// ======================= المناسخات =======================

class MunasakhatCase(
    val id: String,
    val title: String,
    val stages: List<MunasakhatStage>,
    val dead: List<Heir>,
    val expect: Map<Heir, String>
)

object MunasakhatCases {
    private val list = ArrayList<MunasakhatCase>()
    init {
        list.add(MunasakhatCase("M01", "زوج + ابن مات قبل القسمة (ورثته: زوجة وبنت)",
            listOf(
                MunasakhatStage(mapOf(Heir.HUSBAND to 1, Heir.SON to 1)),
                MunasakhatStage(mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1))
            ),
            listOf(Heir.SON),
            mapOf(Heir.HUSBAND to "1/4", Heir.WIFE to "3/32", Heir.DAUGHTER to "21/32")))

        list.add(MunasakhatCase("M02", "أم + أخوان شقيقان، مات أحدهما قبل القسمة (ورثته: زوجة وبنت)",
            listOf(
                MunasakhatStage(mapOf(Heir.MOTHER to 1, Heir.FULL_BROTHER to 2)),
                MunasakhatStage(mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1))
            ),
            listOf(Heir.FULL_BROTHER),
            mapOf(Heir.MOTHER to "1/6", Heir.FULL_BROTHER to "5/12", Heir.WIFE to "5/96", Heir.DAUGHTER to "35/96")))
    }
    fun all(): List<MunasakhatCase> = list
}

// ======================= الغرقى =======================

class GharqaCase(
    val id: String,
    val title: String,
    val people: List<IncidentPerson>,
    val deadAmong: Map<String, List<Heir>>,
    val expect: Map<String, Map<Heir, String>>
)

object GharqaCases {
    private val list = ArrayList<GharqaCase>()
    init {
        list.add(GharqaCase("G01", "أخوان شقيقان غرقا معاً ولكل واحد ولد",
            listOf(
                IncidentPerson("A", mapOf(Heir.FULL_BROTHER to 1, Heir.SON to 1)),
                IncidentPerson("B", mapOf(Heir.FULL_BROTHER to 1, Heir.DAUGHTER to 1))
            ),
            mapOf("A" to listOf(Heir.FULL_BROTHER), "B" to listOf(Heir.FULL_BROTHER)),
            mapOf("A" to mapOf(Heir.SON to "1"), "B" to mapOf(Heir.DAUGHTER to "1"))))

        list.add(GharqaCase("G02", "زوج وزوجة غرقا معاً",
            listOf(
                IncidentPerson("A", mapOf(Heir.WIFE to 1, Heir.FULL_BROTHER to 1)),
                IncidentPerson("B", mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1))
            ),
            mapOf("A" to listOf(Heir.WIFE), "B" to listOf(Heir.HUSBAND)),
            mapOf("A" to mapOf(Heir.FULL_BROTHER to "1"), "B" to mapOf(Heir.MOTHER to "1"))))
    }
    fun all(): List<GharqaCase> = list
}
