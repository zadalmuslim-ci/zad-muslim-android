/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * أيقونة التطبيق: ١٠ بدائل حقيقية + الأصلية.
 *
 * كل بديل أصل PNG مشحون في `res` (مش مرسوم بالكود): `mipmap-anydpi-v26/ic_launcher_vN.xml` للطبقات
 * الثلاث (خلفية/مقدمة/أحادية) فوق `drawable-nodpi/ic_vN_*.png`، ونسخ لكل كثافة تحت
 * `mipmap-{mdpi..xxxhdpi}/ic_launcher_vN.png` للأجهزة قبل أندرويد ٨ (minSdk 24).
 *
 * التغيير على اللانشر بطريقة أندرويد الرسمية: كل أيقونة ليها `<activity-alias>` باسم
 * `LauncherIcon<N>` في المانيفست، والشاشة الرئيسية `.MainActivity` بقت بلا intent-filter
 * (exported=false) والـalias هو اللي مكشوف. الاختيار بيقلب الـ11 alias بـ
 * `PackageManager.setComponentEnabledSetting` — بلا صلاحية جديدة، بلا شبكة، بلا restart للتطبيق
 * (DONT_KILL_APP)، وترتيب التنفيذ: الجديد يتفعّل الأول وبعدين القديم يتقفل، عشان ما تبقاش فيه لحظة
 * الأيقونة فيها مختفية.
 *
 * الاختيار بيتحفظ في [CryptoStore] بنفس مفتاح باقي الإعدادات ("appicon").
 */
object AppIcons {

    /** بديل واحد: رقمه، اسمه للمستخدم، لونه، ملف الـmipmap، واسم الـalias في المانيفست. */
    class Icon(val n: Int, val name: String, val note: String, val mipmap: Int, val round: Int, val alias: String)

    /** مفتاح التخزين المشفّر. */
    const val KEY = "appicon"

    /** 0 = الأيقونة الأصلية المشحونة من أول يوم (الـalias `LauncherDefault`). */
    const val DEFAULT = 0

    /** الأيقونة اللي بتفتح التطبيق دلوقتي: 0 للأصلية، أو 1..10. */
    @Volatile private var chosen: Int = DEFAULT
    val current: Int get() = chosen

    val ALL: List<Icon> = listOf(
        Icon(1, "هلال ونجمة", "أخضر غامق وذهبي", R.mipmap.ic_launcher_v1, R.mipmap.ic_launcher_v1_round, "LauncherIcon1"),
        Icon(2, "مصحف مفتوح", "عنابي وصفحات عاجية", R.mipmap.ic_launcher_v2, R.mipmap.ic_launcher_v2_round, "LauncherIcon2"),
        Icon(3, "قبة ومآذن", "كحلي وقبة فضية", R.mipmap.ic_launcher_v3, R.mipmap.ic_launcher_v3_round, "LauncherIcon3"),
        Icon(4, "محراب", "فحمي وقوس ذهبي", R.mipmap.ic_launcher_v4, R.mipmap.ic_launcher_v4_round, "LauncherIcon4"),
        Icon(5, "نجمة ثمانية", "عاجي ونجمة ذهبية", R.mipmap.ic_launcher_v5, R.mipmap.ic_launcher_v5_round, "LauncherIcon5"),
        Icon(6, "ربع الحزب", "فيروزي وذهبي", R.mipmap.ic_launcher_v6, R.mipmap.ic_launcher_v6_round, "LauncherIcon6"),
        Icon(7, "مسبحة", "بني ونحاسي", R.mipmap.ic_launcher_v7, R.mipmap.ic_launcher_v7_round, "LauncherIcon7"),
        Icon(8, "فانوس", "أسود وفانوس مضيء", R.mipmap.ic_launcher_v8, R.mipmap.ic_launcher_v8_round, "LauncherIcon8"),
        Icon(9, "وردة زخرفية", "أخضر وفضي", R.mipmap.ic_launcher_v9, R.mipmap.ic_launcher_v9_round, "LauncherIcon9"),
        Icon(10, "مصحف مغلق", "كحلي وغلاف عاجي", R.mipmap.ic_launcher_v10, R.mipmap.ic_launcher_v10_round, "LauncherIcon10"),
    )

    /** alias الأصلية — الأيقونة اللي كانت قبل الميزة، ما اتغيّرتش ولا بكسل. */
    const val DEFAULT_ALIAS = "LauncherDefault"

    /** كل الـaliases اللي على شاشة التطبيقات: الأصلية + العشرة. */
    val ALL_ALIASES: List<String> = listOf(DEFAULT_ALIAS) + ALL.map { it.alias }

    val count: Int get() = ALL.size

