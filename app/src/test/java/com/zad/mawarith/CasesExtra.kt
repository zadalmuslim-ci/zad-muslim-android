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
        c("C56", "عم لأم + عمة لأبوين + خال لأبوين + خالة لأبوين (القوة تحجب — م35)",
            mapOf(Heir.T1_UNCLE_UM to 1, Heir.T1_AUNT_ABWYN to 1, Heir.T1_KHAL_ABWYN to 1, Heir.T1_KHALA_ABWYN to 1),
            mapOf(Heir.T1_UNCLE_UM to "0", Heir.T1_AUNT_ABWYN to "2/3", Heir.T1_KHAL_ABWYN to "2/9", Heir.T1_KHALA_ABWYN to "1/9"),
            listOf(Sources.A_31, Sources.A_35, Sources.A_38),
            "DERIVED: م35 «قدم أقواهم قرابة» ⇒ العمة لأبوين تحجب العم لأم داخل فريق الأب، فيأخذ الفريق كله (الثلثان)؛ وفريق الأم الثلث ٢:١ (م38).")

        c("C57", "خال + خالتان (فريق الأم وحده)",
            mapOf(Heir.T1_KHAL_ABWYN to 1, Heir.T1_KHALA_ABWYN to 2),
            mapOf(Heir.T1_KHAL_ABWYN to "1/2", Heir.T1_KHALA_ABWYN to "1/2"),
            listOf(Sources.A_31, Sources.A_35, Sources.A_38),
            "DERIVED: عند انفراد فريق الأم يأخذ التركة، ويُقسم ٢:١ — للخال 1/2 وللخالتين 1/2 (م35/م38).")

        // ---- ذوو الأرحام: الصنف الرابع، الطائفة الثانية (م36) ----
        c("C58", "ابن من الطائفة الأولى + بنت العم (ولد العاصب أولى)",
            mapOf(Heir.T2_PAT_M_RHM to 1, Heir.T2_PAT_M_ASB to 1),
            mapOf(Heir.T2_PAT_M_ASB to "1", Heir.T2_PAT_M_RHM to "0"),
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

        // م39(٣): الأم غير حرة الأصل — واقعة متاحة، وشرط الجرّ غير ممثَّل (يُعلَن ولا يُخمَّن).
        c("C81", "أم + أخ لأم + أم غير حرة الأصل (م39 — شرط الجرّ غير ممثَّل)",
            mapOf(Heir.MOTHER to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.MOTHER to "2/3", Heir.MAT_BROTHER to "1/3"),
            listOf(Sources.A_39),
            "DERIVED: الأم الثلث والأخ لأم السدس، والباقي ردًّا ٢:١ (م٣٠/م٣٨). وشرط الجرّ في م٣٩(٣) غير ممثَّل — يُعرض تحذير صريح.",
            opt = Options(motherNotFreeborn = true))

        // ===== مسائل الحياة اليومية (مصدرها مواد القانون ١١ · ١٢ · ١٤ · ١٦ · ١٧ · ٣٠) =====
        c("D01", "زوج + بنتان (رد على البنتين — م12/م30)",
            mapOf(Heir.HUSBAND to 1, Heir.DAUGHTER to 2),
            mapOf(Heir.HUSBAND to "1/4", Heir.DAUGHTER to "3/4"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوج الربع مع الفرع (م11)، والبنتان الثلثان (م12)، والباقي ردًّا عليهما (م30).")

        c("D02", "زوجة + بنتان + أب",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 2, Heir.FATHER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "2/3", Heir.FATHER to "5/24"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_21),
            "DERIVED: الزوجة الثمن (م11)، البنتان الثلثان (م12)، والأب السدس فرضًا وما بقى تعصيبًا (م16/م21).")

        c("D03", "أم + أخوان شقيقان",
            mapOf(Heir.MOTHER to 1, Heir.FULL_BROTHER to 2),
            mapOf(Heir.MOTHER to "1/6", Heir.FULL_BROTHER to "5/6"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم السدس لوجود العدد من الإخوة (م14)، والأخوان الباقي تعصيبًا (م16).")

        c("D04", "ابن + بنت (للذكر مثل حظ الأنثيين)",
            mapOf(Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.SON to "2/3", Heir.DAUGHTER to "1/3"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: الابن والبنت عصبة بالغير، للذكر مثل حظ الأنثيين (م16، النساء ١١).")

        c("D05", "ابنان + بنت (٢:١)",
            mapOf(Heir.SON to 2, Heir.DAUGHTER to 1),
            mapOf(Heir.SON to "4/5", Heir.DAUGHTER to "1/5"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: خمسة أسهم: لكل ابن سهمان وللبنت سهم (م16).")

        c("D06", "زوجة + ابنان",
            mapOf(Heir.WIFE to 1, Heir.SON to 2),
            mapOf(Heir.WIFE to "1/8", Heir.SON to "7/8"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوجة الثمن مع الفرع (م11)، والابنان الباقي تعصيبًا (م16).")

        c("D07", "أب + بنتان",
            mapOf(Heir.FATHER to 1, Heir.DAUGHTER to 2),
            mapOf(Heir.FATHER to "1/3", Heir.DAUGHTER to "2/3"),
            listOf(Sources.A_12, Sources.A_21),
            "DERIVED: البنتان الثلثان (م12)، والأب السدس فرضًا والباقي تعصيبًا فيصير الثلث (م21).")

        c("D08", "أم + بنت + أب",
            mapOf(Heir.MOTHER to 1, Heir.DAUGHTER to 1, Heir.FATHER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.DAUGHTER to "1/2", Heir.FATHER to "1/3"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_21),
            "DERIVED: البنت النصف (م12)، الأم السدس مع الفرع (م14)، والأب الباقي (م21).")

        c("D09", "زوج + بنت + أم (رد)",
            mapOf(Heir.HUSBAND to 1, Heir.DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.DAUGHTER to "9/16", Heir.MOTHER to "3/16"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_14, Sources.A_30),
            "DERIVED: الزوج الربع (م11)، البنت النصف (م12)، الأم السدس (م14)، والباقي ردًّا بنسبة الفروض (م30).")

        c("D10", "ثلاث بنات (الرد عليهن)",
            mapOf(Heir.DAUGHTER to 3),
            mapOf(Heir.DAUGHTER to "1"),
            listOf(Sources.A_12, Sources.A_30),
            "DERIVED: البنات الثلثان فرضًا (م12)، والباقي ردًّا عليهن (م30).")

        c("D11", "زوجة + ثلاث بنات",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 3),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "7/8"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوجة الثمن (م11)، البنات الثلثان فرضًا والباقي ردًّا (م12/م30).")

        c("D12", "أخ لأم + أختان لأم (بالتساوي ثم رد — م10)",
            mapOf(Heir.MAT_BROTHER to 1, Heir.MAT_SISTER to 2),
            mapOf(Heir.MAT_BROTHER to "1/3", Heir.MAT_SISTER to "2/3"),
            listOf(Sources.A_10, Sources.A_30),
            "DERIVED: أولاد الأم الثلث فرضًا (م10) **بالتساوي — الذكر كالأنثى**، والباقي ردًّا عليهم بالسواء (م30).")

        c("D13", "جدة أم الأم + أم (الأم تحجب الجدة)",
            mapOf(Heir.GRANDMOTHER_MAT to 1, Heir.MOTHER to 1),
            mapOf(Heir.MOTHER to "1"),
            listOf(Sources.A_25, Sources.A_30),
            "DERIVED: الأم تحجب الجدة مطلقًا (م25)، وتأخذ فرضها والباقي ردًّا (م14/م30).")

        c("D14", "زوج + أم + أخ لأم + أخت لأم",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_BROTHER to 1, Heir.MAT_SISTER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "1/6", Heir.MAT_SISTER to "1/6"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_10),
            "DERIVED: الزوج النصف (م11)، الأم السدس لوجود العدد (م14)، وأولاد الأم الثلث بينهم بالتساوي (م10).")

        c("D15", "أب + ابن + بنت",
            mapOf(Heir.FATHER to 1, Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.FATHER to "1/6", Heir.SON to "5/9", Heir.DAUGHTER to "5/18"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: الأب السدس (م16)، والباقي للابن والبنت ٢:١ (م16).")

        c("D16", "زوجة + أم + أخ لأم (رد)",
            mapOf(Heir.WIFE to 1, Heir.MOTHER to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.MOTHER to "1/2", Heir.MAT_BROTHER to "1/4"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_10, Sources.A_30),
            "DERIVED: الزوجة الربع (م11)، الأم الثلث (م14)، الأخ لأم السدس (م10)، والباقي ردًّا عليهما ٢:١ (م30).")

        c("D17", "بنت + بنت ابن (تكملة الثلثين ثم رد)",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "3/4", Heir.SON_DAUGHTER to "1/4"),
            listOf(Sources.A_12, Sources.A_27, Sources.A_30),
            "DERIVED: البنت النصف (م12)، وبنت الابن السدس تكملة الثلثين (م12/م27)، والباقي ردًّا بنسبة الفروض (م30).")

        c("D18", "أم + ثلاثة إخوة لأم (رد)",
            mapOf(Heir.MOTHER to 1, Heir.MAT_BROTHER to 3),
            mapOf(Heir.MOTHER to "1/3", Heir.MAT_BROTHER to "2/3"),
            listOf(Sources.A_14, Sources.A_10, Sources.A_30),
            "DERIVED: الأم السدس (م14) وأولاد الأم الثلث (م10)، والباقي ردًّا عليهما ١:٢ (م30).")

        c("D19", "زوج + ابن",
            mapOf(Heir.HUSBAND to 1, Heir.SON to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.SON to "3/4"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوج الربع مع الفرع (م11)، والابن الباقي تعصيبًا (م16).")

        c("D20", "زوجة + أب",
            mapOf(Heir.WIFE to 1, Heir.FATHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.FATHER to "3/4"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوجة الربع (م11)، والأب الباقي فرضًا وتعصيبًا (م16).")

        c("D21", "زوج + أم + أخ شقيق",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/3", Heir.FULL_BROTHER to "1/6"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_16),
            "DERIVED: الزوج النصف (م11)، الأم الثلث (م14)، والأخ الشقيق الباقي تعصيبًا (م16).")

        c("D22", "زوجة + أخت شقيقة (رد)",
            mapOf(Heir.WIFE to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.FULL_SISTER to "3/4"),
            listOf(Sources.A_11, Sources.A_13, Sources.A_30),
            "DERIVED: الزوجة الربع (م11)، والأخت النصف (م13)، والباقي ردًّا عليها (م30).")

        c("D23", "بنت + أم (رد ٣:١)",
            mapOf(Heir.DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.DAUGHTER to "3/4", Heir.MOTHER to "1/4"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_30),
            "DERIVED: البنت النصف (م12)، الأم السدس مع الفرع (م14)، والباقي ردًّا بنسبة الفروض (م30).")

        c("D24", "أب + أم + بنت",
            mapOf(Heir.FATHER to 1, Heir.MOTHER to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.FATHER to "1/3", Heir.MOTHER to "1/6", Heir.DAUGHTER to "1/2"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_21),
            "DERIVED: البنت النصف (م12)، الأم السدس (م14)، والأب السدس فرضًا والباقي تعصيبًا (م21).")

        c("D25", "ابن + أم + أب",
            mapOf(Heir.SON to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.SON to "2/3", Heir.MOTHER to "1/6", Heir.FATHER to "1/6"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم السدس مع الفرع (م14)، الأب السدس (م16)، والابن الباقي تعصيبًا (م16).")

        c("D26", "زوجة + ابن + بنت",
            mapOf(Heir.WIFE to 1, Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.SON to "7/12", Heir.DAUGHTER to "7/24"),
            listOf(Sources.A_11, Sources.A_16, Sources.Q4_11),
            "DERIVED: الزوجة الثمن (م11)، والباقي للابن والبنت ٢:١ (م16).")

        c("D27", "بنتان + أم + أب",
            mapOf(Heir.DAUGHTER to 2, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.DAUGHTER to "2/3", Heir.MOTHER to "1/6", Heir.FATHER to "1/6"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_21),
            "DERIVED: البنتان الثلثان (م12)، الأم السدس (م14)، والأب السدس فرضًا (م21).")

        c("D28", "زوج + ابن + بنت",
            mapOf(Heir.HUSBAND to 1, Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.SON to "1/2", Heir.DAUGHTER to "1/4"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوج الربع مع الفرع (م11)، والباقي للابن والبنت ٢:١ (م16).")

        c("D29", "أخت شقيقة + أم (رد ٣:٢)",
            mapOf(Heir.FULL_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.FULL_SISTER to "3/5", Heir.MOTHER to "2/5"),
            listOf(Sources.A_13, Sources.A_14, Sources.A_30),
            "DERIVED: الأخت النصف (م13)، الأم الثلث (م14)، والباقي ردًّا بنسبة الفروض ٣:٢ (م30).")

        c("D30", "أخ شقيق + أخت شقيقة (٢:١)",
            mapOf(Heir.FULL_BROTHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.FULL_BROTHER to "2/3", Heir.FULL_SISTER to "1/3"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: عصبة بالغير للذكر مثل حظ الأنثيين (م16).")

        c("D31", "جدة أم الأب + ابن",
            mapOf(Heir.GRANDMOTHER_PAT to 1, Heir.SON to 1),
            mapOf(Heir.GRANDMOTHER_PAT to "1/6", Heir.SON to "5/6"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الجدة السدس (م14)، والابن الباقي تعصيبًا (م16).")

        c("D33", "ثلاث أخوات شقيقات (رد)",
            mapOf(Heir.FULL_SISTER to 3),
            mapOf(Heir.FULL_SISTER to "1"),
            listOf(Sources.A_13, Sources.A_30),
            "DERIVED: الأخوات الثلثان فرضًا (م13)، والباقي ردًّا عليهن (م30).")

        c("D35", "زوج + أم + أختان لأم",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_SISTER to 2),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.MAT_SISTER to "1/3"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_10),
            "DERIVED: الزوج النصف (م11)، الأم السدس (م14)، وأولاد الأم الثلث بالتساوي (م10).")

        c("D36", "بنت + بنت ابن + ابن ابن (ابن الابن يعصب)",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.SON_SON to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.SON_SON to "1/3", Heir.SON_DAUGHTER to "1/6"),
            listOf(Sources.A_12, Sources.A_19),
            "DERIVED: البنت النصف (م12)، وابن الابن يعصب بنت الابن (م19) فيقتسمان الباقي ٢:١ — ولا تأخذ بنت الابن السدس تكملةً لأن المعصِّب أقوى.")

        c("D37", "زوجة + أم + أختان شقيقتان (عول ١٢→١٣)",
            mapOf(Heir.WIFE to 1, Heir.MOTHER to 1, Heir.FULL_SISTER to 2),
            mapOf(Heir.WIFE to "3/13", Heir.MOTHER to "2/13", Heir.FULL_SISTER to "8/13"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_13, Sources.A_15),
            "DERIVED: ١/٤ + ١/٦ + ٢/٣ = ١٣/١٢ فتعول إلى ١٣ (م15).")

        c("D38", "أب + أخ شقيق (الأب يحجب الأخ)",
            mapOf(Heir.FATHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.FATHER to "1"),
            listOf(Sources.A_23, Sources.A_16),
            "DERIVED: الأب يحجب الإخوة حجب حرمان (م23)، ويأخذ التركة تعصيبًا (م16).")

        c("D39", "ثلاث بنات + زوج + أم (عول ١٢→١٣)",
            mapOf(Heir.DAUGHTER to 3, Heir.HUSBAND to 1, Heir.MOTHER to 1),
            mapOf(Heir.DAUGHTER to "8/13", Heir.HUSBAND to "3/13", Heir.MOTHER to "2/13"),
            listOf(Sources.A_12, Sources.A_11, Sources.A_14, Sources.A_15),
            "DERIVED: ٢/٣ + ١/٤ + ١/٦ = ١٣/١٢ فتعول إلى ١٣ (م15).")

        c("D40", "زوج + أخت شقيقة + أم (عول ٦→٨)",
            mapOf(Heir.HUSBAND to 1, Heir.FULL_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.HUSBAND to "3/8", Heir.FULL_SISTER to "3/8", Heir.MOTHER to "1/4"),
            listOf(Sources.A_11, Sources.A_13, Sources.A_14, Sources.A_15),
            "DERIVED: ١/٢ + ١/٢ + ١/٣ = ٨/٦ فتعول إلى ٨ (م15).")

        c("D41", "أب + أم",
            mapOf(Heir.FATHER to 1, Heir.MOTHER to 1),
            mapOf(Heir.FATHER to "2/3", Heir.MOTHER to "1/3"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم الثلث (م14)، والأب الباقي تعصيبًا (م16).")

        c("D42", "ابن فقط",
            mapOf(Heir.SON to 1),
            mapOf(Heir.SON to "1"),
            listOf(Sources.A_16),
            "DERIVED: الابن يستغرق التركة تعصيبًا (م16).")

        c("D43", "بنت فقط",
            mapOf(Heir.DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "1"),
            listOf(Sources.A_12, Sources.A_30),
            "DERIVED: البنت النصف فرضًا (م12)، والباقي ردًّا (م30).")

        c("D44", "أخت شقيقة فقط",
            mapOf(Heir.FULL_SISTER to 1),
            mapOf(Heir.FULL_SISTER to "1"),
            listOf(Sources.A_13, Sources.A_30),
            "DERIVED: الأخت النصف (م13)، والباقي ردًّا (م30).")

        c("D45", "أخ لأم فقط",
            mapOf(Heir.MAT_BROTHER to 1),
            mapOf(Heir.MAT_BROTHER to "1"),
            listOf(Sources.A_10, Sources.A_30),
            "DERIVED: الأخ لأم السدس (م10)، والباقي ردًّا (م30).")

        c("D46", "عم شقيق + بنت",
            mapOf(Heir.FULL_UNCLE to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_UNCLE to "1/2"),
            listOf(Sources.A_12, Sources.A_17),
            "DERIVED: البنت النصف (م12)، والعم الباقي تعصيبًا (م17).")

        c("D47", "ابن أخ شقيق + بنت",
            mapOf(Heir.FULL_NEPHEW to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_NEPHEW to "1/2"),
            listOf(Sources.A_12, Sources.A_17),
            "DERIVED: البنت النصف (م12)، وابن الأخ الباقي تعصيبًا (م17).")

        c("D48", "جد + بنت",
            mapOf(Heir.GRANDFATHER to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.GRANDFATHER to "1/2"),
            listOf(Sources.A_12, Sources.A_22),
            "DERIVED: البنت النصف (م12)، والجد الباقي (م22).")

        c("D49", "بنت + جدة أم الأم (رد)",
            mapOf(Heir.DAUGHTER to 1, Heir.GRANDMOTHER_MAT to 1),
            mapOf(Heir.DAUGHTER to "3/4", Heir.GRANDMOTHER_MAT to "1/4"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_30),
            "DERIVED: البنت النصف (م12)، الجدة السدس (م14)، والباقي ردًّا ٣:١ (م30).")

        c("D50", "جد + أخوان لأم (الجد يحجب أولاد الأم — م26)",
            mapOf(Heir.GRANDFATHER to 1, Heir.MAT_BROTHER to 2),
            mapOf(Heir.GRANDFATHER to "1"),
            listOf(Sources.A_26, Sources.A_22),
            "DERIVED: م26: «يحجب أولاد الأم كل من الأب والجد الصحيح وإن علا» ⇒ الأخوان لأم محجوبان، والجد يأخذ الكل.")

        c("D51", "بنت ابن + بنت بنت (ذوو الأرحام لا يرثون مع صاحبة فرض — م31)",
            mapOf(Heir.SON_DAUGHTER to 1, Heir.DAUGHTER_DAUGHTER to 1),
            mapOf(Heir.SON_DAUGHTER to "1"),
            listOf(Sources.A_12, Sources.A_30, Sources.A_31),
            "DERIVED: بنت الابن النصف (م12) والباقي ردًّا عليها (م30)؛ وبنت البنت من ذوي الأرحام (م31) فلا ترث مع وجود صاحبة فرض نسبية.")

        c("D52", "زوجتان + ابن",
            mapOf(Heir.WIFE to 2, Heir.SON to 1),
            mapOf(Heir.WIFE to "1/8", Heir.SON to "7/8"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوجتان الثمن بينهما (م11)، والابن الباقي (م16).")

        c("D53", "زوج + أم + أخوان لأم",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_BROTHER to 2),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/6", Heir.MAT_BROTHER to "1/3"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_10),
            "DERIVED: الزوج النصف (م11)، الأم السدس (م14)، وأولاد الأم الثلث (م10).")

        c("D54", "أم + أخ شقيق",
            mapOf(Heir.MOTHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.MOTHER to "1/3", Heir.FULL_BROTHER to "2/3"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم الثلث (م14)، والأخ الباقي تعصيبًا (م16).")

        c("D55", "أخت لأب + أخ لأب",
            mapOf(Heir.PAT_SISTER to 1, Heir.PAT_BROTHER to 1),
            mapOf(Heir.PAT_BROTHER to "2/3", Heir.PAT_SISTER to "1/3"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: الأخ لأب يعصب أخته ٢:١ (م16).")

        c("D56", "بنتان + بنت ابن (بنت الابن محجوبة)",
            mapOf(Heir.DAUGHTER to 2, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "1"),
            listOf(Sources.A_12, Sources.A_27),
            "DERIVED: البنتان تستغرقان الثلثين (م12) فتُحجب بنت الابن (م27)، والباقي ردًّا للبنتين (م30).")

        c("D57", "أم + جدة أم الأم (الأم تحجب)",
            mapOf(Heir.MOTHER to 1, Heir.GRANDMOTHER_MAT to 1),
            mapOf(Heir.MOTHER to "1"),
            listOf(Sources.A_25, Sources.A_14),
            "DERIVED: الأم تحجب الجدة (م25) وتأخذ الثلث والباقي ردًّا (م14/م30).")

        c("D58", "ابن + بنت + أم",
            mapOf(Heir.SON to 1, Heir.DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.SON to "5/9", Heir.DAUGHTER to "5/18", Heir.MOTHER to "1/6"),
            listOf(Sources.A_14, Sources.A_16, Sources.Q4_11),
            "DERIVED: الأم السدس مع الفرع (م14)، والباقي ٢:١ (م16).")

        c("D59", "زوجة + بنت + بنت ابن",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "21/32", Heir.SON_DAUGHTER to "7/32"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوجة الثمن (م11)، البنت النصف وبنت الابن السدس تكملة الثلثين (م12)، والباقي ردًّا بينهما ٣:١ (م30).")

        c("D60", "أم + أختان شقيقتان + أخ لأم",
            mapOf(Heir.MOTHER to 1, Heir.FULL_SISTER to 2, Heir.MAT_BROTHER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.FULL_SISTER to "2/3", Heir.MAT_BROTHER to "1/6"),
            listOf(Sources.A_14, Sources.A_13, Sources.A_10),
            "DERIVED: الأم السدس (م14)، الأختان الثلثان (م13)، والأخ لأم السدس (م10) — ومجموعها ١.")

        c("D61", "بنت + بنت ابن + أم + أب",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.SON_DAUGHTER to "1/6", Heir.MOTHER to "1/6", Heir.FATHER to "1/6"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_21),
            "DERIVED: البنت النصف (م12)، بنت الابن السدس تكملةً (م12)، الأم السدس (م14)، والأب السدس فرضًا (م21).")

        c("D62", "زوج + أخت شقيقة + أخ لأم",
            mapOf(Heir.HUSBAND to 1, Heir.FULL_SISTER to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.HUSBAND to "3/7", Heir.FULL_SISTER to "3/7", Heir.MAT_BROTHER to "1/7"),
            listOf(Sources.A_11, Sources.A_13, Sources.A_10, Sources.A_15),
            "DERIVED: الزوج النصف والأخت النصف والأخ لأم السدس = ٧/٦ فتعول إلى ٧ (م10/م11/م13/م15).")

        c("D63", "بنتان + زوجة + أم",
            mapOf(Heir.DAUGHTER to 2, Heir.WIFE to 1, Heir.MOTHER to 1),
            mapOf(Heir.DAUGHTER to "7/10", Heir.WIFE to "1/8", Heir.MOTHER to "7/40"),
            listOf(Sources.A_12, Sources.A_11, Sources.A_14, Sources.A_30),
            "DERIVED: البنتان الثلثان (م12)، الزوجة الثمن (م11)، الأم السدس (م14)، والباقي ١/٢٤ ردًّا بنسبة الفروض ٤:١ (م30) فيصير ٧/١٠ · ١/٨ · ٧/٤٠.")

        c("D64", "أم + أخ لأب + أخت لأب",
            mapOf(Heir.MOTHER to 1, Heir.PAT_BROTHER to 1, Heir.PAT_SISTER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.PAT_BROTHER to "5/9", Heir.PAT_SISTER to "5/18"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم السدس لوجود اثنين من الإخوة (م14)، والباقي ٢:١ للأخ لأب وأخته (م16).")

        c("D65", "ثلاث أخوات لأم + أم",
            mapOf(Heir.MAT_SISTER to 3, Heir.MOTHER to 1),
            mapOf(Heir.MAT_SISTER to "2/3", Heir.MOTHER to "1/3"),
            listOf(Sources.A_10, Sources.A_14, Sources.A_30),
            "DERIVED: الأخوات لأم الثلث بالتساوي (م10) والأم السدس (م14)، والباقي ردًّا ١:٢ (م30).")

        c("D66", "ابن عم شقيق + بنت",
            mapOf(Heir.FULL_COUSIN to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_COUSIN to "1/2"),
            listOf(Sources.A_12, Sources.A_17),
            "DERIVED: البنت النصف (م12)، وابن العم الباقي تعصيبًا (م17).")

        c("D67", "بنتان + أخ لأم",
            mapOf(Heir.DAUGHTER to 2, Heir.MAT_BROTHER to 1),
            mapOf(Heir.DAUGHTER to "1"),
            listOf(Sources.A_12, Sources.A_26, Sources.A_30),
            "DERIVED: البنتان الثلثان فرضًا والباقي ردًّا (م12/م30)، والأخ لأم محجوب بالفرع الوارث (م26).")

        c("D68", "زوجة + أخ لأم + أخ شقيق",
            mapOf(Heir.WIFE to 1, Heir.MAT_BROTHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.MAT_BROTHER to "1/6", Heir.FULL_BROTHER to "7/12"),
            listOf(Sources.A_11, Sources.A_10, Sources.A_16),
            "DERIVED: الزوجة الربع (م11)، الأخ لأم السدس (م10)، والأخ الشقيق الباقي تعصيبًا (م16).")

        c("D69", "أم + جد + أخ شقيق",
            mapOf(Heir.MOTHER to 1, Heir.GRANDFATHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.MOTHER to "1/3", Heir.GRANDFATHER to "1/3", Heir.FULL_BROTHER to "1/3"),
            listOf(Sources.A_14, Sources.A_22, Sources.S_JADD, Sources.SH_JADD),
            "DERIVED: الأم الثلث (م14)، والباقي يقاسمه الجد الأخ كأخ (م22) نصفين. ومذهب أبي حنيفة: الجد يحجب الإخوة — يُعرضان معاً.",
            div = true)

        c("D70", "بنت + أم + جدة أم الأب",
            mapOf(Heir.DAUGHTER to 1, Heir.MOTHER to 1, Heir.GRANDMOTHER_PAT to 1),
            mapOf(Heir.DAUGHTER to "3/4", Heir.MOTHER to "1/4"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_25, Sources.A_30),
            "DERIVED: البنت النصف (م12)، الأم السدس (م14) والباقي ردًّا (م30)، والجدة لأب محجوبة بالأم (م25).")

        c("D71", "زوج + بنت ابن",
            mapOf(Heir.HUSBAND to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.SON_DAUGHTER to "3/4"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوج الربع مع الفرع (م11)، وبنت الابن النصف والباقي ردًّا (م12/م30).")

        c("D72", "أخوان شقيقان + أخت شقيقة",
            mapOf(Heir.FULL_BROTHER to 2, Heir.FULL_SISTER to 1),
            mapOf(Heir.FULL_BROTHER to "4/5", Heir.FULL_SISTER to "1/5"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: خمسة أسهم: لكل أخ سهمان وللأخت سهم (م16).")

        c("D73", "أم + بنتان + أخ شقيق",
            mapOf(Heir.MOTHER to 1, Heir.DAUGHTER to 2, Heir.FULL_BROTHER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.DAUGHTER to "2/3", Heir.FULL_BROTHER to "1/6"),
            listOf(Sources.A_14, Sources.A_12, Sources.A_16),
            "DERIVED: الأم السدس (م14)، البنتان الثلثان (م12)، والأخ الباقي تعصيبًا (م16).")

        c("D74", "جدة أم الأب + جدة أم الأم + بنت",
            mapOf(Heir.GRANDMOTHER_PAT to 1, Heir.GRANDMOTHER_MAT to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "3/4", Heir.GRANDMOTHER_PAT to "1/8", Heir.GRANDMOTHER_MAT to "1/8"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_30),
            "DERIVED: البنت النصف (م12)، والجدتان السدس بينهما بالسواء (م14)، والباقي ردًّا بنسبة الفروض (م30).")

        c("D75", "ابن أخ شقيق + أخت شقيقة",
            mapOf(Heir.FULL_NEPHEW to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.FULL_SISTER to "1/2", Heir.FULL_NEPHEW to "1/2"),
            listOf(Sources.A_13, Sources.A_17),
            "DERIVED: الأخت النصف (م13)، وابن الأخ الباقي تعصيبًا (م17).")

        c("D76", "زوجة + بنت + بنت ابن + أم",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "21/40", Heir.SON_DAUGHTER to "7/40", Heir.MOTHER to "7/40"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_14, Sources.A_30),
            "DERIVED: الزوجة الثمن (م11)، البنت النصف وبنت الابن السدس (م12)، الأم السدس (م14) = ٢٣/٢٤، والباقي ردًّا ٣:١:١ (م30).")

        c("D77", "أخت شقيقة + أخوان لأم + أم",
            mapOf(Heir.FULL_SISTER to 1, Heir.MAT_BROTHER to 2, Heir.MOTHER to 1),
            mapOf(Heir.FULL_SISTER to "1/2", Heir.MAT_BROTHER to "1/3", Heir.MOTHER to "1/6"),
            listOf(Sources.A_13, Sources.A_10, Sources.A_14),
            "DERIVED: الأخت النصف (م13)، أولاد الأم الثلث (م10)، الأم السدس (م14) — ومجموعها ١.")

        c("D78", "بنت + عم شقيق + أخ لأم",
            mapOf(Heir.DAUGHTER to 1, Heir.FULL_UNCLE to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_UNCLE to "1/2"),
            listOf(Sources.A_12, Sources.A_26, Sources.A_17),
            "DERIVED: البنت النصف (م12)، والعم الباقي تعصيبًا (م17)، والأخ لأم محجوب بالفرع الوارث (م26).")

        c("E01", "زوج + أم + أخت لأم",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1, Heir.MAT_SISTER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.MOTHER to "1/3", Heir.MAT_SISTER to "1/6"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_10),
            "DERIVED: الزوج النصف (م11)، الأم الثلث (م14)، والأخت لأم السدس (م10).")

        c("E02", "زوجة + بنت ابن",
            mapOf(Heir.WIFE to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.SON_DAUGHTER to "7/8"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوجة الثمن (م11)، وبنت الابن النصف والباقي ردًّا (م12/م30).")

        c("E03", "أم + أخت لأب (رد ٢:٣)",
            mapOf(Heir.MOTHER to 1, Heir.PAT_SISTER to 1),
            mapOf(Heir.MOTHER to "2/5", Heir.PAT_SISTER to "3/5"),
            listOf(Sources.A_14, Sources.A_13, Sources.A_30),
            "DERIVED: الأم الثلث (م14)، الأخت لأب النصف (م13)، والباقي ردًّا بنسبة الفروض ٢:٣ (م30).")

        c("E04", "أخ لأب + أخت لأب + أم",
            mapOf(Heir.PAT_BROTHER to 1, Heir.PAT_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.PAT_BROTHER to "5/9", Heir.PAT_SISTER to "5/18"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم السدس لوجود اثنين (م14)، والباقي ٢:١ (م16).")

        c("E05", "بنت + أخت شقيقة + أم (عصبة مع الغير + عول)",
            mapOf(Heir.DAUGHTER to 1, Heir.FULL_SISTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.FULL_SISTER to "1/3", Heir.MOTHER to "1/6"),
            listOf(Sources.A_12, Sources.A_20, Sources.A_14),
            "DERIVED: البنت النصف فرضًا (م12)، والأم السدس (م14)، والأخت الشقيقة عصبة مع الغير فتأخذ الباقي ثلثًا (م20).")

        c("E06", "جدة أم الأم + أم + أب (الجدة محجوبة)",
            mapOf(Heir.GRANDMOTHER_MAT to 1, Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.MOTHER to "1/3", Heir.FATHER to "2/3"),
            listOf(Sources.A_25, Sources.A_14, Sources.A_16),
            "DERIVED: الأم تحجب الجدة (م25) وتأخذ الثلث (م14)، والأب الباقي (م16).")

        c("E07", "ابن ابن + بنت ابن (٢:١)",
            mapOf(Heir.SON_SON to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.SON_SON to "2/3", Heir.SON_DAUGHTER to "1/3"),
            listOf(Sources.A_16, Sources.Q4_11),
            "DERIVED: أولاد الابن عصبة بالغير ٢:١ (م16).")

        c("E08", "أختان شقيقتان + أم (رد ٤:١)",
            mapOf(Heir.FULL_SISTER to 2, Heir.MOTHER to 1),
            mapOf(Heir.FULL_SISTER to "4/5", Heir.MOTHER to "1/5"),
            listOf(Sources.A_13, Sources.A_14, Sources.A_30),
            "DERIVED: الأختان الثلثان (م13)، الأم السدس (م14)، والباقي ردًّا ٤:١ (م30).")

        c("E09", "زوج + أخ شقيق",
            mapOf(Heir.HUSBAND to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.HUSBAND to "1/2", Heir.FULL_BROTHER to "1/2"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوج النصف (م11)، والأخ الباقي تعصيبًا (م16).")

        c("E10", "زوجة + أخ شقيق",
            mapOf(Heir.WIFE to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.FULL_BROTHER to "3/4"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوجة الربع (م11)، والأخ الباقي تعصيبًا (م16).")

        c("E11", "بنت + أخ لأب",
            mapOf(Heir.DAUGHTER to 1, Heir.PAT_BROTHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.PAT_BROTHER to "1/2"),
            listOf(Sources.A_12, Sources.A_16),
            "DERIVED: البنت النصف (م12)، والأخ لأب الباقي تعصيبًا (م16).")

        c("E12", "أم + ابن ابن + بنت ابن",
            mapOf(Heir.MOTHER to 1, Heir.SON_SON to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.SON_SON to "5/9", Heir.SON_DAUGHTER to "5/18"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الأم السدس مع الفرع (م14)، والباقي لأولاد الابن ٢:١ (م16).")

        c("P01", "زوج + أم + حمل (يوقف أوفر النصيبين)",
            mapOf(Heir.HUSBAND to 1, Heir.MOTHER to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.MOTHER to "1/6", Heir.UNBORN to "7/12"),
            listOf(Sources.A_42, Sources.S_HAML, Sources.A_11, Sources.A_14),
            "DERIVED: لو ذكراً فالباقي ٧/١٢، ولو أنثى فحصة البنت ٩/١٦ — فيوقف الأوفر ٧/١٢ (م42).", opt = Options(pregnancy = true))

        c("P02", "أم + حمل",
            mapOf(Heir.MOTHER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.UNBORN to "5/6"),
            listOf(Sources.A_42, Sources.S_HAML, Sources.A_14),
            "DERIVED: لو ذكراً ٥/٦، ولو أنثى ٣/٤ — فيوقف الأوفر ٥/٦ (م42).", opt = Options(pregnancy = true))

        c("P03", "زوجة + حمل",
            mapOf(Heir.WIFE to 1),
            mapOf(Heir.WIFE to "1/8", Heir.UNBORN to "7/8"),
            listOf(Sources.A_42, Sources.S_HAML, Sources.A_11),
            "DERIVED: نصيب الحمل ٧/٨ في التقديرين (ذكراً أو أنثى) بعد ثمن الزوجة (م42).", opt = Options(pregnancy = true))

        c("M01", "أم + ابن مفقود + بنت (يوقف نصيب المفقود)",
            mapOf(Heir.MOTHER to 1, Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.SON to "5/9", Heir.DAUGHTER to "5/18"),
            listOf(Sources.A_45, Sources.S_MAPQUD, Sources.A_14, Sources.A_19),
            "DERIVED: الأم السدس (م14)، والباقي بين الابن والبنت ٢:١، ويوقف نصيب الابن حتى يتبين حاله (م45).", opt = Options(missing = Heir.SON))

        c("M02", "زوجة + أخ شقيق مفقود + أخت شقيقة",
            mapOf(Heir.WIFE to 1, Heir.FULL_BROTHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.FULL_BROTHER to "1/2", Heir.FULL_SISTER to "1/4"),
            listOf(Sources.A_45, Sources.S_MAPQUD, Sources.A_11, Sources.A_16),
            "DERIVED: الزوجة الربع (م11)، والباقي ٢:١ بين الأخ والأخت، ويوقف نصيب الأخ المفقود (م45).", opt = Options(missing = Heir.FULL_BROTHER))

        c("K01", "خنثى مشكل + أم + أب",
            mapOf(Heir.MOTHER to 1, Heir.FATHER to 1),
            mapOf(Heir.KHANTHA to "1/2", Heir.MOTHER to "1/6", Heir.FATHER to "1/3"),
            listOf(Sources.A_46, Sources.S_KHANTHA, Sources.A_14),
            "DERIVED: لو ذكراً ٢/٣، ولو أنثى ١/٢ — فيأخذ أقل النصيبين ١/٢ (م46).", opt = Options(khantha = 1))

        c("N01", "زوج + بنت + أخت شقيقة (عصبة مع الغير)",
            mapOf(Heir.HUSBAND to 1, Heir.DAUGHTER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.HUSBAND to "1/4", Heir.DAUGHTER to "1/2", Heir.FULL_SISTER to "1/4"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_20),
            "DERIVED: الزوج الربع (م11)، البنت النصف (م12)، والأخت عصبة مع الغير تأخذ الباقي (م20).")

        c("N02", "زوجة + ابن + بنتان",
            mapOf(Heir.WIFE to 1, Heir.SON to 1, Heir.DAUGHTER to 2),
            mapOf(Heir.WIFE to "1/8", Heir.SON to "7/16", Heir.DAUGHTER to "7/16"),
            listOf(Sources.A_11, Sources.A_16, Sources.Q4_11),
            "DERIVED: الزوجة الثمن (م11)، والباقي ٧/٨ بين الابن والبنتين ٢:١:١ — للابن ٧/١٦ وللبنتين ٧/١٦.")

        c("N03", "أم + ابن + بنت",
            mapOf(Heir.MOTHER to 1, Heir.SON to 1, Heir.DAUGHTER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.SON to "5/9", Heir.DAUGHTER to "5/18"),
            listOf(Sources.A_14, Sources.A_16, Sources.Q4_11),
            "DERIVED: الأم السدس مع الفرع (م14)، والباقي ٢:١ (م16).")

        c("N04", "أب + بنت + بنت ابن",
            mapOf(Heir.FATHER to 1, Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.FATHER to "1/3", Heir.DAUGHTER to "1/2", Heir.SON_DAUGHTER to "1/6"),
            listOf(Sources.A_12, Sources.A_21),
            "DERIVED: البنت النصف وبنت الابن السدس تكملةً (م12)، والأب السدس فرضاً والباقي تعصيباً فيصير الثلث (م21).")

        c("N05", "زوج + أخوان شقيقان",
            mapOf(Heir.HUSBAND to 1, Heir.FULL_BROTHER to 2),
            mapOf(Heir.HUSBAND to "1/2", Heir.FULL_BROTHER to "1/2"),
            listOf(Sources.A_11, Sources.A_16),
            "DERIVED: الزوج النصف (م11)، والأخوان الباقي تعصيباً (م16).")

        c("N06", "بنت + أم + جدة أم الأب (الجدة محجوبة)",
            mapOf(Heir.DAUGHTER to 1, Heir.MOTHER to 1, Heir.GRANDMOTHER_PAT to 1),
            mapOf(Heir.DAUGHTER to "3/4", Heir.MOTHER to "1/4"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_25, Sources.A_30),
            "DERIVED: البنت النصف (م12)، الأم السدس (م14) والباقي ردّاً (م30)، والجدة لأب محجوبة بالأم (م25).")

        c("O01", "زوج + بنتان + أم (عول ١٢→١٣)",
            mapOf(Heir.HUSBAND to 1, Heir.DAUGHTER to 2, Heir.MOTHER to 1),
            mapOf(Heir.HUSBAND to "3/13", Heir.DAUGHTER to "8/13", Heir.MOTHER to "2/13"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_14, Sources.A_15),
            "DERIVED: ١/٤ + ٢/٣ + ١/٦ = ١٣/١٢ فتعول إلى ١٣ (م15).")

        c("O02", "أب + أم + بنتان",
            mapOf(Heir.FATHER to 1, Heir.MOTHER to 1, Heir.DAUGHTER to 2),
            mapOf(Heir.FATHER to "1/6", Heir.MOTHER to "1/6", Heir.DAUGHTER to "2/3"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_21),
            "DERIVED: البنتان الثلثان (م12)، الأم السدس (م14)، والأب السدس فرضاً (م21).")

        c("O03", "جدة أم الأم + ابن",
            mapOf(Heir.GRANDMOTHER_MAT to 1, Heir.SON to 1),
            mapOf(Heir.GRANDMOTHER_MAT to "1/6", Heir.SON to "5/6"),
            listOf(Sources.A_14, Sources.A_16),
            "DERIVED: الجدة السدس (م14)، والابن الباقي تعصيباً (م16).")

        c("O04", "أخ لأم + أخت شقيقة (رد ١:٣)",
            mapOf(Heir.MAT_BROTHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.MAT_BROTHER to "1/4", Heir.FULL_SISTER to "3/4"),
            listOf(Sources.A_10, Sources.A_13, Sources.A_30),
            "DERIVED: الأخ لأم السدس (م10)، الأخت النصف (م13)، والباقي ردّاً ١:٣ (م30).")

        c("O05", "بنت + ابن ابن",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_SON to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.SON_SON to "1/2"),
            listOf(Sources.A_12, Sources.A_16),
            "DERIVED: البنت النصف (م12)، وابن الابن الباقي تعصيباً (م16).")

        c("O06", "زوجتان + أب + أم (العمرية الثانية)",
            mapOf(Heir.WIFE to 2, Heir.FATHER to 1, Heir.MOTHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.MOTHER to "1/4", Heir.FATHER to "1/2"),
            listOf(Sources.A_11, Sources.A_14, Sources.A_16),
            "DERIVED: الزوجتان الربع (م11)، الأم ثلث الباقي ربعاً (العمرية — م14)، والأب الباقي (م16).")

        c("O07", "ثلاث زوجات + بنتان (رد)",
            mapOf(Heir.WIFE to 3, Heir.DAUGHTER to 2),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "7/8"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_30),
            "DERIVED: الزوجات الثمن بينهن (م11)، والبنتان الثلثان فرضاً والباقي ردّاً (م12/م30).")

        c("O08", "جد + بنت + أم",
            mapOf(Heir.GRANDFATHER to 1, Heir.DAUGHTER to 1, Heir.MOTHER to 1),
            mapOf(Heir.GRANDFATHER to "1/3", Heir.DAUGHTER to "1/2", Heir.MOTHER to "1/6"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_22),
            "DERIVED: البنت النصف (م12)، الأم السدس (م14)، والجد الباقي (م22).")

        c("O09", "بنت + بنت ابن + أخ شقيق",
            mapOf(Heir.DAUGHTER to 1, Heir.SON_DAUGHTER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.SON_DAUGHTER to "1/6", Heir.FULL_BROTHER to "1/3"),
            listOf(Sources.A_12, Sources.A_16),
            "DERIVED: البنت النصف وبنت الابن السدس تكملةً (م12)، والأخ الباقي تعصيباً (م16).")

        c("O10", "ابن + أب",
            mapOf(Heir.SON to 1, Heir.FATHER to 1),
            mapOf(Heir.SON to "5/6", Heir.FATHER to "1/6"),
            listOf(Sources.A_16),
            "DERIVED: الأب السدس فرضاً (م16)، والابن الباقي تعصيباً (م16).")

        c("O11", "بنتان + ابن ابن",
            mapOf(Heir.DAUGHTER to 2, Heir.SON_SON to 1),
            mapOf(Heir.DAUGHTER to "2/3", Heir.SON_SON to "1/3"),
            listOf(Sources.A_12, Sources.A_16),
            "DERIVED: البنتان الثلثان (م12)، وابن الابن الباقي تعصيباً (م16).")

        c("O12", "أم + أختان لأم + أخ شقيق",
            mapOf(Heir.MOTHER to 1, Heir.MAT_SISTER to 2, Heir.FULL_BROTHER to 1),
            mapOf(Heir.MOTHER to "1/6", Heir.MAT_SISTER to "1/3", Heir.FULL_BROTHER to "1/2"),
            listOf(Sources.A_14, Sources.A_10, Sources.A_16),
            "DERIVED: الأم السدس (م14)، أولاد الأم الثلث (م10)، والأخ الشقيق الباقي تعصيباً (م16).")

        c("Q01", "بنت + أم + أخت شقيقة",
            mapOf(Heir.DAUGHTER to 1, Heir.MOTHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.DAUGHTER to "1/2", Heir.MOTHER to "1/6", Heir.FULL_SISTER to "1/3"),
            listOf(Sources.A_12, Sources.A_14, Sources.A_20),
            "DERIVED: البنت النصف (م12)، الأم السدس (م14)، والأخت عصبة مع الغير بالباقي (م20).")

        c("Q02", "زوجة + بنت + أب",
            mapOf(Heir.WIFE to 1, Heir.DAUGHTER to 1, Heir.FATHER to 1),
            mapOf(Heir.WIFE to "1/8", Heir.DAUGHTER to "1/2", Heir.FATHER to "3/8"),
            listOf(Sources.A_11, Sources.A_12, Sources.A_21),
            "DERIVED: الزوجة الثمن (م11)، البنت النصف (م12)، والأب الباقي سدساً وتعصيباً (م21).")

        c("Q03", "أختان لأب + أم (رد ٤:١)",
            mapOf(Heir.PAT_SISTER to 2, Heir.MOTHER to 1),
            mapOf(Heir.PAT_SISTER to "4/5", Heir.MOTHER to "1/5"),
            listOf(Sources.A_13, Sources.A_14, Sources.A_30),
            "DERIVED: الأختان لأب الثلثان (م13)، الأم السدس (م14)، والباقي ردّاً ٤:١ (م30).")

        c("Q04", "عم شقيق + أخت شقيقة",
            mapOf(Heir.FULL_UNCLE to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.FULL_SISTER to "1/2", Heir.FULL_UNCLE to "1/2"),
            listOf(Sources.A_13, Sources.A_17),
            "DERIVED: الأخت النصف (م13)، والعم الباقي تعصيباً (م17).")

        c("Q05", "جد + أخت شقيقة",
            mapOf(Heir.GRANDFATHER to 1, Heir.FULL_SISTER to 1),
            mapOf(Heir.FULL_SISTER to "1/2", Heir.GRANDFATHER to "1/2"),
            listOf(Sources.A_13, Sources.A_22, Sources.S_JADD),
            "DERIVED: الأخت النصف (م13)، والجد الباقي (م22). ومذهب أبي حنيفة: الجد يحجب الأخت ويأخذ الكل — يُعرضان معاً.",
            div = true)

        c("Q06", "أم + أخ لأم (رد ٢:١)",
            mapOf(Heir.MOTHER to 1, Heir.MAT_BROTHER to 1),
            mapOf(Heir.MOTHER to "2/3", Heir.MAT_BROTHER to "1/3"),
            listOf(Sources.A_14, Sources.A_10, Sources.A_30),
            "DERIVED: الأم الثلث (م14)، الأخ لأم السدس (م10)، والباقي ردّاً ٢:١ (م30).")

        c("Q07", "بنتان + ابن ابن + بنت ابن",
            mapOf(Heir.DAUGHTER to 2, Heir.SON_SON to 1, Heir.SON_DAUGHTER to 1),
            mapOf(Heir.DAUGHTER to "2/3", Heir.SON_SON to "2/9", Heir.SON_DAUGHTER to "1/9"),
            listOf(Sources.A_12, Sources.A_19),
            "DERIVED: البنتان الثلثان (م12)، والباقي ١/٣ لأولاد الابن ٢:١ — ابن الابن يعصب بنت الابن (م19).")

        c("Q08", "زوجة + جد + أخ شقيق",
            mapOf(Heir.WIFE to 1, Heir.GRANDFATHER to 1, Heir.FULL_BROTHER to 1),
            mapOf(Heir.WIFE to "1/4", Heir.GRANDFATHER to "3/8", Heir.FULL_BROTHER to "3/8"),
            listOf(Sources.A_11, Sources.A_22, Sources.S_JADD),
            "DERIVED: الزوجة الربع (م11)، والباقي ٣/٤ يقاسمه الجد الأخ كأخ (م22) نصفين — والحنفي يحجب الأخ بالجد.",
            div = true)

        c("C75", "الطائفة الثانية بجهتين (الثلثان للأب والثلث للأم)",
            mapOf(Heir.T2_PAT_M_ASB to 1, Heir.T2_MAT_F_ASB to 1),
            mapOf(Heir.T2_PAT_M_ASB to "2/3", Heir.T2_MAT_F_ASB to "1/3"),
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
