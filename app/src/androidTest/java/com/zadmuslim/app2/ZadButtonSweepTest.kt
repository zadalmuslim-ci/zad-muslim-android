/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * كل زرار على كل شاشة مسجّلة — يتضغط، والنتيجة تتكتب.
 *
 * 2026-12-13 (طلب محمد: «كل زرار يتضغط، وكل ضغطة معاها صورة + نتيجة (فتح شاشة / مفيش استجابة / كراش)»).
 *
 * الفرق عن `ZadLiveSweepTest`: ده بيقيس الشكل (قص/خروج/هدف لمس) وما بيضغطش زراير.
 * ده بيضغط كل عقدة عليها `OnClick` جوّه الشاشة المفتوحة، ويطلّع صف لكل ضغطة.
 *
 * النتيجة واحدة من تلاتة:
 *   CHANGED      — شجرة الـsemantics اتغيّرت بعد الضغط (فتح شاشة أو غيّر حالة).
 *   NO_RESPONSE  — مفيش أي تغيّر: الزرار ده **ميت** من ناحية السلوك.
 *   GUARDED      — زرار تدميري (حذف/مسح/إعادة تعيين) مااتضغطش عن قصد، واسمه مكتوب في الـCSV.
 * الكراش مش صف في الـCSV: العملية بتموت، والـrunner بيسجّل فشل، وآخر سطر `BTN_PRESS` في اللوج
 * بيسمّي الزرار اللي قتل الجوب. مفيش طريقة تكتب صف بعد موت العملية.
 *
 * الصور: `screens/btn_<id>_<i>_before.png` و`_after.png` — بيتسحبوا مع باقي `screens/` في الـworkflow.
 * الأرقام: `screens/buttons.csv` + سطر `ZAD_BUTTONS pressed=... total=... dead=... guarded=...`.
 *
 * الفلتر: `-e zad.screens a,b,c` (نفس اللي في `ZadLiveSweepTest`) عشان التقسيم على جوبات.
 */
@RunWith(AndroidJUnit4::class)
class ZadButtonSweepTest {

