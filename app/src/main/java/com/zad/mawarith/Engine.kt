package com.zad.mawarith

/**
 * محرك حساب المواريث — قانون 77/1943 + الفقه الحنفي.
 *
 * الترتيب المنفذ: الفروض (م8–م14) ← العصبة (م16–م22) ← العول (م15) ← الرد (م30) ← ذوو الأرحام (م31–م38).
 * وكل رقم يخرج من هنا يحمل رموز مصادره. ولا يوجد في هذا الملف أي ثابت بلا مصدر.
 */
class MawarithEngine {

    class Dist(
        val f: LinkedHashMap<Heir, Frac> = LinkedHashMap(),
        val basis: LinkedHashMap<Heir, Basis> = LinkedHashMap(),
        val notes: ArrayList<String> = ArrayList(),
        val excluded: ArrayList<Pair<Heir, String>> = ArrayList(),
        val hajb: ArrayList<HajbNuqsan> = ArrayList(),
        var awlFrom: Long? = null,
        var awlTo: Long? = null,
        var radd: Boolean = false,
        var arham: Boolean = false,
        var status: Status = Status.OK,
        var reason: String = ""
    )

    // ------------------------- الواجهة -------------------------

    /** جهة الأب في النسب — تُسدّ في ولد الزنا واللعان (م47). */
    private val PATERNAL_SIDE: Set<Heir> = setOf(
        Heir.FATHER, Heir.GRANDFATHER, Heir.GRANDMOTHER_PAT,
        Heir.FULL_BROTHER, Heir.FULL_SISTER, Heir.PAT_BROTHER, Heir.PAT_SISTER,
        Heir.FULL_NEPHEW, Heir.PAT_NEPHEW, Heir.FULL_UNCLE, Heir.PAT_UNCLE,
        Heir.FULL_COUSIN, Heir.PAT_COUSIN, Heir.PAT_UNCLE_MAT, Heir.PAT_AUNT,
        Heir.FALSE_GRANDFATHER, Heir.FALSE_GRANDMOTHER,
        Heir.FALSE_GRANDFATHER_PAT, Heir.FALSE_GRANDMOTHER_PAT,
        Heir.T2_PAT_M, Heir.T2_PAT_F, Heir.T3_PAT_M_ABWYN, Heir.T3_PAT_M_AB, Heir.T3_PAT_M_UM,
        Heir.T3_PAT_F_ABWYN, Heir.T3_PAT_F_AB, Heir.T3_PAT_F_UM,
        Heir.T4_PAT_M_ASB, Heir.T4_PAT_M_RHM, Heir.T4_PAT_F_ASB, Heir.T4_PAT_F_RHM,
        Heir.T5_PAT_M_ABWYN, Heir.T5_PAT_M_AB, Heir.T5_PAT_M_UM,
        Heir.T5_PAT_F_ABWYN, Heir.T5_PAT_F_AB, Heir.T5_PAT_F_UM,
        Heir.T6_PAT_M_ASB, Heir.T6_PAT_M_RHM, Heir.T6_PAT_F_ASB, Heir.T6_PAT_F_RHM,
        Heir.MOLA_MASTER_KIN
    )

    fun solve(c: Case): Outcome {
        val o = c.options
        val base = LinkedHashMap<Heir, Int>()
        for ((h, cnt) in c.heirs) if (cnt > 0) base[h] = cnt

        val mahrums = ArrayList<Heir>()
        for (h in o.blocked) {
            if (base.containsKey(h)) { base.remove(h); mahrums.add(h) }
        }

        val divergences = ArrayList<Divergence>()
        val notes = ArrayList<String>()

        // ---- ولد الزنا وولد اللعان (م47): «يرث من الأم وقرابتها، وترثه الأم وقرابتها» ----
        // فجهة الأب كلها مسدودة بالنسب: تُخرج من الحساب ويُبيَّن سببها لكل وارث.
        if (o.illegitimate) {
            for (h in PATERNAL_SIDE) if (base.containsKey(h)) base.remove(h)
            notes.add("ولد زنا/لعان: لا نسب من الأب ⇒ جهة الأب كلها لا ترث ولا تحجب — م47.")
        }

        // ---- الخنثى المشكل (م46): أقل النصيبين ----
        if (o.khantha > 0) {
            val asMale = HashMap(base)
            asMale[Heir.SON] = (asMale[Heir.SON] ?: 0) + o.khantha
            val asFemale = HashMap(base)
            asFemale[Heir.DAUGHTER] = (asFemale[Heir.DAUGHTER] ?: 0) + o.khantha
            val dM = distribute(asMale, divergences, notes)
            val dF = distribute(asFemale, divergences, notes)
            val mShare = dM.f[Heir.SON] ?: Frac.ZERO
            val fShare = dF.f[Heir.DAUGHTER] ?: Frac.ZERO
            val chosen = if (mShare <= fShare) dM else dF
            val kFrac = if (mShare <= fShare) mShare else fShare
            val drop = if (mShare <= fShare) Heir.SON else Heir.DAUGHTER
            chosen.f.remove(drop)
            chosen.basis.remove(drop)
            chosen.f[Heir.KHANTHA] = kFrac
            chosen.basis[Heir.KHANTHA] = Basis.FARD
            chosen.notes.add("خنثى مشكل: أُعطي أقل النصيبين (" + kFrac + ") بين تقدير الذكورة (" + mShare + ") والأنوثة (" + fShare + ") — م46.")
            notes.addAll(chosen.notes)
            return build(chosen, base, mahrums, divergences, notes)
        }

        // ---- الحمل (م42): أوفر النصيبين ----
        if (o.pregnancy) {
            val asMale = HashMap(base)
            asMale[Heir.SON] = (asMale[Heir.SON] ?: 0) + 1
            val asFemale = HashMap(base)
            asFemale[Heir.DAUGHTER] = (asFemale[Heir.DAUGHTER] ?: 0) + 1
            val dM = distribute(asMale, divergences, notes)
            val dF = distribute(asFemale, divergences, notes)
            val mShare = dM.f[Heir.SON] ?: Frac.ZERO
            val fShare = dF.f[Heir.DAUGHTER] ?: Frac.ZERO
            val chosen = if (mShare >= fShare) dM else dF
            val uFrac = if (mShare >= fShare) mShare else fShare
            val drop = if (mShare >= fShare) Heir.SON else Heir.DAUGHTER
            chosen.f.remove(drop)
            chosen.basis.remove(drop)
            chosen.f[Heir.UNBORN] = uFrac
            chosen.basis[Heir.UNBORN] = Basis.MAUQUF
            chosen.notes.add("حمل: يوقف له أوفر النصيبين (" + uFrac + ") على تقدير أنه ذكر أو أنثى — م42/م43.")
            notes.addAll(chosen.notes)
            return build(chosen, base, mahrums, divergences, notes)
        }

        val d = distribute(base, divergences, notes)

        // ---- المفقود (م45): يوقف نصيبه ----
        val mp = o.missing
        if (mp != null && d.f.containsKey(mp)) {
            val was = d.f[mp]!!
            d.f[mp] = was
            d.basis[mp] = Basis.MAUQUF
            d.notes.add("مفقود: يوقف نصيبه (" + was + ") حتى يتبين حاله — م45.")
        }

        // فرع محروم بمانع: م24 «المحروم من الإرث لمانع من موانعه لا يحجب أحداً من الورثة» —
        // فلا يُحسب فرعاً وارثاً في فروض الغير (الزوجية والأم)، ولا يحجب أحداً.
        val farBlocked = mahrums.filter {
            it == Heir.SON || it == Heir.DAUGHTER || it == Heir.SON_SON || it == Heir.SON_DAUGHTER
        }
        if (farBlocked.isNotEmpty()) {
            d.notes.add("فرع محروم بمانع: لا يحجب أحداً ولا يُحسب فرعاً وارثاً في فروض الغير — م24.")
        }
        notes.addAll(d.notes)
        return build(d, base, mahrums, divergences, notes)
    }

