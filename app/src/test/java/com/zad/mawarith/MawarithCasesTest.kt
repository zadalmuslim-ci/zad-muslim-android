/* © زاد المسلم · 2026 */
package com.zad.mawarith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الـ٤٣ حالة المرجعية **جوه الشجرة** (مش في kotlinc بره): نفس فحوص مشغّل `Main` بالحرف،
 * عشان الرقم اللي بيتقال في التقرير يكون مقيسًا في CI.
 *
 * كل فحص هنا مستقل: النصيب المتوقع لكل وارث · حالة المسألة · الخلاف القانون/الحنفي ·
 * مجموع الأنصباء = ١ · **كل حكم بمصدره** · كل رمز مصدر مستعمل مسجّل في السجل.
 */
class MawarithCasesTest {

    private val engine = MawarithEngine()

    @Test fun everyCaseMatchesItsExpectedShares() {
        val cases = Cases.all()
        assertEquals("عدد الحالات المرجعية", 43, cases.size)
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

    @Test fun everyRulingCarriesItsSource() {
        val cases = Cases.all()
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
        }
        for (code in used) if (Sources.get(code) == null) unsourced.add("رمز مصدر غير مسجل: " + code)
        assertTrue("أحكام بلا مصدر:\n" + unsourced.joinToString("\n"), unsourced.isEmpty())
        assertTrue("مفيش أحكام اتقاست", rulings > 100)
    }

    @Test fun theSourceRegistryIsFiftyFourTexts() {
        val all = Sources.all()
        assertEquals("إجمالي المصادر", 54, all.size)
        assertEquals("آيات", 5, Sources.countByKind(SrcKind.AYAH))
        assertEquals("أحاديث", 5, Sources.countByKind(SrcKind.HADITH))
        assertEquals("مواد القانون ٧٧/١٩٤٣", 33, Sources.countByKind(SrcKind.ARTICLE))
        assertEquals("نصوص حنفية (السراجية)", 11, Sources.countByKind(SrcKind.HANAFI))
        assertTrue("مصدر بلا عنوان أو بلا نص", all.all { it.title.isNotBlank() && it.text.isNotBlank() })
    }

    /** فحص دخان للعقد: كل حالة تمر على `b20` و`b8`، وكل صف شايل طبقاته، وكل عقدة لها سببها. */
    @Test fun everyCasePassesThroughBothScreenContracts() {
        val errors = ArrayList<String>()
        for (c in Cases.all()) {
            val out = engine.solve(c)
            val b20 = MawarithScreens.b20(out)
            val b8 = MawarithScreens.b8(out)
            if (b20.rows.size != out.shares.size) errors.add(c.id + ": عدد صفوف الحاسبة ≠ الأنصباء")
            for (r in b20.rows) if (r.layers.isEmpty()) errors.add(c.id + ": صف بلا طبقات — " + r.heirName)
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

    @Test fun reviewCasesDoNotInventANumber() {
        val cases = Cases.all().filter { it.expectStatus == Status.NEEDS_REVIEW }
        assertTrue("الحالات اللي محتاجة مراجعة", cases.isNotEmpty())
        for (c in cases) {
            val out = engine.solve(c)
            assertEquals("حالة مفروض تفضل «تحتاج مراجعة»", Status.NEEDS_REVIEW, out.status)
            assertTrue("حالة «تحتاج مراجعة» بلا سبب مكتوب: " + c.id, out.reason.isNotBlank())
            // قاعدة العرض: «تحتاج مراجعة» ما بتعرضش رقمًا. المقيس على C41: بيطلع صف واحد للابن
            // بكسر صفر وأساس MAHRUM (محروم) — صف بيقول السبب، مش نصيب. فالممنوع هو كسر موجب.
            assertTrue("حالة «تحتاج مراجعة» طلعت نصيبًا موجبًا: " + c.id,
                out.shares.none { it.frac.isPositive() })
        }
    }
}