    private companion object {
        /** أزرار بتمسح محتوى/إعدادات — الضغط عليها بيخرّب باقي القياس في نفس التشغيل. */
        val DESTRUCTIVE = listOf("حذف", "مسح", "إعادة تعيين", "إفراغ", "استعادة ضبط")
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val rows = ArrayList<String>()

    private fun walk(n: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(n)
        n.children.forEach { walk(it, out) }
    }

    /** نص العقدة + وصفها + تاجها، من غير فواصل تفسد الـCSV. */
    private fun label(n: SemanticsNode): String {
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: ""
        val d = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        val g = n.config.getOrNull(SemanticsProperties.TestTag) ?: ""
        return (t + " " + d + " " + g).trim().replace(',', '،').replace('\n', ' ').take(80)
    }

    /** بصمة الشاشة: كل النصوص والأوصاف والتاجات بالترتيب. بتتغيّر لو الشاشة اتغيّرت أو الحالة اتحركت. */
    private fun fingerprint(): String {
        val all = ArrayList<SemanticsNode>()
        walk(rule.onRoot().fetchSemanticsNode(), all)
        return all.joinToString("|") { label(it) }
    }

    private fun shot(id: String) {
        try {
            rule.runOnUiThread {
                val v = rule.activity.window.decorView
                if (v.width <= 0 || v.height <= 0) { println("SHOT_SKIP $id (0x0)"); return@runOnUiThread }
                val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(bmp))
                val dir = java.io.File(rule.activity.getExternalFilesDir(null), "screens").apply { mkdirs() }
                java.io.FileOutputStream(java.io.File(dir, id + ".png")).use {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it)
                }
            }
        } catch (e: Throwable) {
            println("SHOT_FAIL $id ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /**
     * 2026-12-13: شاشة فيها ساعة/عدّاد بتتغيّر **لوحدها** بين البصمتين، فأي ضغطة عليها تطلع
     * `CHANGED` كذب — وده أسوأ من `NO_RESPONSE` لأنه بيدّي شهادة حياة لزرار ميت.
     * القياس: بصمتين بلا أي ضغطة بينهم. اتغيّرت ⇒ الشاشة مش ثابتة، والحكم عليها `UNSTABLE`.
     */
    private fun unstable(): Boolean {
        val a = fingerprint()
        Thread.sleep(700)
        rule.waitForIdle()
        return fingerprint() != a
    }

    private fun backHome() {
        runCatching { rule.onNodeWithTag("back_home").performClick() }
        rule.waitForIdle()
    }

    private fun openScreen(id: String) {
        rule.onNodeWithTag("home_scroller").performScrollToNode(hasTestTag("home_" + id))
        rule.onNodeWithTag("home_" + id).performClick()
        rule.waitForIdle()
    }

    /** (الليبل، الإحداثي الأفقي، الإحداثي الرأسي) لكل عقدة عليها OnClick، بلا تكرار على نفس النقطة. */
    private fun targets(): List<Triple<String, Float, Float>> {
        val all = ArrayList<SemanticsNode>()
        walk(rule.onRoot().fetchSemanticsNode(), all)
        val out = ArrayList<Triple<String, Float, Float>>()
        val seen = HashSet<String>()
        for (n in all) {
            if (n.config.getOrNull(SemanticsActions.OnClick) == null) continue
            val b = n.boundsInRoot
            if (b.width <= 1f || b.height <= 1f) continue
            val cx = (b.left + b.right) / 2f
            val cy = (b.top + b.bottom) / 2f
            if (!seen.add("${cx.toInt()}:${cy.toInt()}")) continue
            out.add(Triple(label(n), cx, cy))
        }
        return out
    }

    @Test fun everyButtonOnEveryScreenIsPressed() {
        // نفس إصلاح `ZadLiveSweepTest`: عملية `am instrument` جديدة بترجّع شاشة استيراد المحتوى
        // (`CorpusImport.skipped` في الذاكرة مش على القرص)، فلازم دوسة «بعدين» قبل أي حاجة.
        runCatching {
            rule.waitUntil(timeoutMillis = 30_000) {
                rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty() ||
                    rule.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty()
            }
        }
        if (runCatching {
                rule.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        ) {
            println("BTN_SKIPPED_IMPORT")
            rule.onNodeWithTag("import_skip").performClick()
            rule.waitForIdle()
        }
        rule.waitUntil(timeoutMillis = 120_000) {
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("الشاشة الرئيسية ما فتحتش",
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty())

        val only = (System.getProperty("zad.screens")
            ?: InstrumentationRegistry.getArguments().getString("zad.screens"))
            ?.split(',')?.filter { it.isNotBlank() }
        val defs = Registry.all().filter { only == null || it.id in only }

        rows.add("screen,index,label,x,y,outcome")
        var pressed = 0
        var dead = 0
        var guarded = 0
        var unstableRows = 0
        for (d in defs) {
            backHome()
            // 2026-12-13: `continue` جوه onFailure (inline) = "break continue in inline lambdas" experimental
            // ⇒ :app:compileCiTestAndroidTestKotlin بيفشل (smoke run 49062670773). الفشل بيتقرا كـoutcome
            // وبعدين `continue` في جسم الحلقة نفسه — نفس السلوك بلا خاصية تجريبية.
            val opened = runCatching { openScreen(d.id) }
            if (opened.isFailure) {
                val err = opened.exceptionOrNull()
                println("BTN_SCREEN_UNREACHABLE ${d.id} ${err?.javaClass?.simpleName}: ${err?.message}")
                rows.add("${d.id},-1,\"UNREACHABLE\",0,0,UNREACHABLE")
                continue
            }
            val list = targets()
            val moving = unstable()
            if (moving) println("BTN_UNSTABLE_SCREEN ${d.id}")
            println("BTN_SCREEN id=${d.id} targets=${list.size} unstable=$moving")
            for ((i, t) in list.withIndex()) {
                // إعادة فتح الشاشة قبل كل ضغطة: الضغطة اللي قبلها ممكن تكون نقلت مكان تاني.
                backHome()
                if (runCatching { openScreen(d.id) }.isFailure) {
                    rows.add("${d.id},$i,\"${t.first}\",${t.second.toInt()},${t.third.toInt()},SCREEN_LOST")
                    continue
                }
                val before = fingerprint()
                shot("btn_${d.id}_${i}_before")
                if (moving) unstableRows++
                // زرار تدميري واحد بيمسح المحتوى بيخرّب باقي التشغيل كله، فبنسيبه **معلن**:
                // صف GUARDED في الـCSV بالاسم، والعدد في سطر ZAD_BUTTONS. مش تخطّي صامت.
                if (DESTRUCTIVE.any { t.first.contains(it) }) {
                    println("BTN_GUARDED screen=${d.id} i=$i label=${t.first}")
                    rows.add("${d.id},$i,\"${t.first}\",${t.second.toInt()},${t.third.toInt()},GUARDED")
                    guarded++
                    continue
                }
                println("BTN_PRESS screen=${d.id} i=$i label=${t.first} at=${t.second.toInt()},${t.third.toInt()}")
                rule.onRoot().performTouchInput { click(Offset(t.second, t.third)) }
                rule.waitForIdle()
                val after = fingerprint()
                // شاشة بتتحرك لوحدها: مفيش حكم على الضغطة — بتتسجّل UNSTABLE وبتتحسب لوحدها.
                val outcome = when {
                    moving -> "UNSTABLE"
                    after == before -> "NO_RESPONSE"
                    else -> "CHANGED"
                }
                shot("btn_${d.id}_${i}_after")
                rows.add("${d.id},$i,\"${t.first}\",${t.second.toInt()},${t.third.toInt()},$outcome")
                pressed++
                if (outcome == "NO_RESPONSE") dead++
            }
        }

        val dir = java.io.File(rule.activity.getExternalFilesDir(null), "screens").apply { mkdirs() }
        java.io.File(dir, "buttons.csv").writeText(rows.joinToString("\n") + "\n")
        val total = rows.size - 1
        val unreachable = rows.count { it.endsWith(",UNREACHABLE") }
        println("ZAD_BUTTONS pressed=$pressed total=$total dead=$dead guarded=$guarded unstable=$unstableRows unreachable=$unreachable screens=${defs.size}")
        // 2026-12-13: الهارنس اللي بيخلص على صفر ضغطة كان بيفضل أخضر — بوابة على صفر مدخلات مش بوابة.
        assertTrue("الهارنس ما ضغطش ولا زرار (screens=${defs.size})", pressed > 0)
        assertTrue("كل الشاشات غير قابلة للفتح ($unreachable/${defs.size})", unreachable < defs.size)
    }
}
