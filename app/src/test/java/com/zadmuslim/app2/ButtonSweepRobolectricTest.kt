/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.createComposeRule
// 2026-12-13: `onAllNodes` **دالة عضو** في `SemanticsNodeInteractionsProvider` مش extension في الحزمة،
// فالـimport ليها بيفشل بـ«Unresolved reference: onAllNodes» — والنداء `rule.onAllNodes(...)` شغال بدونها.
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * كل زرار على كل شاشة مسجّلة — يتضغط على **الـJVM** (Robolectric، بلا محاكي وبلا KVM) والنتيجة تتكتب.
 *
 * ليه الملف ده: `ZadButtonSweepTest` بيضغط على جهاز/محاكي، والرَنَر المجاني مش فيه KVM فالتست ما
 * اشتغلتش ولا مرة — يعني «صفر زرار ميت» كان استنتاج من تحليل ثابت مش قياس. الملف ده بيعمل نفس
 * الشغل على Robolectric جوّه رن التستات العادي، فالنمرة بقت من رن.
 *
 * الحكم لكل ضغطة:
 *   CHANGED     — الشجرة/المسار اتغيّروا بعد الضغط.
 *   NO_RESPONSE — مفيش أي تغيّر: الزرار **ميت**.
 *   GUARDED     — زرار تدميري (حذف/مسح/إعادة تعيين) مااتضغطش عن قصد، ومعلن في الـCSV.
 *   UNSTABLE    — الشاشة بتتغيّر لوحدها (ساعة/عدّاد)، فمفيش حكم على الضغطة.
 *
 * المخرجات: `build/test-out/screens/btn/<id>_<i>_{before,after}.png` + `screens/buttons_jvm.csv`
 * + سطر `ZAD_BUTTONS_JVM screens=... clicks=... changed=... dead=... guarded=... unstable=...`.
 *
 * الكاناري (جوّه نفس الملف، وشغّالة في نفس الرن):
 *   · شاشة فاضية مزروعة ⇒ فحص «الشاشة مش فاضية» لازم يفشل.
 *   · زرار بلا معالج مزروع ⇒ التصنيف لازم يقول NO_RESPONSE.
 * الاتنين بيقيسوا **الفحص نفسه**: لو الفحص بيعدّي الفاضي، التست ده بيحمرّ.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ButtonSweepRobolectricTest {

    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }

        /** أزرار بتمسح محتوى/إعدادات — الضغط عليها بيخرّب باقي القياس في نفس التشغيل. */
        val DESTRUCTIVE = listOf("حذف", "مسح", "إعادة تعيين", "إفراغ", "استعادة ضبط")

        const val NO_RESPONSE = "NO_RESPONSE"
        const val CHANGED = "CHANGED"
        const val GUARDED = "GUARDED"
        const val UNSTABLE = "UNSTABLE"

        /**
         * 2026-12-14 (أمر main): عنصر عند الحد — مختار بالفعل أو معطّل — فمفيش تغيير متوقّع منه.
         * «ناقص دقايق عند الصفر» و«اختيار بدون وهو المختار» و«الشهر الحالي وهو معروض» كلهم هنا.
         */
        const val NO_OP_AT_BOUNDARY = "NO_OP_AT_BOUNDARY"

        /** سقف انتظار تحميل المحتوى — أوسع من `UiWait.CAP_MS` (٦٠ث) لأن الشجرة بتحمّل حزمة محتوى كاملة. */
        const val CONTENT_WAIT_MS = 240_000L
    }

    @get:Rule val rule = createComposeRule()

    /**
     * 2026-12-14 (مقيس على ٣٣٠ صف): خانة الإدخال عندها `OnClick` (للتركيز)، فالهارنس كان بيعدّها «زرار»
     * وبيضغطها فما بيتغيّرش حاجة ⇒ ٥٣ من ١٣٦ «زرار ميت» كانت خانات إدخال، مش زرار.
     * الماتشر ده بيستثني أي عقدة عندها `SetText` من العدّ والضغط. الخانات ليها مسارها: `fillInputs()`.
     */
    private val CLICKABLE = SemanticsMatcher("قابل للضغط ومش خانة إدخال") { n ->
        n.config.contains(SemanticsActions.OnClick) && !n.config.contains(SemanticsActions.SetText)
    }

    /**
     * 2026-12-13 (كومبايل أحمر — COMPILE=FAIL مقيس): الاتنين كانوا متعرّفين **جوّه** التست،
     * و`shot()` دالة عضو فمش شايفاهم (Unresolved reference). اتنقلوا لمستوى الكلاس.
     */
    private val emptyShots = ArrayList<String>()
    private val shotFail = ArrayList<String>()

    /** نفس حل `GoldenScreensTest`: المحتوى بيتحمّل من `MainActivity`، والقاعدة هنا بلا activity. */
    @org.junit.Before fun bootForContent() {
        if (!Data.ready.value && !Data.loadFailed.value) {
            org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        }
    }

    // ---------------------------------------------------------------- أدوات القياس

    private fun walk(n: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(n)
        n.children.forEach { walk(it, out) }
    }

    private fun roots(): List<SemanticsNode> = rule.onAllNodes(isRoot()).fetchSemanticsNodes()

    /**
     * 2026-12-14 (أمر main): الشجرة كلها من **كل** الجذور. `firstRoot` حلّ كراش `onRoot()`، بس ساب
     * النافذة التانية برّه القياس: قوايم `DropdownMenu` (Picker في muezzin، اختيار السنة في MonthGrid)
     * بتفتح في نافذة تانية، والضغط عليها كان بيطلع NO_RESPONSE وهي بتفتح قايمة.
     * الصورة واللمس على الجذر الأول (`firstRoot`)، والنصوص/البصمة على الكل.
     */
    private fun allNodes(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        roots().forEach { walk(it, out) }
        return out
    }

    /** النصوص الظاهرة في الشجرة. شاشة بصفر نص = شاشة فاضية من ناحية المستخدم. */
    private fun visibleTexts(): List<String> = allNodes().mapNotNull { n ->
        val t = n.config.getOrNull(SemanticsProperties.Text)
        t?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() }
    }

    /** بصمة الشاشة: كل النصوص والتاجات بالترتيب — بتتغيّر لو الشاشة اتغيّرت أو الحالة اتحركت. */
    private fun fingerprint(): String = allNodes().joinToString("|") { n ->
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: ""
        val g = n.config.getOrNull(SemanticsProperties.TestTag) ?: ""
        // 2026-12-14: الحالة (مختار/مش مختار) كانت برّه البصمة، فأي عنصر بيغيّر لونه بس كان بيطلع
        // NO_RESPONSE وهو شغال. الحالة بقت جوه البصمة.
        val sel = n.config.getOrNull(SemanticsProperties.Selected)?.toString() ?: ""
        val sd = n.config.getOrNull(SemanticsProperties.StateDescription) ?: ""
        val tg = n.config.getOrNull(SemanticsProperties.ToggleableState)?.toString() ?: ""
        // 2026-12-14 (أمر main): مربعات prayerWeek بتحط «✓» في contentDescription لما تتعلّم —
        // ومن غيرها في البصمة، الضغطة كانت بتتكتب وتفضل NO_RESPONSE (٣٥ صف كاذب).
        val cd = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        (t + "#" + g + "#" + sel + "#" + sd + "#" + tg + "#" + cd).replace('\n', ' ')
    }

    private fun label(n: SemanticsNode): String {
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: ""
        val d = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        val g = n.config.getOrNull(SemanticsProperties.TestTag) ?: ""
        return (t + " " + d + " " + g).trim().replace(',', '،').replace('\n', ' ').take(80)
    }

    /**
     * الزرار بلا أي اسم (لا نص ولا contentDescription ولا testTag) — في الـCSV بيتكتب «زرار #رقم».
     * 2026-12-13 (قرار main): العدد ده يتقال لوحده، عشان «زرار #٣» في التقرير تبقى حالة معروفة مش غموض.
     */
    private fun unnamed(n: SemanticsNode): Boolean =
        // 2026-12-14: العنصر القابل للضغط اللي نصّه في أبناء (ListItem/Row ونصّه جوه) كان بيتحسب «بلا اسم»،
        // وده غلط: قارئ الشاشة بيقرا نص الأبناء. ٣٤ من ٦٩ «بلا اسم» كانوا صفوف قوايم بأسماء ظاهرة.
        // الاسم = نص العقدة أو نص أي ابن (بأي عمق) أو تاج.
        ownName(n).isBlank() && (n.config.getOrNull(SemanticsProperties.TestTag) ?: "").isBlank()

    /**
     * 2026-12-14 (عيب مقاس · رن 49194609820): كل الـ٧٠ شاشة وقعت بـ
     * `Failed: assertExists. Reason: Expected exactly '1' node but found '2' nodes`.
     * السبب: `rule.onRoot()` = `onNode(isRoot())`، وبيطلب **جذر واحد بالظبط**. الشاشة اللي فيها
     * حوار/نافذة (أو أي تركيب تاني) بتعمل جذر تاني، فالماتشر بيرمي قبل أي قياس — عشان كده
     * clicks=0 وscreen_failed=70 وPX_MISSING=330/330: الهارنس ما وصلش لأي صورة ولا ضغطة.
     * الحل: نختار الجذر الأول **صراحةً** بدل ما نفترض إن فيه واحد، ونطبع عددهم وحدودهم.
     */
    private fun firstRoot(tag: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        val roots = rule.onAllNodes(isRoot()).fetchSemanticsNodes()
        // 2026-12-14: الجذر اللي بيتقاس هو اللي فيه أكبر شجرة — `[0]` مش مضمون إنه نافذة الشاشة،
        // ولو الجذر التاني طلع الأول (نافذة قديمة/حوار) هنقيس شاشة فاضية ونسمّيها «بلا نص».
        var pick = 0
        if (roots.size > 1) {
            val sizes = roots.map { r -> ArrayList<SemanticsNode>().also { walk(r, it) }.size }
            pick = sizes.indices.maxByOrNull { sizes[it] } ?: 0
        }
        if (roots.size != 1) {
            // 2026-12-14 (main): لازم نعرف **إيه** الجذر التاني، مش بس إنه موجود. في رن الـ٣٣٠ صف
            // `onRoot()` كان شغال والنصوص اتقرت لـ٨٥ شاشة — فالجذر التاني جديد على الشجرة دي،
            // ويحتمل يكون نافذة/حوار بيروح للمستخدم. بنطبع: الحدود · أول نص · عدد الأبناء.
            println("ROOTS=" + roots.size + " at=" + tag + " picked=" + pick + " · " + roots.joinToString(" | ") { r ->
                val sub = ArrayList<SemanticsNode>().also { walk(r, it) }
                val firstText = sub.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { t -> t.text } }
                    .firstOrNull { it.isNotBlank() } ?: ""
                // `boundsInRoot` للجذر دايمًا نسبي لنفسه (٠٫٠) فالحدود مش بتفرّق بين النوافذ؛
                // `boundsInWindow` هي اللي بتقول النافذة التانية صغيرة (حوار) ولا الشاشة كلها.
                "boundsInWindow=" + r.boundsInWindow + " nodes=" + sub.size +
                    " text=" + firstText.take(40).replace('\n', ' ')
            })
        }
        return rule.onAllNodes(isRoot())[pick]
    }

    /** نص العقدة أو نص أبنائها — اللي قارئ الشاشة بيقراه فعلًا. */
    private fun ownName(n: SemanticsNode): String {
        val own = (n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: "") +
            (n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: "")
        if (own.isNotBlank()) return own.trim()
        return n.children.joinToString(" ") { ownName(it) }.trim()
    }

    /** بصمتين بلا ضغط: الشاشة اللي بتتغيّر لوحدها (ساعة/عدّاد) بتخلّي أي ضغطة تطلع CHANGED كذب. */
    private fun unstable(): Boolean {
        val a = fingerprint()
        Thread.sleep(120)
        rule.waitForIdle()
        return fingerprint() != a
    }

    /**
     * تصنيف ضغطة واحدة. دالة نقية عشان الكاناري يقدر يقيسها على حالة مزروعة.
     */
    /**
     * تصنيف ضغطة واحدة. الترتيب مقصود:
     * 1) المدمر بيوقف قبل أي حكم. 2) شاشة بتتحرك لوحدها ⇒ UNSTABLE مهما كانت البصمة (قبل كده زرار
     * ميت كان بيستخبّي جوه CHANGED). 3) تغيّر فعلي ⇒ CHANGED. 4) مفيش تغيير والعنصر عند الحد ⇒
     * NO_OP_AT_BOUNDARY. 5) الباقي ⇒ NO_RESPONSE.
     */
    private fun classify(
        label: String,
        before: String,
        after: String,
        navBefore: String?,
        navAfter: String?,
        moving: Boolean = false,
        boundary: Boolean = false,
    ): String = when {
        DESTRUCTIVE.any { label.contains(it) } -> GUARDED
        moving -> UNSTABLE
        after != before || navAfter != navBefore -> CHANGED
        boundary -> NO_OP_AT_BOUNDARY
        else -> NO_RESPONSE
    }

    /** العنصر عند الحد: مختار بالفعل، أو معطّل. */
    private fun atBoundary(n: SemanticsNode): Boolean =
        n.config.getOrNull(SemanticsProperties.Selected) == true ||
            n.config.getOrNull(SemanticsProperties.Disabled) != null

    /**
     * صورة + دليل إنها **فيها حبر**، مكتوبة في الشجرة المتعقَّبة (`screens/btn/`).
     * 2026-12-13: إطار أبيض أو أسود بيكتب PNG سليم وبيعدّي فحوص الحجم — البكسلات نفسها هي الدليل.
     * صورة فاضية أو مش مكتوبة = MISSING، مش PASS.
     */
    private var lastShotErr: String = ""

    private fun shot(name: String): Bitmap? {
        return try {
            val img = firstRoot("shot").captureToImage().asAndroidBitmap()
            val out = TestPaths.tracked("screens/btn/" + name + ".png")
            out.parentFile?.mkdirs()
            out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 90, it) }
            assertTrue("الصورة مش مكتوبة على القرص: " + out.path, out.isFile && out.length() > 0L)
            if (ink(img) == 0) emptyShots.add(name)
            img
        } catch (e: AssertionError) {
            throw e
        } catch (e: Throwable) {
            // 2026-12-14: سبب فشل الصورة كان بيروح على الـstdout اللي مش في الأرتيفاكت،
            // فـ٣٣٠ صف طلعوا px=-1 بلا سبب مكتوب. السبب دلوقتي بيتكتب في الـCSV نفسه.
            lastShotErr = (name + " " + e.javaClass.simpleName + ": " + (e.message ?: "")).replace('"', '\'').replace('\n', ' ').take(160)
            shotFail.add(name + "(" + e.javaClass.simpleName + ")")
            println("SHOT_FAIL $name ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    /**
     * بيكتب نص في كل خانة إدخال قبل الضغط.
     * 2026-12-13 (رن CI حقيقي): ٨٢ من ٩١ ضغطة طلعت NO_RESPONSE، وكلها أزواج (خانة إدخال + زرار «أضف»)
     * — الزرار مش ميت، هو محتاج نص. من غير الملء، الرقم بيكذب ويحوّل ٣١ شاشة لعطل وهمي.
     */
    private fun fillInputs(): Int {
        var filled = 0
        val n = try { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size } catch (e: Throwable) { 0 }
        for (j in 0 until n) {
            try {
                rule.onAllNodes(hasSetTextAction())[j].performTextReplacement("1")
                filled++
            } catch (e: Throwable) {
                try { rule.onAllNodes(hasSetTextAction())[j].performTextInput("1"); filled++ } catch (e2: Throwable) { }
            }
        }
        if (filled > 0) rule.waitForIdle()
        return filled
    }

    /** بكسلات مش خلفية (الخلفية = لون الكورنر) — عيّنة كل ٤ بكسل، رخيصة وكافية. */
    private fun ink(bmp: Bitmap): Int {
        val bg = bmp.getPixel(0, 0)
        var n = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) { if (bmp.getPixel(x, y) != bg) n++; x += 4 }
            y += 4
        }
        return n
    }

    /** كام بكسل اتغيّر بين صورتين — -1 لو المقاس مختلف (يعني مفيش مقارنة أصلًا). */
    private fun diffPx(a: Bitmap?, b: Bitmap?): Int {
        if (a == null || b == null || a.width != b.width || a.height != b.height) return -1
        var n = 0
        var y = 0
        while (y < a.height) {
            var x = 0
            while (x < a.width) { if (a.getPixel(x, y) != b.getPixel(x, y)) n++; x += 4 }
            y += 4
        }
        return n
    }

    // ---------------------------------------------------------------- الكاناري

    /** شاشة فاضية: الفحص لازم يشوف صفر نص. لو شاف نص، الفحص نفسه بايظ. */
    @Test fun canaryEmptyScreenIsCaught() {
        rule.setContent {
            MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                Box { /* مقصود: مفيش أي محتوى */ }
            }
        }
        rule.waitForIdle()
        val texts = visibleTexts()
        println("CANARY_EMPTY texts=" + texts.size)
        assertTrue("الفحص عدّى شاشة فاضية — الفحص نفسه بايظ (texts=" + texts.size + ")", texts.isEmpty())
    }

    /**
     * زرار بلا معالج: التصنيف لازم يقول NO_RESPONSE.
     *
     * 2026-12-13 (رن حقيقي 9d2cd17): النسخة القديمة كانت بتزرع `Button(onClick = {})` جوه Compose
     * وتدوّر عليه بـ`onAllNodes(hasClickAction())[0]` — وطلعت `Failed: assertExists`، يعني الكاناري
     * نفسه اللي وقع. والكاناري وظيفته يقيس **التصنيف**، مش يقيس Compose. النسخة دي بتقيس نفس الدالة
     * اللي القياس بيستخدمها (`classify`) على مدخلات مصنوعة، فما بتبقاش رهينة جذر Compose ولا تحميل بيانات.
     */
    @Test fun canaryDeadButtonIsClassifiedDead() {
        val dead = classify("زرار ميت", "a|b", "a|b", null, null)
        val alive = classify("زرار حي", "a|b", "a|c", null, null)
        val nav = classify("زرار بيودّي", "a|b", "a|b", null, "surah")
        println("CANARY_DEAD_BUTTON dead=" + dead + " alive=" + alive + " nav=" + nav)
        assertTrue("زرار بلا معالج اتصنّف " + dead + " مش " + NO_RESPONSE, dead == NO_RESPONSE)
        assertTrue("زرار بيغيّر الشجرة اتصنّف " + alive + " مش " + CHANGED, alive == CHANGED)
        assertTrue("زرار بينقل اتصنّف " + nav + " مش " + CHANGED, nav == CHANGED)
        // 2026-12-14: كاناري للنتيجتين الجديدتين — الحدّ والحركة.
        val edge = classify("ناقص عند الصفر", "a|b", "a|b", null, null, moving = false, boundary = true)
        val shaky = classify("زرار على شاشة بتتحرك", "a|b", "a|c", null, null, moving = true)
        println("CANARY_BOUNDARY edge=" + edge + " moving=" + shaky)
        assertTrue("عنصر عند الحد اتصنّف " + edge + " مش " + NO_OP_AT_BOUNDARY, edge == NO_OP_AT_BOUNDARY)
        assertTrue("ضغطة على شاشة متحركة اتصنّفت " + shaky + " مش " + UNSTABLE, shaky == UNSTABLE)
    }

    // ---------------------------------------------------------------- القياس الحقيقي

    @Test fun everyScreenHasContentAndEveryButtonHasAnEffect() {
        // 2026-12-13 (رن حقيقي 9d2cd17): المحتوى ما اتحمّلش في ٦٠ ثانية (ready=false failedFiles=0)
        // على شجرة بحزمة محتوى مدمجة — التحميل ما خلصش، ما فشلش. السقف هنا صريح ومقيس ومطبوع،
        // وميزانية الشاشات (٢٥ دقيقة) أكبر منه، فالسقف ده ما بياكلش القياس.
        // 2026-12-14 (رن 49170558721): `rule.waitUntil` **بيرمي** عند انتهاء السقف، فالسطر اللي بعده
        // ما بيطبعش أبدًا — يعني الرقم اللي بيقول «التحميل أخد كام» كان بيضيع بالظبط في الحالة اللي محتاجينه فيها.
        // الحلقة دي بتطبع كل ١٥ ثانية (باسم مرحلة `Packs.init` الحالية) وبتطبع السطر الأخير قبل أي assert،
        // فالرقم بيوصل سواء التحميل خلص أو السقف خلص.
        val contentT0 = System.nanoTime()
        var waited = 0L
        var mark = 0L
        while (!Data.ready.value && !Data.loadFailed.value && waited < CONTENT_WAIT_MS) {
            Thread.sleep(250)
            rule.waitForIdle()
            waited = (System.nanoTime() - contentT0) / 1_000_000
            if (waited / 15_000 > mark) {
                mark = waited / 15_000
                println("CONTENT_WAIT_SO_FAR ms=" + waited + " step=" + Packs.step +
                    " ready=" + Data.ready.value + " loadFailed=" + Data.loadFailed.value)
            }
        }
        println("CONTENT_WAIT ms=" + waited + " cap=" + CONTENT_WAIT_MS +
            " ready=" + Data.ready.value + " loadFailed=" + Data.loadFailed.value + " step=" + Packs.step)
        // 2026-12-14 (أمر main): ErrLog بيكتب في ملف في تخزين التطبيق مش في stdout (Guard.kt:44)،
        // فسطور `Packs.init` عمرها ما كانت هتظهر في أرتفاكت button-sweep. طبعة واحدة تنقلها للّوج.
        ErrLog.snapshot().forEach { println("ERRLOG " + it) }
        assertTrue("content load failed: ready=" + Data.ready.value + " failedFiles=" + Data.failedFiles.value,
            Data.ready.value)
        CorpusImport.skipped = true

        val only = System.getProperty("sweep.ids")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
        val all = Registry.all()
        val base = if (only == null) all else all.filter { it.id in only }
        /* 2026-12-14 (قرار main، مقيس): ٢٩ دقيقة على ٢٨٠ شاشة = ٦.٢ ثانية/شاشة، والجوب مسقوف ٣٥ دقيقة.
           التقسيم بالـindex على الكل بالتساوي — مش بالاسم ولا بنوع الشاشة، عشان التوزيع يبقى مضمون. */
        val shardIdx = (System.getProperty("sweep.shard")?.toIntOrNull() ?: 0).coerceAtLeast(0)
        val shards = (System.getProperty("sweep.shards")?.toIntOrNull() ?: 1).coerceAtLeast(1)
        val screens = if (shards <= 1) base else base.filterIndexed { i, _ -> i % shards == shardIdx }
        println("SWEEP_SHARD shard=" + shardIdx + "/" + shards + " screens=" + screens.size + " of=" + base.size)
        assertTrue("مفيش شاشة مسجّلة (registry=" + all.size + ")", screens.isNotEmpty())

        val current = mutableStateOf(screens.first())
        val gen = mutableIntStateOf(0)
        rule.setContent {
            MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                // key بالجيل: كل ضغطة بتاخد تكوين جديد، فحالة remember ما بتتسرّبش من ضغطة للتانية
                key(current.value.id, gen.intValue) { Box { current.value.content() } }
            }
        }

        // 2026-12-14 (قرار main): الحاسم هو **إمتى** ظهر الجذر التاني: قبل أي شاشة = الهارنس/الـrule،
        // وأثناء شاشة معيّنة = نافذة التطبيق. السطر ده بيتطبع مرة واحدة قبل اللوب.
        rule.waitForIdle()
        run {
            val rs = rule.onAllNodes(isRoot()).fetchSemanticsNodes()
            println("ROOTS_AT_START=" + rs.size + " · " + rs.joinToString(" | ") { r ->
                val sub = ArrayList<SemanticsNode>().also { walk(r, it) }
                "boundsInWindow=" + r.boundsInWindow + " nodes=" + sub.size
            })
        }

        // سقف لكل شاشة: الشاشة الواحدة ممكن يكون فيها عشرات المواقع، والـshard في الـCI مسقوف بـ١٨
        // دقيقة. اللي بيتقصّ **بيتعدّ ويتطبع**، مش بيتشال بصمت.
        val maxPerScreen = (System.getProperty("sweep.max")?.toIntOrNull() ?: 40).coerceAtLeast(1)
        var trimmed = 0
        // ميزانية وقت: الشِرد في الـCI مسقوف ١٨ دقيقة **لكل الكلاسات**، و٢٨٠ شاشة × لحد ٤٠ ضغطة
        // ممكن ياكلوها كلها. لو الميزانية خلصت بنوقف ونعلن `truncated` ونفشل — «قياس ناقص» مش «صفر ميت».
        // 2026-12-13: ٨ دقايق خلصت عند شاشة ٢٧٦ من ٢٧٨ في الرن الحقيقي — والملء بيزوّد الوقت،
        // فالافتراضي بقى ٢٠، و`-Dsweep.budgetMin` بيوصّل قيمة الـCI (build.gradle.kts بيمرّرها).
        val budgetMs = (System.getProperty("sweep.budgetMin")?.toIntOrNull() ?: 20) * 60_000L
        val startedAt = System.currentTimeMillis()
        var truncated = false

        /* 2026-12-14 (قرار main): الصفوف كانت بتتجمّع في الذاكرة وتتكتب في الآخر — فأي قتل للجوب
           (٣٥ دقيقة · OOM · إلغاء) كان بيضيّع كل القياس. دلوقتي الصف بيتكتب ويتعمله flush فور ما يخلص:
           اقتل الجوب في النص، والملف فيه عدد صفوف = عدد الضغطات اللي خلصت فعلًا. */
        val suffix = if (shards <= 1) "" else ".shard" + shardIdx
        val csv = TestPaths.tracked("screens/buttons_jvm" + suffix + ".csv")
        csv.parentFile?.mkdirs()
        val csvOut = java.io.BufferedWriter(java.io.OutputStreamWriter(csv.outputStream(), Charsets.UTF_8))
        csvOut.write("screen,index,label,outcome,px,filled,named,shot_err\n"); csvOut.flush()
        val zeroOut = TestPaths.tracked("screens/buttons_zero" + suffix + ".tsv")
        zeroOut.parentFile?.mkdirs()
        val zeroWriter = java.io.BufferedWriter(java.io.OutputStreamWriter(zeroOut.outputStream(), Charsets.UTF_8))
        zeroWriter.write("screen\tvisible_texts\n"); zeroWriter.flush()
        val textless = ArrayList<String>()
        var clicks = 0
        var changed = 0
        var dead = 0
        var guarded = 0
        var unstableRows = 0
        var noopRows = 0
        var disambiguated = 0
        val tagCollisions = ArrayList<String>()
        val tagOrdinal = HashMap<Int, String>()
        val deadList = ArrayList<String>()
        // 2026-12-13: من ٢٧٦ شاشة اتفتحت في الرن، ٥٠ بس كان فيها عنصر قابل للضغط. الـ٢٢٦ الباقيين
        // لازم يطلعوا بالاسم عشان يتفرّقوا: شاشة عرض مقصودة (قايمة مسموحة بسبب) ولا شاشة مكسورة.
        val zeroClick = ArrayList<String>()
        // 2026-12-14 (قرار main): hasClickAction() ما بيشوفش pointerInput/detectTapGestures.
        // الشاشة الإيمائية (خريطة العالم) كانت هتتحسب «صفر عنصر» وهي شغّالة. دي بتتفصل لوحدها.
        val gestureOnly = ArrayList<String>()
        // 2026-12-14 (پاتش sweep-shard-atomic): شاشة وقعت في try/catch بتتسمى، مش تضيّع الرن كله.
        val screenFailed = ArrayList<String>()
        var unnamedCount = 0
        val unnamedList = ArrayList<String>()

        // 2026-12-21 (مقاس، رن 50747890296): الرسالة كانت بتقول «trimmed=35» ومش بتقول أنهي ٣٥ شاشة،
        // فالفشل كان بيدفن الشاشات اللي ما اتقاستش. الأسماء بتتجمع هنا وبتتحط في رسالة الـassert.
        val notMeasured = ArrayList<String>()
        for ((screenIdx, def) in screens.withIndex()) {
            if (System.currentTimeMillis() - startedAt > budgetMs) {
                truncated = true
                screens.drop(screenIdx).forEach { notMeasured.add(it.id) }
                break
            }
            try {
            gen.intValue = gen.intValue + 1
            current.value = def
            Nav.target = null
            rule.waitForIdle()

            // 2026-12-14 (قرار main): التكرار الشرعي (ayahNow_open على ٦ شرائح) **بيترقّم** بدل ما يفشل:
            // التاج في التقرير بيبقى `ayahNow_open#0..#5`، و`ZAD_TAG_DISAMBIGUATED` بيقول كام واحد اترقّم.
            // الفشل على التصادم الحقيقي بس: نفس التاج على عقدتين بنص أو دور مختلف ⇒ زرارين بيتباعوا كواحد.
            tagOrdinal.clear()
            run {
                val byTag = HashMap<String, MutableList<SemanticsNode>>()
                rule.onAllNodes(CLICKABLE).fetchSemanticsNodes().forEach { n ->
                    val g = n.config.getOrNull(SemanticsProperties.TestTag) ?: return@forEach
                    byTag.getOrPut(g) { ArrayList() }.add(n)
                }
                byTag.forEach { (g, nodes) ->
                    if (nodes.size < 2) return@forEach
                    disambiguated += nodes.size
                    val names = nodes.map { ownName(it) }.toSet()
                    val roles = nodes.map { it.config.getOrNull(SemanticsProperties.Role)?.toString() ?: "" }.toSet()
                    if (names.size > 1 || roles.size > 1) {
                        tagCollisions.add(def.id + " tag=" + g + " ×" + nodes.size +
                            " names=" + names.joinToString("/") + " roles=" + roles.joinToString("/"))
                    }
                    nodes.forEachIndexed { k, n -> tagOrdinal[n.id] = g + "#" + k }
                }
            }

            val texts = visibleTexts()
            if (texts.isEmpty()) textless.add(def.id)

            val moving = unstable()
            val n = rule.onAllNodes(CLICKABLE).fetchSemanticsNodes().size
            val rawClicks = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().size
            if (rawClicks > n) println("INPUTS_SKIPPED " + def.id + " " + (rawClicks - n))
            println("SWEEP_SCREEN id=" + def.id + " clicks=" + n + " texts=" + texts.size + " unstable=" + moving)
            shot(def.id + "_screen")

            if (n == 0) {
                // لمسة واحدة في نص الشاشة: لو البصمة اتغيّرت، الشاشة بتستجيب للمس لكن مالهاش OnClick.
                val beforeTap = fingerprint()
                var gesture = false
                try {
                    firstRoot("click").performTouchInput { click(center) }
                    rule.waitForIdle()
                    gesture = fingerprint() != beforeTap
                } catch (e: Throwable) {
                    gesture = false
                }
                if (gesture) {
                    gestureOnly.add(def.id)
                    println("GESTURE_ONLY " + def.id + " texts=" + texts.size)
                } else {
                    zeroClick.add(def.id + "\t" + texts.size)
                    // flush شاشة بشاشة: قتل الجوب مبيضيّعش القياس
                    zeroWriter.write(def.id + "\t" + texts.size + "\n")
                    zeroWriter.flush()
                }
            }
            if (n > maxPerScreen) {
                trimmed += n - maxPerScreen
                println("SWEEP_TRIM " + def.id + " clicks=" + n + " cap=" + maxPerScreen)
            }
            for (i in 0 until minOf(n, maxPerScreen)) {
                // إعادة فتح الشاشة قبل كل ضغطة: الضغطة اللي قبلها ممكن تكون نقلت مكان تاني
                gen.intValue = gen.intValue + 1
                current.value = def
                Nav.target = null
                rule.waitForIdle()
                if (rule.onAllNodes(CLICKABLE).fetchSemanticsNodes().size <= i) continue

                // النص الأول، وبعدين البصمة: الضغط بيحصل على شاشة فيها محتوى، مش على خانة فاضية.
                val filled = fillInputs()
                val before = fingerprint()
                val navBefore = Nav.target
                val node = rule.onAllNodes(CLICKABLE).fetchSemanticsNodes()[i]
                val lbl = label(node) + (tagOrdinal[node.id]?.let { " ~" + it } ?: "")
                if (unnamed(node)) { unnamedCount++; unnamedList.add(def.id + " #" + i) }
                lastShotErr = ""
                val beforeBmp = shot(def.id + "_" + i + "_before")
                val verdict = try {
                    rule.onAllNodes(CLICKABLE)[i].performSemanticsAction(SemanticsActions.OnClick)
                    rule.waitForIdle()
                    classify(lbl, before, fingerprint(), navBefore, Nav.target, moving = moving, boundary = atBoundary(node))
                } catch (e: Throwable) {
                    println("CLICK_FAIL " + def.id + " i=" + i + " " + e.javaClass.simpleName + ": " + e.message)
                    "CLICK_FAILED"
                }
                val afterBmp = shot(def.id + "_" + i + "_after")
                // اتغيروا فعلًا؟ عمود مقيس، مش استنتاج من شجرة الـsemantics وحدها.
                val px = diffPx(beforeBmp, afterBmp)
                csvOut.write(def.id + "," + i + ",\"" + lbl + "\"," + verdict + "," + px + "," + filled + "," + (if (unnamed(node)) 0 else 1) + ",\"" + lastShotErr + "\"\n")
                csvOut.flush()
                clicks++
                when (verdict) {
                    CHANGED -> changed++
                    GUARDED -> guarded++
                    NO_RESPONSE -> { dead++; deadList.add(def.id + " #" + i + " «" + lbl + "»") }
                    NO_OP_AT_BOUNDARY -> noopRows++
                    UNSTABLE -> unstableRows++
                }
                if (moving && verdict == CHANGED) unstableRows++
            }
            } catch (e: Throwable) {
                // شاشة واحدة بترمي كانت بتقتل الرن كله (رن b51f992: ٢٩ دقيقة وبلا ملخّص).
                // 2026-12-14 (طلب main): الستاك كان بيضيع — الـcatch كان بيحفظ الاسم والرسالة بس.
                val why = e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")
                val stack = e.stackTrace.take(10).joinToString(" ← ") {
                    it.className.substringAfterLast('.') + "." + it.methodName + "(" + it.fileName + ":" + it.lineNumber + ")"
                }
                screenFailed.add(def.id + "(" + why + " · " + stack + ")")
                println("SCREEN_FAILED " + def.id + " " + why)
                println("SCREEN_FAILED_STACK " + def.id + " " + stack)
            }
        }
        csvOut.close()
        zeroWriter.close()

        // الملفين اتكتبوا ويتعملهم flush شاشة بشاشة فوق — مفيش كتابة نهائية تضيع لو الجوب اتقتل.
        // 2026-12-14: الأسطر دي كانت على الـstdout بس، والـstdout مش في الأرتيفاكت (٠ سطر SWEEP_SCREEN
        // في الـlog اللي وصلنا) — فالملخّص كان موجود ومش مقروء. بيتكتب دلوقتي ملف جوه مجلد الأرتيفاكت.
        val summary = TestPaths.tracked("screens/buttons_jvm" + suffix + "_summary.txt")
        val sumOut = java.io.BufferedWriter(java.io.OutputStreamWriter(summary.outputStream(), Charsets.UTF_8))
        fun say(line: String) { println(line); sumOut.write(line + "\n"); sumOut.flush() }
        say("ZAD_ZERO_CLICK=" + zeroClick.size + " من " + screens.size)
        say("ZAD_UNNAMED=" + unnamedCount + " من " + clicks + " ضغطة" +
            (if (unnamedList.isEmpty()) "" else " | " + unnamedList.joinToString(" ")))
        // TODO(BAD_ROWS): بعد ما bundle الـqtools ينزل، السطر ده بيتضاف هنا — العدّاد من مكان واحد
        // (`QTools.tableRejected: List<String>`، معرّف كل صف مرفوض، مش Int):
        //   say("ZAD_BAD_ROWS=" + QTools.tableRejected.size +
        //       (if (QTools.tableRejected.isEmpty()) "" else " " + QTools.tableRejected.joinToString(" | ")))
        if (disambiguated > 0) say("ZAD_TAG_DISAMBIGUATED=" + disambiguated)
        if (tagCollisions.isNotEmpty()) say("ZAD_TAG_COLLISION=" + tagCollisions.joinToString(" | "))
        say("ZAD_BUTTONS_JVM shard=" + shardIdx + "/" + shards + " screens=" + screens.size + " clicks=" + clicks + " changed=" + changed +
            " dead=" + dead + " noop_boundary=" + noopRows + " guarded=" + guarded + " unstable=" + unstableRows +
            " tag_collisions=" + tagCollisions.size + " disambiguated=" + disambiguated + " textless=" + textless.size +
            " gesture_only=" + gestureOnly.size + " screen_failed=" + screenFailed.size +
            " trimmed=" + trimmed + " cap=" + maxPerScreen + " truncated=" + truncated +
            " elapsedMs=" + (System.currentTimeMillis() - startedAt))
        if (deadList.isNotEmpty()) say("ZAD_DEAD_BUTTONS=" + deadList.joinToString(" | "))
        if (screenFailed.isNotEmpty()) say("ZAD_SCREEN_FAILED=" + screenFailed.joinToString(" | "))
        if (notMeasured.isNotEmpty()) say("ZAD_NOT_MEASURED=" + notMeasured.joinToString(" | "))

        sumOut.close()
        assertTrue(
            "القياس ناقص: الميزانية " + budgetMs / 60_000 + " دقيقة خلصت قبل آخر شاشة " +
                "(screens=" + screens.size + " trimmed=" + trimmed +
                " · مش مقاسة: " + notMeasured.joinToString(",") + ") — " +
                "ارفع sweep.budgetMin أو قسّم بـ-Dsweep.ids. الرقم الجزئي مش رقم.",
            !truncated)
        assertTrue("صور فاضية أو مش مكتوبة (MISSING مش PASS): " + (emptyShots + shotFail), emptyShots.isEmpty() && shotFail.isEmpty())
        assertTrue("شاشات بلا أي نص ظاهر: " + textless, textless.isEmpty())
        assertTrue("الهارنس ما ضغطش ولا زرار (screens=" + screens.size + ")", clicks > 0)
        assertTrue("تصادم تاجات (نفس التاج بنص أو دور مختلف): " + tagCollisions, tagCollisions.isEmpty())
        assertTrue("أزرار ميتة (مفيش أي أثر للضغط): " + deadList, deadList.isEmpty())
    }
}
