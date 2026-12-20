/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * إذن الإشعارات: قرار واحد نقي + تنفيذ واحد.
 *
 * الحالة من أندرويد ١٣: `POST_NOTIFICATIONS` إذن وقت تشغيل. التطبيق بيقرا الحالة ويعرضها (شاشة الأذان)،
 * وبيطلبها في مكانين: أول فتح للتطبيق (MainActivity)، واللحظة الطبيعية اللي المستخدم بيفعّل فيها صلاة
 * (شاشة الأذان) — 2026-12-11.
 *
 * **ليه مفيش `shouldShowRequestPermissionRationale` هنا:** الدالة دي بترجع `false` في حالتين مختلفتين —
 * قبل أول طلب وبعد الرفض الدائم — فاستخدامها لاختيار المسار بيخلّي أول طلب يتخطّى ويودّي المستخدم على
 * الإعدادات على طول. القرار هنا بيبعت الطلب والنظام نفسه هو اللي بيقرر يعرض الحوار أو لأ، وبعد أي رفض
 * الزرار بيودّي على إعدادات النظام مباشرة.
 */
object NotificationGate {
    const val PERMISSION = "android.permission.POST_NOTIFICATIONS"

    /** مفتاح «الحوار اتعرض مرة» في المخزن المشفّر — boolean واحد، مش عدّاد. */
    private const val ASKED_KEY = "notify_asked"

    /** إيه اللي المفروض يحصل دلوقتي. */
    enum class Step { NONE, REQUEST, SETTINGS }

    /**
     * قرار نقي يُختبر على الـJVM بلا أندرويد:
     *  · الإذن ممنوح ⇒ مفيش حاجة.
     *  · أندرويد ١٣+ ومش ممنوح ⇒ اطلب من النظام (هو اللي بيقرر يعرض الحوار).
     *  · أقدم من ١٣ ⇒ مفيش حوار أصلاً؛ الطريق الوحيد إعدادات النظام.
     */
    /**
     * القرار، وكل مدخلاته صريحة:
     *  · `asked` = اتسأل مرة على الأقل ([askedBefore]).
     *  · `rationale` = النظام لسه بيسمح بحوار ([rationaleNow]).
     *
     * **ليه المدخلين مع بعض:** `shouldShowRequestPermissionRationale` بترجّع `false` في **حالتين**:
     * لسه ما اتسألش، ورفض دائم. لوحدها مش بتفرّق بينهم، والزرار بيرجع ميت بعد الرفض الدائم.
     * بـ`asked && !rationale` بنعرف «اتسأل ورفض رفضًا مش هيتسأل تاني» ⇒ إعدادات النظام.
     */
    fun step(sdkInt: Int, canNotify: Boolean, asked: Boolean = false, rationale: Boolean = false): Step = when {
        canNotify -> Step.NONE
        sdkInt < 33 -> Step.SETTINGS
        // الحوار مش مضمون: اتسأل قبل كده والنظام مش بيسمح بالسؤال تاني ⇒ الطريق المضمون إعدادات النظام.
        // (قبل 2026-12-12 كان بيرجع REQUEST دايمًا، فالزرار كان بيقف في مكانه بعد رفض دائم.)
        asked && !rationale -> Step.SETTINGS
        else -> Step.REQUEST
    }

    /** الخطوة للحالة الحقيقية: الإذن + «اتسأل قبل كده» + سماح النظام بالسؤال. */
    fun stepNow(ctx: Context): Step =
        step(android.os.Build.VERSION.SDK_INT, PrayerAlarms.canNotify(ctx), askedBefore(ctx), rationaleNow(ctx))

    /**
     * النظام لسه بيسمح بحوار إذن؟ (`shouldShowRequestPermissionRationale`)
     * **مش بتفرّق لوحدها** بين «أول مرة» و«رفض دائم» — الاتنين `false`؛ التفريق في [askedBefore].
     */
    fun rationaleNow(ctx: Context): Boolean {
        rationaleForTest?.let { return it(PERMISSION) }
        val a = activityOf(ctx) ?: return false
        return try { a.shouldShowRequestPermissionRationale(PERMISSION) } catch (e: Throwable) {
            ErrLog.log("ADHAN", "rationale check failed: " + e.javaClass.simpleName); false
        }
    }

