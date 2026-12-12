/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * عدّاد أزرار: كل شاشة مسجّلة، كل عنصر عليها عنده `testTag` و`OnClick`، يتضغط **مرة**.
 *
 * ليه الاختبار ده موجود: `ZadLiveSweepTest` بيفتح كل شاشة ويرجّع، وده بيثبت إن الشاشة بتفتح —
 * **مش** إن الزراير جوّاها متوصّلة. قبل الملف ده كان في الشجرة كلها **٢ `performClick` بس**
 * (`home_<id>` و`back_home`). الرقم ده كان بيقرا كأن «الزراير متغطية» وهو مش كده.
 *
 * القواعد اللي الاختبار بيمشي عليها:
 *  1. بياخد الشاشة من `Registry.all()` — نفس مصدر `ZadLiveSweepTest`، مش قايمة مكتوبة بالإيد.
 *  2. **بيدخل الشاشة من جديد قبل كل ضغطة** (مش بيكمل على حالة متغيّرة)، وبيرجع لـ`home` بعدها.
 *  3. بيطبع `ZAD_BTN screen=<id> clickables=<n> untagged=<n>` لكل شاشة، و`ZAD_BTN_TOTAL` في الآخر،
 *     ويكتب CSV في `build/reports/zad-button-sweep.csv` — الأرقام من التشغيل مش من الملف.
 *  4. **أي ضغطة ترمي استثناء أو تسيب الشاشة فاضية ⇒ التست يفشل بالاسم** (`شاشة/زرار`)،
 *     وبيتكتب PNG للحالة اللي فشلت زي ما هي.
 *  5. `untagged` = عنصر قابل للضغط **مفيش عليه `testTag`** ⇒ مش ممكن يتضغط بشكل محدَّد.
 *     ده مش فشل في التطبيق، ده ثغرة تغطية، وبيتعدّ ويطلع في اللوج.
 *  6. `offscreen` = العنصر موجود بس مش معروض (جوّه سكرول مثلًا) والضغط عليه مستحيل من غير تمرير.
 *     **مش بيتحسب فشل** (الفشل هنا هيبقى عيب في الهارنس مش في التطبيق) وبيتعدّ لوحده.
 *
 * الأمان: أي زرار اسمه بيوحي بحذف/شراء/دفع/إرسال/مشاركة/تصفير **ما بيتضغطش**، وبيتسجّل
 * `skipped` مع السبب. السكيب صريح في الكود والـCSV — مش صامت.
 *
 * محتاج نفس اعتماديات `ZadLiveSweepTest`: `ui-test-junit4` و`androidx.test.ext:junit`
 * و`testInstrumentationRunner = AndroidJUnitRunner`.
 */