    fun byN(n: Int): Icon? = ALL.firstOrNull { it.n == n }

    /** اسم الأيقونة للعرض — بيُقرأ من الكتالوج، مش نص مكتوب في الشاشة. */
    fun labelOf(n: Int): String = if (n == DEFAULT) "الأصلية" else (byN(n)?.name ?: "الأصلية")

    fun aliasOf(n: Int): String = if (n == DEFAULT) DEFAULT_ALIAS else (byN(n)?.alias ?: DEFAULT_ALIAS)

    fun component(ctx: Context, alias: String): ComponentName = ComponentName(ctx.packageName, ctx.packageName + "." + alias)

    /**
     * يقرأ الاختيار المحفوظ مرة واحدة عند الإقلاع. أي رقم مش في الكتالوج بيرجع للأصلية.
     * لو مفيش اختيار محفوظ (تثبيت جديد، أو التخزين المشفّر مقفول في الوضع الآمن) بنقرأ الحقيقة من
     * النظام نفسه: أي alias مفعّل هو الأيقونة اللي المستخدم شايفها — فالواجهة ما تكدبش على اللانشر.
     */
    fun load(ctx: Context? = null) {
        val raw = Guard.safe<String?>("icon-read", null) { CryptoStore.read(KEY)?.let { String(it) } }
        val n = raw?.trim()?.toIntOrNull()
        chosen = when {
            n != null && (n == DEFAULT || byN(n) != null) -> n
            ctx != null -> fromSystem(ctx)
            else -> DEFAULT
        }
    }

    /** الأيقونة الفعّالة عند النظام — مصدر الحقيقة لو التخزين المحلي فاضي. */
    fun fromSystem(ctx: Context): Int {
        for (a in ALL_ALIASES) {
            if (!enabled(ctx, a)) continue
            if (a == DEFAULT_ALIAS) return DEFAULT
            val icon = ALL.firstOrNull { it.alias == a } ?: return DEFAULT
            return icon.n
        }
        return DEFAULT
    }

    /**
     * يختار أيقونة: يثبّت الاختيار على اللانشر ويكتبه في المخزن المشفّر.
     * بيرجع false لو النظام رفض النداء (مش بيرمي — الشاشة بتعرض اللي حصل).
     */
    fun select(ctx: Context, n: Int): Boolean {
        if (n != DEFAULT && byN(n) == null) return false
        val applied = apply(ctx, n)
        // الحالة بتتغيّر بس لما النظام يقبل النداء: شاشة بتقول «اتغيّرت» ولانشر ما اتغيّرش أسوأ من رسالة فشل.
        if (applied) {
            chosen = n
            Guard.safe("icon-write", Unit) { CryptoStore.writeAsync(KEY, n.toString().toByteArray()) }
        }
        return applied
    }

    /**
     * الترتيب مقصود: تفعيل الجديد الأول، وبعدها تعطيل الباقي. العكس بيسيب لحظة الأيقونة مختفية
     * من شاشة التطبيقات على بعض اللانشرات (Samsung خصوصًا)، واللي بيحصل في اللحظة دي إن المستخدم
     * بيدوّر على تطبيق مش موجود.
     */
    fun apply(ctx: Context, n: Int): Boolean {
        val pm = ctx.packageManager
        val target = aliasOf(n)
        val ok = Guard.safe("icon-apply", false) {
            pm.setComponentEnabledSetting(
                component(ctx, target),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            true
        }
        if (!ok) return false
        for (a in ALL_ALIASES) {
            if (a == target) continue
            Guard.safe("icon-off", Unit) {
                pm.setComponentEnabledSetting(
                    component(ctx, a),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        // أيقونة واحدة بس على شاشة التطبيقات: لو التعطيل فشل لأي سبب، النظام شايف أكتر من أيقونة والمستخدم
        // بيلاقي تطبيقين. بنقيس الحقيقة من النظام بدل ما نفترض إن النداءات نجحت.
        return enabledCount(ctx) == 1
    }

    /** هل الـalias ده مفعّل فعلًا عند النظام؟ (مقيس، مش مفترض) — للاختبار والتقرير. */
    fun enabled(ctx: Context, alias: String): Boolean = Guard.safe("icon-state", false) {
        ctx.packageManager.getComponentEnabledSetting(component(ctx, alias)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    /** عدد الـaliases المفعّلة عند النظام — لازم يبقى ١ في أي وقت. */
    fun enabledCount(ctx: Context): Int = ALL_ALIASES.count { enabled(ctx, it) }

    /** للاختبارات: يرجع الحالة للذاكرة بس، بلا نداء نظام. */
    internal fun forget() { chosen = DEFAULT }
}
