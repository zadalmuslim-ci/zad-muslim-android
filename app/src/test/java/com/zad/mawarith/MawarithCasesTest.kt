/* © زاد المسلم · 2026 */
package com.zad.mawarith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حالات المرجع **جوه الشجرة** (مش في kotlinc بره): نفس فحوص مشغّل `Main` بالحرف،
 * عشان الرقم اللي بيتقال في التقرير يكون مقيسًا في CI.
 *
 * كل فحص هنا مستقل: النصيب المتوقع لكل وارث · حالة المسألة · الخلاف القانون/الحنفي ·
 * مجموع الأنصباء = ١ · **كل حكم بمصدره** · كل رمز مصدر مستعمل مسجّل في السجل ·
 * تصحيح المسألة صحيح (سهام صحيحة) · الوصية الواجبة في حدود الثلث · المناسخات مجموعها ١ ·
 * الغرقى لا يورث بعضهم من بعض.
 */
class MawarithCasesTest {

    private val engine = MawarithEngine()

    private fun allCases(): List<Case> = Cases.all() + CasesExtra.all()

    @Test fun thereAreAtLeastFiftyReferenceCases() {
        val n = allCases().size + WasiyyaCases.all().size + MunasakhatCases.all().size + GharqaCases.all().size
        assertTrue("عدد المسائل المرجعية لازم ٥٠ على الأقل، والموجود " + n, n >= 50)
        assertEquals("عدد حالات المحرك الأساسية", 201, allCases().size)
    }

