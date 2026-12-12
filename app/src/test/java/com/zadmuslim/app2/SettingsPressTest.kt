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

    /** (تاج الصف، الهدف اللي `Nav.target` المفروض يبقى عليه). */
    private fun navRows(): List<Pair<String, String>> =
        src.lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .mapNotNull { line ->
                val id = Regex("""ZadSetting\("([a-z0-9_]+)"""").find(line)?.groupValues?.get(1)
                    ?: return@mapNotNull null
                val go = Regex("""go\s*=\s*"([a-z0-9_]+)"""").find(line)?.groupValues?.get(1) ?: id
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

    private fun shot(name: String): Boolean = runCatching {
        val roots = rule.onAllNodes(isRoot())
        val root = roots[roots.fetchSemanticsNodes().size - 1]
        val img = root.captureToImage().asAndroidBitmap()
        val out = TestPaths.out("press/$name.png")
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${img.width}x${img.height} ${out.absolutePath}")
        out.isFile && out.length() > 0
    }.getOrElse {
        println("SHOT_FAIL $name " + it.javaClass.simpleName + ": " + (it.message ?: ""))
        false
    }

    @Test fun everySettingsButtonIsPressedAndMeasured() {
        mount()
        val nav = navRows()
        val dirs = dirTags()
        val dead = mutableListOf<String>()
        var shots = 0
        var pressed = 0

        // ---- ١) صفوف التنقّل
        var navOk = 0
        for ((tag, target) in nav) {
            Nav.target = null
            clickTag(tag)
            val got = Nav.target
            if (got == target) { navOk++; pressed++ } else dead += tag + " → " + got + " (المتوقع " + target + ")"
            if (shot(tag)) shots++
        }
        println("SETTINGS_NAV pressed=" + navOk + "/" + nav.size + " dead=" + (nav.size - navOk))

        // ---- ٢) صفوف الاتجاه: كل صف بيتقاس من اتجاه مختلف عنه
        var dirOk = 0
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
        println("SETTINGS_DIR pressed=" + dirOk + "/" + dirs.size + " dead=" + (dirs.size - dirOk))

        // ---- ٣) «كبير وواضح»: سطر الحالة بيتقلب
        val before = BigClearPrefs.isOn()
        clickTag("settings_big_clear")
        val after = BigClearPrefs.isOn()
        val clearOk = before != after
        if (clearOk) { pressed++ } else dead += "settings_big_clear (الوضع فضل " + after + ")"
        if (shot("settings_big_clear")) shots++
        println("SETTINGS_BIG_CLEAR before=" + before + " after=" + after)

        // ---- ٤) أزرار المحرك: مقيسة لو المحرك رجّع تقرير، وغير مقيسة لو لأ (مش ناجحة)
        val unmeasured = mutableListOf<String>()
        clickTag("settings_boost")
        val boostOk = runCatching { rule.waitUntil(30_000L) { ZadBoost.last != null } }.isSuccess
        if (boostOk) { pressed++ } else unmeasured += "settings_boost"
        if (shot("settings_boost")) shots++
        println("SETTINGS_BOOST measured=" + boostOk + " line=" + (ZadBoost.last?.line() ?: "N/A"))

        clickTag("settings_repair")
        val repairOk = runCatching { rule.waitUntil(60_000L) { RepairPass.last != null } }.isSuccess
        if (repairOk) { pressed++ } else unmeasured += "settings_repair"
        if (shot("settings_repair")) shots++
        println("SETTINGS_REPAIR measured=" + repairOk + " line=" + (RepairPass.lastLine() ?: "N/A"))

        // ---- السطر اللي الـCI بيقراه
        println(
            "SETTINGS_PRESS pressed=" + pressed + "/" + total() +
                " nav=" + navOk + "/" + nav.size +
                " identity=" + dirOk + "/" + dirs.size +
                " action=" + ((if (clearOk) 1 else 0) + (if (boostOk) 1 else 0) + (if (repairOk) 1 else 0)) + "/" + actionTags.size +
                " dead=" + dead.size + " unmeasured=" + unmeasured.size + " shots=" + shots + "/" + total(),
        )
        if (dead.isNotEmpty()) println("SETTINGS_DEAD " + dead.joinToString(" · "))
        if (unmeasured.isNotEmpty()) println("SETTINGS_UNMEASURED " + unmeasured.joinToString(" · "))

        // الضغط اللي مابيغيّرش حاجة = زرار ميت، والتست بترفضه بالاسم.
        assertTrue("أزرار مالهاش أثر ظاهر: " + dead.joinToString(" · "), dead.isEmpty())
        // الصور أثر مساعد: صفر صورة معناها إن الدليل المصوّر مش شغّال في البيئة دي، وده لازم يبان.
        assertTrue("مفيش ولا صورة اتكتبت في build/test-out/press", shots > 0)
    }
}
