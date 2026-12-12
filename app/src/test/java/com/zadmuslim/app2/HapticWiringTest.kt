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

    /**
     * استثناء **بالمكان** مش بالملف (قرار المالك 2026-12-12): كل استثناء = (ملف, نمط السطر اللي بيطابقه) + سبب مكتوب.
     *
     * ليه مش بالملف: ملف مستثنى بالكامل بيفتح الباب لأي `.clickable` جديد فيه يعدّي بصمت — ده باب مش قفل.
     * الاستثناء بالمكان بيقفل الموضع ده بس، وأي موضع جديد في نفس الملف بيتحسب وبيحمر.
     * **والاستثناء الميت بيفشل**: لو النص المطابق اتشال أو اتغيّر، العدّاد مش هيلاقيه ⇒ التست بيحمر ويقول
     * إن الاستثناء بقى بلا مطابقة. استثناء بلا مطابقة بيبان مش بيتساب.
     */
    private class AllowedSite(val file: String, val pattern: Regex, val why: String)

    private val allowed = listOf(
        AllowedSite(
            "SigBlockedScreen.kt",
            // 2026-12-12 (D-03): كان `Button\\(` بس، والشاشة بتستخدم `TextButton(` — فالمطابقة كانت
            // ناقصة والموضع كان بيتحسب مخالفة. النمط بقى يغطي الشكلين: الاستثناء بالمكان، مش بالاسم.
            Regex("(?<![A-Za-z])(?:Text)?Button\\("),
            "شاشة الحجب الأمنية fail-closed: ما تعتمدش على طبقة السمة ولا الاهتزاز. تحويلها لـzadClickable " +
                "بيربطها بالسمة — نقض للسبب اللي وُجدت عشانه.",
        ),
        AllowedSite(
            "SkinC.kt",
            Regex("\\.clickable\\(interactionSource = src, indication = LocalIndication\\.current, onClick = onClick\\)"),
            "السطر جوّه fun Modifier.… غير @Composable بيرجّع Modifier ويرسم graphicsLayer بنفسه؛ zadClickable " +
                "هي @Composable فتحويله بيغيّر توقيع الدالة وكل مستدعيها. وهو تعريف مش استهلاك.",
        ),
    )

    private val rawPatterns = listOf(
        Regex("(?<!Zad)TextButton\\("),
        Regex("(?<![A-Za-z])Button\\("),
        Regex("(?<!zad)\\.clickable")
    )

    @Test fun noButtonBypassesTheHapticHelper() {
        /* 2026-12-12 (قرار المالك): الرقم المثبّت **صفر**، مش العدد الحالي — تثبيت ٣٧ بيثبّت العيب.
           الرسالة بتطبع العدد الحالي وتوزيعه على الملفات، فالفشل بيقول كام بالظبط وفين،
           مش بس «فيه حاجة». القياس على 35b0690: ٣٧ موضع في ٢٣ ملف (٣٥ clickable · ١ TextButton · ١ Button). */
        val perFile = LinkedHashMap<String, Int>()
        var total = 0
        var allowedHits = 0
        for (f in files()) {
            if (f.name in defs) continue
            val s = code(f.readText())
            var n = rawPatterns.sumOf { r -> r.findAll(s).count() }
            for (a in allowed) {
                if (a.file != f.name) continue
                val c = a.pattern.findAll(s).count()
                if (c == 0) fail(
                    "الاستثناء المسمّى في ${a.file} بقى ميت: النمط «${a.pattern.pattern}» مش موجود في الكود. " +
                        "استثناء بلا مطابقة = استثناء ميت — شيله أو صحّحه. السبب المكتوب وقت إقراره: ${a.why}",
                )
                allowedHits += c
                n -= c
            }
            if (n > 0) { perFile[f.name] = n; total += n }
        }
        assertEquals(
            "raw button/clickable sites that bypass ZadHaptic: $total in ${perFile.size} files -> $perFile " +
                "(استثناءات بالمكان: $allowedHits)",
            0,
            total,
        )
        assertTrue("فيه استثناء مسمّى ما طابقش ولا موضع — استثناء ميت", allowedHits >= allowed.size)
    }

    /**
     * هل الملف ده بيستخدم `.clickable` في الكود **وبلا** `import androidx.compose.foundation.clickable`؟
     *
     * نفس الدالة بتتنده من الفحص ومن الكاناري — كاناري على نسخة تانية من المنطق مش كاناري.
     */
    private fun lostClickableImport(raw: String): Boolean =
        code(raw).contains(".clickable") &&
            raw.lineSequence().none { it.trim() == "import androidx.compose.foundation.clickable" }

    /**
     * 2026-12-12 (قرار المالك): ملف فيه `zadClickable` ولسه فيه `.clickable` لازم يكون عنده الـimport.
     *
     * الغلطة دي **مش** بتبان في `git apply` ولا في أي بوابة — بتبان في الكومبايل بعد الدفع. والحالة كانت
     * سليمة (صفر ملف ناقص) **بلا بوابة تحميها**، والحالة السليمة بلا بوابة بتتكسّر بعد أسبوع ومحدش يعرف.
     */
    @Test fun aFileThatStillCallsClickableKeepsItsImport() {
        val missing = LinkedHashMap<String, String>()
        for (f in files()) {
            if (lostClickableImport(f.readText())) {
                missing[f.name] = "بيستخدم .clickable وبلا import androidx.compose.foundation.clickable"
            }
        }
        assertTrue(
            "ملفات بتستخدم .clickable وفقدت الـimport (ده خطأ كومبايل مش ذوق): $missing",
            missing.isEmpty(),
        )
    }

    /** كاناري: الحالتين اللي الفحص لازم يفرّق بينهم، على نفس الدالة. */
    @Test fun theImportCanaryCatchesBothDirections() {
        val without = "package x\nfun f(m: Modifier) { m.clickable { } }\n"
        val with = "package x\nimport androidx.compose.foundation.clickable\nfun f(m: Modifier) { m.clickable { } }\n"
        val commented = "package x\n// m.clickable { }\nfun f() { }\n"
        assertTrue("كاناري: ملف بيستخدم .clickable بلا import ما اتلقطش", lostClickableImport(without))
        assertFalse("كاناري: ملف معاه الـimport اتلقط غلط", lostClickableImport(with))
        assertFalse("كاناري: تعليق فيه .clickable اتحسب استخدام", lostClickableImport(commented))
    }

    /**
     * 2026-12-12 (بند D-03): الفحص التانى كان **اتجاه واحد** — «بينده وبلا import» بس.
     * الاستيراد الميّت (import بلا أى نداء) كان بيعدّى بصمت، والعدد المقيس كان **١٦ ملف**.
     * الفحص ده بيقيس الاتجاه التانى بنفس الدالة-المساعدة على الكود المنزوع منه التعليقات والـimport.
     */
    private fun deadClickableImport(raw: String): Boolean =
        raw.lineSequence().any { it.trim() == "import androidx.compose.foundation.clickable" } &&
            !code(raw).contains("clickable")

    @Test fun aDeadClickableImportIsAlsoAFailure() {
        val dead = LinkedHashMap<String, String>()
        for (f in files()) if (deadClickableImport(f.readText())) dead[f.name] = "import بلا أى .clickable"
        assertTrue("استيراد ميّت (بيزود الـAPK وبيلغبط القارئ، ومش بيتحسب مخالفة): $dead", dead.isEmpty())
    }

    /** كاناري على نفس الدالة: التلات حالات لازم تتفصل. */
    @Test fun theDeadImportCanaryCatchesAllThreeCases() {
        assertTrue(
            "كاناري: import بلا نداء ما اتلقطش",
            deadClickableImport("package x\nimport androidx.compose.foundation.clickable\nfun f() { }\n"),
        )
        assertFalse(
            "كاناري: ملف فيه نداء + import اتلقط غلط",
            deadClickableImport("package x\nimport androidx.compose.foundation.clickable\nfun f(m: Modifier) { m.clickable { } }\n"),
        )
        assertFalse("كاناري: ملف بلا import وبلا نداء اتلقط غلط", deadClickableImport("package x\nfun f() { }\n"))
    }

    /**
     * كاناري على **نداء فعلي**: نص فيه `.clickable { }` و`TextButton(` لازم يتعدّوا مخالفتين،
     * ونداء `zadClickable` مش مخالفة. قبل كده الكاناري كانت بتثبت إن التعليقات والـimport مش كود —
     * بس مفيش كاناري بتثبت إن **النداء الحقيقي بيتلقط**. تست بيقول PASS وهو مش بيمسك نداء = بوابة بتكدب.
     */
    private fun rawSites(s: String): Int {
        val c = code(s)
        return rawPatterns.sumOf { r -> r.findAll(c).count() }
    }

    @Test fun canaryARealRawCallIsCaught() {
        assertEquals("نداء clickable خام ما اتلقطش", 1, rawSites("fun f(m: Modifier) { m.clickable { } }\n"))
        assertEquals("TextButton خام ما اتلقطش", 1, rawSites("fun f() { TextButton({ }) { Text(\"x\") } }\n"))
        assertEquals("zadClickable اتحسب مخالفة", 0, rawSites("fun f(m: Modifier) { m.zadClickable { } }\n"))
        assertEquals("ZadTextButton اتحسب مخالفة", 0, rawSites("fun f() { ZadTextButton({ }) { Text(\"x\") } }\n"))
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