    @Test fun everyCaseMatchesItsExpectedShares() {
        val cases = allCases()
        val failures = ArrayList<String>()
        for (c in cases) {
            val out = engine.solve(c)
            if (c.expectStatus != out.status) {
                failures.add(c.id + ": الحالة متوقعة " + c.expectStatus + " وجاءت " + out.status + " (" + out.reason + ")")
            }
            if (c.expectDivergence != out.divergences.isNotEmpty()) {
                failures.add(c.id + ": الخلاف متوقع " + c.expectDivergence + " وجاء " + out.divergences.size)
            }
            for (h in c.heirs.keys) {
                val exp = c.expected[h]?.let { Frac.parse(it) } ?: Frac.ZERO
                val act = out.fractionOf(h)
                if (exp != act) failures.add(c.id + ": " + h.ar + " متوقع " + exp + " وجاء " + act)
            }
            for ((h, v) in c.expected) {
                if (h == Heir.KHANTHA || h == Heir.UNBORN) continue
                if (!c.heirs.containsKey(h)) failures.add(c.id + ": " + h.ar + " متوقع " + v + " ومش في الحالة")
            }
            if (out.status == Status.OK && out.total() != Frac.ONE) {
                failures.add(c.id + ": المجموع " + out.total() + " ≠ ١")
            }
        }
        assertTrue("حالات ما عدّتش:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun everyCaseCarriesItsOwnAnswerSource() {
        // كل حالة لازم تكون معلَّمة: إما حل منشور في المصدر (PUBLISHED) وإما مستخرجة من نص المادة (DERIVED).
        val bad = allCases().filter { !it.source.startsWith("PUBLISHED") && !it.source.startsWith("DERIVED") }
        assertTrue("حالات بلا تمييز مصدر الحل: " + bad.joinToString { it.id }, bad.isEmpty())
    }

    @Test fun everyRulingCarriesItsSource() {
        val cases = allCases()
        val unsourced = ArrayList<String>()
        val used = HashSet<String>()
        var rulings = 0
        for (c in cases) {
            val out = engine.solve(c)
            for (s in out.shares) {
                if (s.basis == Basis.MAHRUM) continue
                rulings++
                if (s.refs.isEmpty()) unsourced.add(c.id + ": حكم بلا مصدر — " + s.heir.ar)
                used.addAll(s.refs)
            }
            used.addAll(c.refs)
            for (h in out.hajbNuqsan) {
                if (h.refs.isEmpty()) unsourced.add(c.id + ": حجب نقصان بلا مصدر — " + h.heir.ar)
                used.addAll(h.refs)
            }
        }
        for (code in used) if (Sources.get(code) == null) unsourced.add("رمز مصدر غير مسجل: " + code)
        assertTrue("أحكام بلا مصدر:\n" + unsourced.joinToString("\n"), unsourced.isEmpty())
        assertTrue("مفيش أحكام اتقاست", rulings > 100)
    }

    @Test fun theSourceRegistryIsSeventyOneTexts() {
        val all = Sources.all()
        assertEquals("إجمالي المصادر", 73, all.size)
        assertEquals("آيات", 5, Sources.countByKind(SrcKind.AYAH))
        assertEquals("أحاديث", 5, Sources.countByKind(SrcKind.HADITH))
        assertEquals("مواد القانون", 47, Sources.countByKind(SrcKind.ARTICLE))
        assertEquals("نصوص حنفية (السراجية والرحبية والشنشورية)", 16, Sources.countByKind(SrcKind.HANAFI))
        assertTrue("مصدر بلا عنوان أو بلا نص", all.all { it.title.isNotBlank() && it.text.isNotBlank() })
    }

    @Test fun everyTashihIsExact() {
        val failures = ArrayList<String>()
        for (c in allCases()) {
            val o = engine.solve(c)
            if (o.status != Status.OK) continue
            val t = o.tashih
            var sum = 0L
            for (s in o.shares) {
                if (s.frac.isZero()) continue
                val units = o.tashih.perHeadUnits[s.heir] ?: -1L
                if (units < 0) { failures.add(c.id + ": " + s.heir.ar + " بلا سهام بعد التصحيح"); continue }
                sum += units * s.count
                // النصيب = السهام × عدد الرؤوس ÷ أصل المسألة المصحح
                val back = Frac.of(units * s.count, t.total)
                if (back != s.frac) failures.add(c.id + ": " + s.heir.ar + " " + back + " ≠ " + s.frac)
            }
            if (sum != t.total) failures.add(c.id + ": مجموع السهام " + sum + " ≠ أصل المسألة المصحح " + t.total)
        }
        assertTrue("تصحيح غير مضبوط:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun wasiyyaWajibaCases() {
        val failures = ArrayList<String>()
        for (wc in WasiyyaCases.all()) {
            val r = Wasiyya.solve(wc.base, wc.branches)
            if (r.wajibaTotal != Frac.parse(wc.expectTotal))
                failures.add(wc.id + ": مجموع الوصية " + r.wajibaTotal + " ≠ " + wc.expectTotal)
            if (r.cappedToThird != wc.expectCapped)
                failures.add(wc.id + ": الحد بالثلث " + r.cappedToThird + " ≠ " + wc.expectCapped)
            if (r.wajibaTotal > Frac.of(1, 3)) failures.add(wc.id + ": الوصية زادت على الثلث")
            for ((k, v) in wc.expectPerChild) {
                val got = r.branches[k.first].perChild[k.second] ?: Frac.ZERO
                if (got != Frac.parse(v)) failures.add(wc.id + ": فرع " + k.first + " " + k.second.ar + " " + got + " ≠ " + v)
            }
            // التركة كلها = أنصباء الورثة بعد الوصية + الوصية
            var sum = r.wajibaTotal
            for (v in r.heirsAfter.values) sum += v
            if (r.wajibaTotal.isPositive() && sum != Frac.ONE) failures.add(wc.id + ": المجموع " + sum + " ≠ ١")
        }
        assertTrue("الوصية الواجبة:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun munasakhatCases() {
        val failures = ArrayList<String>()
        for (mc in MunasakhatCases.all()) {
            val r = Munasakhat.solve(mc.stages, mc.dead)
            if (r.status != Status.OK) failures.add(mc.id + ": " + r.reason)
            if (r.total() != Frac.ONE) failures.add(mc.id + ": المجموع " + r.total() + " ≠ ١")
            for ((h, v) in mc.expect) {
                val got = r.finalShares[h] ?: Frac.ZERO
                if (got != Frac.parse(v)) failures.add(mc.id + ": " + h.ar + " " + got + " ≠ " + v)
            }
        }
        assertTrue("المناسخات:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun gharqaCases() {
        val failures = ArrayList<String>()
        for (gc in GharqaCases.all()) {
            val rs = Gharqa.solve(gc.people, gc.deadAmong)
            for (r in rs) {
                val exp = gc.expect[r.id] ?: emptyMap()
                for ((h, v) in exp) {
                    val got = r.outcome.fractionOf(h)
                    if (got != Frac.parse(v)) failures.add(gc.id + "/" + r.id + ": " + h.ar + " " + got + " ≠ " + v)
                }
                // من مات معه في الحادث لا يرث منه
                for (h in r.removed) {
                    if (r.outcome.shares.any { it.heir == h && it.frac.isPositive() })
                        failures.add(gc.id + "/" + r.id + ": " + h.ar + " مات معه وورث منه")
                }
            }
        }
        assertTrue("الغرقى:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** فحص دخان للعقد: كل حالة تمر على `b20` و`b8`، وكل صف شايل طبقاته، وكل عقدة لها سببها. */
    @Test fun everyCasePassesThroughBothScreenContracts() {
        val errors = ArrayList<String>()
        for (c in allCases()) {
            val out = engine.solve(c)
            val b20 = MawarithScreens.b20(out)
            val b8 = MawarithScreens.b8(out)
            if (b20.rows.size != out.shares.size) errors.add(c.id + ": عدد صفوف الحاسبة ≠ الأنصباء")
            for (r in b20.rows) if (r.layers.isEmpty()) errors.add(c.id + ": صف بلا طبقات — " + r.heirName)
            if (b20.tashihText.isBlank()) errors.add(c.id + ": بلا نص تصحيح")
            for (n in b8.nodes) {
                if (n.group.isBlank()) errors.add(c.id + ": عقدة بلا مجموعة — " + n.label)
                if (n.state == MawarithScreens.NodeState.MAHJOOB && n.detail.isBlank()) errors.add(c.id + ": عقدة محجوبة بلا سبب")
            }
            if (out.status == Status.NEEDS_REVIEW && out.shares.any { it.frac.isPositive() }) {
                errors.add(c.id + ": تحتاج مراجعة ومعها أرقام")
            }
        }
        assertTrue("أخطاء عقد الربط:\n" + errors.joinToString("\n"), errors.isEmpty())
    }

    /**
     * مجموعة الانحدار لتمييز القوة: المسائل اللي اتغيّرت نتيجتها (أو ثبتت) بعد إصلاح القوة.
     * أي تغيير في المحرك يكسرها لازم يبان هنا فورًا — مش يتدفن في بوابة عامة.
     */
    @Test fun strengthRegressionSetIsIntact() {
        val ids = listOf("C56", "C71", "C72", "C73", "C76", "C78", "C79")
        for (id in ids) {
            val c = allCases().first { it.id == id }
            val out = engine.solve(c)
            assertEquals("انحدار القوة — حالة " + id, Status.OK, out.status)
            for ((h, exp) in c.expected) {
                assertEquals("انحدار القوة — " + id + " / " + h.ar, exp, out.fractionOf(h).toString())
            }
            assertEquals("انحدار القوة — مجموع " + id, Frac.ONE, out.total())
        }
    }

    @Test fun everyRowCarriesItsGenerationColumn() {
        // خانة «جيل»: كل وارث لازم يطلع بجهته ودرجته، والدرجة مبنية على م٣٢–م٣٤.
        for (c in allCases()) {
            val st = MawarithScreens.b20(engine.solve(c))
            for (r in st.rows) assertTrue("خانة «جيل» فاضية: " + c.id + " / " + r.heirName, r.generationText.isNotBlank())
        }
        assertEquals("فرع · درجة ١", MawarithScreens.generationOf(Heir.SON))
        assertEquals("فرع · درجة ٢", MawarithScreens.generationOf(Heir.SON_SON))
        assertEquals("أصل · درجة ١", MawarithScreens.generationOf(Heir.MOTHER))
        assertEquals("أصل · درجة ٢", MawarithScreens.generationOf(Heir.GRANDMOTHER_PAT))
        assertEquals("حاشية · درجة ١", MawarithScreens.generationOf(Heir.FULL_BROTHER))
        assertEquals("حاشية · درجة ٢", MawarithScreens.generationOf(Heir.FULL_UNCLE))
        assertEquals("حاشية · درجة ٣", MawarithScreens.generationOf(Heir.FULL_COUSIN))
        assertEquals("أرحام · الصنف ٤ · طائفة ٤", MawarithScreens.generationOf(Heir.T4_PAT_M_ASB))
        assertEquals("الزوجية — لا درجة", MawarithScreens.generationOf(Heir.WIFE))
    }

    @Test fun reviewCasesDoNotInventANumber() {
        val cases = allCases().filter { it.expectStatus == Status.NEEDS_REVIEW }
        assertTrue("الحالات اللي محتاجة مراجعة", cases.isNotEmpty())
        for (c in cases) {
            val out = engine.solve(c)
            assertEquals("حالة مفروض تفضل «تحتاج مراجعة»", Status.NEEDS_REVIEW, out.status)
            assertTrue("حالة «تحتاج مراجعة» بلا سبب مكتوب: " + c.id, out.reason.isNotBlank())
            assertTrue("حالة «تحتاج مراجعة» طلعت نصيبًا موجبًا: " + c.id,
                out.shares.none { it.frac.isPositive() })
            // قاعدة العرض: المستخدم يشوف سطرًا واضحًا، لا رسالة خطأ ولا رقمًا.
            val line = MawarithScreens.b20(out).statusLine
            assertTrue("سطر الحالة فاضي: " + c.id, line.isNotBlank())
            assertTrue("سطر الحالة لازم يكون «راجع عالم» أو سطر الخزينة: " + c.id,
                line == REVIEW_LINE || line.contains("الخزانة العامة"))
        }
        // «لا وارث» ليست خلافًا: م4 تحسمها ⇒ سطر الخزينة، مش سطر الخلاف.
        val noHeir = allCases().first { it.id == "C39" }
        assertTrue("«لا وارث» لازم تتعرض بسطر الخزينة (م4)",
            MawarithScreens.b20(engine.solve(noHeir)).statusLine.contains("الخزانة العامة"))
    }
}