    private fun build(
        d: Dist, base: Map<Heir, Int>, mahrums: List<Heir>,
        divs: List<Divergence>, notes: List<String>
    ): Outcome {
        val shares = ArrayList<Share>()
        for ((h, v) in d.f) {
            if (v.isZero()) continue
            val cnt = base[h] ?: 1
            shares.add(
                Share(h, cnt, v, d.basis[h] ?: Basis.FARD,
                    Frac.of(v.n, v.d * cnt), refsFor(h, d.basis[h] ?: Basis.FARD), "")
            )
        }
        for (h in mahrums) {
            shares.add(Share(h, 1, Frac.ZERO, Basis.MAHRUM, Frac.ZERO,
                listOf(if (h == Heir.SON || h == Heir.DAUGHTER) Sources.A_5 else Sources.A_6),
                "محروم بمانع (م5 قتل عمد / م6 اختلاف دين) — م24: لا يحجب أحداً."))
        }
        var asl = 1L
        for (s in shares) asl = lcm(asl, s.frac.d)
        val excl = ArrayList<Excluded>()
        for ((h, why) in d.excluded) excl.add(Excluded(h, why, false))
        for (h in mahrums) excl.add(Excluded(h, "مانع من موانع الإرث (م5 قتل عمد / م6 اختلاف دين)", true))
        return Outcome(shares, excl, asl, d.awlFrom, d.awlTo, d.radd, d.arham,
            d.status, d.reason, divs, notes, tashihOf(shares, asl), d.hajb)
    }

    // ------------------------- التوزيع -------------------------

