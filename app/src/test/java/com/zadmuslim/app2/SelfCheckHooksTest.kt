package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * المحور ٢ — الخطّافات اللى `RepairPass` بيبني عليها: الإيقاف وقائمة «مش هيتصلح».
 *
 * `RepairPass` نفسه مش قابل للتست هنا (محتاج سياق أندرويد)، لكن **اللى بيتقاس فعلًا**
 * هو سلوك `SelfCheck.Hooks` — وهو اللي الإيقاف و`deadNames` متبنيتين عليه.
 * البيئة هنا بلا أصول مشحونة على القرص، فكل بصمة بتفشل وكل إصلاح بيفشل — وده بالظبط
 * اللى بيثبت إن `deadNames` شغالة وإن مفيش إصلاح وهمى.
 */
class SelfCheckHooksTest {

    @Test fun stopEndsAfterTheCurrentCycleNotBefore() {
        var done = 0
        // المستخدم داس إيقاف وهو فى الدورة الأولى: الدورة دى تخلص، واللى بعدها ما تبدأش.
        val hooks = SelfCheck.Hooks(onCycle = { done++ }, stop = { done >= 1 })
        SelfCheck.run(5, null, hooks)
        assertEquals("دورة واحدة اكتملت وبعدها وقف", 1, done)
    }

    @Test fun withoutStopEveryCycleRuns() {
        var done = 0
        SelfCheck.run(3, null, SelfCheck.Hooks(onCycle = { done++ }))
        assertEquals("٣ دورات زي ما اتطلب", 3, done)
    }

    @Test fun aDeadNameIsReportedOnceNotEveryCycle() {
        val issues = ArrayList<String>()
        SelfCheck.run(4, null, SelfCheck.Hooks(onIssue = { n, _ -> issues.add(n) }))
        assertTrue("فيه فشل اترصد", issues.isNotEmpty())
        assertEquals("كل اسم مرة واحدة بس مهما كانت الدورات", issues.distinct().size, issues.size)
    }

    @Test fun repairIsNeverClaimedWhenNothingCanBeRepaired() {
        val repaired = ArrayList<String>()
        SelfCheck.run(2, null, SelfCheck.Hooks(onRepair = { n, _ -> repaired.add(n) }))
        assertTrue("مفيش إصلاح وهمى بلا أصل على القرص", repaired.isEmpty())
    }
}
