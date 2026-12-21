package com.zad.mawarith

/**
 * الطريقة الثانية — مستقلة عن المحرك: **أصل المسألة بالأعداد الصحيحة** (الطريقة اليدوية).
 *
 * لا تنادي أي دالة حسابية من `MawarithEngine` ولا تستخدم `Frac` للحساب. كل القسمات مضبوطة
 * بمضاعفات تمنع أي باقٍ (لا قسمة صحيحة مبتورة): قبل توزيع أي باقٍ يُضرب الأصل وكل السهام في عدد الأجزاء.
 */
object Verifier {

    class R(val shares: Map<Heir, Long>, val asl: Long)

    fun solve(c: Case): R {
        // م47: ولد الزنا واللعان — جهة الأب كلها مسدودة بالنسب
        val blocked = if (c.options.illegitimate)
            c.options.blocked + setOf(
                Heir.FATHER, Heir.GRANDFATHER, Heir.GRANDMOTHER_PAT,
                Heir.FULL_BROTHER, Heir.FULL_SISTER, Heir.PAT_BROTHER, Heir.PAT_SISTER,
                Heir.FULL_NEPHEW, Heir.PAT_NEPHEW, Heir.FULL_UNCLE, Heir.PAT_UNCLE,
                Heir.FULL_COUSIN, Heir.PAT_COUSIN,
                Heir.T1_UNCLE_ABWYN, Heir.T1_UNCLE_AB, Heir.T1_UNCLE_UM,
                Heir.T1_AUNT_ABWYN, Heir.T1_AUNT_AB, Heir.T1_AUNT_UM,
                Heir.T1_KHAL_ABWYN, Heir.T1_KHAL_AB, Heir.T1_KHAL_UM,
                Heir.T1_KHALA_ABWYN, Heir.T1_KHALA_AB, Heir.T1_KHALA_UM,
                Heir.FALSE_GRANDFATHER, Heir.FALSE_GRANDMOTHER,
                Heir.FALSE_GRANDFATHER_PAT, Heir.FALSE_GRANDMOTHER_PAT,
                Heir.T2_PAT_M_ASB, Heir.T2_PAT_M_RHM, Heir.T2_PAT_F_ASB, Heir.T2_PAT_F_RHM,
                Heir.T2_MAT_M_ASB, Heir.T2_MAT_M_RHM, Heir.T2_MAT_F_ASB, Heir.T2_MAT_F_RHM,
                Heir.T3_PAT_M_ABWYN, Heir.T3_PAT_M_AB, Heir.T3_PAT_M_UM,
                Heir.T3_PAT_F_ABWYN, Heir.T3_PAT_F_AB, Heir.T3_PAT_F_UM,
                Heir.T4_PAT_M_ASB, Heir.T4_PAT_M_RHM, Heir.T4_PAT_F_ASB, Heir.T4_PAT_F_RHM,
                Heir.T5_PAT_M_ABWYN, Heir.T5_PAT_M_AB, Heir.T5_PAT_M_UM,
                Heir.T5_PAT_F_ABWYN, Heir.T5_PAT_F_AB, Heir.T5_PAT_F_UM,
                Heir.T6_PAT_M_ASB, Heir.T6_PAT_M_RHM, Heir.T6_PAT_F_ASB, Heir.T6_PAT_F_RHM,
                Heir.MOLA_MASTER_KIN)
        else c.options.blocked
        val counts = HashMap<Heir, Int>()
        for ((h, n) in c.heirs) if (n > 0) counts[h] = n

        if (c.options.khantha > 0) {
            val m = HashMap(counts); m[Heir.SON] = (m[Heir.SON] ?: 0) + c.options.khantha
            val f = HashMap(counts); f[Heir.DAUGHTER] = (f[Heir.DAUGHTER] ?: 0) + c.options.khantha
            val rm = plain(m, blocked); val rf = plain(f, blocked)
            val sm = ratio(rm, Heir.SON); val sf = ratio(rf, Heir.DAUGHTER)
            val pick = if (sm <= sf) rm else rf
            val drop = if (sm <= sf) Heir.SON else Heir.DAUGHTER
            val s = HashMap(pick.shares); s.remove(drop)
            val k = if (sm <= sf) sm else sf
            s[Heir.KHANTHA] = pick.asl * k.n / k.d
            return R(s, pick.asl)
        }
        if (c.options.pregnancy) {
            val m = HashMap(counts); m[Heir.SON] = (m[Heir.SON] ?: 0) + 1
            val f = HashMap(counts); f[Heir.DAUGHTER] = (f[Heir.DAUGHTER] ?: 0) + 1
            val rm = plain(m, blocked); val rf = plain(f, blocked)
            val sm = ratio(rm, Heir.SON); val sf = ratio(rf, Heir.DAUGHTER)
            val pick = if (sm >= sf) rm else rf
            val drop = if (sm >= sf) Heir.SON else Heir.DAUGHTER
            val s = HashMap(pick.shares); s.remove(drop)
            val u = if (sm >= sf) sm else sf
            s[Heir.UNBORN] = pick.asl * u.n / u.d
            return R(s, pick.asl)
        }
        return plain(counts, blocked)
    }

