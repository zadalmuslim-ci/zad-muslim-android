/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * إعادة التسليح بعد الريستارت (2026-12-11).
 *
 * ليه التست ده موجود: `RECEIVE_BOOT_COMPLETED` كان معلن في المانيفست ومستخدَم في `FridayScheduler.onReceive`،
 * ومفيش أي تست سلوكي عليه. لو الفرع ده اتشال أو الـaction اتغيّر اسمه، المنبّهات ما بتتعادش بعد الريستارت
 * والتطبيق بيفضل ساكت — والراجل يعرف في وقت الصلاة، مش قبلها.
 *
 * **علاقته بـ`FullDayAlarmTest`:** الملف ده مش بديل عنه، والاتنين مطلوبين.
 * `FullDayAlarmTest` (٣ تستات) بيقيس **النتيجة على مستوى اليوم**:
 *  · `aFullDayFiresTenExactAlarmsInTheirMinute` — ١٠ منبّهات مجدولة و١٠ طلعت، مش ٩ ولا ١١، ومفيش لحظة متكررة.
 *  · `theDayThatCrossesTheDstChangeStillFiresTenOnTime` — ١٠ عبر تغيير الساعة، ومفيش واحد بيطلع قبل وقته المحسوب
 *    (قرار المالك: الأذان ما بيجيش قبل وقته).
 *  · `aRebootMidDayRearmsAndTheDayStillFiresTen` — `BootReceiver.now` على الضهر، واليوم لسه بيطلع ١٠.
 *  التلاتة دول **مش** بيبصّوا على فلتر المانيفست ولا على النداءات اللي الفرع بيعملها — وده بالظبط اللي الملف ده بيقيسه. التست ده بيقيس **التوصيل** بس:
 * الفلتر في المانيفست، والفرع اللي بينادي `armAll` و`armNext`، وإن الاثنين بيتنادوا مع بعض. الاتنين مطلوبين:
 * لو الفرع اتشال، `FullDayAlarmTest` بيمسك النتيجة والتست ده بيمسك السبب؛ ولو الفلتر اتغيّر، التست ده بيمسكها
 * قبل ما حد يجرّب على جهاز.
 * **اللي مش مقاس هنا (وممنوع إن حد يرقّيه):** إن البث بيوصل فعلًا من النظام وقت الريستارت. التست ده **مش**
 * دليل إن «الأذان بيشتغل بعد الريستارت» — هو بيثبت إن الشجرة موصّلة صح. النتيجة السلوكية مقاسة في
 * `FullDayAlarmTest` (وخصوصًا `aRebootMidDayRearmsAndTheDayStillFiresTen`)، والوصول الحقيقي للبث محتاج جهاز.
 */
class BootRearmTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val scheduler = File(dir, "FridayScheduler.kt").readText()

    /** الـactions اللي لازم تعيد التسليح، بنفس اللي في الفرع. */
    /** (نص الـaction في المانيفست ← الثابت اللي بيستخدمه الكود). `TIME_SET` اسمه في الكود `ACTION_TIME_CHANGED`. */
    private val rearmActions = listOf(
        "android.intent.action.BOOT_COMPLETED" to "ACTION_BOOT_COMPLETED",
        "android.intent.action.TIMEZONE_CHANGED" to "ACTION_TIMEZONE_CHANGED",
        "android.intent.action.TIME_SET" to "ACTION_TIME_CHANGED",
        "android.intent.action.MY_PACKAGE_REPLACED" to "ACTION_MY_PACKAGE_REPLACED"
    )

    private fun bootFilter(text: String): String =
        Regex("<receiver[^>]*android:name=\"\\.BootReceiver\"(.*?)</receiver>", RegexOption.DOT_MATCHES_ALL)
            .find(text)?.groupValues?.get(1) ?: ""

    /** الفرع اللي بيعالج الريستارت: من أول BOOT_COMPLETED لحد الحدث اللي بعده. */
    private fun bootBranch(text: String): String {
        val i = text.indexOf("Intent.ACTION_BOOT_COMPLETED")
        if (i < 0) return ""
        val j = text.indexOf("ACTION_EXACT_ALARM_GRANTED", i)
        return if (j > i) text.substring(i, j) else text.substring(i)
    }

    @Test fun theBootReceiverIsDeclaredForEveryRearmAction() {
        val filter = bootFilter(manifest)
        assertTrue("مفيش receiver اسمه .BootReceiver في المانيفست", filter.isNotEmpty())
        for ((a, _) in rearmActions) assertTrue("الفلتر ناقص $a", filter.contains(a))
        assertTrue("الـreceiver لازم يكون مش مُصدَّر", Regex("<receiver[^>]*\\.BootReceiver[^>]*android:exported=\"false\"").containsMatchIn(manifest))
    }

    @Test fun theBootBranchRearmsPrayersAndFriday() {
        val branch = bootBranch(scheduler)
        assertTrue("مفيش فرع BOOT_COMPLETED في FridayScheduler.onReceive", branch.isNotEmpty())
        assertTrue("الفرع ما بيناديش PrayerAlarms.armAll", branch.contains("PrayerAlarms.armAll("))
        assertTrue("الفرع ما بيناديش FridayScheduler.armNext", branch.contains("FridayScheduler.armNext("))
        // التسليح بيتنادى جوّه Guard.safe: استثناء في الريستارت ما يقتلش العملية.
        assertTrue("التسليح مش محمي بـGuard.safe", branch.contains("Guard.safe(\"boot-rearm\""))
        // وكل action من الأربعة لازم يكون في نفس الفرع.
        for ((action, constant) in rearmActions) {
            assertTrue("الفرع مش بيستقبل $action (الثابت $constant)", branch.contains("Intent.$constant"))
        }
    }

    /** الكاناري: شيل BOOT_COMPLETED من الفلتر أو من الفرع ⇒ نفس الفحص لازم يمسكها. */
    @Test fun canaryAMissingBootActionIsCaught() {
        val noBoot = manifest.replace("android.intent.action.BOOT_COMPLETED", "android.intent.action.SOMETHING_ELSE")
        assertFalse("الفحص ما كشفش غياب BOOT_COMPLETED من الفلتر", bootFilter(noBoot).contains("android.intent.action.BOOT_COMPLETED"))
        val noArm = scheduler.replace("PrayerAlarms.armAll(", "noop(")
        assertFalse("الفحص ما كشفش غياب armAll", bootBranch(noArm).contains("PrayerAlarms.armAll("))
    }
}