@RunWith(AndroidJUnit4::class)
class ZadButtonSweepTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val rows = ArrayList<String>()
    private val failures = ArrayList<String>()

    private var screens = 0
    private var clickables = 0
    private var untagged = 0
    private var attempted = 0
    private var skipped = 0
    private var offscreen = 0
    private var failed = 0
    private var invariantBreaks = 0
    private var pressedTotal = 0

    /** سقف لكل شاشة عشان تشغيل بايظ ما يستهلكش الـ١٢٠ دقيقة كلها. بيتطبع لو اشتغل. */
    private val maxPerScreen = 40

    /**
     * 2026-12-12: قايمة منع صريحة. المطابقة على substring في الـtag (lowercase).
     * لو زرار خطير مش في القايمة، اسمه هيتضغط — فالقايمة دي محتاجة مراجعة كل ما شاشة جديدة تتضاف.
     */
    private val dangerous = listOf(
        "delete", "remove", "clear", "reset", "erase", "wipe", "uninstall", "format",
        "purchase", "buy", "subscribe", "checkout", "pay", "donate",
        "send", "share", "export", "import", "post", "upload",
        "حذف", "مسح", "شراء", "اشتراك", "دفع", "ارسال", "إرسال", "مشاركة", "تصفير", "اعادة", "إعادة"
    )

    private data class Btn(val tag: String, val index: Int)

    private fun walk(n: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(n)
        n.children.forEach { walk(it, out) }
    }

    private fun isClickable(n: SemanticsNode) = n.config.getOrNull(SemanticsActions.OnClick) != null

    private fun tagOf(n: SemanticsNode): String? = n.config.getOrNull(SemanticsProperties.TestTag)

    private fun atHome() =
        rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty()

    private fun bodyThrew() =
        rule.onAllNodesWithTag("screen_body_fallback").fetchSemanticsNodes().isNotEmpty()

    /** يقفل الشاشة اللي فتحت بالضغط (حوار، تفاصيل، أي حاجة) ويرجع للرئيسية. */
    private fun recoverToHome() {
        repeat(5) {
            if (atHome()) return
            if (rule.onAllNodesWithTag("back_home").fetchSemanticsNodes().isNotEmpty()) {
                rule.onAllNodesWithTag("back_home")[0].performClick()
            } else {
                rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            }
            rule.waitForIdle()
        }
    }

    private fun openScreen(id: String) {
        rule.onNodeWithTag("home_scroller").performScrollToNode(hasTestTag("home_" + id))
        rule.onNodeWithTag("home_" + id).performClick()
        rule.waitForIdle()
    }

    /** كل عنصر قابل للضغط على الشاشة المفتوحة، مرتَّب بترتيب الشجرة، مع رقم التكرار لو الـtag مكرّر. */
    private fun collectButtons(): Pair<List<Btn>, Int> {
        val all = ArrayList<SemanticsNode>()
        walk(rule.onRoot().fetchSemanticsNode(), all)
        val seen = HashMap<String, Int>()
        val out = ArrayList<Btn>()
        var noTag = 0
        for (n in all) {
            if (!isClickable(n)) continue
            val t = tagOf(n)
            if (t.isNullOrBlank()) { noTag++; continue }
            // أزرار التنقل نفسها بتتغطى في ZadLiveSweepTest — هنا بنقيس اللي جوّه الشاشة.
            if (t == "back_home" || t.startsWith("home_")) continue
            val i = seen[t] ?: 0
            seen[t] = i + 1
            out.add(Btn(t, i))
        }
        return out to noTag
    }

    private fun dangerReason(tag: String): String? {
        val t = tag.lowercase()
        for (w in dangerous) if (t.contains(w)) return "الاسم فيه '$w' — محتاج ضغطة متعمّدة مش سويب"
        return null
    }

    private fun safeName(s: String) = s.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(64)

    /** نفس فكرة `ZadLiveSweepTest.shot`: الـdecorView لـPNG في مجلد التطبيق الخارجي، والـworkflow بيسحبها. */
    private fun shot(id: String) {
        try {
            rule.runOnUiThread {
                val v = rule.activity.window.decorView
                if (v.width <= 0 || v.height <= 0) { println("SHOT_SKIP $id (0x0)"); return@runOnUiThread }
                val bmp = android.graphics.Bitmap.createBitmap(
                    v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888
                )
                v.draw(android.graphics.Canvas(bmp))
                // لازم `screens/` مش مجلد جديد: emulator-matrix.yml بيسحب
                // `/sdcard/Android/data/$APP_ID/files/screens/.` بس (سطر 256)، وأي مجلد تاني
                // الصور بتضيع والـjob بيقول SHOTS=<عدد أقل> من غير ما حد يعرف ليه.
                val dir = File(rule.activity.getExternalFilesDir(null), "screens").apply { mkdirs() }
                FileOutputStreamCompat.write(File(dir, id + ".png"), bmp)
            }
        } catch (e: Throwable) {
            println("SHOT_FAIL $id ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** صغير عشان ما نكررش كود الـcompress في مكانين. */
    private object FileOutputStreamCompat {
        fun write(f: File, bmp: android.graphics.Bitmap) {
            java.io.FileOutputStream(f).use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it)
            }
        }
    }

    private fun isNotDisplayed(e: Throwable): Boolean {
        val m = (e.message ?: "").lowercase()
        return m.contains("not displayed") || m.contains("not visible") || m.contains("is not displayed")
    }

    @Test fun everyButtonOnEveryScreenIsPressedOnce() {
        rule.waitUntil(timeoutMillis = 120_000) {
            atHome() || rule.onAllNodesWithTag("load_failed").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "الرئيسية ما فتحتش: البيانات مش محمّلة",
            atHome()
        )

        val only = (System.getProperty("zad.screens")
            ?: androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("zad.screens"))
            ?.split(',')?.filter { it.isNotBlank() }
        val defs = Registry.all().filter { only == null || it.id in only }

        rows.add("screen,index,tag,status,reason")

        for (d in defs) {
            screens++
            openScreen(d.id)
            val (btns, noTag) = collectButtons()
            clickables += btns.size
            untagged += noTag
            println("ZAD_BTN_COLLECT screen=${d.id} clickable=${btns.size} untagged=$noTag")

            // 2026-12-12 (شرط main): كل عنصر لازم يقع في دلو واحد بالظبط، والمجموع = عدد العناصر.
            // من غير السطر ده، `offscreen` يبقى المخبأ اللي بيبلع الأرقام والتست يبقى أخضر وهو مش مغطّي.
            var pressed = 0
            var skipHere = 0
            var offHere = 0
            var failHere = 0
            var capped = 0
            var tried = 0
            for (b in btns) {
                if (tried >= maxPerScreen) {
                    capped = btns.size - (pressed + skipHere + offHere + failHere)
                    println("ZAD_BTN_CAP screen=${d.id} وقف عند $maxPerScreen · capped=$capped من ${btns.size}")
                    break
                }
                val why = dangerReason(b.tag)
                if (why != null) {
                    skipped++
                    skipHere++
                    rows.add("${d.id},${b.index},${b.tag},skipped,$why")
                    continue
                }

                // دخول نضيف قبل كل ضغطة: مفيش ضغطة بتشوف حالة الضغطة اللي قبلها.
                openScreen(d.id)
                tried++
                attempted++
                val label = "${d.id}/${b.tag}#${b.index}"
                try {
                    rule.onAllNodesWithTag(b.tag)[b.index].performClick()
                    rule.waitForIdle()
                    if (bodyThrew()) {
                        failed++
                        failHere++
                        failures.add("$label: الشاشة رمت استثناء (screen_body_fallback)")
                        rows.add("${d.id},${b.index},${b.tag},FAIL,body threw")
                        shot("btnFAIL_${d.id}__${safeName(b.tag)}_${b.index}")
                    } else {
                        pressed++
                        rows.add("${d.id},${b.index},${b.tag},ok,")
                        shot("btn_${d.id}__${safeName(b.tag)}_${b.index}")
                    }
                } catch (e: Throwable) {
                    if (isNotDisplayed(e)) {
                        // العنصر مش معروض — تمرير الأول، وبعد كده نحاول تاني مرة واحدة.
                        var clicked = false
                        try {
                            rule.onAllNodesWithTag(b.tag)[b.index].performScrollTo()
                            rule.onAllNodesWithTag(b.tag)[b.index].performClick()
                            rule.waitForIdle()
                            clicked = true
                        } catch (e2: Throwable) {
                            offscreen++
                            offHere++
                            rows.add("${d.id},${b.index},${b.tag},offscreen,مش معروض ومستحيل تمريره")
                            println("ZAD_BTN_OFFSCREEN ${d.id}/${b.tag}#${b.index}")
                        }
                        if (clicked) {
                            pressed++
                            rows.add("${d.id},${b.index},${b.tag},ok,بعد تمرير")
                            shot("btn_${d.id}__${safeName(b.tag)}_${b.index}")
                        }
                    } else {
                        failed++
                        failHere++
                        val m = "${e.javaClass.simpleName}: ${e.message}"
                        failures.add("$label: $m")
                        rows.add("${d.id},${b.index},${b.tag},FAIL,$m")
                        shot("btnFAIL_${d.id}__${safeName(b.tag)}_${b.index}")
                    }
                } finally {
                    recoverToHome()
                }
            }

            if (!atHome()) recoverToHome()

            pressedTotal += pressed
            val sum = pressed + skipHere + offHere + failHere + capped
            println(
                "ZAD_BTN screen=${d.id} clickable=${btns.size} pressed=$pressed " +
                    "skipped=$skipHere offscreen=$offHere failed=$failHere capped=$capped"
            )
            if (sum != btns.size) {
                invariantBreaks++
                failures.add(
                    "${d.id}: الحساب مش مطابق — clickable=${btns.size} " +
                        "pressed=$pressed+skipped=$skipHere+offscreen=$offHere+failed=$failHere+capped=$capped=$sum"
                )
                rows.add("${d.id},-,-,INVARIANT,sum=$sum of ${btns.size}")
            }
        }

        val out = File("build/reports"); out.mkdirs()
        File(out, "zad-button-sweep.csv").writeText(rows.joinToString("\n") + "\n")

        println(
            "ZAD_BTN_TOTAL screens=$screens clickables=$clickables untagged=$untagged " +
                "attempted=$attempted pressed=$pressedTotal skipped=$skipped offscreen=$offscreen " +
                "failed=$failed invariant_breaks=$invariantBreaks"
        )

        // 2026-12-12: كان `assertEquals(..., 0, failed)` — وده ما كانش بيسقط على كسر الحساب
        // (اللي بيتزاد في `failures` مش في `failed`). بوابة ما بتفشلش على الحاجة اللي بتحرسها
        // هي عداد. الحكم بقى على `failures.size`.
        assertEquals(
            "فشل (${failures.size}):\n" + failures.joinToString("\n"),
            0,
            failures.size
        )
    }
}