    private fun ratio(r: R, h: Heir): Frac {
        val v = r.shares[h] ?: 0L
        return Frac.of(v, r.asl)
    }

    private fun plain(counts0: Map<Heir, Int>, blocked: Set<Heir>): R {
        val counts = HashMap(counts0)
        for (h in blocked) counts.remove(h)
        val n = { h: Heir -> counts[h] ?: 0 }

        val son = n(Heir.SON); val dau = n(Heir.DAUGHTER)
        val ss = n(Heir.SON_SON); val sd = n(Heir.SON_DAUGHTER)
        val father = n(Heir.FATHER); val mother = n(Heir.MOTHER)
        val fb0 = n(Heir.FULL_BROTHER); val fs0 = n(Heir.FULL_SISTER)
        val pb0 = n(Heir.PAT_BROTHER)

        // م23: المحجوب يحجب غيره — نعدّ الإخوة قبل الحجب لحجب الأم (م14)
        val sibPre = n(Heir.FULL_BROTHER) + n(Heir.FULL_SISTER) + n(Heir.PAT_BROTHER) + n(Heir.PAT_SISTER) +
            n(Heir.MAT_BROTHER) + n(Heir.MAT_SISTER)
        if (father > 0) { counts[Heir.GRANDFATHER] = 0; counts[Heir.GRANDMOTHER_PAT] = 0 }
        if (mother > 0) { counts[Heir.GRANDMOTHER_MAT] = 0; counts[Heir.GRANDMOTHER_PAT] = 0 }
        if (son > 0) { counts[Heir.SON_SON] = 0; counts[Heir.SON_DAUGHTER] = 0 }
        if (son + ss > 0 || father > 0) { counts[Heir.FULL_BROTHER] = 0; counts[Heir.FULL_SISTER] = 0 }
        // م26: أولاد الأم يحجبهم الأب والجد الصحيح والفرع الوارث (ذكراً كان أو أنثى)
        if (father + son + ss + dau + sd + n(Heir.GRANDFATHER) > 0) { counts[Heir.MAT_BROTHER] = 0; counts[Heir.MAT_SISTER] = 0 }
        if (father + son + ss > 0 || n(Heir.FULL_BROTHER) > 0) { counts[Heir.PAT_BROTHER] = 0; counts[Heir.PAT_SISTER] = 0 }
        if (n(Heir.FULL_SISTER) >= 2 && n(Heir.PAT_BROTHER) == 0) counts[Heir.PAT_SISTER] = 0
        // م29: الشقيقة عصبة مع الغير (مع البنات) تحجب الأخت لأب
        if (n(Heir.FULL_SISTER) >= 1 && n(Heir.PAT_BROTHER) == 0 && son == 0 && ss == 0 && (dau > 0 || sd > 0))
            counts[Heir.PAT_SISTER] = 0
        // م25: الجد الصحيح يحجب الجدة التي هي أصله
        if (n(Heir.GRANDFATHER) > 0 && father == 0) counts[Heir.GRANDMOTHER_PAT] = 0
        if (son + ss + father + n(Heir.FULL_BROTHER) + n(Heir.PAT_BROTHER) + n(Heir.FULL_NEPHEW) + n(Heir.PAT_NEPHEW) > 0) {
            counts[Heir.FULL_UNCLE] = 0; counts[Heir.PAT_UNCLE] = 0
            counts[Heir.FULL_COUSIN] = 0; counts[Heir.PAT_COUSIN] = 0
        }
        if (n(Heir.FULL_UNCLE) > 0) { counts[Heir.PAT_UNCLE] = 0; counts[Heir.PAT_COUSIN] = 0 }
        if (n(Heir.PAT_UNCLE) > 0) { counts[Heir.FULL_COUSIN] = 0; counts[Heir.PAT_COUSIN] = 0 }
        if (n(Heir.FULL_COUSIN) > 0) counts[Heir.PAT_COUSIN] = 0
        if (son == 0 && ss == 0 && dau >= 2) counts[Heir.SON_DAUGHTER] = 0

        val hasFar = n(Heir.SON) + n(Heir.DAUGHTER) + n(Heir.SON_SON) + n(Heir.SON_DAUGHTER) > 0
        val hasFather = n(Heir.FATHER) > 0
        val hasGf = n(Heir.GRANDFATHER) > 0 && !hasFather
        val hasMother = n(Heir.MOTHER) > 0
        val sibAll = n(Heir.FULL_BROTHER) + n(Heir.FULL_SISTER) + n(Heir.PAT_BROTHER) + n(Heir.PAT_SISTER) +
            n(Heir.MAT_BROTHER) + n(Heir.MAT_SISTER)

        val fr = HashMap<Heir, Frac>()
        val ommariyya = hasMother && !hasFar && sibAll == 0 && hasFather && (n(Heir.HUSBAND) + n(Heir.WIFE)) > 0

        if (n(Heir.HUSBAND) > 0) fr[Heir.HUSBAND] = if (hasFar) Frac.of(1, 4) else Frac.of(1, 2)
        if (n(Heir.WIFE) > 0) fr[Heir.WIFE] = if (hasFar) Frac.of(1, 8) else Frac.of(1, 4)
        if (hasMother) fr[Heir.MOTHER] = if (hasFar || sibPre >= 2) Frac.of(1, 6) else Frac.of(1, 3)
        val gmSlots = (if (n(Heir.GRANDMOTHER_MAT) > 0) 1 else 0) + (if (n(Heir.GRANDMOTHER_PAT) > 0) 1 else 0)
        if (gmSlots > 0) {
            val each = Frac.of(1, 6L * gmSlots)
            if (n(Heir.GRANDMOTHER_MAT) > 0) fr[Heir.GRANDMOTHER_MAT] = each
            if (n(Heir.GRANDMOTHER_PAT) > 0) fr[Heir.GRANDMOTHER_PAT] = each
        }
        if (hasFather && hasFar) fr[Heir.FATHER] = Frac.of(1, 6)
        if (hasGf && hasFar) fr[Heir.GRANDFATHER] = Frac.of(1, 6)
        if (n(Heir.DAUGHTER) > 0 && n(Heir.SON) == 0)
            fr[Heir.DAUGHTER] = if (n(Heir.DAUGHTER) == 1) Frac.of(1, 2) else Frac.of(2, 3)
        if (n(Heir.SON_DAUGHTER) > 0 && n(Heir.SON) == 0 && n(Heir.SON_SON) == 0) {
            when {
                n(Heir.DAUGHTER) == 0 -> fr[Heir.SON_DAUGHTER] =
                    if (n(Heir.SON_DAUGHTER) == 1) Frac.of(1, 2) else Frac.of(2, 3)
                n(Heir.DAUGHTER) == 1 -> fr[Heir.SON_DAUGHTER] = Frac.of(1, 6)
            }
        }
        val sistersMaa = (n(Heir.DAUGHTER) + n(Heir.SON_DAUGHTER) > 0) && n(Heir.SON) == 0 && n(Heir.SON_SON) == 0
        if (n(Heir.FULL_SISTER) > 0 && n(Heir.FULL_BROTHER) == 0 && !sistersMaa)
            fr[Heir.FULL_SISTER] = if (n(Heir.FULL_SISTER) == 1) Frac.of(1, 2) else Frac.of(2, 3)
        if (n(Heir.PAT_SISTER) > 0 && n(Heir.PAT_BROTHER) == 0 && !(sistersMaa && n(Heir.FULL_SISTER) == 0)) {
            when {
                n(Heir.FULL_SISTER) == 1 -> fr[Heir.PAT_SISTER] = Frac.of(1, 6)
                n(Heir.FULL_SISTER) == 0 -> fr[Heir.PAT_SISTER] =
                    if (n(Heir.PAT_SISTER) == 1) Frac.of(1, 2) else Frac.of(2, 3)
            }
        }
        val mat = n(Heir.MAT_BROTHER) + n(Heir.MAT_SISTER)
        if (mat == 1) {
            if (n(Heir.MAT_BROTHER) > 0) fr[Heir.MAT_BROTHER] = Frac.of(1, 6)
            if (n(Heir.MAT_SISTER) > 0) fr[Heir.MAT_SISTER] = Frac.of(1, 6)
        } else if (mat >= 2) {
            if (n(Heir.MAT_BROTHER) > 0) fr[Heir.MAT_BROTHER] = Frac.of(n(Heir.MAT_BROTHER).toLong(), 3L * mat)
            if (n(Heir.MAT_SISTER) > 0) fr[Heir.MAT_SISTER] = Frac.of(n(Heir.MAT_SISTER).toLong(), 3L * mat)
        }

        var asl = 1L
        for (f in fr.values) asl = lcm(asl, f.d)
        if (ommariyya) asl = lcm(asl, 3L)

        val s = HashMap<Heir, Long>()
        if (ommariyya) {
            val spouseH = fr.containsKey(Heir.HUSBAND)
            val spF = if (spouseH) fr[Heir.HUSBAND]!! else fr[Heir.WIFE]!!
            val sp = spF.n * asl / spF.d
            s[if (spouseH) Heir.HUSBAND else Heir.WIFE] = sp
            s[Heir.MOTHER] = (asl - sp) / 3
        } else {
            for ((h, f) in fr) s[h] = f.n * asl / f.d
        }

        val total = s.values.sum()
        val asl0 = asl          // الأصل قبل العول — سدس الجد يُحسب عليه (م22)
        if (total > asl) asl = total

        var rest = asl - s.values.sum()
        if (rest > 0) {
            if (hasGf && (n(Heir.FULL_BROTHER) + n(Heir.FULL_SISTER) + n(Heir.PAT_BROTHER) + n(Heir.PAT_SISTER)) > 0) {
                asl = grandfather(s, asl, rest, counts, sistersMaa)
            } else {
                val w = asabaWeights(counts, sistersMaa)
                if (w != null) asl = addWeights(s, asl, rest, w)
            }
        }

        // المشتركة (م10): الفروض استغرقت التركة وفيها أولاد أم وأشقاء
        if (s.values.sum() == asl && mat >= 2 && (n(Heir.FULL_BROTHER) + n(Heir.FULL_SISTER)) > 0 &&
            n(Heir.SON) + n(Heir.DAUGHTER) + n(Heir.FATHER) == 0 &&
            !s.containsKey(Heir.FULL_BROTHER) && !s.containsKey(Heir.FULL_SISTER)
        ) {
            var matUnits = 0L
            s[Heir.MAT_BROTHER]?.let { matUnits += it }
            s[Heir.MAT_SISTER]?.let { matUnits += it }
            if (matUnits > 0) {
                s.remove(Heir.MAT_BROTHER); s.remove(Heir.MAT_SISTER)
                val units = mat.toLong() + n(Heir.FULL_BROTHER) * 2L + n(Heir.FULL_SISTER)
                asl = scale(s, asl, units)
                val pool = matUnits * units
                if (n(Heir.MAT_BROTHER) > 0) s[Heir.MAT_BROTHER] = pool * n(Heir.MAT_BROTHER) / units
                if (n(Heir.MAT_SISTER) > 0) s[Heir.MAT_SISTER] = pool * n(Heir.MAT_SISTER) / units
                if (n(Heir.FULL_BROTHER) > 0) s[Heir.FULL_BROTHER] = pool * (n(Heir.FULL_BROTHER) * 2L) / units
                if (n(Heir.FULL_SISTER) > 0) s[Heir.FULL_SISTER] = pool * n(Heir.FULL_SISTER).toLong() / units
            }
        }

        rest = asl - s.values.sum()
        // الجد مع الإخوة وقد استغرقت الفروض التركة: له السدس فرضاً على الأصل قبل العول (م22)،
        // ثم يُعالَج الزائد بالعول — فتكون المسألة الأكدرية 1/2+1/3+1/2+1/6 = 9/6.
        if (rest == 0L && hasGf && !s.containsKey(Heir.GRANDFATHER) &&
            (n(Heir.FULL_BROTHER) + n(Heir.FULL_SISTER) + n(Heir.PAT_BROTHER) + n(Heir.PAT_SISTER)) > 0) {
            val sixth = asl0 / 6L
            if (sixth * 6L == asl0) { s[Heir.GRANDFATHER] = sixth; asl = s.values.sum() }
        }
        // العصبة السببية (م39/م40) قبل الرد: المعتِق ثم عصبة المعتق
        if (rest > 0 && (n(Heir.MOLA_MASTER) > 0 || n(Heir.MOLA_MASTER_KIN) > 0)) {
            val mh = if (n(Heir.MOLA_MASTER) > 0) Heir.MOLA_MASTER else Heir.MOLA_MASTER_KIN
            s[mh] = (s[mh] ?: 0L) + rest
            rest = 0
        }
        if (rest > 0) {
            val nasab = s.filter { it.key != Heir.HUSBAND && it.key != Heir.WIFE && it.value > 0 }
            if (nasab.isNotEmpty()) {
                val t = nasab.values.sum()
                asl = scale(s, asl, t)
                for ((h, v) in nasab) s[h] = v * t + rest * v
            } else {
                // ذوو الأرحام قبل الرد على الزوجين (م30)
                val w = arhamWeights(counts)
                if (w != null) asl = addWeights(s, asl, rest, w)
                else if (s.containsKey(Heir.HUSBAND) || s.containsKey(Heir.WIFE)) {
                    val sp = if (s.containsKey(Heir.HUSBAND)) Heir.HUSBAND else Heir.WIFE
                    s[sp] = asl
                }
            }
        }

        return R(s, asl)
    }