    private fun distribute(counts0: Map<Heir, Int>, divs: MutableList<Divergence>, notes: MutableList<String>): Dist {
        val d = Dist()
        val counts = HashMap(counts0)
        val f = d.f
        val basis = d.basis

        val hasSon0 = n(counts, Heir.SON) > 0
        val hasDaughter0 = n(counts, Heir.DAUGHTER) > 0
        val hasSonSon0 = n(counts, Heir.SON_SON) > 0
        val hasSonDaughter0 = n(counts, Heir.SON_DAUGHTER) > 0
        val hasFar0 = hasSon0 || hasDaughter0 || hasSonSon0 || hasSonDaughter0
        val hasFather0 = n(counts, Heir.FATHER) > 0
        val hasMother0 = n(counts, Heir.MOTHER) > 0
        val fullBro0 = n(counts, Heir.FULL_BROTHER)
        val fullSis0 = n(counts, Heir.FULL_SISTER)
        val patBro0 = n(counts, Heir.PAT_BROTHER)
        val patSis0 = n(counts, Heir.PAT_SISTER)
        val matCount0 = n(counts, Heir.MAT_BROTHER) + n(counts, Heir.MAT_SISTER)

        // ================= الحجب =================
        val blocked = HashMap<Heir, String>()
        if (hasFather0) {
            blocked[Heir.GRANDFATHER] = "الأب يحجب الجد (م25، سراجية: يسقط الجد بالأب)"
            blocked[Heir.GRANDMOTHER_PAT] = "الأب يحجب الجدة لأب (م25)"
        }
        if (hasMother0) {
            blocked[Heir.GRANDMOTHER_MAT] = "الأم تحجب الجدة (م25)"
            blocked[Heir.GRANDMOTHER_PAT] = "الأم تحجب الجدة (م25)"
        }
        // م25: «كما يحجب الجد الصحيح الجدة إذا كانت أصلاً له» — والجد الصحيح هنا أبو الأب، فيحجب أم الأب.
        if (n(counts, Heir.GRANDFATHER) > 0 && !hasFather0) {
            blocked[Heir.GRANDMOTHER_PAT] = "الجد الصحيح يحجب الجدة التي هي أصله (م25)"
        }
        // الجدات في الدرجة نفسها (أم الأم وأم الأب) يتقاسمن السدس، ولا تحجب إحداهما الأخرى (م14).
        // الحجب بالقربى (م25) يقع بين جدات مختلفات في الدرجة، والنموذج هنا لا يحمل الدرجة.
        if (hasSon0) {
            blocked[Heir.SON_SON] = "الابن يحجب ابن الابن (م27)"
            blocked[Heir.SON_DAUGHTER] = "الابن يحجب بنت الابن (م27)"
        }
        if (hasSon0 || hasSonSon0) {
            blocked[Heir.FULL_BROTHER] = "الابن أو ابن الابن يحجب الأخ (م28)"
            blocked[Heir.FULL_SISTER] = "الابن أو ابن الابن يحجب الأخت (م28)"
        }
        if (hasFather0) {
            blocked[Heir.FULL_BROTHER] = "الأب يحجب الأخ (م28)"
            blocked[Heir.FULL_SISTER] = "الأب يحجب الأخت (م28)"
        }
        if (hasFather0 || hasFar0 || (n(counts, Heir.GRANDFATHER) > 0 && !hasFather0)) {
            blocked[Heir.MAT_BROTHER] = "أولاد الأم يسقطون بالأب والجد والفرع الوارث (م26)"
            blocked[Heir.MAT_SISTER] = "أولاد الأم يسقطون بالأب والجد والفرع الوارث (م26)"
        }
        if (hasFather0 || hasSon0 || hasSonSon0) {
            blocked[Heir.PAT_BROTHER] = "الأب/الابن/ابن الابن يحجب الأخ لأب (م29)"
            blocked[Heir.PAT_SISTER] = "الأب/الابن/ابن الابن يحجب الأخت لأب (م29)"
        }
        if (fullBro0 > 0) {
            blocked[Heir.PAT_BROTHER] = "الأخ الشقيق يحجب الأخ لأب (م29)"
            blocked[Heir.PAT_SISTER] = "الأخ الشقيق يحجب الأخت لأب (م29)"
        }
        if (fullSis0 >= 2 && patBro0 == 0) blocked[Heir.PAT_SISTER] = "الأختان الشقيقتان تحجبهما (م29)"
        // م29: «كما يحجبها الأخ لأبوين والأخت لأبوين إذا كانت عصبة مع غيرها طبقاً للمادة 20» —
        // فالأخت الشقيقة مع البنات (عصبة مع الغير) تحجب الأخت لأب، ولو كانت واحدة.
        if (fullSis0 >= 1 && patBro0 == 0 && !hasSon0 && !hasSonSon0 && (hasDaughter0 || hasSonDaughter0))
            blocked[Heir.PAT_SISTER] = "الأخت الشقيقة عصبة مع الغير (مع البنات) فتحجب الأخت لأب (م20/م29)"

        val uncleChain = hasFather0 || hasSon0 || hasSonSon0 || fullBro0 > 0 || patBro0 > 0 ||
            n(counts, Heir.FULL_NEPHEW) > 0 || n(counts, Heir.PAT_NEPHEW) > 0
        if (uncleChain) {
            blocked[Heir.FULL_UNCLE] = "عاصب أقرب درجة"
            blocked[Heir.PAT_UNCLE] = "عاصب أقرب درجة"
            blocked[Heir.FULL_COUSIN] = "عاصب أقرب درجة"
            blocked[Heir.PAT_COUSIN] = "عاصب أقرب درجة"
        }
        if (hasSon0 || hasSonSon0 || hasFather0 || n(counts, Heir.GRANDFATHER) > 0 || fullBro0 > 0 || patBro0 > 0) {
            blocked[Heir.FULL_NEPHEW] = "الابن أو الأب أو الجد أو الأخ يحجب ابن الأخ"
            blocked[Heir.PAT_NEPHEW] = "الابن أو الأب أو الجد أو الأخ يحجب ابن الأخ"
        }
        if (n(counts, Heir.FULL_NEPHEW) > 0) blocked[Heir.PAT_NEPHEW] = "ابن الأخ الشقيق أقرب درجة"
        if (n(counts, Heir.FULL_UNCLE) > 0) {
            blocked[Heir.PAT_UNCLE] = "العم الشقيق يحجب العم لأب"
            blocked[Heir.PAT_COUSIN] = "العم الشقيق يحجب ابن العم"
        }
        if (n(counts, Heir.PAT_UNCLE) > 0) {
            blocked[Heir.FULL_COUSIN] = "العم لأب في الدرجة نفسها أقوى من ابن العم"
            blocked[Heir.PAT_COUSIN] = "العم لأب يحجب ابن العم"
        }
        if (n(counts, Heir.FULL_COUSIN) > 0) blocked[Heir.PAT_COUSIN] = "ابن العم الشقيق يحجب ابن العم لأب"
        if (!hasSon0 && !hasSonSon0 && n(counts, Heir.DAUGHTER) >= 2) {
            blocked[Heir.SON_DAUGHTER] = "بنتان تحجبان بنت الابن ما لم يعصبها ابن ابن (م27)"
        }

        for ((h, why) in blocked) {
            if ((counts[h] ?: 0) > 0) {
                counts[h] = 0
                d.excluded.add(h to why)
                d.notes.add("محجوب: " + h.ar + " — " + why)
            }
        }

        val hasSon = n(counts, Heir.SON) > 0
        val hasDaughter = n(counts, Heir.DAUGHTER) > 0
        val hasSonSon = n(counts, Heir.SON_SON) > 0
        val hasSonDaughter = n(counts, Heir.SON_DAUGHTER) > 0
        val hasFar = hasSon || hasDaughter || hasSonSon || hasSonDaughter
        val hasFather = n(counts, Heir.FATHER) > 0
        val hasGrandfather = n(counts, Heir.GRANDFATHER) > 0 && !hasFather
        val hasMother = n(counts, Heir.MOTHER) > 0
        val fullBro = n(counts, Heir.FULL_BROTHER)
        val fullSis = n(counts, Heir.FULL_SISTER)
        val patBro = n(counts, Heir.PAT_BROTHER)
        val patSis = n(counts, Heir.PAT_SISTER)
        val matCount = n(counts, Heir.MAT_BROTHER) + n(counts, Heir.MAT_SISTER)

        // ================= الفروض =================
        val spouse = if (n(counts, Heir.HUSBAND) > 0) {
            val v = if (hasFar) Frac.of(1, 4) else Frac.of(1, 2)
            f[Heir.HUSBAND] = v; basis[Heir.HUSBAND] = Basis.FARD; v
        } else if (n(counts, Heir.WIFE) > 0) {
            val v = if (hasFar) Frac.of(1, 8) else Frac.of(1, 4)
            f[Heir.WIFE] = v; basis[Heir.WIFE] = Basis.FARD; v
        } else Frac.ZERO

        if (hasMother) {
            // م23: «والمحجوب يحجب غيره» — فالإخوة المحجوبون بالأب يحجبون الأم من الثلث إلى السدس (م14).
            // والمحروم بمانع لا يحجب (م24)، وقد أُخرج من `counts` قبل الحساب. فنعدّ الإخوة قبل الحجب.
            val sibAll = fullBro0 + fullSis0 + patBro0 + patSis0 + matCount0
            val umariyya = !hasFar && sibAll == 0 && hasFather && spouse.isPositive()
            val rem = Frac.ONE - spouse
            val v = when {
                hasFar || sibAll >= 2 -> Frac.of(1, 6)
                umariyya -> Frac.of(rem.n, rem.d * 3)
                else -> Frac.of(1, 3)
            }
            f[Heir.MOTHER] = v; basis[Heir.MOTHER] = Basis.FARD
            if (umariyya) d.notes.add("المسألة العمرية: الأم تأخذ ثلث الباقي بعد فرض الزوج/الزوجة — م14.")
        }

        val gmSlots = (if (n(counts, Heir.GRANDMOTHER_MAT) > 0) 1 else 0) + (if (n(counts, Heir.GRANDMOTHER_PAT) > 0) 1 else 0)
        if (gmSlots > 0) {
            val each = Frac.of(1, 6L * gmSlots)
            if (n(counts, Heir.GRANDMOTHER_MAT) > 0) { f[Heir.GRANDMOTHER_MAT] = each; basis[Heir.GRANDMOTHER_MAT] = Basis.FARD }
            if (n(counts, Heir.GRANDMOTHER_PAT) > 0) { f[Heir.GRANDMOTHER_PAT] = each; basis[Heir.GRANDMOTHER_PAT] = Basis.FARD }
            if (gmSlots > 1) d.notes.add("الجدات: السدس يقسم بينهن على السواء — م14.")
        }

        if (hasFather && hasFar) { f[Heir.FATHER] = Frac.of(1, 6); basis[Heir.FATHER] = Basis.FARD }
        if (hasGrandfather && hasFar) { f[Heir.GRANDFATHER] = Frac.of(1, 6); basis[Heir.GRANDFATHER] = Basis.FARD }

        if (hasDaughter) {
            if (!hasSon) {
                f[Heir.DAUGHTER] = if (n(counts, Heir.DAUGHTER) == 1) Frac.of(1, 2) else Frac.of(2, 3)
                basis[Heir.DAUGHTER] = Basis.FARD
            } else basis[Heir.DAUGHTER] = Basis.ASABA_GH
        }
        if (hasSonDaughter) {
            if (hasSonSon) basis[Heir.SON_DAUGHTER] = Basis.ASABA_GH
            else {
                val nd = n(counts, Heir.DAUGHTER)
                val v = when {
                    nd == 0 -> if (n(counts, Heir.SON_DAUGHTER) == 1) Frac.of(1, 2) else Frac.of(2, 3)
                    nd == 1 -> Frac.of(1, 6)
                    else -> Frac.ZERO
                }
                if (v.isPositive()) { f[Heir.SON_DAUGHTER] = v; basis[Heir.SON_DAUGHTER] = Basis.FARD }
            }
        }
        if (hasSonSon) basis[Heir.SON_SON] = Basis.ASABA

        val sistersAsabaMaa = (hasDaughter || hasSonDaughter) && !hasSon && !hasSonSon
        if (fullSis > 0) {
            when {
                fullBro > 0 -> basis[Heir.FULL_SISTER] = Basis.ASABA_GH
                sistersAsabaMaa -> basis[Heir.FULL_SISTER] = Basis.ASABA_MAA
                else -> {
                    f[Heir.FULL_SISTER] = if (fullSis == 1) Frac.of(1, 2) else Frac.of(2, 3)
                    basis[Heir.FULL_SISTER] = Basis.FARD
                }
            }
        }
        if (fullBro > 0) basis[Heir.FULL_BROTHER] = Basis.ASABA

        if (patSis > 0) {
            when {
                patBro > 0 -> basis[Heir.PAT_SISTER] = Basis.ASABA_GH
                sistersAsabaMaa && fullSis == 0 -> basis[Heir.PAT_SISTER] = Basis.ASABA_MAA
                fullSis == 1 -> { f[Heir.PAT_SISTER] = Frac.of(1, 6); basis[Heir.PAT_SISTER] = Basis.FARD }
                fullSis == 0 -> {
                    f[Heir.PAT_SISTER] = if (patSis == 1) Frac.of(1, 2) else Frac.of(2, 3)
                    basis[Heir.PAT_SISTER] = Basis.FARD
                }
                else -> {}
            }
        }
        if (patBro > 0) basis[Heir.PAT_BROTHER] = Basis.ASABA

        if (matCount > 0) {
            val total = if (matCount == 1) Frac.of(1, 6) else Frac.of(1, 3)
            val nb = n(counts, Heir.MAT_BROTHER)
            val ns = n(counts, Heir.MAT_SISTER)
            if (nb > 0) { f[Heir.MAT_BROTHER] = Frac.of(total.n * nb, total.d * matCount); basis[Heir.MAT_BROTHER] = Basis.FARD }
            if (ns > 0) { f[Heir.MAT_SISTER] = Frac.of(total.n * ns, total.d * matCount); basis[Heir.MAT_SISTER] = Basis.FARD }
        }

        // ================= حجب النقصان (م23) =================
        // الانتقال من فرض إلى أقل منه لوجود وارث آخر. لا يُخفى عن المستخدم: يظهر مع سببه ومادته.
        val sibAllN = fullBro + fullSis + patBro + patSis + matCount
        if (n(counts, Heir.HUSBAND) > 0 && hasFar)
            d.hajb.add(HajbNuqsan(Heir.HUSBAND, Frac.of(1, 2), Frac.of(1, 4),
                "الفرع الوارث ينقل الزوج من النصف إلى الربع", listOf(Sources.Q4_12, Sources.A_11, Sources.A_23)))
        if (n(counts, Heir.WIFE) > 0 && hasFar)
            d.hajb.add(HajbNuqsan(Heir.WIFE, Frac.of(1, 4), Frac.of(1, 8),
                "الفرع الوارث ينقل الزوجة من الربع إلى الثمن", listOf(Sources.Q4_12, Sources.A_11, Sources.A_23)))
        if (hasMother && (hasFar || sibAllN >= 2))
            d.hajb.add(HajbNuqsan(Heir.MOTHER, Frac.of(1, 3), Frac.of(1, 6),
                if (hasFar) "الفرع الوارث ينقل الأم من الثلث إلى السدس" else "تعدد الإخوة (اثنان فأكثر) ينقل الأم من الثلث إلى السدس",
                listOf(Sources.Q4_11, Sources.A_14, Sources.A_23)))
        if (hasMother && !hasFar && sibAllN == 0 && hasFather && spouse.isPositive())
            d.hajb.add(HajbNuqsan(Heir.MOTHER, Frac.of(1, 3), Frac.of(1, 6),
                "المسألة العمرية: الأم تأخذ ثلث الباقي بعد فرض الزوج/الزوجة (وهو أقل من الثلث)",
                listOf(Sources.A_14, Sources.S_FURUD)))
        if (hasSonDaughter && n(counts, Heir.DAUGHTER) == 1)
            d.hajb.add(HajbNuqsan(Heir.SON_DAUGHTER, Frac.of(1, 2), Frac.of(1, 6),
                "البنت الأعلى درجة تنقل بنت الابن من النصف إلى السدس", listOf(Sources.A_12, Sources.A_27)))
        if (patSis > 0 && fullSis == 1)
            d.hajb.add(HajbNuqsan(Heir.PAT_SISTER, Frac.of(1, 2), Frac.of(1, 6),
                "الأخت الشقيقة تنقل الأخت لأب من النصف إلى السدس", listOf(Sources.Q4_176, Sources.A_13, Sources.A_29)))

        // ================= العصبة (تُحسب قبل العول) =================
        // العول يُطبَّق مرة واحدة في النهاية على مجموع الأنصباء كلها؛ لأن الجد مع الإخوة قد يضيف
        // سدسه بعد أن تكون الفروض قد استغرقت التركة، فلو عُلّت المسألة قبل إدخاله لنال أكثر من حقه.
        var residue = Frac.ONE - sumOf(f)
        // الجد مع الإخوة: قد تستغرق الفروض التركة بالعول ومع ذلك يبقى للجد حدُّه الأدنى (السدس — م22)،
        // فيُدخل في الحساب ولو كان الباقي صفراً، ثم يُعالَج الزائد بالعول بعد ذلك.
        if (residue.isPositive() || hasGrandfather) {
            val res = if (residue.isPositive()) residue else Frac.ZERO
            applyAsaba(counts, f, basis, res, hasSon, hasSonSon, hasFather, hasGrandfather,
                sistersAsabaMaa, divs, d)
            residue = Frac.ONE - sumOf(f)
        }

        // ============ العصبة السببية (م39/م40): بالولاء، بعد العصبة بالنسب وقبل الرد ============
        // م40: «يرث المولى ذكراً كان أو أنثى معتقه… وعند عدمه يقوم مقامه عصبته بالنفس».
        // ترتيب السراجية: الفروض ← العصبة بالنسب ← العصبة بالسبب ← الرد ← ذوو الأرحام.
        if (residue.isPositive()) {
            if (n(counts, Heir.MOLA_MASTER) > 0) {
                f[Heir.MOLA_MASTER] = (f[Heir.MOLA_MASTER] ?: Frac.ZERO) + residue
                basis[Heir.MOLA_MASTER] = Basis.ASABA
                d.notes.add("العصبة السببية: المعتِق يرث بالولاء — م39/م40.")
                residue = Frac.ZERO
            } else if (n(counts, Heir.MOLA_MASTER_KIN) > 0) {
                f[Heir.MOLA_MASTER_KIN] = (f[Heir.MOLA_MASTER_KIN] ?: Frac.ZERO) + residue
                basis[Heir.MOLA_MASTER_KIN] = Basis.ASABA
                d.notes.add("العصبة السببية: عصبة المعتق تقوم مقامه — م40.")
                residue = Frac.ZERO
            }
        }

        // ================= الرد (م30) =================
        if (residue.isPositive()) {
            val nasabiyya = f.keys.filter { it != Heir.HUSBAND && it != Heir.WIFE && f[it]!!.isPositive() }
            if (nasabiyya.isNotEmpty()) {
                var nasabTotal = Frac.ZERO
                for (h in nasabiyya) nasabTotal += f[h]!!
                for (h in nasabiyya) {
                    val share = f[h]!!
                    f[h] = share + residue * (share / nasabTotal)
                    basis[h] = Basis.RADD
                }
                d.radd = true
                d.notes.add("رد: لم تستغرق الفروض التركة ولا عصبة، فرد الباقي على غير الزوجين بنسبة فروضهم — م30.")
            } else if (f.containsKey(Heir.HUSBAND) || f.containsKey(Heir.WIFE)) {
                // م30: الرد على أحد الزوجين مشروط بألا يوجد عصبة ولا صاحب فرض نسبي **ولا ذوو أرحام**.
                // فذوو الأرحام يُقدَّمون على الزوجين — ولا تُعطى التركة للزوج/الزوجة إلا بعد نفادهم.
                val arhamOkSp = applyArham(counts, f, basis, residue, d)
                if (arhamOkSp) {
                    d.notes.add("ذوو الأرحام مُقدَّمون على الرد على الزوج/الزوجة — م30/م31.")
                } else {
                val sp = if (f.containsKey(Heir.HUSBAND)) Heir.HUSBAND else Heir.WIFE
                f[sp] = Frac.ONE
                basis[sp] = Basis.RADD
                d.radd = true
                d.notes.add("رد على الزوج/الزوجة عند عدم وجود وارث آخر ولا ذوي أرحام — م30.")
                divs.add(Divergence(
                    "الرد على أحد الزوجين عند عدم وجود وارث آخر",
                    "م30: يرد باقي التركة إلى أحد الزوجين إذا لم يوجد عصبة ولا صاحب فرض نسبي ولا ذوو أرحام.",
                    "الحنفية: لا رد على الزوجين؛ الباقي بعدهما لذوي الأرحام ثم لبيت المال (ترتيب السراجية).",
                    listOf(Sources.A_30, Sources.S_RADD)))
                }
            } else {
                val arhamOk = applyArham(counts, f, basis, residue, d)
                if (!arhamOk && d.status == Status.OK) {
                    d.status = Status.NEEDS_REVIEW
                    d.reason = "لا وارث مدعوم بهذه المدخلات — م4: «آلت التركة أو ما بقي منها إلى الخزانة العامة»."
                }
            }
        }

        applyMusharrika(counts, f, basis, d, divs)

        val finalSum = sumOf(f)
        if (finalSum > Frac.ONE) {
            d.awlFrom = finalSum.d
            d.awlTo = finalSum.n
            scaleTo(f, finalSum)
            d.notes.add("عول: زادت الفروض على التركة (" + finalSum + ") فقسمت بينهم بنسبة أنصبائهم — م15.")
        }
        if (f.isEmpty() && d.status == Status.OK) {
            d.status = Status.NEEDS_REVIEW
            d.reason = "لم يثبت وارث مستحق بهذه المدخلات — تحتاج مراجعة شرعية."
        }
        return d
    }