    /**
     * **حوار الإذن اتعرض قبل كده؟** (مش «الإذن اتطلب»: على sdk < 33 مفيش حوار أصلًا فالفلاج عمره ما
     * بيتسجّل، وده صح.) **boolean واحد محفوظ، مش عدّاد.**
     * التصفير مع إعادة التثبيت **صح**: النظام نفسه بيصفّر إذن الإشعارات مع إعادة التثبيت،
     * فالحالتين بيتصفّروا مع بعض — وده الفرق بين boolean صادق وعدّاد بيكدب.
     *
     * **فشل مفتوح مقصود:** لو المخزن وقع، النداء بيرجع `false` ⇒ الخطوة تبقى `REQUEST` ⇒ زرار الطلب
     * بيرجع (مش إعدادات). مقبول كحل أخير هنا **بس** لأن البديل هو منع المستخدم من الإعدادات تمامًا،
     * والسطر بيتسجّل في الـErrLog باسمه (`notify-asked-read`) جوّه [Guard.safe] — فالصمت مش مسموح.
     */
    fun askedBefore(ctx: Context): Boolean {
        askedForTest?.let { return it() }
        return Guard.safe("notify-asked-read", false) {
            CryptoStore.read(ASKED_KEY)?.let { String(it).trim() == "1" } ?: false
        }
    }

    /**
     * يتنادى **قبل** إطلاق الطلب مباشرة: معناه إن الحوار بقى اتعرض (أو هيظهر) ⇒ بعد كده مش مضمون.
     *
     * **مقايضة مقصودة (2026-12-12):** لو العملية اتقتلت بين [markAsked] والحوار — نادرة، بس بتحصل —
     * المستخدم مش هيتسأل تاني أبدًا، والسطر في الرئيسية هو اللي هيفضل يقول له. قبلناها لأن البديل
     * (سؤال كل فتحة للتطبيق) أسوأ بكتير: بيزهّق المستخدم وبيخلّيه يرفض رفضًا دائمًا أسرع.
     */
    fun markAsked(ctx: Context): Boolean {
        // 2026-12-13: النتيجة مستهلكة عن قصد — الفشل بيتعدّ في CryptoStore.commit (WriteFaults) وبيتسجل
        // هنا كمان؛ اللي كان بيحصل قبل كده إن الـBoolean يترمي في السكوت خالص.
        if (!Guard.safe("notify-asked-write", false) { CryptoStore.writeNow(ASKED_KEY, "1".toByteArray()) }) {
            ErrLog.log("STATE", "notify-asked flag not persisted")
            return false
        }
        return true
    }

    /** صفر الفلاج (تست فقط). */
    fun forgetAsked(ctx: Context): Boolean {
        if (!Guard.safe("notify-asked-clear", false) { CryptoStore.writeNow(ASKED_KEY, "0".toByteArray()) }) {
            ErrLog.log("STATE", "notify-asked flag could not be cleared")
            return false
        }
        return true
    }

    /** خطّاف تست: يثبّت إجابة «اتسأل قبل كده؟» بلا مخزن. */
    @Volatile var askedForTest: (() -> Boolean)? = null

    /** خطّاف تست: يثبّت إجابة `shouldShowRequestPermissionRationale` بلا نشاط حقيقي. */
    @Volatile var rationaleForTest: ((String) -> Boolean)? = null

    /** النشاط اللي جوه الـContext — Compose بيمرّر غلاف مش النشاط نفسه في بعض الحالات. */
    private fun activityOf(ctx: Context): Activity? {
        var c: Context? = ctx
        while (c is android.content.ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return c as? Activity
    }

    /** خطّاف تست: يتسجل كل طلب إذن **قبل** ما يوصل للنظام، عشان يتقاس إن الطلب اتبعت فعلًا. */
    @Volatile var onRequestForTest: ((String) -> Unit)? = null

    /** شاشة إشعارات التطبيق نفسها — المسار المباشر لما الحوار مابقاش متاح. */
    fun settingsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** يفتح إعدادات النظام. بيرجّع false لو مفيش شاشة تفتح (والنداء بيحصل في Guard). */
    fun openSettings(ctx: Context): Boolean = try {
        ctx.startActivity(settingsIntent(ctx)); true
    } catch (e: Exception) {
        ErrLog.log("ADHAN", "notification settings intent failed: " + e.javaClass.simpleName); false
    }

    /**
     * شاشة معلومات التطبيق نفسها — `ACTION_APPLICATION_DETAILS_SETTINGS` بالحرف (طلب المالك 2026-12-12).
     * مسار تاني غير [settingsIntent]: التاني بيروح لصفحة إشعارات التطبيق، وده بيروح لصفحة التطبيق اللي
     * فيها مفتاح الإشعارات وكل الصلاحيات — أوضح للمستخدم اللي مش عارف فين المفتاح.
     */
    fun appDetailsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** يفتح شاشة معلومات التطبيق. بيرجّع false لو الجهاز رفض الفتح (والنداء بيحصل في Guard). */
    fun openAppDetails(ctx: Context): Boolean = try {
        ctx.startActivity(appDetailsIntent(ctx)); true
    } catch (e: Exception) {
        ErrLog.log("ADHAN", "app details intent failed: " + e.javaClass.simpleName); false
    }
}
