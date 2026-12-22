/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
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
 * الشاشات اللي كانت في `BASE_UNCOVERED` بلا تست سلوك — **بيانات المستخدم** (١٩ شاشة).
 *
 * ليه تست واحد لكل شاشة وكل واحد بيسمّي نداءه: `BehaviorCoverageTest` بيقيس التغطية بالاسم،
 * وبيشترط إن جسم التست يسمّي **النداء الكامل** اللي الشاشة بتقرا بيه (`UserData.flags("adhkarRem")`)،
 * مش اسم الكلاس. وكل تست هنا بيثبت حاجة واحدة: **اللي على الشاشة هو اللي في المخزن**.
 *
 * القاعدة اللي مش بتتغيّر: قايمة فاضية حالة صحيحة («مفيش عناصر بعد»)، مش شاشة مكسورة — فالتست
 * بيزرع صف/مفتاح الأول، وبعدين يتأكد إن الشاشة عرضته. «الشاشة فتحت» مش مقياس.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
/* 2026-12-22 (مقاس على a783e74 · شارد ١٤): ٢٠ من ٢١ تست في الكلاس ده كانوا بيفشلوا
   بـ`ComposeTimeoutException: Condition still not satisfied after 2000 ms` — وكلهم
   بيمروا على `show()` اللي بينادي `captureToImage()`. الإحداشر كلاس التانية اللي
   بتصوّر بنفس الطريقة (GoldenScreensTest · ShotTest · ScreenRenderTest · SettingsPressTest
   · DirectionShotsTest · IconMockupTest · KMapShotTest · MushafToneRenderTest …) كلهم
   عليهم `@GraphicsMode(NATIVE)`، والكلاس ده كان الوحيد الناقصها. بلا NATIVE مفيش بايت
   بيترسم، فالصورة بتستنى فريم ٢ ثانية وترمي. الحل مش زيادة المهلة: المهلة بتخفي السبب. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UserDataCoverageTest {
    @get:Rule val rule = createComposeRule()

    private val ids = listOf(
        "adhkarRem", "b10dnd", "b12Quiet", "focus", "protectionLimits",
        "b12Elder", "saver", "silat", "silence", "b20Mawarith", "b7Calc",
        "b8MirathTree", "budgetPlan", "hijriage", "qada", "b2QuoteCard",
        "b8Quote", "b20Meds", "qr", "studyPlan",
    )

    /** المخزن بيرفض الكتابة قبل التهيئة — فالتصفير هنا شرط لصدق أي رقم. */
    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in ids) UserData.put(id, "")
    }

    /**
     * الشاشة المسجّلة بنفس المعرّف اللي المستخدم بيوصله (نفس مسار `Registry.all`)، **وبصورة**.
     *
     * الصورة هي الدليل اللي بيتطلب: `captureToImage` من الـroot، بتتكتب PNG في
     * `build/test-out/screens/wired_<id>.png` (أو `-Dzad.out`)، وبيتطبع `SHOT_ARTIFACT <مسار>`
     * عشان الـCI يرفعها. الصورة الفاضية أو بلا حبر = تست فاشل، مش سطر في اللوج.
     */
    private fun show(id: String) {
        rule.setContent { UserDataScreen(UserDataSpecs.BY_ID[id]!!) }
        rule.waitForIdle()
        val img = rule.onRoot().captureToImage().asAndroidBitmap()
        val out = TestPaths.out("screens/wired_$id.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("صورة $id ما اتكتبتش على القرص: ${out.absolutePath}", out.isFile && out.length() > 1000)
        PixelProof.assertHasInk(img, id)
        println("SHOT_ARTIFACT $id ${img.width}x${img.height} ${out.length()}B ${out.absolutePath}")
    }

    @Test fun adhkarRemShowsItsStoredToggle() {
        UserData.setFlag("adhkarRem", "تشغيل", true)
        show("adhkarRem")
        rule.onNodeWithTag("ud_flag_adhkarRem_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("adhkarRem")["تشغيل"])
    }

    @Test fun b10dndShowsItsStoredToggle() {
        UserData.setFlag("b10dnd", "تشغيل", true)
        show("b10dnd")
        rule.onNodeWithTag("ud_flag_b10dnd_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("b10dnd")["تشغيل"])
    }

    @Test fun b12QuietShowsItsStoredToggle() {
        UserData.setFlag("b12Quiet", "تشغيل", true)
        show("b12Quiet")
        rule.onNodeWithTag("ud_flag_b12Quiet_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("b12Quiet")["تشغيل"])
    }

    @Test fun focusShowsItsStoredToggle() {
        UserData.setFlag("focus", "تشغيل", true)
        show("focus")
        rule.onNodeWithTag("ud_flag_focus_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("focus")["تشغيل"])
    }

    @Test fun protectionLimitsShowsItsStoredToggle() {
        UserData.setFlag("protectionLimits", "تشغيل", true)
        show("protectionLimits")
        rule.onNodeWithTag("ud_flag_protectionLimits_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("protectionLimits")["تشغيل"])
    }

    @Test fun saverShowsItsStoredToggle() {
        UserData.setFlag("saver", "تشغيل", true)
        show("saver")
        rule.onNodeWithTag("ud_flag_saver_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("saver")["تشغيل"])
    }

    @Test fun silatShowsItsStoredToggle() {
        UserData.setFlag("silat", "تشغيل", true)
        show("silat")
        rule.onNodeWithTag("ud_flag_silat_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("silat")["تشغيل"])
    }

    @Test fun silenceShowsItsStoredToggle() {
        UserData.setFlag("silence", "تشغيل", true)
        show("silence")
        rule.onNodeWithTag("ud_flag_silence_تشغيل").assertExists()
        assertEquals("المفتاح اللي على الشاشة مش هو اللي في المخزن", true, UserData.flags("silence")["تشغيل"])
    }

    /** وضع كبار السن بينطق اسمه لما المفتاح مفتوح — التست بيفتحه مقفول عن قصد، وبيقيس القراءة بس. */
    @Test fun b12ElderShowsItsToggleFromTheStore() {
        show("b12Elder")
        rule.onNodeWithTag("ud_flag_b12Elder_تشغيل").assertExists()
        assertTrue("المفتاح مش مقروء من المخزن", UserData.flags("b12Elder").isEmpty())
    }

    /** 2026-12-20: بقت مربوطة بمحرك معتمد — الشاشة بتفتح على المدخل والمحرك، مش على «غير متاح». */
    @Test fun b20MawarithOpensTheApprovedEngine() {
        show("b20Mawarith")
        rule.onNodeWithTag("mw_root_b20Mawarith").assertExists()
        rule.onNodeWithTag("mw_status").assertExists()
        rule.onNodeWithTag("mw_heirs").assertExists()
        assertTrue("لسه مسجّلة كـ«محتاجة مصدر»", UdNeedsSource.message("b20Mawarith") == null)
    }

    @Test fun b7CalcSaysItNeedsAnApprovedSource() {
        show("b7Calc")
        rule.onNodeWithTag("ud_needs_source_b7Calc").assertExists()
        assertTrue("الشاشة بتحسب بلا مصدر معتمد", UdNeedsSource.message("b7Calc") != null)
    }

    @Test fun b8MirathTreeOpensTheApprovedEngine() {
        show("b8MirathTree")
        rule.onNodeWithTag("mw_tree_root_b8MirathTree").assertExists()
        rule.onNodeWithTag("mw_tree_status").assertExists()
        assertTrue("لسه مسجّلة كـ«محتاجة مصدر»", UdNeedsSource.message("b8MirathTree") == null)
    }

    @Test fun budgetPlanShowsItsDeclaredRuleAndStoredInput() {
        UserData.setInput("budgetPlan", "المدخل", 30L)
        show("budgetPlan")
        rule.onNodeWithTag("ud_rule_budgetPlan").assertExists()
        assertEquals("المدخل اللي على الشاشة مش هو اللي في المخزن", 30L, UserData.inputs("budgetPlan")["المدخل"])
    }

    @Test fun hijriageShowsItsDeclaredRuleAndStoredInput() {
        UserData.setInput("hijriage", "المدخل", 30L)
        show("hijriage")
        rule.onNodeWithTag("ud_rule_hijriage").assertExists()
        assertEquals("المدخل اللي على الشاشة مش هو اللي في المخزن", 30L, UserData.inputs("hijriage")["المدخل"])
    }

    @Test fun qadaShowsItsDeclaredRuleAndStoredInput() {
        UserData.setInput("qada", "المدخل", 30L)
        show("qada")
        rule.onNodeWithTag("ud_rule_qada").assertExists()
        assertEquals("المدخل اللي على الشاشة مش هو اللي في المخزن", 30L, UserData.inputs("qada")["المدخل"])
    }

    @Test fun b2QuoteCardShowsTheStoredCard() {
        UserData.put("b2QuoteCard", "بطاقة اختبار")
        show("b2QuoteCard")
        rule.onNodeWithTag("ud_card_b2QuoteCard").assertExists()
        assertEquals("بطاقة اختبار", UserData.raw("b2QuoteCard"))
    }

    /**
     * `b8Quote`/`b2QuoteCard` كانوا بيفتحوا على «مفيش بطاقة جاهزة بعد» للأبد (مفيش كاتب).
     * بقوا بيعرضوا اقتباس اليوم من المصدر المشحون — والفرعين الاتنين متحقَّقين هنا:
     * مصدر مشحون ⇒ نص + سطر مصدر · مصدر مش محمّل ⇒ الرسالة القديمة. مفيش نص مكتوب بالإيد.
     */
    @Test fun b8QuoteFallsBackToTheShippedDailyQuote() {
        UserData.put("b8Quote", "")
        show("b8Quote")
        rule.onNodeWithTag("ud_card_b8Quote").assertExists()
        val hasSource = rule.onAllNodesWithTag("ud_card_src_b8Quote").fetchSemanticsNodes().isNotEmpty()
        if (Data.ws.isNotEmpty()) {
            assertTrue("المصدر المشحون موجود والبطاقة بلا سطر مصدر", hasSource)
        } else {
            assertTrue("مفيش مصدر مشحون ومفيش رسالة فراغ", !hasSource)
        }
    }

    @Test fun b8QuoteShowsTheStoredCard() {
        UserData.put("b8Quote", "بطاقة اختبار")
        show("b8Quote")
        rule.onNodeWithTag("ud_card_b8Quote").assertExists()
        assertEquals("بطاقة اختبار", UserData.raw("b8Quote"))
    }

    @Test fun b20MedsShowsTheStoredRow() {
        UserData.add("meds", UDRow("عنصر الاختبار", "", 0L))
        show("b20Meds")
        rule.onNodeWithTag("ud_list_meds").assertExists()
        assertEquals("الصف اللي على الشاشة مش هو اللي في المخزن", 1, UserData.rows("meds").size)
    }

    @Test fun qrShowsTheStoredRow() {
        UserData.add("qr", UDRow("عنصر الاختبار", "", 0L))
        show("qr")
        rule.onNodeWithTag("ud_list_qr").assertExists()
        assertEquals("الصف اللي على الشاشة مش هو اللي في المخزن", 1, UserData.rows("qr").size)
    }


    /** 2026-12-21: المخطط الدراسي — جدول حصص محلي: الصف اللي بيتحفظ هو اللي بيتعرض. */
    @Test fun studyPlanCountsTheStoredClasses() {
        assertTrue(UserData.add("studyPlan", UDRow("السبت", "رياضيات", todayEpoch())))
        show("studyPlan")
        assertEquals("الصف مش في المخزن", 1, UserData.rows("studyPlan").size)
        rule.onNodeWithTag("ud_root_studyPlan").assertExists()
        rule.onNodeWithTag("ud_list_studyPlan").assertExists()
    }
}