    // ------------------------- العصبة -------------------------

    private fun applyAsaba(
        counts: Map<Heir, Int>, f: LinkedHashMap<Heir, Frac>, basis: LinkedHashMap<Heir, Basis>,
        residue: Frac, hasSon: Boolean, hasSonSon: Boolean, hasFather: Boolean, hasGrandfather: Boolean,
        sistersAsabaMaa: Boolean, divs: MutableList<Divergence>, d: Dist
    ) {
        val nSon = n(counts, Heir.SON)
        val nDaughter = n(counts, Heir.DAUGHTER)
        val nSS = n(counts, Heir.SON_SON)
        val nSD = n(counts, Heir.SON_DAUGHTER)
        val nFB = n(counts, Heir.FULL_BROTHER)
        val nFS = n(counts, Heir.FULL_SISTER)
        val nPB = n(counts, Heir.PAT_BROTHER)
        val nPS = n(counts, Heir.PAT_SISTER)

        if (hasSon) {
            shareUnits(f, basis, residue, mapOf(Heir.SON to nSon * 2L, Heir.DAUGHTER to nDaughter.toLong()),
                mapOf(Heir.SON to Basis.ASABA, Heir.DAUGHTER to Basis.ASABA_GH))
            return
        }
        if (hasSonSon) {
            shareUnits(f, basis, residue, mapOf(Heir.SON_SON to nSS * 2L, Heir.SON_DAUGHTER to nSD.toLong()),
                mapOf(Heir.SON_SON to Basis.ASABA, Heir.SON_DAUGHTER to Basis.ASABA_GH))
            return
        }
        if (hasFather) {
            if (!f.containsKey(Heir.FATHER)) { f[Heir.FATHER] = residue; basis[Heir.FATHER] = Basis.ASABA }
            else {
                f[Heir.FATHER] = f[Heir.FATHER]!! + residue
                basis[Heir.FATHER] = Basis.ASABA
                d.notes.add("الأب: السدس فرضاً والباقي تعصيباً — م21.")
            }
            return
        }
        if (hasGrandfather && nFB + nFS + nPB + nPS == 0) {
            if (!f.containsKey(Heir.GRANDFATHER)) { f[Heir.GRANDFATHER] = residue; basis[Heir.GRANDFATHER] = Basis.ASABA }
            else {
                f[Heir.GRANDFATHER] = f[Heir.GRANDFATHER]!! + residue
                basis[Heir.GRANDFATHER] = Basis.ASABA
                d.notes.add("الجد: السدس فرضاً والباقي تعصيباً — م21.")
            }
            return
        }
        if (hasGrandfather) { grandfatherWithSiblings(counts, f, basis, residue, sistersAsabaMaa, divs, d); return }

        if (nFB > 0) {
            shareUnits(f, basis, residue, mapOf(Heir.FULL_BROTHER to nFB * 2L, Heir.FULL_SISTER to nFS.toLong()),
                mapOf(Heir.FULL_BROTHER to Basis.ASABA, Heir.FULL_SISTER to Basis.ASABA_GH))
            return
        }
        if (nPB > 0) {
            shareUnits(f, basis, residue, mapOf(Heir.PAT_BROTHER to nPB * 2L, Heir.PAT_SISTER to nPS.toLong()),
                mapOf(Heir.PAT_BROTHER to Basis.ASABA, Heir.PAT_SISTER to Basis.ASABA_GH))
            return
        }
        if (sistersAsabaMaa && (nFS > 0 || nPS > 0)) {
            val units = HashMap<Heir, Long>()
            val bs = HashMap<Heir, Basis>()
            if (nFS > 0) { units[Heir.FULL_SISTER] = nFS.toLong(); bs[Heir.FULL_SISTER] = Basis.ASABA_MAA }
            if (nPS > 0) { units[Heir.PAT_SISTER] = nPS.toLong(); bs[Heir.PAT_SISTER] = Basis.ASABA_MAA }
            shareUnits(f, basis, residue, units, bs)
            d.notes.add("الأخوات عصبة مع الغير مع البنات — م20.")
            return
        }
        if (n(counts, Heir.FULL_NEPHEW) > 0) { f[Heir.FULL_NEPHEW] = residue; basis[Heir.FULL_NEPHEW] = Basis.ASABA; return }
        if (n(counts, Heir.PAT_NEPHEW) > 0) { f[Heir.PAT_NEPHEW] = residue; basis[Heir.PAT_NEPHEW] = Basis.ASABA; return }
        if (n(counts, Heir.FULL_UNCLE) > 0) { f[Heir.FULL_UNCLE] = residue; basis[Heir.FULL_UNCLE] = Basis.ASABA; return }
        if (n(counts, Heir.PAT_UNCLE) > 0) { f[Heir.PAT_UNCLE] = residue; basis[Heir.PAT_UNCLE] = Basis.ASABA; return }
        if (n(counts, Heir.FULL_COUSIN) > 0) { f[Heir.FULL_COUSIN] = residue; basis[Heir.FULL_COUSIN] = Basis.ASABA; return }
        if (n(counts, Heir.PAT_COUSIN) > 0) { f[Heir.PAT_COUSIN] = residue; basis[Heir.PAT_COUSIN] = Basis.ASABA; return }
    }

