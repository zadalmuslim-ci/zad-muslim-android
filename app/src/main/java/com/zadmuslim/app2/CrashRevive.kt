/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * الإنعاش التلقائي بعد وقوع — 2026-12-12.
 *
 * **المسار اللي التطبيق بيعرف بيه إنه وقع موجود أصلًا** ([SelfHeal.install] بيحط
 * `Thread.setDefaultUncaughtExceptionHandler` وبيكتب أثر على القرص، و[SelfHeal.boot] بيقراه في الإقلاع
 * اللي بعده)، وبيغطي أي خيط: الخيط الرئيسي والكوروتينات وCompose كلهم بيموتوا في نفس المعالج،
 * وأي وقوع بيقفل العملية بيسيب الأثر.
 *
 * **اللي كان ناقص:** بعد ما الإقلاع يلاقي الأثر، مفيش حاجة بتعمل إنعاش. الإصلاح العميق
 * ([DataStore.deepRepair]) بيعيد البصمة، لكن خطوات الإنعاش السبعة (المحتوى · المشتق · المواقيت ·
 * الإعدادات · الكاش · ملفات المستخدم · الواجهة) مكانتش بتشتغل غير لما المستخدم يفتح شاشة الإصلاح ويدوس.
 *
 * **ما بينفّذش جوّه معالج الاستثناء:** العملية ساعتها ميتة وحالتها مش معروفة. بيتنفّذ في الإقلاع
 * اللي بعده، بعد ما المحتوى يبقى جاهز، من غير أي حاجة من المستخدم.
 */
object CrashRevive {

    /** آخر إنعاش تلقائي في نفس تشغيل التطبيق. `null` = ما اشتغلش. */
    @Volatile var last: Revive.Report? = null
        private set

    /**
     * قرار «الإقلاع اللي فات ما قفلش نضيف». **مصدر واحد:** [DataStore.deepPassNeeded] نفسه —
     * الدالة دي بتعدّي عليه، مش بتعيد كتابته، عشان مسارين ما يختلفوش يوم.
     */
    fun shouldReviveAfter(crashSeen: String?, abandoned: Int): Boolean =
        DataStore.deepPassNeeded(crashSeen != null, abandoned)

    /** سطر للمستخدم: اشتغل ولا لأ، ونتيجته. الأرقام من التقرير نفسه، مش من تقدير. */
    fun lastLine(): String? = last?.let { r ->
        val okN = r.steps.count { it.ok }
        "إنعاش تلقائي بعد وقوع: نجحت " + okN + " من " + r.steps.size + " خطوة · " + r.ms + " مللي"
    }

    /**
     * بينفّذ الإنعاش. [reload] بيتسيب `null` من مسار الإقلاع بقصد: المحتوى اتحمّل خلاص في نفس التشغيل،
     * وخطوة «المحتوى» بتتحقق من الحالة القايمة — إعادة تحميل من جوّه التحميل كانت هتلف على نفسها.
     */
    fun run(ctx: Context, reload: (() -> Boolean)? = null): Revive.Report? =
        Guard.safe("crash-revive", null) {
            val r = Revive.run(
                ctx = ctx,
                onProgress = null,
                reload = reload,
                userData = RepairUi.userStateFiles(ctx),
            )
            last = r
            ErrLog.log(
                "REVIVE",
                "REVIVE_AUTO ok=" + r.steps.count { it.ok } + "/" + r.steps.size + " ms=" + r.ms,
            )
            r
        }
}