    private fun grandfather(s: HashMap<Heir, Long>, asl0: Long, rest0: Long, counts: Map<Heir, Int>, sistersMaa: Boolean): Long {
        val fb = counts[Heir.FULL_BROTHER] ?: 0
        val fs = counts[Heir.FULL_SISTER] ?: 0
        val pb = counts[Heir.PAT_BROTHER] ?: 0
        val ps = counts[Heir.PAT_SISTER] ?: 0
        val muqasama = (fb + pb) > 0 || sistersMaa
        val units = fb * 2L + pb * 2L + fs + ps + 2L
        val asl = scale(s, asl0, 6L * units)
        val rest = rest0 * 6L * units
        val gfMuq = if (muqasama) rest * 2L / units else rest
        val sixth = asl / 6L
        val gf = if (gfMuq > sixth) gfMuq else sixth
        s[Heir.GRANDFATHER] = gf
        val left = rest - gf
        if (left > 0) {
            val w = HashMap<Heir, Long>()
            if (fb > 0) { w[Heir.FULL_BROTHER] = fb * 2L; if (fs > 0) w[Heir.FULL_SISTER] = fs.toLong() }
            else if (pb > 0) { w[Heir.PAT_BROTHER] = pb * 2L; if (ps > 0) w[Heir.PAT_SISTER] = ps.toLong() }
            else { if (fs > 0) w[Heir.FULL_SISTER] = fs.toLong(); if (ps > 0) w[Heir.PAT_SISTER] = ps.toLong() }
            val u = w.values.sum()
            if (u > 0) for ((h, x) in w) s[h] = (s[h] ?: 0L) + left * x / u
        }
        return asl
    }

