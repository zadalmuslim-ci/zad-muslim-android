package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * الإحساس الفيزيائى — بند «أزرار بإحساس فيزيائي».
 *
 * الفحص الأساسى هنا **سلبى**: مفيش زرار فى أى شاشة بيعدّى من غير `ZadHaptic`. يعنى لو رجّعت زرار واحد
 * لـ`TextButton` الخام، أو شلت `ZadHaptic.fire` من `ZadTextButton`، التست بيفشل بالاسم.
 *
 * **قاعدة (2026-12-11):** أي تست بيقرا نص مصدر عشان يستنتج حاجة، بيشيل **التعليقات وسطور `import`** الأول،
 * وبيعدّ **عدّ** مش «موجود/مش موجود». اللي علّمنا: `app/build.gradle.kts:299` (تعليق «كان minSdk = 24» اتقرا قيمة)
 * و`MushafPackImport.kt:31` (تعليق `READ_EXTERNAL_STORAGE` اتقرا مخالفة) و`import androidx.compose.foundation.clickable`
 * (اتقرا `.clickable` خام). *
 * اللى **مش** مقيس هنا: الإحساس نفسه على جهاز حقيقى — ده محتاج جهاز بإعداد اهتزاز شغّال، والقياس بتاعه
 * فى `spec/haptic_wiring.csv` معلَّم «غير مقيس على جهاز».
 */
class HapticWiringTest {
    /** كود بلا تعليقات وبلا سطور import: تعليق بيذكر نداء مش نداء، و`import ...clickable` مش نداء. */
    private fun code(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().filterNot { it.trimStart().startsWith("import ") }
            .joinToString("\n") { it.substringBefore("//") }

    /** عدّ ظهور نص في الكود — عدّ مش «موجود/مش موجود». */
    private fun count(hay: String, needle: String): Int = if (needle.isEmpty()) 0 else hay.split(needle).size - 1

    /** كاناري: تعليق أو سطر import فيه نفس النص لازم يرجّع صفر. */
    @Test fun canaryCommentsAndImportsAreNotCode() {
        val fake = "import a.b.clickable\n// ZadHaptic.fire(view, kind)\n/* TextButton( */\nfun x() { }\n"
        assertEquals("تعليق/import اتحسب كود", 0, count(code(fake), "ZadHaptic.fire(view, kind)"))
        assertEquals("import اتحسب نداء", 0, count(code(fake), ".clickable"))
        assertEquals("تعليق بلوك اتحسب نداء", 0, count(code(fake), "TextButton("))
        assertEquals("الكود الحقيقي ما اتحسبش", 1, count(code("fun x() { ZadHaptic.fire(view, kind) }"), "ZadHaptic.fire(view, kind)"))
    }

    private val dir = File("src/main/java/com/zadmuslim/app2")
    private fun files() = dir.listFiles { f -> f.name.endsWith(".kt") }!!
    private fun text(n: String) = code(File(dir, n).readText())

    /** الملفات اللى مسموح فيها النداء الخام: التعريف نفسه بس. */
    private val defs = setOf("ZadHaptic.kt", "ZadDesign.kt", "ZadButton.kt")

    private val rawPatterns = listOf(
        Regex("(?<!Zad)TextButton\\("),
        Regex("(?<![A-Za-z])Button\\("),
        Regex("(?<!zad)\\.clickable")
    )

    @Test fun noButtonBypassesTheHapticHelper() {
        val bad = files().filter { it.name !in defs }.filter { f ->
            val s = code(f.readText())
            rawPatterns.sumOf { r -> r.findAll(s).count() } > 0
        }.map { it.name }
        assertEquals("buttons that bypass ZadHaptic: $bad", emptyList<String>(), bad)
    }

    @Test fun theWrapperFiresBeforeTheAction() {
        val s = text("ZadHaptic.kt")
        val fire = s.indexOf("ZadHaptic.fire(view, kind)")
        val act = s.indexOf("            onClick()")
        assertTrue("the wrapper must fire the haptic", fire > 0)
        assertTrue("the haptic must fire before the action runs", fire < act)
        assertTrue("both wrappers fire", Regex("ZadHaptic\\.fire\\(view, kind\\)").findAll(s).count() >= 2)
    }

    @Test fun theSystemSettingIsReadBeforeVibrating() {
        val s = text("ZadHaptic.kt")
        assertTrue("the helper must read the system setting", "HAPTIC_FEEDBACK_ENABLED" in s)
        val guard = s.indexOf("if (!enabled(view.context)) return false")
        val call = s.indexOf("view.performHapticFeedback(")
        assertTrue("the setting guard must exist", guard > 0)
        assertTrue("the guard must come before the vibration", guard < call)
    }

    @Test fun criticalActionsUseADifferentPattern() {
        val s = text("ZadHaptic.kt")
        assertTrue("normal tap", "HapticFeedbackConstants.KEYBOARD_TAP" in s)
        assertTrue("commit has its own constant", "HapticFeedbackConstants.CONFIRM" in s)
        assertTrue("critical has its own constant", "HapticFeedbackConstants.REJECT" in s)
        assertTrue("old devices fall back", "LONG_PRESS" in s)
    }

    @Test fun noVibratorAndNoPermissionAreUsed() {
        val s = text("ZadHaptic.kt")
        assertFalse("Vibrator needs the VIBRATE permission and must not be used", "Vibrator" in s)
        assertTrue("haptics go through View.performHapticFeedback", "performHapticFeedback" in s)
    }

    @Test fun thePhysicalButtonAndEverySurfaceFire() {
        assertTrue("ZadButton must fire", "ZadHaptic.fire(" in text("ZadButton.kt"))
        assertTrue("zadClickable must fire", "ZadHaptic.fire(" in text("ZadDesign.kt"))
    }

    /** حصانة العدد: الأزرار الموصولة ما تقلّش. الأرقام من `spec/haptic_wiring.csv`. */
    @Test fun theWiredButtonCountDoesNotFall() {
        var tb = 0
        var filled = 0
        var surf = 0
        for (f in files()) {
            val s = code(f.readText())
            tb += Regex("ZadTextButton\\(").findAll(s).count()
            filled += Regex("ZadFilledButton\\(").findAll(s).count()
            surf += Regex("zadClickable").findAll(s).count()
        }
        // ZadHaptic.kt فيه التعريف نفسه، فبينزل واحد من كل عدّاد
        assertTrue("ZadTextButton sites fell: $tb", tb - 1 >= 60)
        assertTrue("ZadFilledButton sites fell: $filled", filled - 1 >= 9)
        assertTrue("zadClickable sites fell: $surf", surf >= 20)
    }
}
