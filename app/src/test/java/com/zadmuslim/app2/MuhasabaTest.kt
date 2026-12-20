/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.deeds.Deed
import com.zadmuslim.app2.deeds.DeedLog
import com.zadmuslim.app2.muhasaba.MuhasabaBank
import com.zadmuslim.app2.muhasaba.MuhasabaCodec
import com.zadmuslim.app2.muhasaba.MuhasabaDeeds
import com.zadmuslim.app2.muhasaba.MuhasabaLog
import com.zadmuslim.app2.muhasaba.MuhasabaScale
import com.zadmuslim.app2.muhasaba.MuhasabaView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * محاسبة النفس — المنطق كله مقيس على الـJVM بلا أندرويد.
 *
 * اللي بيتقاس هنا هو اللي الشاشة بتقراه فعلًا: خطة اليوم، والدرجة، والسلسلة، والمعدل، والترميز،
 * والربط بخزنة الأعمال، ووقت التذكير. مفيش رقم مكتوب بالإيد في الشاشة عشان يتعارض مع الأرقام دي.
 */
class MuhasabaTest {

    /** سلوك الشاشة: الإجابة بتتسجّل، الدرجة بتتحسب، وصفحة المراجعة بتعدّد اللي فات. */
    @Test fun muhasabaAnswersScoreAndReviewListMissed() {
        val day = 20_090
        val plan = MuhasabaBank.plan(day)
        var log = MuhasabaLog()
        log = log.put(day, plan[0].id, 3).put(day, plan[1].id, 1)
        assertEquals(2, log.answered(day)) // design: behavior
        assertEquals(Math.round(100.0 * 4 / (plan.size * 3)).toInt(), log.score(day))
        val missed = MuhasabaView.missed(log, DeedLog(), day).map { it.id }
        assertTrue(missed.contains(plan[1].id))       // «بعضه» مش كمال
        assertFalse(missed.contains(plan[0].id))
        assertEquals(plan.size - 2, missed.size)      // الباقي كله ما اتسألش
        assertFalse(MuhasabaView.complete(log, DeedLog(), day))
    }

    @Test fun plan_hasCorePlusTwoRotating() {
        val plan = MuhasabaBank.plan(20_000)
        assertEquals(MuhasabaBank.CORE.size + MuhasabaBank.ROTATING_PER_DAY, plan.size)
        // الثمانية الثابتة موجودة بنفس الترتيب في كل يوم.
        assertEquals(MuhasabaBank.CORE.map { it.id }, plan.take(MuhasabaBank.CORE.size).map { it.id })
        // مفيش تكرار داخل اليوم.
        assertEquals(plan.size, plan.map { it.id }.toSet().size)
    }

    @Test fun plan_isDeterministic_andRotatesAcrossDays() {
        assertEquals(MuhasabaBank.plan(19_000).map { it.id }, MuhasabaBank.plan(19_000).map { it.id })
        val a = MuhasabaBank.plan(19_000).drop(MuhasabaBank.CORE.size).map { it.id }
        val b = MuhasabaBank.plan(19_001).drop(MuhasabaBank.CORE.size).map { it.id }
        assertNotEquals("الأسئلة المتغيّرة لازم تتغيّر من يوم ليوم", a, b)
    }

    @Test fun plan_coversTheWholeRotatingBankInOneCycle() {
        val seen = HashSet<String>()
        val days = MuhasabaBank.ROTATING.size / MuhasabaBank.ROTATING_PER_DAY
        for (i in 0 until days) seen.addAll(MuhasabaBank.plan(30_000 + i).drop(MuhasabaBank.CORE.size).map { it.id })
        assertEquals("كل سؤال في البنك لازم يتسأل مرة على الأقل في الدورة", MuhasabaBank.ROTATING.size, seen.size)
    }

    @Test fun plan_negativeDaysStillWork() {
        // تواريخ قبل ١٩٧٠ موجودة في السجل النظري، والـmod لازم يفضل موجب.
        val plan = MuhasabaBank.plan(-5)
        assertEquals(MuhasabaBank.CORE.size + MuhasabaBank.ROTATING_PER_DAY, plan.size)
        assertEquals(plan.size, plan.map { it.id }.toSet().size)
    }

    @Test fun scale_percent() {
        assertEquals(-1, MuhasabaScale.percent(emptyList())) // design: behavior
        assertEquals(0, MuhasabaScale.percent(listOf(0))) // design: behavior
        assertEquals(100, MuhasabaScale.percent(listOf(3, 3, 3))) // design: behavior
        assertEquals(50, MuhasabaScale.percent(listOf(3, 0))) // design: behavior
        // قيمة برّه السلّم بتتقصّ، مش بترمي استثناء.
        assertEquals(100, MuhasabaScale.percent(listOf(9))) // design: behavior
        assertFalse(MuhasabaScale.valid(4))
        assertFalse(MuhasabaScale.valid(-1))
        assertTrue(MuhasabaScale.valid(3))
    }

