/* © زاد المسلم · 2026 */
package com.zad.mawarith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة الطريقتين (قرار الوكيل 2026-12-21): كل حالة تُحسب مرتين بطريقتين مستقلتين —
 * المحرك (كسور، `MawarithEngine`) والطريقة اليدوية بأصل المسألة (`Verifier`، أعداد صحيحة،
 * لا تنادي المحرك ولا تستخدم `Frac` في حسابها). أي اختلاف = الحالة تتحوّل «تحتاج مراجعة»،
 * والحاسبة ما تتشحنش.
 *
 * الحالات الثلاث اللي بترجع «تحتاج مراجعة» بلا رقم لا تُقارن — ولا تتحول لرقم أبداً.
 */
class MawarithTwoMethodsTest {

    private val engine = MawarithEngine()

    @Test fun everyCaseAgreesOnBothMethods() {
        val cases = Cases.all() + CasesExtra.all()
        var agree = 0
        var skipped = 0
        val diffs = ArrayList<String>()
        for (c in cases) {
            val out = engine.solve(c)
            if (out.status == Status.NEEDS_REVIEW && out.shares.none { it.frac.isPositive() }) { skipped++; continue }
            val d = Verifier.compare(c, out)
            if (d.isEmpty()) agree++ else diffs.add(c.id + " (" + c.title + "): " + d.joinToString(" ; "))
        }
        assertTrue("اختلاف بين الطريقتين:\n" + diffs.joinToString("\n"), diffs.isEmpty())
        assertEquals("الحالات التي عدّت الطريقتين", 200, agree)
        assertEquals("حالات بلا رقم (تحتاج مراجعة)", 1, skipped)
    }

    /** كل حكم معروض يحمل مصدره وقناة الوصول، والقناة المنقولة معلّمة لا مخفية. */
    @Test fun everyRulingCarriesItsSourceAndChannel() {
        for (c in Cases.all() + CasesExtra.all()) {
            val out = engine.solve(c)
            for (s in out.shares) {
                if (s.basis == Basis.MAHRUM) continue
                assertTrue(c.id + ": حكم بلا مصدر — " + s.heir.ar, s.refs.isNotEmpty())
                for (code in s.refs) assertTrue(c.id + ": رمز مصدر غير مسجل — " + code, Sources.get(code) != null)
            }
            for (l in Layers.forOutcome(out)) {
                assertTrue(c.id + ": طبقة بلا قناة وصول — " + l.title, l.via.isNotBlank())
            }
        }
    }

    /** المصادر المنقولة عن ناقل تُعلَّم كما هي، ولا تُقدَّم كنص أولي. */
    @Test fun narratedSourcesAreLabelled() {
        val secondary = Sources.all().filter { it.verified == Verified.SECONDARY }
        assertTrue("لازم يكون فيه مصادر منقولة معلَّمة", secondary.isNotEmpty())
        for (s in secondary) {
            assertEquals("منقول عن ناقل يذكر تخريجه", Sources.via(s))
        }
        for (s in Sources.all().filter { it.verified == Verified.PRIMARY }) {
            assertEquals("من نصه المنشور", Sources.via(s))
        }
    }
}