    /** الجد مع الإخوة: يعرض القانون (م22) ومذهب أبي حنيفة معاً. */
    private fun grandfatherWithSiblings(
        counts: Map<Heir, Int>, f: LinkedHashMap<Heir, Frac>, basis: LinkedHashMap<Heir, Basis>,
        residue: Frac, sistersAsabaMaa: Boolean, divs: MutableList<Divergence>, d: Dist
    ) {
        val nFB = n(counts, Heir.FULL_BROTHER)
        val nFS = n(counts, Heir.FULL_SISTER)
        val nPB = n(counts, Heir.PAT_BROTHER)
        val nPS = n(counts, Heir.PAT_SISTER)
        if (nFB + nFS + nPB + nPS == 0) return

        // م22 الحالة الأولى: المقاسمة كأخ — إذا كان الإخوة ذكوراً فقط، أو ذكوراً وإناثاً، أو إناثاً عُصبن بالفرع الوارث
        val muqasamaApplicable = (nFB + nPB) > 0 || sistersAsabaMaa
        val units = nFB * 2L + nPB * 2L + nFS + nPS + 2L
        val muqasama = if (muqasamaApplicable) Frac.of(residue.n * 2L, residue.d * units) else residue
        val sixth = Frac.of(1, 6)
        // م22 الحالة الثانية: يأخذ الباقي تعصيباً مع أخوات لم يعصبن بالذكور
        val lawShare = if (muqasama > sixth) muqasama else sixth

        f[Heir.GRANDFATHER] = lawShare
        basis[Heir.GRANDFATHER] = if (lawShare == sixth) Basis.FARD else Basis.ASABA

        val rest = residue - lawShare
        if (rest.isPositive()) {
            if (nFB > 0) shareUnits(f, basis, rest, mapOf(Heir.FULL_BROTHER to nFB * 2L, Heir.FULL_SISTER to nFS.toLong()),
                mapOf(Heir.FULL_BROTHER to Basis.ASABA, Heir.FULL_SISTER to Basis.ASABA_GH))
            else if (nPB > 0) shareUnits(f, basis, rest, mapOf(Heir.PAT_BROTHER to nPB * 2L, Heir.PAT_SISTER to nPS.toLong()),
                mapOf(Heir.PAT_BROTHER to Basis.ASABA, Heir.PAT_SISTER to Basis.ASABA_GH))
            else if (nFS > 0 || nPS > 0) {
                val u = HashMap<Heir, Long>(); val bs = HashMap<Heir, Basis>()
                if (nFS > 0) { u[Heir.FULL_SISTER] = nFS.toLong(); bs[Heir.FULL_SISTER] = Basis.ASABA_MAA }
                if (nPS > 0) { u[Heir.PAT_SISTER] = nPS.toLong(); bs[Heir.PAT_SISTER] = Basis.ASABA_MAA }
                shareUnits(f, basis, rest, u, bs)
            }
        }
        d.notes.add("الجد مع الإخوة: طُبق القانون م22 (مقاسمة/الأحظ، ولا ينقص عن السدس).")
        divs.add(Divergence(
            "ميراث الجد مع الإخوة",
            "م22: يقاسم الجدُّ الإخوةَ كأخ أو يأخذ الباقي، ولا ينقص عن السدس — مذهب الصاحبين وجمهور الفقهاء.",
            "الحنفية (المفتى به، قول أبي حنيفة): الجد كالأب يحجب الإخوة مطلقاً ويأخذ الباقي وحده.",
            listOf(Sources.A_22, Sources.S_JADD, Sources.SH_JADD)))
    }

    // ------------------------- المشتركة (م10) -------------------------

    private fun applyMusharrika(
        counts: Map<Heir, Int>, f: LinkedHashMap<Heir, Frac>, basis: LinkedHashMap<Heir, Basis>,
        d: Dist, divs: MutableList<Divergence>
    ) {
        val matCount = n(counts, Heir.MAT_BROTHER) + n(counts, Heir.MAT_SISTER)
        val nFB = n(counts, Heir.FULL_BROTHER)
        val nFS = n(counts, Heir.FULL_SISTER)
        if (matCount < 2 || (nFB + nFS) == 0) return
        if (n(counts, Heir.SON) + n(counts, Heir.DAUGHTER) + n(counts, Heir.FATHER) > 0) return
        if (f.containsKey(Heir.FULL_BROTHER) || f.containsKey(Heir.FULL_SISTER)) return
        if (sumOf(f) != Frac.ONE) return

        var matTotal = Frac.ZERO
        f[Heir.MAT_BROTHER]?.let { matTotal += it }
        f[Heir.MAT_SISTER]?.let { matTotal += it }
        if (matTotal.isZero()) return

        f.remove(Heir.MAT_BROTHER); f.remove(Heir.MAT_SISTER)
        basis.remove(Heir.MAT_BROTHER); basis.remove(Heir.MAT_SISTER)
        val u = HashMap<Heir, Long>()
        val nb = n(counts, Heir.MAT_BROTHER)
        val ns = n(counts, Heir.MAT_SISTER)
        if (nb > 0) u[Heir.MAT_BROTHER] = nb.toLong()
        if (ns > 0) u[Heir.MAT_SISTER] = ns.toLong()
        if (nFB > 0) u[Heir.FULL_BROTHER] = nFB * 2L
        if (nFS > 0) u[Heir.FULL_SISTER] = nFS.toLong()
        val bs = HashMap<Heir, Basis>()
        for (k in u.keys) bs[k] = Basis.FARD
        shareUnits(f, basis, matTotal, u, bs)
        d.notes.add("المسألة المشتركة (الحمارية): شارك الأشقاء أولادَ الأم في الثلث — م10 (خلافاً لأبي حنيفة).")
        divs.add(Divergence(
            "المسألة المشتركة (الحمارية)",
            "م10: إذا استغرقت الفروض التركة شارك أولاد الأم الإخوةَ الأشقاء في الثلث وقُسم بينهم جميعاً.",
            "أبو حنيفة: لا تشريك — يسقط الأشقاء ولا شيء لهم، والثلث لأولاد الأم وحدهم.",
            listOf(Sources.A_10, Sources.S_FURUD)))
    }