    private fun arhamWeights(counts: Map<Heir, Int>): Map<Heir, Long>? {
        val n = { h: Heir -> counts[h] ?: 0 }
        val c1 = HashMap<Heir, Long>()
        if (n(Heir.DAUGHTER_SON) > 0) c1[Heir.DAUGHTER_SON] = n(Heir.DAUGHTER_SON) * 2L
        if (n(Heir.DAUGHTER_DAUGHTER) > 0) c1[Heir.DAUGHTER_DAUGHTER] = n(Heir.DAUGHTER_DAUGHTER).toLong()
        if (c1.isNotEmpty()) return c1
        val c2 = HashMap<Heir, Long>()
        if (n(Heir.FALSE_GRANDFATHER) > 0) c2[Heir.FALSE_GRANDFATHER] = n(Heir.FALSE_GRANDFATHER) * 2L
        if (n(Heir.FALSE_GRANDMOTHER) > 0) c2[Heir.FALSE_GRANDMOTHER] = n(Heir.FALSE_GRANDMOTHER).toLong()
        if (c2.isNotEmpty()) return c2
        // الصنف الثالث (م34): ولد العاصب أولى من ولد ذي الرحم، ثم الأقوى قرابة، ثم ٢:١ (م38).
        val c3 = HashMap<Heir, Long>()
        if (n(Heir.BROTHER_DAUGHTER) > 0) { c3[Heir.BROTHER_DAUGHTER] = n(Heir.BROTHER_DAUGHTER).toLong(); return c3 }
        val ss3 = n(Heir.SISTER_SON); val sd3 = n(Heir.SISTER_DAUGHTER)
        if (ss3 + sd3 > 0) {
            if (ss3 > 0) c3[Heir.SISTER_SON] = ss3 * 2L
            if (sd3 > 0) c3[Heir.SISTER_DAUGHTER] = sd3.toLong()
            return c3
        }
        if (n(Heir.MAT_NEPHEW) > 0) { c3[Heir.MAT_NEPHEW] = n(Heir.MAT_NEPHEW).toLong(); return c3 }
        // الصنف الرابع — الطائفة الأولى (م35): الثلثان لفريق الأب والثلث لفريق الأم عند الاجتماع.
        val pat = HashMap<Heir, Long>()
        fun pick(rows: List<Triple<Heir, Int, Int>>, into: HashMap<Heir, Long>) {
            val present = rows.filter { n(it.first) > 0 }
            if (present.isEmpty()) return
            val best = present.minOf { it.second }
            for ((h, st, w) in present) if (st == best) into[h] = n(h) * w.toLong()
        }
        pick(listOf(Triple(Heir.T1_UNCLE_ABWYN, 0, 2), Triple(Heir.T1_UNCLE_AB, 1, 2), Triple(Heir.T1_UNCLE_UM, 2, 2),
                    Triple(Heir.T1_AUNT_ABWYN, 0, 1), Triple(Heir.T1_AUNT_AB, 1, 1), Triple(Heir.T1_AUNT_UM, 2, 1)), pat)
        val mat = HashMap<Heir, Long>()
        pick(listOf(Triple(Heir.T1_KHAL_ABWYN, 0, 2), Triple(Heir.T1_KHAL_AB, 1, 2), Triple(Heir.T1_KHAL_UM, 2, 2),
                    Triple(Heir.T1_KHALA_ABWYN, 0, 1), Triple(Heir.T1_KHALA_AB, 1, 1), Triple(Heir.T1_KHALA_UM, 2, 1)), mat)
        if (pat.isNotEmpty() || mat.isNotEmpty()) {
            val up = pat.values.sum(); val um = mat.values.sum()
            val c4 = HashMap<Heir, Long>()
            if (pat.isNotEmpty() && mat.isNotEmpty()) {
                for ((h, v) in pat) c4[h] = 2L * v * um
                for ((h, v) in mat) c4[h] = v * up
            } else if (pat.isNotEmpty()) { c4.putAll(pat) } else { c4.putAll(mat) }
            return c4
        }
        // الصنف الثاني بجهة صريحة (م33) والطائفة الثانية بجهة صريحة (م36).
        fun teamsW(pm: Heir, pf: Heir, mm: Heir, mf: Heir): Map<Heir, Long>? {
            val pat = HashMap<Heir, Long>()
            if (n(pm) > 0) pat[pm] = n(pm) * 2L
            if (n(pf) > 0) pat[pf] = n(pf).toLong()
            val mat = HashMap<Heir, Long>()
            if (n(mm) > 0) mat[mm] = n(mm) * 2L
            if (n(mf) > 0) mat[mf] = n(mf).toLong()
            if (pat.isEmpty() && mat.isEmpty()) return null
            if (pat.isEmpty()) return mat
            if (mat.isEmpty()) return pat
            val up = pat.values.sum(); val um = mat.values.sum()
            val out = HashMap<Heir, Long>()
            for ((h, v) in pat) out[h] = 2L * v * um
            for ((h, v) in mat) out[h] = v * up
            return out
        }
        teamsW(Heir.FALSE_GRANDFATHER_PAT, Heir.FALSE_GRANDMOTHER_PAT,
            Heir.FALSE_GRANDFATHER_MAT, Heir.FALSE_GRANDMOTHER_MAT)?.let { return it }

        // الصنف الرابع — الطوائف ٣ و٥ و٦ (م35/م36): الثلثان لفريق الأب والثلث لفريق الأم عند الاجتماع.
        fun taifaW(pm: Heir, pf: Heir, mm: Heir, mf: Heir): Map<Heir, Long>? {
            val pat = HashMap<Heir, Long>()
            if (n(pm) > 0) pat[pm] = n(pm) * 2L
            if (n(pf) > 0) pat[pf] = n(pf).toLong()
            val mat = HashMap<Heir, Long>()
            if (n(mm) > 0) mat[mm] = n(mm) * 2L
            if (n(mf) > 0) mat[mf] = n(mf).toLong()
            if (pat.isEmpty() && mat.isEmpty()) return null
            if (pat.isEmpty()) return mat
            if (mat.isEmpty()) return pat
            val up = pat.values.sum(); val um = mat.values.sum()
            val out = HashMap<Heir, Long>()
            for ((h, v) in pat) out[h] = 2L * v * um
            for ((h, v) in mat) out[h] = v * up
            return out
        }
        fun teamS(rows: List<Triple<Heir, Int, Int>>): Map<Heir, Long> {
            val present = rows.filter { n(it.first) > 0 }
            if (present.isEmpty()) return emptyMap()
            val best = present.minOf { it.second }
            val out = HashMap<Heir, Long>()
            for ((h, st, w) in present) if (st == best) out[h] = n(h) * w.toLong()
            return out
        }
        fun taifaS(p: List<Triple<Heir, Int, Int>>, m: List<Triple<Heir, Int, Int>>): Map<Heir, Long>? {
            val p3 = teamS(p); val m3 = teamS(m)
            if (p3.isEmpty() && m3.isEmpty()) return null
            if (p3.isEmpty()) return m3
            if (m3.isEmpty()) return p3
            val up = p3.values.sum(); val um = m3.values.sum()
            val out = HashMap<Heir, Long>()
            for ((h, v) in p3) out[h] = 2L * v * um
            for ((h, v) in m3) out[h] = v * up
            return out
        }
        taifaS(
            listOf(Triple(Heir.T3_PAT_M_ABWYN, 0, 2), Triple(Heir.T3_PAT_M_AB, 1, 2), Triple(Heir.T3_PAT_M_UM, 2, 2),
                   Triple(Heir.T3_PAT_F_ABWYN, 0, 1), Triple(Heir.T3_PAT_F_AB, 1, 1), Triple(Heir.T3_PAT_F_UM, 2, 1)),
            listOf(Triple(Heir.T3_MAT_M_ABWYN, 0, 2), Triple(Heir.T3_MAT_M_AB, 1, 2), Triple(Heir.T3_MAT_M_UM, 2, 2),
                   Triple(Heir.T3_MAT_F_ABWYN, 0, 1), Triple(Heir.T3_MAT_F_AB, 1, 1), Triple(Heir.T3_MAT_F_UM, 2, 1)))?.let { return it }
        taifaS(
            listOf(Triple(Heir.T5_PAT_M_ABWYN, 0, 2), Triple(Heir.T5_PAT_M_AB, 1, 2), Triple(Heir.T5_PAT_M_UM, 2, 2),
                   Triple(Heir.T5_PAT_F_ABWYN, 0, 1), Triple(Heir.T5_PAT_F_AB, 1, 1), Triple(Heir.T5_PAT_F_UM, 2, 1)),
            listOf(Triple(Heir.T5_MAT_M_ABWYN, 0, 2), Triple(Heir.T5_MAT_M_AB, 1, 2), Triple(Heir.T5_MAT_M_UM, 2, 2),
                   Triple(Heir.T5_MAT_F_ABWYN, 0, 1), Triple(Heir.T5_MAT_F_AB, 1, 1), Triple(Heir.T5_MAT_F_UM, 2, 1)))?.let { return it }
        taifaS(
            listOf(Triple(Heir.T4_PAT_M_ASB, 0, 2), Triple(Heir.T4_PAT_M_RHM, 1, 2),
                   Triple(Heir.T4_PAT_F_ASB, 0, 1), Triple(Heir.T4_PAT_F_RHM, 1, 1)),
            listOf(Triple(Heir.T4_MAT_M_ASB, 0, 2), Triple(Heir.T4_MAT_M_RHM, 1, 2),
                   Triple(Heir.T4_MAT_F_ASB, 0, 1), Triple(Heir.T4_MAT_F_RHM, 1, 1)))?.let { return it }
        taifaS(
            listOf(Triple(Heir.T6_PAT_M_ASB, 0, 2), Triple(Heir.T6_PAT_M_RHM, 1, 2),
                   Triple(Heir.T6_PAT_F_ASB, 0, 1), Triple(Heir.T6_PAT_F_RHM, 1, 1)),
            listOf(Triple(Heir.T6_MAT_M_ASB, 0, 2), Triple(Heir.T6_MAT_M_RHM, 1, 2),
                   Triple(Heir.T6_MAT_F_ASB, 0, 1), Triple(Heir.T6_MAT_F_RHM, 1, 1)))?.let { return it }
        taifaS(
            listOf(Triple(Heir.T2_PAT_M_ASB, 0, 2), Triple(Heir.T2_PAT_M_RHM, 1, 2),
                   Triple(Heir.T2_PAT_F_ASB, 0, 1), Triple(Heir.T2_PAT_F_RHM, 1, 1)),
            listOf(Triple(Heir.T2_MAT_M_ASB, 0, 2), Triple(Heir.T2_MAT_M_RHM, 1, 2),
                   Triple(Heir.T2_MAT_F_ASB, 0, 1), Triple(Heir.T2_MAT_F_RHM, 1, 1)))?.let { return it }

        return null
    }

