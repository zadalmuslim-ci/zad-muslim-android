package com.zadmuslim.app2

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import org.json.JSONObject

/**
 * شاشة «التشغيل التلقائي» على رومات الشركات.
 *
 * القاعدة اللي بتحكم الملف كله: **مفيش زر بيفتح شاشة مش موجودة**. المسار بيتحقق بـ
 * `resolveActivity` قبل ما يتعرض للمستخدم، ولو مفيش ولا مسار موجود على الجهاز بنعرض
 * الخطوات بس ومفيش زر. السبب إن الروم بيتغيّر من نسخة لنسخة: مسار كان شغال على MIUI 12
 * مش مضمون على HyperOS، والزر الميت أسوأ من مفيش زر، لأن المستخدم بيفتكر إنه ظبط الأذان
 * وهو ما ظبطهوش.
 *
 * كل المسارات والأسماء في `assets/oem_autostart.json`، مش في الكود. السبب: البوابة
 * بتقرا نفس الملف اللي التطبيق بيقراه، فمستحيل الجدول اللي في الاختبار يختلف عن اللي
 * على الجهاز.
 *
 * ملاحظة مانيفست لازمة: من أندرويد ١١، `resolveActivity` بيرجّع null لأي حزمة مش معلنة
 * في `<queries>`، فكل حزمة هنا لازم تكون معلنة في المانيفست وإلا الزر بيختفي بلا أي خطأ.
 * البوابة بتقيس التطابق ده.
 */
class Rom(
    val id: String,
    val label: String,
    val brands: List<String>,
    val candidates: List<Intent>,
    val steps: List<String>,
)

/** اللي حصل فعلًا لما المستخدم دوس، مش اللي كنا ناوي نعمله. */
enum class OemOutcome { DEEP_LINK, APP_DETAILS, BATTERY_SETTINGS, NOTHING }

object OemAutostart {

    private const val ASSET = "oem_autostart.json"

    @Volatile
    private var cached: List<Rom>? = null

    fun roms(ctx: Context): List<Rom> {
        cached?.let { return it }
        val text = ctx.assets.open(ASSET).use { String(readCapped(it, MAX_ASSET_BYTES), Charsets.UTF_8) }
        val arr = JSONObject(text).getJSONArray("roms")
        val out = ArrayList<Rom>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)

            val brandsArr = o.getJSONArray("brands")
            val brands = ArrayList<String>(brandsArr.length())
            for (j in 0 until brandsArr.length()) brands.add(brandsArr.getString(j).lowercase())

            val candsArr = o.getJSONArray("candidates")
            val cands = ArrayList<Intent>(candsArr.length())
            for (j in 0 until candsArr.length()) {
                val c = candsArr.getJSONObject(j)
                val intent = Intent().setComponent(ComponentName(c.getString("pkg"), c.getString("cls")))
                if (c.has("data")) intent.data = Uri.parse(c.getString("data"))
                if (c.optBoolean("default_category", false)) intent.addCategory(Intent.CATEGORY_DEFAULT)
                cands.add(intent)
            }

            val stepsArr = o.getJSONArray("steps")
            val steps = ArrayList<String>(stepsArr.length())
            for (j in 0 until stepsArr.length()) steps.add(stepsArr.getString(j))

