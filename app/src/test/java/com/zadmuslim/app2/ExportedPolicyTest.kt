/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 — المكوّنات المكشوفة. القاعدة: مكشوف ⇒ محمى بصلاحية، إلا الـlauncher.
 *
 * الشكل المُشحَن (من AndroidManifest.xml + gates G2: exported_true=2) كان بيفشل على `exported <= 1`،
 * وده بالظبط اللى التستات دى بتقفله.
 */
class ExportedPolicyTest {
    private fun comp(kind: String, name: String, exported: Boolean, permission: String? = null) =
        ExportedPolicy.Comp(kind, name, exported, permission)

    /**
     * 2026-12-11: الشكل المُشحَن بقى فيه ١١ `activity-alias` (الأيقونة الأصلية + ١٠ بدائل) مكشوفة
     * بالتصميم، والـMainActivity فضلت exported=true (زي الأصل) لكن من غير category LAUNCHER، لأن الـaliases
     * هي اللي على شاشة التطبيقات.
     * الأرقام دي مقيسة من المانيفست (BackupTest بيثبت العدّ نفسه).
     */
    private val shipped = listOf(
        comp("activity", "com.zadmuslim.app2.MainActivity", true),
        comp("activity", "com.zadmuslim.app2.LauncherDefault", true),
    ) + AppIcons.ALL.map { comp("activity", "com.zadmuslim.app2." + it.alias, true) } + listOf(
        comp("receiver", "com.zadmuslim.app2.ZadWidget", true, "android.permission.BIND_APPWIDGET"),
        comp("receiver", "com.zadmuslim.app2.AdhkarWidget", true, "android.permission.BIND_APPWIDGET"),
        comp("receiver", "com.zadmuslim.app2.AlarmReceiver", false),
        comp("receiver", "com.zadmuslim.app2.BootReceiver", false),
    )

    @Test fun theShippedConfigurationIsClean() {
        val s = ExportedPolicy.surface(shipped)
        assertEquals("المشغّل + ودجتين + ١١ alias أيقونات", 3 + AppIcons.ALL_ALIASES.size, s.exported)
        assertTrue("لا مكوّن مكشوف بلا صلاحية: " + s.unguarded, s.unguarded.isEmpty())
    }

    @Test fun aNewUnguardedReceiverIsCaught() {
        val s = ExportedPolicy.surface(shipped + comp("receiver", "com.zadmuslim.app2.Leak", true))
        assertEquals(listOf("receiver:com.zadmuslim.app2.Leak"), s.unguarded)
    }

    @Test fun aSecondLauncherLikeActivityIsNotExcused() {
        val s = ExportedPolicy.surface(shipped + comp("activity", "com.zadmuslim.app2.Hidden", true))
        assertEquals(listOf("activity:com.zadmuslim.app2.Hidden"), s.unguarded)
    }

    @Test fun onlyTheLauncherIsExcusedByName() {
        assertTrue(ExportedPolicy.isLauncher("activity", "com.zadmuslim.app2.MainActivity"))
        assertTrue(!ExportedPolicy.isLauncher("receiver", "com.zadmuslim.app2.MainActivity"))
        assertTrue(!ExportedPolicy.isLauncher("activity", "com.zadmuslim.app2.Other"))
    }
}
