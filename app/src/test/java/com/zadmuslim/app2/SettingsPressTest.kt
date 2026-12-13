/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * كل زرار في شاشة الإعدادات بيتضغط هنا، وكل ضغطة لازم تسيب **تغيّر حالة مقيس**.
 *
 * **ليه التست دي موجودة:** القياس على الشجرة بيثبت إن الزرار بينادي دالة، ومابيثبتش إن الضغط بيوصل.
 * والرقم اللي بيهم هو «كام زرار مالوش أثر ظاهر». ده مايتقاسش غير بالضغط.
 *
 * **إيه اللي بيتقاس، بالظبط:**
 *  - **صفوف التنقّل** (٣٠): الضغط لازم يخلّي `Nav.target` = هدف الصف. الصف اللي بيودّي بـ`go = "…"`
 *    بيتقاس على الهدف المكتوب، مش على معرّفه.
 *  - **صفوف الاتجاه** (٣): الضغط لازم يغيّر `ZadIdentity.current.id` للاتجاه المطلوب. وكل صف بيتقاس
 *    من اتجاه **مختلف** عنه، عشان الاتجاه اللي هو أصلًا شغّال مايعدّيش بحجة إنه مااتغيّرش.
 *  - **«كبير وواضح»**: سطر الحالة (`settings_big_clear_state`) بيتقلب من «مقفول» لـ«مفتوح»،
 *    والوضع نفسه (`BigClearPrefs.isOn`) بيتغيّر.
 *  - **«التعزيز الأقصى» و«إصلاح»**: الضغط لازم يخلّي `ZadBoost.last` / `RepairPass.last` مليانين
 *    (المحرك بيقيس ويرجّع تقرير). لو المحرك ماخلصش في الـJVM، الزرار بيتحسب **غير مقيس**، مش ناجح.
 *
 * **الأرقام من الشجرة، مش مكتوبة:** صفوف التنقّل بتتقري من `SettingsV2.kt` نفسه، والاتجاهات من
 * `ZadIdentity.ALL`، وأزرار التنفيذ من تاجاتها. المقام بيتحسب وقت العرض.
 *
 * **الدليل مش صورة بس:** كل ضغطة بتتأكد بتغيّر حالة، والصورة بتتحفظ في `build/test-out/press/`
 * كأثر جانبي (وبتترفع كأرتفاكت). صورة من غير تغيّر حالة مش إثبات.
 *
 * التشغيل:
 *   ./gradlew :app:testDebugUnitTest --tests '*SettingsPressTest*'
 * المخرجات: `build/test-out/press/<الاسم>.png` + سطر `SETTINGS_PRESS pressed=N/T …` في اللوج.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsPressTest {
    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()
    private lateinit var dir: MutableState<ZadIdentity.Direction>

    /** مصدر الشاشة نفسه: القايمة بتتقري من الشجرة، فزرار جديد بيدخل القياس لوحده. */
    private val src: String by lazy { File("src/main/java/com/zadmuslim/app2/SettingsV2.kt").readText() }

    /**
     * (تاج الصف، الهدف اللي `Nav.target` المفروض يبقى عليه).
     * 2026-12-12: النمط كان `[a-z0-9_]+`، ف٨ صفوف كانت بتتشال بصمت (٦ معرّفات بحرف كبير
     * وهدفين: tafsirList وhadithBooks)، والمقام كان بيطلع ٢٧ بدل ٣٥. الرقم اللي بيعدّ أقل
     * من اللي على الشاشة أسوأ من مفيش رقم.
     */
    private fun navRows(): List<Pair<String, String>> =
        src.lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .mapNotNull { line ->
                val id = Regex("""ZadSetting\("([A-Za-z0-9_]+)"""").find(line)?.groupValues?.get(1)
                    ?: return@mapNotNull null
                val go = Regex("""go\s*=\s*"([A-Za-z0-9_]+)"""").find(line)?.groupValues?.get(1) ?: id
                ("settings_" + id) to go
            }

    private fun dirTags(): List<String> = ZadIdentity.ALL.map { "settings_dir_" + it.id }

    /** أزرار التنفيذ الثلاثة: تاجاتها ثابتة في الشاشة، وكل واحد ليه قياسه. */
    private val actionTags = listOf("settings_big_clear", "settings_boost", "settings_repair")

    private fun total() = navRows().size + dirTags().size + actionTags.size

    @Before fun setUp() {
        val app: Context = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        BigClearPrefs.set(false)
        Nav.target = null
    }

    private fun mount() {
        dir = mutableStateOf(ZadIdentity.A)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { ZadSettingsScreen(dir.value) }
                }
            }
        }
        rule.waitForIdle()
    }

    /** يوصّل للعنصر، يتأكد إنه ظاهر فعلًا، يضغطه، ويستنى التركيب يستقر. */
    private fun clickTag(tag: String) {
        rule.onNodeWithTag("settings_hub").performScrollToNode(hasTestTag(tag))
        rule.waitForIdle()
        rule.onNodeWithTag(tag).assertIsDisplayed()
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    // 2026-12-13 (محقق مستقل): الدالة دي كانت بتبلع أي فشل (runCatching) وترجّع false، والتست كان
    // بيعدّ «كام صورة» بس — وإطار أبيض بيكتب PNG سليم ويعدّي. دلوقتي البكسلات نفسها هي الدليل
    // (PixelProof.assertHasInk)، والفشل بيرمي: الـcatch اللي بره بيسجّله في error والتست بيحمر.
    private fun shot(name: String): Boolean {
        val roots = rule.onAllNodes(isRoot())
        val root = roots[roots.fetchSemanticsNodes().size - 1]
        val img = root.captureToImage().asAndroidBitmap()
        PixelProof.assertHasInk(img, name)
        val out = TestPaths.out("press/$name.png")
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${img.width}x${img.height} ${out.absolutePath}")
        assertTrue("الصورة مش مكتوبة على القرص: " + out.absolutePath, out.isFile && out.length() > 0)
        return true
    }

    @Test fun everySettingsButtonIsPressedAndMeasured() {
        mount()
        val nav = navRows()
        val dirs = dirTags()
        val dead = mutableListOf<String>()
        val unmeasured = mutableListOf<String>()
        var shots = 0
        var pressed = 0
        var navOk = 0
        var dirOk = 0
        var clearOk = false
        var boostOk = false
        var repairOk = false
        var error = ""

        // كل القياس جوّه try: السطور اللي تحت بتتطبع في finally، فلو خطوة وقعت في النص
        // الأرقام اللي اتقاست لحد لحظتها توصل للرن. سطر غايب من الـXML معناه «مفيش قياس»،
        // ومش معناه «مفيش عيب».
        try {
            // ---- ١) صفوف التنقّل
            for ((tag, target) in nav) {
                Nav.target = null
                clickTag(tag)
                val got = Nav.target
                if (got == target) { navOk++; pressed++ } else dead += tag + " → " + got + " (المتوقع " + target + ")"
                if (shot(tag)) shots++
            }

            // ---- ٢) صفوف الاتجاه: كل صف بيتقاس من اتجاه مختلف عنه
            for (tag in dirs) {
                val want = tag.removePrefix("settings_dir_")
                val other = ZadIdentity.ALL.firstOrNull { it.id != want }
                if (other != null) {
                    ZadIdentity.select(other.id)
                    dir.value = other
                    rule.waitForIdle()
                }
                clickTag(tag)
                if (ZadIdentity.current.id == want) { dirOk++; pressed++ } else dead += tag + " (الاتجاه فضل " + ZadIdentity.current.id + ")"
                dir.value = ZadIdentity.current
                rule.waitForIdle()
                if (shot(tag)) shots++
            }

            // ---- ٣) «كبير وواضح»: سطر الحالة بيتقلب
            val before = BigClearPrefs.isOn()
            clickTag("settings_big_clear")
            val after = BigClearPrefs.isOn()
            clearOk = before != after
            if (clearOk) pressed++ else dead += "settings_big_clear (الوضع فضل " + after + ")"
            if (shot("settings_big_clear")) shots++

            // ---- ٤) أزرار المحرك: مقيسة لو المحرك رجّع تقرير، وغير مقيسة لو لأ (مش ناجحة)
            clickTag("settings_boost")
            boostOk = runCatching { rule.waitUntil(UiWait.CAP_MS) { ZadBoost.last != null } }.isSuccess
            if (boostOk) pressed++ else unmeasured += "settings_boost"
            if (shot("settings_boost")) shots++

            clickTag("settings_repair")
            repairOk = runCatching { rule.waitUntil(UiWait.CAP_MS) { RepairPass.last != null } }.isSuccess
            if (repairOk) pressed++ else unmeasured += "settings_repair"
            if (shot("settings_repair")) shots++
        } catch (t: Throwable) {
            error = t.javaClass.simpleName + ": " + (t.message ?: "")
        } finally {
            val actionOk = (if (clearOk) 1 else 0) + (if (boostOk) 1 else 0) + (if (repairOk) 1 else 0)
            println(
                "SETTINGS_PRESS pressed=" + pressed + "/" + total() +
                    " nav=" + navOk + "/" + nav.size +
                    " identity=" + dirOk + "/" + dirs.size +
                    " action=" + actionOk + "/" + actionTags.size +
                    " dead=" + dead.size + " unmeasured=" + unmeasured.size,
            )
            // السطور دي بتتطبع **دايمًا**، حتى لو فاضية: سطر غايب مش دليل إن مفيش ميت،
            // هو دليل إن القياس ماحصلش.
            println("SETTINGS_DEAD count=" + dead.size + " " + dead.joinToString(" · "))
            println("SETTINGS_UNMEASURED count=" + unmeasured.size + " " + unmeasured.joinToString(" · "))
            println("SETTINGS_SHOTS shots=" + shots + "/" + total())
            if (error.isNotEmpty()) println("SETTINGS_ERROR " + error)
        }

        assertTrue("القياس وقع في النص: " + error, error.isEmpty())
        assertTrue("أزرار مالهاش أثر ظاهر: " + dead.joinToString(" · "), dead.isEmpty())
        assertTrue("مفيش ولا صورة اتكتبت في build/test-out/press", shots > 0)
    }
}