    @Test fun log_putEraseClear() {
        val day = 20_001
        var log = MuhasabaLog()
        assertEquals(-1, log.score(day)) // design: behavior
        log = log.put(day, "wird", 3)
        assertEquals(3, log.value(day, "wird")) // design: behavior
        assertEquals(1, log.answered(day)) // design: behavior
        log = log.put(day, "wird", 9)      // قيمة غير صالحة: مفيش تغيير
        assertEquals(3, log.value(day, "wird")) // design: behavior
        log = log.erase(day, "wird")
        assertEquals(-1, log.value(day, "wird")) // design: behavior
        assertEquals(0, log.recordedDays)  // اليوم اللي فضى بيتشال بالكامل // design: behavior
        log = log.put(day, "sidq", 2).put(day, "lisan", 1)
        assertEquals("يوم واحد فيه إجابتين = يوم واحد مسجَّل", 1, log.recordedDays) // design: behavior
        assertEquals(2, log.answered(day)) // design: behavior
        assertEquals(0, log.clear(day).recordedDays) // design: behavior
    }

    @Test fun scoreAndComplete() {
        val day = 20_010
        val plan = MuhasabaBank.plan(day)
        var log = MuhasabaLog()
        for (q in plan) log = log.put(day, q.id, 3)
        assertTrue(log.complete(day))
        assertEquals(100, log.score(day)) // design: behavior
        log = log.put(day, plan.first().id, 0)
        // درجة واحدة صفر والباقي كامل ⇒ النسبة = (n−1)/n من ١٠٠ بالتقريب.
        val expected = Math.round(100.0 * (plan.size - 1) / plan.size).toInt()
        assertEquals(expected, log.score(day))
        // «مكتمل» = الخطة اتسألت كلها، مش إن كل الدرجات كاملة. الدرجة الناقصة بتظهر في «اللي فات».
        assertTrue(log.complete(day))
        assertTrue(log.missed(day).any { it.id == plan.first().id })
        assertTrue(log.missed(day).size == 1)
    }

    @Test fun streak_countsConsecutiveCompleteDays() {
        var log = MuhasabaLog()
        val today = 20_020
        for (d in listOf(today, today - 1, today - 2)) for (q in MuhasabaBank.plan(d)) log = log.put(d, q.id, 3)
        assertEquals(3, log.streak(today)) // design: behavior
        assertEquals(3, log.bestStreak()) // design: behavior
        // يوم ناقص في النص بيقطع السلسلة.
        log = log.clear(today - 1)
        assertEquals(1, log.streak(today)) // design: behavior
        assertEquals(1, log.bestStreak()) // design: behavior
    }

    @Test fun streak_todayIncompleteDoesNotBreakIt() {
        var log = MuhasabaLog()
        val today = 20_030
        for (d in listOf(today - 1, today - 2)) for (q in MuhasabaBank.plan(d)) log = log.put(d, q.id, 3)
        // النهارده لسه ما بدأش — السلسلة بتفضل ٢ مش صفر.
        assertEquals(2, log.streak(today)) // design: behavior
    }

    @Test fun weekAverage_onlyCountsDaysWithAnswers() {
        var log = MuhasabaLog()
        val today = 20_040
        val plan = MuhasabaBank.plan(today)
        for (q in plan) log = log.put(today, q.id, 3)
        assertEquals(100, log.weekAverage(today)) // design: behavior
        assertEquals(1, log.weekDays(today)) // design: behavior
        assertEquals(-1, MuhasabaLog().weekAverage(today)) // design: behavior
        assertEquals(14, log.trend(today).size) // design: behavior
        assertEquals(7, log.trend(today, 7).size) // design: behavior
        assertEquals(100, log.trend(today).last()) // design: behavior
        assertEquals(-1, log.trend(today).first()) // design: behavior
    }

    @Test fun codec_roundTrip_andRejectsGarbage() {
        val log = MuhasabaLog()
            .put(20_050, "wird", 3).put(20_050, "sidq", 1)
            .put(20_051, "nazar", 2)
        val text = MuhasabaCodec.encode(log)
        assertEquals("v1;20050=sidq:1,wird:3;20051=nazar:2", text)
        val back = MuhasabaCodec.decode(text)
        assertNotNull(back)
        assertEquals(text, MuhasabaCodec.encode(back!!))
        assertNull(MuhasabaCodec.decode(null))
        assertNull(MuhasabaCodec.decode(""))
        assertNull(MuhasabaCodec.decode("v2;1=wird:3"))
        assertNull(MuhasabaCodec.decode("v1;1=wird:9"))
        assertNull(MuhasabaCodec.decode("v1;x=wird:3"))
        assertNull(MuhasabaCodec.decode("v1;1=wird"))
        assertNull(MuhasabaCodec.decode("v1;1=w ird:3"))
        assertEquals(0, MuhasabaCodec.decode("v1;")!!.recordedDays) // design: behavior
    }

