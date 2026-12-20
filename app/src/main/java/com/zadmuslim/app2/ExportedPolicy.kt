/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * المكوّنات المكشوفة: القاعدة على ورق، بلا أندرويد (ExportedPolicyTest).
 *
 * القاعدة: المكوّن المكشوف لازم يكون محمى بصلاحية، إلا الـlauncher. النسخة القديمة كانت بتطلب
 * `exported <= 1` (SecurityAudit.kt:83) والـAPK السليم فيه اتنين بالتصميم — الرئيسية والودجت المحمى
 * بـ BIND_APPWIDGET — فالفحص كان بيفشل على بناء سليم. رقم أمان بيفشل دايمًا مش رقم.
 */
object ExportedPolicy {
    class Comp(val kind: String, val name: String, val exported: Boolean, val permission: String?)
    class Surface(val exported: Int, val unguarded: List<String>, val names: List<String>)

    /**
     * الـlauncher المسموح بلا صلاحية: النظام لازم يقدر يفتحه، ومفيش بديل.
     *
     * 2026-12-11: بقى سطح الـlauncher مش نشاطًا واحدًا — الشاشة الرئيسية بقت بلا intent-filter
     * واللي على شاشة التطبيقات هو `activity-alias` واحد من ١١ (`LauncherDefault` + `LauncherIcon1..10`)،
     * لأن أيقونة التطبيق بتتغيّر من الإعدادات. الـaliases دي مش سطح هجوم: كل واحد منها بيفتح نفس
     * الـactivity جوّه نفس التطبيق، ونفس اللي كان الـlauncher بيعمله قبل الميزة.
     */
    fun isLauncher(kind: String, name: String): Boolean {
        if (kind != "activity") return false
        val simple = name.substringAfterLast('.')
        return simple.endsWith("MainActivity") || simple.startsWith("Launcher")
    }

    /** ما الذى يعدّه الجهاز مكشوفًا فعلًا: exported، وبلا صلاحية، ومش الـlauncher. */
    fun unguarded(comps: List<Comp>): List<String> = comps.filter {
        it.exported && it.permission.isNullOrBlank() && !isLauncher(it.kind, it.name)
    }.map { it.kind + ":" + it.name }

    fun surface(comps: List<Comp>): Surface = Surface(
        exported = comps.count { it.exported },
        unguarded = unguarded(comps),
        names = comps.filter { it.exported }.map { it.kind + ":" + it.name },
    )
}