    // ------------------------- ذوو الأرحام -------------------------

    private fun applyArham(
        counts: Map<Heir, Int>, f: LinkedHashMap<Heir, Frac>, basis: LinkedHashMap<Heir, Basis>,
        residue: Frac, d: Dist
    ): Boolean {
        val class1 = HashMap<Heir, Long>()
        val nDS = n(counts, Heir.DAUGHTER_SON)
        val nDD = n(counts, Heir.DAUGHTER_DAUGHTER)
        if (nDS > 0) class1[Heir.DAUGHTER_SON] = nDS.toLong() * 2L
        if (nDD > 0) class1[Heir.DAUGHTER_DAUGHTER] = nDD.toLong()

        val class2 = HashMap<Heir, Long>()
        val nFGf = n(counts, Heir.FALSE_GRANDFATHER)
        val nFGm = n(counts, Heir.FALSE_GRANDMOTHER)
        if (nFGf > 0) class2[Heir.FALSE_GRANDFATHER] = nFGf.toLong() * 2L
        if (nFGm > 0) class2[Heir.FALSE_GRANDMOTHER] = nFGm.toLong()

        val class3 = n(counts, Heir.MAT_NEPHEW) + n(counts, Heir.SISTER_SON) +
            n(counts, Heir.SISTER_DAUGHTER) + n(counts, Heir.BROTHER_DAUGHTER)

        if (class1.isNotEmpty()) {
            val bs = HashMap<Heir, Basis>()
            for (k in class1.keys) bs[k] = Basis.ARHAM
            shareUnits(f, basis, residue, class1, bs)
            d.arham = true
            d.notes.add("ذوو الأرحام — الصنف الأول (أولاد البنات): للذكر مثل حظ الأنثيين — م31/م32/م38.")
            return true
        }
        // الصنف الثاني بجهة صريحة (م33): عند اختلاف الحيز الثلثان لقرابة الأب والثلث لقرابة الأم.
        val c2pat = HashMap<Heir, Long>()
        val c2mat = HashMap<Heir, Long>()
        if (n(counts, Heir.FALSE_GRANDFATHER_PAT) > 0) c2pat[Heir.FALSE_GRANDFATHER_PAT] = n(counts, Heir.FALSE_GRANDFATHER_PAT) * 2L
        if (n(counts, Heir.FALSE_GRANDMOTHER_PAT) > 0) c2pat[Heir.FALSE_GRANDMOTHER_PAT] = n(counts, Heir.FALSE_GRANDMOTHER_PAT).toLong()
        if (n(counts, Heir.FALSE_GRANDFATHER_MAT) > 0) c2mat[Heir.FALSE_GRANDFATHER_MAT] = n(counts, Heir.FALSE_GRANDFATHER_MAT) * 2L
        if (n(counts, Heir.FALSE_GRANDMOTHER_MAT) > 0) c2mat[Heir.FALSE_GRANDMOTHER_MAT] = n(counts, Heir.FALSE_GRANDMOTHER_MAT).toLong()
        if (c2pat.isNotEmpty() || c2mat.isNotEmpty()) {
            val bs = HashMap<Heir, Basis>()
            for (k in c2pat.keys) bs[k] = Basis.ARHAM
            for (k in c2mat.keys) bs[k] = Basis.ARHAM
            when {
                c2pat.isNotEmpty() && c2mat.isNotEmpty() -> {
                    shareUnits(f, basis, Frac.of(residue.n * 2L, residue.d * 3L), c2pat, bs)
                    shareUnits(f, basis, Frac.of(residue.n, residue.d * 3L), c2mat, bs)
                    d.notes.add("ذوو الأرحام — الصنف الثاني: الثلثان لقرابة الأب والثلث لقرابة الأم — م33.")
                }
                c2pat.isNotEmpty() -> shareUnits(f, basis, residue, c2pat, bs)
                else -> shareUnits(f, basis, residue, c2mat, bs)
            }
            d.arham = true
            return true
        }

        if (class2.isNotEmpty()) {
            // م33: الأقرب درجة أولاً، ثم من يدلي بصاحب فرض، ثم الاشتراك. والنموذج هنا يحمل
            // الجد/الجدة غير الصحيحين بلا تحديد جهة (أب/أم)، فإذا اجتمعا وكانا في درجة واحدة
            // قسما ٢:١ (م38). وإن اختلفت الجهة فالمادة ٣٣ تجعل الثلثين لقرابة الأب والثلث لقرابة الأم،
            // وهذا يحتاج جهةً لكل وارث — مسجَّل في «يحتاج مصدر/نموذج»، لا يُخمَّن.
            val bs = HashMap<Heir, Basis>()
            for (k in class2.keys) bs[k] = Basis.ARHAM
            shareUnits(f, basis, residue, class2, bs)
            d.arham = true
            d.notes.add("ذوو الأرحام — الصنف الثاني (الجد/الجدة غير الصحيحان) — م31/م33/م38. " +
                "لو اختلفت جهة القرابة بينهم فالتقسيم ٢:١ بين الأب والأم (م33) يحتاج تحديد جهة كل وارث.")
            return true
        }
        if (class3 > 0) {
            // م34: الأقرب درجة أولاً؛ فإن استووا فولد العاصب أولى من ولد ذي الرحم؛
            // وإلا فأقواهم قرابة (أصل لأبوين > لأب > لأم)؛ فإن اتحدوا اشتركوا ٢:١ (م38).
            val nBD = n(counts, Heir.BROTHER_DAUGHTER)   // بنت الأخ — أبوها عاصب
            val nSs = n(counts, Heir.SISTER_SON)         // ابن الأخت — أمها صاحبة فرض
            val nSd = n(counts, Heir.SISTER_DAUGHTER)
            val nMm = n(counts, Heir.MAT_NEPHEW)         // ابن الأخ لأم — أضعف القرابة (م34)
            val units = HashMap<Heir, Long>()
            val bs = HashMap<Heir, Basis>()
            var note: String
            if (nBD > 0) {
                units[Heir.BROTHER_DAUGHTER] = nBD.toLong()
                bs[Heir.BROTHER_DAUGHTER] = Basis.ARHAM
                note = "ذوو الأرحام — الصنف الثالث: بنت الأخ (ولد العاصب) أولى من ولد ذي الرحم — م34/م31."
            } else if (nSs + nSd > 0) {
                if (nSs > 0) { units[Heir.SISTER_SON] = nSs * 2L; bs[Heir.SISTER_SON] = Basis.ARHAM }
                if (nSd > 0) { units[Heir.SISTER_DAUGHTER] = nSd.toLong(); bs[Heir.SISTER_DAUGHTER] = Basis.ARHAM }
                note = "ذوو الأرحام — الصنف الثالث: أولاد الأخت (قرابة الأبوين/الأب) مقدَّمون على ابن الأخ لأم — م34/م31."
                if (nMm > 0) note += " وابن الأخ لأم محجوب بأقوى القرابة (م34)."
            } else {
                units[Heir.MAT_NEPHEW] = nMm.toLong()
                bs[Heir.MAT_NEPHEW] = Basis.ARHAM
                note = "ذوو الأرحام — الصنف الثالث: ابن الأخ لأم — م31/م34."
            }
            shareUnits(f, basis, residue, units, bs)
            d.arham = true
            d.notes.add(note)
            return true
        }

        // ===== الصنف الرابع — الطائفة الأولى (م31/م35) =====
        // فريق الأب: الأعمام لأم والعمات. فريق الأم: الأخوال والخالات.
        // عند الاجتماع: الثلثان لقرابة الأب والثلث لقرابة الأم؛ وعند الانفراد: الفريق كله.
        val patTeam = HashMap<Heir, Long>()
        val matTeam = HashMap<Heir, Long>()
        if (n(counts, Heir.PAT_UNCLE_MAT) > 0) patTeam[Heir.PAT_UNCLE_MAT] = n(counts, Heir.PAT_UNCLE_MAT) * 2L
        if (n(counts, Heir.PAT_AUNT) > 0) patTeam[Heir.PAT_AUNT] = n(counts, Heir.PAT_AUNT).toLong()
        if (n(counts, Heir.MAT_UNCLE) > 0) matTeam[Heir.MAT_UNCLE] = n(counts, Heir.MAT_UNCLE) * 2L
        if (n(counts, Heir.MAT_AUNT) > 0) matTeam[Heir.MAT_AUNT] = n(counts, Heir.MAT_AUNT).toLong()

        if (patTeam.isNotEmpty() || matTeam.isNotEmpty()) {
            val bs = HashMap<Heir, Basis>()
            for (k in patTeam.keys) bs[k] = Basis.ARHAM
            for (k in matTeam.keys) bs[k] = Basis.ARHAM
            when {
                patTeam.isNotEmpty() && matTeam.isNotEmpty() -> {
                    shareUnits(f, basis, Frac.of(residue.n * 2L, residue.d * 3L), patTeam, bs)
                    shareUnits(f, basis, Frac.of(residue.n, residue.d * 3L), matTeam, bs)
                    d.notes.add("ذوو الأرحام — الصنف الرابع، الطائفة الأولى: الثلثان لقرابة الأب والثلث لقرابة الأم — م31/م35.")
                }
                patTeam.isNotEmpty() -> {
                    shareUnits(f, basis, residue, patTeam, bs)
                    d.notes.add("ذوو الأرحام — الصنف الرابع، الطائفة الأولى (فريق الأب وحده) — م31/م35.")
                }
                else -> {
                    shareUnits(f, basis, residue, matTeam, bs)
                    d.notes.add("ذوو الأرحام — الصنف الرابع، الطائفة الأولى (فريق الأم وحده) — م31/م35.")
                }
            }
            d.notes.add("فيه تمييز قوة داخل الفريق مش محسوب — راجع عالم (لأبوين/لأب/لأم مش ممثَّل في المدخلات، والقسمة ٢:١ على م38).")
            d.arham = true
            return true
        }

        // ===== الصنف الرابع — الطائفة الثانية بجهة صريحة (م36) =====
        val t2pat = HashMap<Heir, Long>()
        val t2mat = HashMap<Heir, Long>()
        if (n(counts, Heir.T2_PAT_M) > 0) t2pat[Heir.T2_PAT_M] = n(counts, Heir.T2_PAT_M) * 2L
        if (n(counts, Heir.T2_PAT_F) > 0) t2pat[Heir.T2_PAT_F] = n(counts, Heir.T2_PAT_F).toLong()
        if (n(counts, Heir.T2_MAT_M) > 0) t2mat[Heir.T2_MAT_M] = n(counts, Heir.T2_MAT_M) * 2L
        if (n(counts, Heir.T2_MAT_F) > 0) t2mat[Heir.T2_MAT_F] = n(counts, Heir.T2_MAT_F).toLong()
        if (t2pat.isNotEmpty() || t2mat.isNotEmpty()) {
            val bs = HashMap<Heir, Basis>()
            for (k in t2pat.keys) bs[k] = Basis.ARHAM
            for (k in t2mat.keys) bs[k] = Basis.ARHAM
            when {
                t2pat.isNotEmpty() && t2mat.isNotEmpty() -> {
                    shareUnits(f, basis, Frac.of(residue.n * 2L, residue.d * 3L), t2pat, bs)
                    shareUnits(f, basis, Frac.of(residue.n, residue.d * 3L), t2mat, bs)
                    d.notes.add("ذوو الأرحام — الطائفة الثانية: الثلثان لفريق الأب والثلث لفريق الأم — م36.")
                }
                t2pat.isNotEmpty() -> shareUnits(f, basis, residue, t2pat, bs)
                else -> shareUnits(f, basis, residue, t2mat, bs)
            }
            d.arham = true
            return true
        }

        // ===== الصنف الرابع — الطائفة الثانية (م31/م36) =====
        val t2 = HashMap<Heir, Long>()
        val nPcd = n(counts, Heir.PAT_COUSIN_DAUGHTER)
        val nT2m = n(counts, Heir.T2_MALE)
        val nT2f = n(counts, Heir.T2_FEMALE)
        if (nPcd > 0) {
            // بنت العم ولد عاصب، فتُقدَّم على ولد ذي الرحم — م36
            t2[Heir.PAT_COUSIN_DAUGHTER] = nPcd.toLong()
        } else {
            if (nT2m > 0) t2[Heir.T2_MALE] = nT2m * 2L
            if (nT2f > 0) t2[Heir.T2_FEMALE] = nT2f.toLong()
        }
        if (t2.isNotEmpty()) {
            val bs = HashMap<Heir, Basis>()
            for (k in t2.keys) bs[k] = Basis.ARHAM
            shareUnits(f, basis, residue, t2, bs)
            d.arham = true
            d.notes.add("ذوو الأرحام — الصنف الرابع، الطائفة الثانية: ولد العاصب أولى من ولد ذي الرحم — م31/م36. " +
                "واختلاف الحيز (٢/٣ لأب و١/٣ لأم) يحتاج جهةً لكل وارث — غير ممثَّل.")
            return true
        }

        // ===== الصنف الرابع — الطوائف ٣ و٥ و٦ (م31/م35/م36) =====
        // كل طائفة فريقان: فريق الأب وفريق الأم. عند الاجتماع: الثلثان لأب والثلث لأم (م35)،
        // وداخل الفريق للذكر مثل حظ الأنثيين (م38). والطائفة الأسبق في الترتيب تحجب ما بعدها (م31).
        fun taifa(name: String, pm: Heir, pf: Heir, mm: Heir, mf: Heir): Boolean {
            val pat = HashMap<Heir, Long>()
            val mat = HashMap<Heir, Long>()
            if (n(counts, pm) > 0) pat[pm] = n(counts, pm) * 2L
            if (n(counts, pf) > 0) pat[pf] = n(counts, pf).toLong()
            if (n(counts, mm) > 0) mat[mm] = n(counts, mm) * 2L
            if (n(counts, mf) > 0) mat[mf] = n(counts, mf).toLong()
            if (pat.isEmpty() && mat.isEmpty()) return false
            val bs = HashMap<Heir, Basis>()
            for (k in pat.keys) bs[k] = Basis.ARHAM
            for (k in mat.keys) bs[k] = Basis.ARHAM
            when {
                pat.isNotEmpty() && mat.isNotEmpty() -> {
                    shareUnits(f, basis, Frac.of(residue.n * 2L, residue.d * 3L), pat, bs)
                    shareUnits(f, basis, Frac.of(residue.n, residue.d * 3L), mat, bs)
                    d.notes.add("ذوو الأرحام — " + name + ": الثلثان لفريق الأب والثلث لفريق الأم — م31/م35.")
                }
                pat.isNotEmpty() -> {
                    shareUnits(f, basis, residue, pat, bs)
                    d.notes.add("ذوو الأرحام — " + name + " (فريق الأب وحده) — م31/م35.")
                }
                else -> {
                    shareUnits(f, basis, residue, mat, bs)
                    d.notes.add("ذوو الأرحام — " + name + " (فريق الأم وحده) — م31/م35.")
                }
            }
            d.notes.add("فيه تمييز قوة داخل الفريق مش محسوب — راجع عالم (لأبوين/لأب/لأم مش ممثَّل في المدخلات، والقسمة ٢:١ على م38).")
            d.arham = true
            return true
        }

        // قوة صريحة (م35): داخل كل فريق الأقوى يحجب الأضعف، ثم ٢:١ بالجنس (م38).
        fun taifaS(name: String, patRows: List<Triple<Heir, Int, Int>>, matRows: List<Triple<Heir, Int, Int>>): Boolean {
            fun team(rows: List<Triple<Heir, Int, Int>>): Map<Heir, Long> {
                val present = rows.filter { n(counts, it.first) > 0 }
                if (present.isEmpty()) return emptyMap()
                val best = present.minOf { it.second }
                val out = HashMap<Heir, Long>()
                for ((h, st, w) in present) if (st == best) out[h] = n(counts, h) * w.toLong()
                return out
            }
            val pat = team(patRows)
            val mat = team(matRows)
            if (pat.isEmpty() && mat.isEmpty()) return false
            val bs = HashMap<Heir, Basis>()
            for (k in pat.keys) bs[k] = Basis.ARHAM
            for (k in mat.keys) bs[k] = Basis.ARHAM
            when {
                pat.isNotEmpty() && mat.isNotEmpty() -> {
                    shareUnits(f, basis, Frac.of(residue.n * 2L, residue.d * 3L), pat, bs)
                    shareUnits(f, basis, Frac.of(residue.n, residue.d * 3L), mat, bs)
                    d.notes.add("ذوو الأرحام — " + name + ": الثلثان لفريق الأب والثلث لفريق الأم — م31/م35.")
                }
                pat.isNotEmpty() -> {
                    shareUnits(f, basis, residue, pat, bs)
                    d.notes.add("ذوو الأرحام — " + name + " (فريق الأب وحده) — م31/م35.")
                }
                else -> {
                    shareUnits(f, basis, residue, mat, bs)
                    d.notes.add("ذوو الأرحام — " + name + " (فريق الأم وحده) — م31/م35.")
                }
            }
            d.notes.add("القوة مميَّزة داخل الفريق: لأبوين يحجب لأب، ولأب يحجب لأم — م35.")
            d.arham = true
            return true
        }

        if (taifaS("الصنف الرابع — الطائفة الثالثة",
                listOf(Triple(Heir.T3_PAT_M_ABWYN, 0, 2), Triple(Heir.T3_PAT_M_AB, 1, 2), Triple(Heir.T3_PAT_M_UM, 2, 2),
                       Triple(Heir.T3_PAT_F_ABWYN, 0, 1), Triple(Heir.T3_PAT_F_AB, 1, 1), Triple(Heir.T3_PAT_F_UM, 2, 1)),
                listOf(Triple(Heir.T3_MAT_M_ABWYN, 0, 2), Triple(Heir.T3_MAT_M_AB, 1, 2), Triple(Heir.T3_MAT_M_UM, 2, 2),
                       Triple(Heir.T3_MAT_F_ABWYN, 0, 1), Triple(Heir.T3_MAT_F_AB, 1, 1), Triple(Heir.T3_MAT_F_UM, 2, 1)))) return true

        if (taifaS("الصنف الرابع — الطائفة الخامسة",
                listOf(Triple(Heir.T5_PAT_M_ABWYN, 0, 2), Triple(Heir.T5_PAT_M_AB, 1, 2), Triple(Heir.T5_PAT_M_UM, 2, 2),
                       Triple(Heir.T5_PAT_F_ABWYN, 0, 1), Triple(Heir.T5_PAT_F_AB, 1, 1), Triple(Heir.T5_PAT_F_UM, 2, 1)),
                listOf(Triple(Heir.T5_MAT_M_ABWYN, 0, 2), Triple(Heir.T5_MAT_M_AB, 1, 2), Triple(Heir.T5_MAT_M_UM, 2, 2),
                       Triple(Heir.T5_MAT_F_ABWYN, 0, 1), Triple(Heir.T5_MAT_F_AB, 1, 1), Triple(Heir.T5_MAT_F_UM, 2, 1)))) return true

        if (taifaS("الصنف الرابع — الطائفة الرابعة",
                listOf(Triple(Heir.T4_PAT_M_ASB, 0, 2), Triple(Heir.T4_PAT_M_RHM, 1, 2),
                       Triple(Heir.T4_PAT_F_ASB, 0, 1), Triple(Heir.T4_PAT_F_RHM, 1, 1)),
                listOf(Triple(Heir.T4_MAT_M_ASB, 0, 2), Triple(Heir.T4_MAT_M_RHM, 1, 2),
                       Triple(Heir.T4_MAT_F_ASB, 0, 1), Triple(Heir.T4_MAT_F_RHM, 1, 1)))) return true
        if (taifaS("الصنف الرابع — الطائفة السادسة",
                listOf(Triple(Heir.T6_PAT_M_ASB, 0, 2), Triple(Heir.T6_PAT_M_RHM, 1, 2),
                       Triple(Heir.T6_PAT_F_ASB, 0, 1), Triple(Heir.T6_PAT_F_RHM, 1, 1)),
                listOf(Triple(Heir.T6_MAT_M_ASB, 0, 2), Triple(Heir.T6_MAT_M_RHM, 1, 2),
                       Triple(Heir.T6_MAT_F_ASB, 0, 1), Triple(Heir.T6_MAT_F_RHM, 1, 1)))) return true

        return false
    }

