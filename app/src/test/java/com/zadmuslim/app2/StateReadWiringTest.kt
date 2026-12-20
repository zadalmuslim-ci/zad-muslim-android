/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **«الحالة بتتكتب» مش «الحالة بتتقرأ».**
 *
 * باگ دوسة الآية: `Store.resume[surah] = ayah` كان بيتكتب، و`SurahScreen` ما كانش بيقراه عند الفتح
 * (كان `@Suppress("UNUSED_VARIABLE")`)، فالدوس كان بيفتح أول السورة. الكومبايل والتستات عدّوا،
 * لأن التست كان بيختبر الكتابة مش القراءة.
 *
 * التست ده بيثبت حاجتين:
 * ١) **القارئ بيقرا طلب الآية فعلًا** — مش بس بيتكتب في مكان تاني ([QuranOpen]).
 * ٢) **الطلب بيتستهلك مرة واحدة** — ففتحة عادية بعدها بتبدأ من أول السورة (السلوك القديم ما اتغيّرش).
 */
class StateReadWiringTest {

    private fun src(path: String): String = File("src/main/java/com/zadmuslim/app2/" + path).readText()

    @Test fun theReaderTakesItsFirstAyahFromThePendingRequest() {
        val s = src("QuranScreens.kt")
        assertTrue(
            "القارئ لازم يقرا الطلب: val startAyah = remember { QuranOpen.consume() }",
            s.contains("val startAyah = remember { QuranOpen.consume() }"),
        )
        assertTrue(
            "والطلب لازم يوصل لفهرس القايمة: initialFirstVisibleItemIndex = initialAyahIndex(startAyah, …)",
            s.contains("initialFirstVisibleItemIndex = initialAyahIndex(startAyah, s.verses.size)"),
        )
        // وما ينفعش يرجع لحالة «بياخد فهرس ثابت» اللي كانت بتخلي كل فتحة من أول السورة.
        assertTrue(
            "مفيش rememberLazyListState() فاضي في القارئ",
            !s.contains("val ayahList = rememberLazyListState()"),
        )
    }

    @Test fun theRequestIsConsumedExactlyOnce() {
        // طلب ⇒ القارئ بياخده مرة واحدة، والتانية صفر (فتحة عادية ما بتتخطفش).
        QuranOpen.request(102)
        assertEquals("أول استهلاك", 102, QuranOpen.consume())
        assertEquals("تاني استهلاك = مفيش طلب", 0, QuranOpen.consume())
        // طلب غير صالح ما بيسيبش أثر.
        QuranOpen.request(0)
        assertEquals("صفر مش طلب", 0, QuranOpen.consume())
        QuranOpen.request(-3)
        assertEquals("سالب مش طلب", 0, QuranOpen.consume())
    }

    @Test fun theFirstAyahIndexStaysInsideTheSurah() {
        assertEquals("مفيش طلب ⇒ أول السورة", 0, initialAyahIndex(0, 7))
        assertEquals("آية ٥ ⇒ فهرس ٥ (الترويسة ٠)", 5, initialAyahIndex(5, 7))
        assertEquals("آية بره السورة بتتقصّ", 7, initialAyahIndex(99, 7))
        assertEquals("سورة فاضية ⇒ صفر", 0, initialAyahIndex(3, 0))
    }

    @Test fun theStoryEntryPointUsesTheSameRequest() {
        // القصص كان بيحفظ في `Store.resume` اللي محدش بيقراه — بقى بيحط الطلب الصريح.
        val story = src("StoryTimeline.kt")
        assertTrue("openAyah بيحط الطلب", story.contains("QuranOpen.request(ayah)"))
        assertTrue("وما بقاش بيعتمد على Store.resume", !story.contains("Store.resume[surah] = ayah"))
    }

    @Test fun noDeadStateReadsAnywhereInTheTree() {
        // **الإشارة اللي الكومبايلر بيديها بنفسه.** `@Suppress("UNUSED_VARIABLE")` على قراءة حالة =
        // قراءة نتيجتها مش بتوصل لحاجة — وده بالظبط اللي كان مستخبي في `QuranScreens` (`val r = resume`):
        // العلامة كانت بتتحفظ وبتتقرا في متغير محدش بيستخدمه، فدوسة الآية كانت بترجع لأول السورة.
        // **صفر استثناءات:** أي واحد جديد بيفشل هنا بالاسم والملف.
        val offenders = ArrayList<String>()
        File("src/main/java").walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    // **كل `UNUSED_*`** مش `UNUSED_VARIABLE` بس: `UNUSED_PARAMETER` بيمسك باراميتر
                    // محدش بيستخدمه (G144 لقطت ٤ في الشجرة، وأنا كنت بلقط واحد).
                    if (line.contains("UNUSED_")) offenders.add(f.name + ":" + (i + 1) + " " + line.trim())
                }
            }
        assertEquals(
            "حالات/باراميترات ميتة (`@Suppress(\"UNUSED_*\")`): " + offenders,
            emptyList<String>(),
            offenders,
        )
    }

    @Test fun theReaderNoLongerCarriesTheDeadResumeRead() {
        // الحالة دي بند مفتوح في STATE.md (استئناف آخر موضع) — **والقراءة الميتة اتشالت**:
        // إما نوصّلها بتست «بتتقرأ»، أو ما نسيبهاش سطر بيوهم إن فيه استئناف.
        val s = src("QuranScreens.kt")
        assertTrue("مفيش قراءة ميتة", !s.contains("@Suppress(\"UNUSED_VARIABLE\")"))
        assertTrue("ومفيش val resume = Store.resume[n] من غير مستخدم", !s.contains("val resume = Store.resume[n]"))
    }
}