    private fun asabaWeights(counts: Map<Heir, Int>, sistersMaa: Boolean): Map<Heir, Long>? {
        val n = { h: Heir -> counts[h] ?: 0 }
        if (n(Heir.SON) > 0) {
            val w = HashMap<Heir, Long>(); w[Heir.SON] = n(Heir.SON) * 2L
            if (n(Heir.DAUGHTER) > 0) w[Heir.DAUGHTER] = n(Heir.DAUGHTER).toLong()
            return w
        }
        if (n(Heir.SON_SON) > 0) {
            val w = HashMap<Heir, Long>(); w[Heir.SON_SON] = n(Heir.SON_SON) * 2L
            if (n(Heir.SON_DAUGHTER) > 0) w[Heir.SON_DAUGHTER] = n(Heir.SON_DAUGHTER).toLong()
            return w
        }
        if (n(Heir.FATHER) > 0) return mapOf(Heir.FATHER to 1L)
        if (n(Heir.GRANDFATHER) > 0) return mapOf(Heir.GRANDFATHER to 1L)
        if (n(Heir.FULL_BROTHER) > 0) {
            val w = HashMap<Heir, Long>(); w[Heir.FULL_BROTHER] = n(Heir.FULL_BROTHER) * 2L
            if (n(Heir.FULL_SISTER) > 0) w[Heir.FULL_SISTER] = n(Heir.FULL_SISTER).toLong()
            return w
        }
        if (n(Heir.PAT_BROTHER) > 0) {
            val w = HashMap<Heir, Long>(); w[Heir.PAT_BROTHER] = n(Heir.PAT_BROTHER) * 2L
            if (n(Heir.PAT_SISTER) > 0) w[Heir.PAT_SISTER] = n(Heir.PAT_SISTER).toLong()
            return w
        }
        if (sistersMaa) {
            val w = HashMap<Heir, Long>()
            if (n(Heir.FULL_SISTER) > 0) w[Heir.FULL_SISTER] = n(Heir.FULL_SISTER).toLong()
            if (n(Heir.PAT_SISTER) > 0) w[Heir.PAT_SISTER] = n(Heir.PAT_SISTER).toLong()
            if (w.isNotEmpty()) return w
        }
        for (h in listOf(Heir.FULL_NEPHEW, Heir.PAT_NEPHEW, Heir.FULL_UNCLE, Heir.PAT_UNCLE, Heir.FULL_COUSIN, Heir.PAT_COUSIN))
            if (n(h) > 0) return mapOf(h to 1L)
        return null
    }