    // ------------------------- مساعدات -------------------------

    private fun n(counts: Map<Heir, Int>, h: Heir): Int = counts[h] ?: 0

    private fun sumOf(f: Map<Heir, Frac>): Frac {
        var s = Frac.ZERO
        for (v in f.values) s += v
        return s
    }

    private fun shareUnits(
        f: LinkedHashMap<Heir, Frac>, basis: LinkedHashMap<Heir, Basis>,
        total: Frac, units: Map<Heir, Long>, bases: Map<Heir, Basis>
    ) {
        var sumUnits = 0L
        for ((_, u) in units) sumUnits += u
        if (sumUnits == 0L || total.isZero()) return
        for ((h, u) in units) {
            if (u == 0L) continue
            val part = Frac.of(total.n * u, total.d * sumUnits)
            f[h] = (f[h] ?: Frac.ZERO) + part
            basis[h] = bases[h] ?: Basis.ASABA
        }
    }

    private fun scaleTo(f: LinkedHashMap<Heir, Frac>, sum: Frac) {
        val inv = Frac.ONE / sum
        for (k in f.keys.toList()) f[k] = f[k]!! * inv
    }

    /**
     * تصحيح المسألة (الرحبية ١٣٦–١٥٣): أصغر مضاعف يجعل نصيب كل فرد سهاماً صحيحة.
     * لا قسمة عشرية هنا: الحساب كله أعداد صحيحة، فما لا ينقسم يُصحَّح بضرب الأصل.
     */
    private fun tashihOf(shares: List<Share>, asl: Long): Tashih {
        val live = shares.filter { !it.frac.isZero() && it.count > 0 }
        var m = 1L
        var found = false
        while (m <= 100000L) {
            var ok = true
            for (s in live) {
                if (asl % s.frac.d != 0L) { ok = false; break }
                val units = s.frac.n * (asl / s.frac.d) * m
                if (units % s.count != 0L) { ok = false; break }
            }
            if (ok) { found = true; break }
            m++
        }
        if (!found) return Tashih(asl, 1L, asl, emptyMap())
        val perHead = LinkedHashMap<Heir, Long>()
        for (s in live) {
            val units = s.frac.n * (asl / s.frac.d) * m
            perHead[s.heir] = (perHead[s.heir] ?: 0L) + units / s.count
        }
        return Tashih(asl, m, asl * m, perHead)
    }