            out.add(Rom(o.getString("id"), o.getString("label"), brands, cands, steps))
        }
        cached = out
        return out
    }

    /** مفاتيح الجهاز: الشركة والبراند والمنتج، كلهم بحروف صغيرة. */
    private fun deviceKeys(): Set<String> {
        val keys = mutableSetOf<String>()
        keys.add(Build.MANUFACTURER.orEmpty().lowercase())
        keys.add(Build.BRAND.orEmpty().lowercase())
        keys.add(Build.PRODUCT.orEmpty().lowercase().substringBefore('_'))
        return keys
    }

    /** الروم اللي الجهاز بيشبهه، أو null لو الجهاز ستوك أندرويد. */
    fun match(ctx: Context): Rom? {
        val keys = deviceKeys()
        return roms(ctx).firstOrNull { rom -> rom.brands.any { it in keys } }
    }

    /** أول مسار موجود فعلًا على الجهاز، أو null. مفيش تخمين ومفيش مسار مش متحقق. */
    fun deepLink(ctx: Context, rom: Rom): Intent? =
        rom.candidates.firstOrNull { ctx.packageManager.resolveActivity(it, 0) != null }

    /** هل نعرض زر «افتح الإعدادات»؟ بس لو فيه مسار متحقق على الجهاز ده. */
    fun hasDeepLink(ctx: Context, rom: Rom?): Boolean = rom != null && deepLink(ctx, rom) != null

    /**
     * يفتح شاشة الروم لو موجودة، وإلا شاشة التطبيق، وإلا شاشة البطارية.
     * بيرجّع اللي حصل فعلًا، والشاشة بتعرض للمستخدم على أساسه.
     */
    fun open(ctx: Context, rom: Rom?): OemOutcome {
        if (rom != null) {
            val deep = deepLink(ctx, rom)
            if (deep != null && launch(ctx, deep)) return OemOutcome.DEEP_LINK
        }
        val details = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + ctx.packageName),
        )
        if (launch(ctx, details)) return OemOutcome.APP_DETAILS
        if (launch(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
            return OemOutcome.BATTERY_SETTINGS
        }
        return OemOutcome.NOTHING
    }

    /**
     * اللي التطبيق يقدر يقيسه بنفسه فعلًا — من غير ما يسأل المستخدم «فعّلت؟».
     *
     * ليه تلاتة بس: حالة «التشغيل التلقائي» عند شاومي/أوبو/فيفو… مالهاش أي API عام في أندرويد،
     * فالتطبيق ما يقدرش يعرفها ولا يعرض «ناقصة» عليها بصدق. اللي يقدر يقيسه هو التلاتة دول،
     * وكل واحد فيهم ليه دالة نظام موثّقة (مكتوبة في [Check.how] كدليل).
     */
    data class Check(val id: String, val label: String, val granted: Boolean, val how: String)

    fun status(ctx: Context): List<Check> {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val bat = try {
            pm?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false
        } catch (e: Exception) {
            ErrLog.log("oem.battery", "isIgnoringBatteryOptimizations failed: " + e.javaClass.simpleName)
            false
        }
        return listOf(
            // استثناء في الفحص = «مش ممنوح» (اتجاه آمن)، بس السبب بيتسجّل: غير كده المستخدم بيشوف
            // «الإذن مقفول» وهو مفتوح، ومحدش يعرف ليه.
            Check("notif", "إذن الإشعارات", try { PrayerAlarms.canNotify(ctx) } catch (e: Throwable) {
                ErrLog.log("OEM", "canNotify threw: " + e.javaClass.simpleName); false
            }, "POST_NOTIFICATIONS"),
            Check("exact", "منبّه دقيق", try { PrayerAlarms.exactAllowed(ctx) } catch (e: Throwable) {
                ErrLog.log("OEM", "exactAllowed threw: " + e.javaClass.simpleName); false
            }, "canScheduleExactAlarms"),
            Check("battery", "بلا قيود بطارية", bat, "isIgnoringBatteryOptimizations"),
        )
    }

    private fun launch(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        // `launch` بترجّع false والشاشة بتعرض `OemOutcome` — الناقص هو السبب: مفيش شاشة نظام ≠ رفض أمني.
        ErrLog.log("OEM", "launch: no activity for " + intent.action + ": " + e.javaClass.simpleName)
        false
    } catch (e: SecurityException) {
        ErrLog.log("OEM", "launch blocked for " + intent.action + ": " + e.javaClass.simpleName)
        false
    }

    /**
     * هل النظام مستثني التطبيق من تحسين البطارية؟ **قراءة فقط** — بلا أي صلاحية وبلا أي طلب.
     * `null` يعني إن PowerManager مش متاح.
     *
     * 2026-12-11: الشاشة كانت بتودّي المستخدم على الإعدادات وما بتقولوش هو مستثنى ولا لأ، فكان بيفتكر
     * إنه ظبط الأذان وهو ما ظبطهوش — نفس العيب اللي الملف ده اتعمل عشانه.
     */
    fun batteryUnrestricted(ctx: Context): Boolean? = try {
        (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (e: Exception) {
        ErrLog.log("OEM", "isIgnoringBatteryOptimizations failed: " + e.javaClass.simpleName); null
    }
}