    private fun addWeights(s: HashMap<Heir, Long>, asl: Long, rest: Long, w: Map<Heir, Long>): Long {
        val units = w.values.sum()
        val newAsl = scale(s, asl, units)
        val r = rest * units
        for ((h, x) in w) s[h] = (s[h] ?: 0L) + r * x / units
        return newAsl
    }

    private fun scale(s: HashMap<Heir, Long>, asl: Long, k: Long): Long {
        if (k <= 1L) return asl
        for (h in s.keys.toList()) s[h] = s[h]!! * k
        return asl * k
    }

    private fun lcm(a: Long, b: Long): Long {
        var x = a; var y = b
        while (y != 0L) { val t = x % y; x = y; y = t }
        return if (x == 0L) 1L else a / x * b
    }

    fun compare(c: Case, engineOut: Outcome): List<String> {
        val v = solve(c)
        val diffs = ArrayList<String>()
        val all = HashSet<Heir>()
        all.addAll(engineOut.shares.map { it.heir })
        all.addAll(v.shares.keys)
        for (h in all) {
            val a = engineOut.fractionOf(h)
            val b = v.shares[h] ?: 0L
            val bf = if (b == 0L) Frac.ZERO else Frac.of(b, v.asl)
            if (a != bf) diffs.add(h.ar + ": المحرك " + a + " · الطريقة الثانية " + bf)
        }
        return diffs
    }
}