    @Test fun merge_isUnion_andNeverDeletes() {
        val a = MuhasabaLog().put(20_060, "wird", 1)
        val b = MuhasabaLog().put(20_060, "wird", 3).put(20_061, "sidq", 2)
        val m = a.mergedWith(b)
        assertEquals(3, m.value(20_060, "wird"))   // الأعلى بيفوز // design: behavior
        assertEquals(2, m.value(20_061, "sidq")) // design: behavior
        assertEquals(2, m.recordedDays) // design: behavior
        // التكرار بنفس النتيجة.
        assertEquals(MuhasabaCodec.encode(m), MuhasabaCodec.encode(m.mergedWith(b)))
    }

    @Test fun deedsLink_prefillReadsVault_andWritesOnlyUpwards() {
        val day = 20_070
        val deeds = DeedLog().set(day, Deed.WIRD, true)
        val prefill = MuhasabaDeeds.prefill(deeds, day)
        assertEquals(MuhasabaScale.TOP, prefill["wird"])
        assertNull(prefill["salah"])   // الصلاة مش عمل في خزنة الأعمال

        // درجة عالية في المحاسبة بتتكتب في الخزنة.
        val log = MuhasabaLog().put(day, "siyam", 3).put(day, "sadaqa", 2)
        val merged = MuhasabaDeeds.toDeeds(log, deeds)
        assertTrue(merged.has(day, Deed.SAWM))
        assertTrue(merged.has(day, Deed.SADAQA))
        assertTrue("العمل القديم ما اتشالش", merged.has(day, Deed.WIRD))

        // درجة منخفضة ما بتشيلش عملًا مسجَّلًا.
        val low = MuhasabaLog().put(day, "wird", 0)
        assertTrue(MuhasabaDeeds.toDeeds(low, deeds).has(day, Deed.WIRD))
        assertFalse(MuhasabaDeeds.wouldChange(low, deeds))
        assertTrue(MuhasabaDeeds.wouldChange(log, deeds))
    }

    @Test fun view_effectiveUsesVaultButUserAnswerWins() {
        val day = 20_080
        val deeds = DeedLog().set(day, Deed.WIRD, true)
        var log = MuhasabaLog()
        assertEquals(100, MuhasabaView.score(log, deeds, day))  // سؤال واحد مربوط، وجوابه من الخزنة // design: behavior
        assertFalse(MuhasabaView.complete(log, deeds, day))
        // إجابة المستخدم بتغلب الخزنة.
        log = log.put(day, "wird", 0)
        assertEquals(0, MuhasabaView.score(log, deeds, day)) // design: behavior
        assertTrue(MuhasabaView.missed(log, deeds, day).any { it.id == "wird" })
    }

    /** التذكير مسجَّل في نظام التذكيرات الواحد: وقت واحد في اليوم، وموجود في جدول الأوقات. */
    @Test fun reminder_isRegisteredInTheOneReminderSystem() {
        assertTrue(Reminders.TIMES.containsKey(Reminders.MUHASABA))
        assertEquals(1, Reminders.TIMES[Reminders.MUHASABA]!!.size) // design: behavior
        val hm = Reminders.TIMES[Reminders.MUHASABA]!!.first()
        assertEquals(21, hm[0]) // design: behavior
        assertEquals(0, hm[1]) // design: behavior
    }

    @Test fun reminder_nextAtIsOneQuietSlotPerDay() {
        val zone = TimeZone.getTimeZone("Africa/Cairo")
        val cal = java.util.Calendar.getInstance(zone)
        cal.set(2026, java.util.Calendar.DECEMBER, 13, 8, 0, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val morning = cal.timeInMillis
        val at = Reminders.nextAt(21, 0, morning, zone)
        val c2 = java.util.Calendar.getInstance(zone).apply { timeInMillis = at }
        assertEquals(21, c2.get(java.util.Calendar.HOUR_OF_DAY)) // design: behavior
        assertEquals(0, c2.get(java.util.Calendar.MINUTE)) // design: behavior
        assertEquals(13, c2.get(java.util.Calendar.DAY_OF_MONTH)) // design: behavior
        // لو الوقت عدّى الموعد، المنبّه بيروح لبكرة — مش بيترمي في الماضي.
        val evening = at + 60_000
        val next = Reminders.nextAt(21, 0, evening, zone)
        assertEquals(at + 24L * 60 * 60 * 1000, next)
    }
}