    private fun lcm(a: Long, b: Long): Long {
        if (a == 0L || b == 0L) return 1L
        return a / gcd(a, b) * b
    }

    private fun gcd(a0: Long, b0: Long): Long {
        var a = Math.abs(a0); var b = Math.abs(b0)
        while (b != 0L) { val t = a % b; a = b; b = t }
        return if (a == 0L) 1L else a
    }

    fun refsFor(h: Heir, b: Basis): List<String> {
        val out = ArrayList<String>()
        when (b) {
            Basis.FARD -> when (h) {
                Heir.HUSBAND, Heir.WIFE -> { out.add(Sources.Q4_12); out.add(Sources.A_11) }
                Heir.MOTHER -> { out.add(Sources.Q4_11); out.add(Sources.A_14) }
                Heir.FATHER, Heir.GRANDFATHER -> { out.add(Sources.Q4_11); out.add(Sources.A_9) }
                Heir.DAUGHTER -> { out.add(Sources.Q4_11); out.add(Sources.A_12) }
                Heir.SON_DAUGHTER -> { out.add(Sources.Q4_11); out.add(Sources.A_12); out.add(Sources.A_27) }
                Heir.FULL_SISTER -> { out.add(Sources.Q4_176); out.add(Sources.A_13) }
                Heir.PAT_SISTER -> { out.add(Sources.Q4_176); out.add(Sources.A_13); out.add(Sources.A_29) }
                Heir.MAT_BROTHER, Heir.MAT_SISTER -> { out.add(Sources.Q4_12); out.add(Sources.A_10) }
                Heir.GRANDMOTHER_MAT, Heir.GRANDMOTHER_PAT -> { out.add(Sources.A_14); out.add(Sources.H_JADDA) }
                Heir.KHANTHA -> { out.add(Sources.A_46); out.add(Sources.S_KHANTHA) }
                else -> out.add(Sources.A_8)
            }
            Basis.ASABA -> { out.add(Sources.H_ASABA); out.add(Sources.A_16); out.add(Sources.A_17) }
            Basis.ASABA_GH -> { out.add(Sources.Q4_11); out.add(Sources.A_19) }
            Basis.ASABA_MAA -> { out.add(Sources.H_SISTERS); out.add(Sources.A_20) }
            Basis.RADD -> { out.add(Sources.A_30); out.add(Sources.S_RADD) }
            Basis.ARHAM -> { out.add(Sources.A_31); out.add(Sources.A_38) }
            Basis.MAUQUF -> { out.add(Sources.A_42); out.add(Sources.A_45) }
            else -> out.add(Sources.A_23)
        }
        return out
    }
}
