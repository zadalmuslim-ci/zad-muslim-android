package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * وصل نظام v2 والحركة بأول شاشة حقيقية (`AyahNowScreen`)، ووصل قارئ الحديث بباب تنقّل.
 *
 * **التستات دي بتقيس الوصل نفسه، مش الشكل:** كل واحد بيثبت إن المكوّن بيتنادى من الشاشة الحقيقية
 * وبالشكل اللي بيمنع الرجوع (مثلًا الزجاج مش على النص الشرعي، والاتجاه بيتغيّر مع الحركة).
 * الاختبارات السلوكية على الجهاز/الرندر بتيجي بعد كده؛ دي الحارس اللي بيمنع إن الوصل يتمسح بصمت
 * ويرجع التعريف خامل تاني (G125).
 *
 * كل الفحوص بتتقرا من **الكود** بعد شيل التعليقات: تعليق بيذكر اسم دالة مش وصل.
 */
class V2WiringTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private fun text(n: String) = File(dir, n).readText()

    /** الكود بلا تعليقات: الفحص على اللي بيتنفّذ فعلًا، مش على اللي مكتوب في شرح. */
    private fun code(n: String): String =
        text(n).replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\\n]*"), "")

    /** ١ · مزوّد v2 بيلبس الشاشة كلها: المزوّد قبل أول تاج في الشاشة. */
    @Test
    fun themeV2WrapsTheWholeScreen() {
        val s = code("AyahNowScreen.kt")
        val provider = s.indexOf("ZadThemeV2(V2.forTheme(theme))")
        val root = s.indexOf("testTag(\"ayah_now\")")
        assertTrue("ZadThemeV2 مش في الشاشة", provider >= 0)
        assertTrue("تاج الجذر مش موجود", root >= 0)
        assertTrue("ZadThemeV2 لازم يلف الشاشة، مش جواها", provider < root)
    }

    /** ٢ · الزجاج على أزرار التحكّم بس، وكارت الآية بيفضل سطحًا مصمتًا (G33). */
    @Test
    fun glassV2CarriesTheControlsAndNotTheScripture() {
        val s = code("AyahNowScreen.kt")
        val glass = s.indexOf("GlassV2(")
        val chips = s.indexOf("testTag(\"ayah_now_chips\")")
        val card = s.indexOf("testTag(\"ayah_card\")")
        assertTrue("GlassV2 مش مستخدم", glass >= 0)
        assertTrue("الزجاج مش على صف الأزرار", glass < chips)
        assertTrue("كارت الآية مش موجود", card >= 0)
        assertTrue("الزجاج لازم ييجي قبل الكارت (التحكّم) والكارت مصمت", glass < card)
        assertTrue("كارت الآية لازم يكون على سطح مصمت", "background(p.raised, V2.Shape.card())" in s)
    }

    /** ٣ · خلفية الشاشة من الطبقة (`v2Background`) مش تدرّج مكتوب بالإيد. */
    @Test
    fun backgroundComesFromTheV2Layer() {
        val s = code("AyahNowScreen.kt")
        assertTrue("v2Background مش مستخدم", "v2Background(theme)" in s)
        assertFalse("لسه فيه تدرّج مكتوب بالإيد", "Brush.verticalGradient" in s)
    }

    /** ٤ · المسافات من شبكة v2 بالاسم (`v2space`)، مش رقم مكتوب في كل سطر. */
    @Test
    fun spacingComesFromTheGridByName() {
        val s = code("AyahNowScreen.kt")
        val uses = Regex("v2space\\(").findAll(s).count()
        assertTrue("v2space مستخدم $uses مرة بس", uses >= 5)
        assertFalse("لسه بياخد المسافة بالرقم", "dpx(V2.Space." in s)
    }

    /** ٥ · تبديل الحالات بيتحرّك باتجاه الحركة (تقدّم/رجوع)، والاتجاه بيتحدد من الفرق بين الحالتين. */
    @Test
    fun directedSwitchMovesInTheUsersDirection() {
        val s = code("AyahNowScreen.kt")
        assertTrue("ZadDirectedSwitch مش مستخدم بالاتجاه", "ZadDirectedSwitch(target = moodIdx, forward = forward)" in s)
        assertTrue("الاتجاه مش بيتحدد من الحركة", "forward = to > moodIdx" in s)
    }

    /** ٦ · كارت الآية عنصر مشترك بين الحالتين، جوّه `SharedTransitionLayout`. */
    @Test
    fun sharedBoundsKeepsTheCardAsOneElement() {
        val s = code("AyahNowScreen.kt")
        assertTrue("SharedTransitionLayout مش موجود", "SharedTransitionLayout" in s)
        assertTrue("ZadSharedBounds مش مستخدم", "ZadSharedBounds(" in s)
        assertTrue("النطاق مش مبعت للعنصر المشترك", "visibilityScope = vis" in s)
        assertTrue("العنصر المشترك لازم يكون الكارت", "key = \"ayah_now_card\"" in s)
    }

    /** ٧ · حالة تحميل التفسير محمولة بـ`ZadStateLayer` (المحتوى ما بيتحركش، المؤشر فوقه). */
    @Test
    fun stateLayerHoldsTheLoadingState() {
        val s = code("AyahNowScreen.kt")
        assertTrue("ZadStateLayer مش مستخدم", "ZadStateLayer(" in s)
        assertTrue("حالة التحميل مش مربوطة بالتفسير", "loading = tf == null" in s)
    }

    /** ٨ · الرجوع التنبئي: النسبة من سحبة النظام، والإتمام بيقفل اللوح قبل الخروج. */
    @Test
    fun predictiveBackDrivesThePanel() {
        val s = code("AyahNowScreen.kt")
        assertTrue("rememberBackProgress مش مستخدم", "rememberBackProgress()" in s)
        assertTrue("PredictiveBackHandler مش مستخدم", "PredictiveBackHandler(" in s)
        assertTrue("السحب مش موصول بالنسبة", "back.drag(e.progress)" in s)
        assertTrue("الإتمام مش موصول", "back.complete()" in s)
        assertTrue("الرجوع لازم يقفل اللوح الأول", "tafsirOpen = false" in s)
    }

    /** ٩ · قارئ الحديث له باب: شاشة مسجّلة بتقرا كتب الحديث من نفس مصدر التخريج وتفتح `HadithScreen`.
     *  2026-12-12: الشاشة بقت بتعرض `TakhrijIndex.READABLE` = BOOKS + EXTRA (١٦ كتابًا مشحونين كانوا بلا قارئ)،
     *  والبحث فضل على `BOOKS` وحده. الشرط بقى إن المصدر واحد، مش إن الاسم واحد. */
    @Test
    fun hadithReaderHasARealDoor() {
        val books = code("HadithBooksScreen.kt")
        val screens = code("Screens.kt")
        assertTrue("قارئ الحديث مش مستخدم", "HadithScreen(book.varName, book.file" in books)
        assertTrue("الكتب مش من نفس مصدر التخريج", "TakhrijIndex.READABLE" in books)
        assertTrue("الشاشة مش مسجّلة في السجل", "ScreenDef(\"hadithBooks\"" in screens)
        assertEquals("الباب لازم يكون واحد", 1, Regex("ScreenDef\\(\"hadithBooks\"").findAll(screens).count())
    }
}
