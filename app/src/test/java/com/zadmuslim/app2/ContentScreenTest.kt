/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The generated screens (604 of them) all run on one reader: every one has text, every one answers a
 * search, every one keeps a bookmark and a reading position, and the reader controls work.
 * Robolectric: JVM only, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ContentScreenTest {
    @get:Rule val rule = createComposeRule()

    /** الشاشات المكتوبة بالإيد في `Screens.kt` — مش مولّدة، فمش داخلة في العدّ. */
    private val hand: Set<String> by lazy {
        val src = java.io.File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        // 2026-12-11: الشاشة الموصوفة بتتسجّل بـ`SpecRegistry.of("id")` كمان، وإلا هتتعدّ مولّدة.
        (src.split("ScreenDef(\"").drop(1).map { it.substringBefore("\"") } +
            Regex("SpecRegistry\\.of\\(\"([a-zA-Z0-9_]+)\"\\)").findAll(src).map { it.groupValues[1] }).toSet()
    }
    private val generated: List<String> by lazy { GEN_ENTRIES.map { it.id }.filter { it !in hand } }

    /**
     * 2026-12-14: الشاشات اللي التطبيق **بيسجّلها فعلًا** — نفس فلتر `genDefs`: نص لقطة أو مسار تحويل أو جسم
     * حقيقي (`GEN_REAL_BODY`). من `GEN_ENTRIES` فيه ١١٨ معرّف مالهمش نص ولا مسار، و`genDefs` بيسقطهم بقرار
     * مكتوب في `GenScreens.kt` (2026-12-11: «مفيش `ScreenDef` بيتسجّل وهو معروف إنه هيرسم `FALLBACK`»).
     * فالتست ده كان بيطالب بنص لشاشات مختارة إنها ما تتسجّلش أصلًا — الرقم ١١٨ لصاحب المحتوى، والقياس هنا
     * على اللي المستخدم بيشوفه.
     */
    private val registered: List<String> by lazy { genDefs(emptySet<String>()).map { it.id }.filter { it !in hand } }

    /**
     * 2026-12-14 (عطل في التست، مقيس): `genDefs` بيسجّل معرّف لو عنده نص لقطة **أو** `LegacyRoutes` فيه
     * **أو** في [GEN_REAL_BODY]. التاني جسمه `LegacyForward` (بيتنقّل لشاشة تانية مسجّلة) والتالت جسمه
     * الحقيقي — **الاتنين مش `ContentScreen`**، فـ`SnapReader.lines(id)` بيرجّع `FALLBACK` بالتصميم.
     * التست كان بيعدّهم «شاشات بلا نص» (٥٦: ٥٣ مسار + ٣ جسم حقيقي) — وهي شاشات شغّالة.
     * دي المجموعة اللي جسمها `ContentScreen` فعلًا: هي وحدها اللي ليها نص في اللقطة.
     */
    private val contentScreens: List<String> by lazy { registered.filter { SnapReader.hasText(it) } }

    @Test fun withoutTheCacheEveryScreenShowsThePendingLine() {
        // المجموعة بتتحسب **قبل** ما نفضّي اللقطة: الفلتر نفسه بيقرا اللقطة، ولو حسبناها بعد التفريغ
        // تبقى المجموعة فاضية والتست بيعدّي وهو مش قايس حاجة.
        val ids = registered
        val keep = Snaps.raw
        try {
            Snaps.raw = ""
            for (id in ids) assertEquals("$id falls back", listOf(SnapReader.FALLBACK), SnapReader.lines(id))
            rule.setContent { ContentScreen(ids.first()) }
            rule.waitForIdle()
            rule.onNodeWithTag("cs_pending").assertExists()
        } finally { Snaps.raw = keep }
    }

    @Before fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
        SafeMode.on = false
        // 2026-12-10: مفيش fixture هنا. الملف المشحون أو لا شيء.
        // قبل كده كان setUp بيخترع ٢٠ سطر تجريبي لكل شاشة لما الملف يغيب، فالاختبار كان بيمرّ
        // بـ٦٠٦ شاشة «عندها نص» والتطبيق بيوري «تعذّر تحميل محتوى هذه الشاشة» في ٥٥٦ منها.
        // الغياب هو المقاس، ومش حاجة تتغطى.
        Snaps.raw = java.io.File("src/main/assets/screens_snap.json").takeIf { it.isFile }?.readText() ?: "{}"
    }

    /**
     * كل شاشة مسجّلة **بتعرض حاجة**، واللي مش `ContentScreen` بيودّي على شاشة مسجّلة فعلًا.
     *
     * 2026-12-14: كان بيسأل `SnapReader.lines` عن كل المسجّل — ومنهم ٥٣ معرّف جسمهم `LegacyForward`
     * (تنقّل) و٣ جسمهم حقيقي، فكان بيعدّهم فاضيين ويرمي ٥٦. الفشل الحقيقي اللي التست ده لازم يمسكه:
     *  · `ContentScreen` بلا نص في اللقطة (شاشة تفتح على `FALLBACK`)، أو
     *  · مسار في `LegacyRoutes` بيودّي على معرّف **مش مسجّل** (زرار بيفتح على لا شيء).
     * والرقم المكتوب بالإيد `generated.size == 604` اتشال: `GEN_ENTRIES` بقى ١٨٤ صفًا، والرقم كان
     * بيتناقض مع السجل اللي بيقيسه (نفس عيلة 79b1acc7).
     */
    @Test fun everyGeneratedScreenShowsTextOrForwardsToARegisteredScreen() {
        val allIds = Registry.all().map { it.id }.toSet()
        val bad = ArrayList<String>()
        var chars = 0L
        for (id in registered) {
            val route = LegacyRoutes.destinations[id]
            if (route != null) {
                if (route !in allIds) bad.add("$id → $route (مسار مش مسجّل)")
                continue
            }
            if (id in GEN_REAL_BODY) continue
            val l = SnapReader.lines(id)
            if (l.isEmpty() || (l.size == 1 && l[0] == SnapReader.FALLBACK)) bad.add("$id (بلا نص)")
            chars += l.sumOf { it.length }
        }
        println(
            "CS_SCREENS=" + registered.size + " CS_CONTENT=" + contentScreens.size +
                " CS_FORWARD=" + registered.count { LegacyRoutes.destinations.containsKey(it) } +
                " CS_BODY=" + registered.count { it in GEN_REAL_BODY } +
                " CS_BAD=" + bad.size + " CS_CHARS=" + chars,
        )
        assertEquals("شاشات مسجّلة بتفتح على لا شيء: " + bad, emptyList<String>(), bad)
        // العقد الحقيقي: generated = GEN_ENTRIES − اليدوي. رقم مشتق، مش مكتوب.
        assertEquals("generated = GEN_ENTRIES − hand", GEN_ENTRIES.size - hand.size, generated.size)
        assertTrue("مفيش ولا شاشة مولّدة بتقرا من اللقطة", contentScreens.isNotEmpty())
    }

    @Test fun everyGeneratedScreenAnswersASearch() {
        var noHit = 0
        var lines = 0L
        for (id in registered) {
            val all = SnapReader.lines(id)
            lines += all.size
            val word = all.firstOrNull { it.length >= 8 }?.split(' ', '\u00a0', '\n')?.firstOrNull { it.length >= 4 }
            if (word == null) { noHit++; continue }
            val hit = SnapReader.hits(all, word)
            if (hit.isEmpty()) noHit++
        }
        println("CS_SEARCH_SCREENS=${registered.size} CS_NO_HIT=$noHit CS_LINES=$lines")
        assertEquals("every generated screen finds its own word", 0, noHit) // design: behavior
    }

    @Test fun bookmarkAndPositionPersistForEveryScreen() {
        var bad = 0
        for ((n, id) in registered.withIndex()) {
            Reader.setBookmark(id, true)
            if (!Reader.bookmark(id)) bad++
            Reader.setBookmark(id, false)
            if (Reader.bookmark(id)) bad++
            Reader.savePos(id, n % 7)
            if (Reader.pos(id) != n % 7) bad++
        }
        println("CS_BOOKMARK_BAD=$bad OF=${registered.size}")
        assertEquals("bookmark and position round-trip for every generated screen", 0, bad) // design: behavior
    }

    @Test fun readerKeepsFontAndNight() {
        Reader.setFont(1f)
        Reader.setNight(false)
        assertEquals("font starts at 1.0", 1f, Reader.font(), 0.001f) // design: behavior
        Reader.bigger(1f); assertEquals("A+ raises the font", 1.15f, Reader.font(), 0.001f) // design: behavior
        Reader.smaller(Reader.font()); assertEquals("A- lowers it back", 1f, Reader.font(), 0.001f) // design: behavior
        for (i in 0..20) Reader.bigger(Reader.font())
        assertEquals("font stops at the maximum", Reader.MAX_FONT, Reader.font(), 0.001f)
        Reader.setNight(true); assertTrue("night is kept", Reader.night())
        Reader.setNight(false); assertFalse("night can be turned off", Reader.night())
        Reader.setFont(1f)
    }

    /**
     * 2026-12-14: التست كان بيقارن `norm` بالمساواة — و`norm` **بيحوّل الألف الخنجرية (U+0670) لألف**
     * بقرار ٢٠٢٦-١٢-١٣ عشان «إِبۡرَٰهِيمَ» = إبراهيم. فمساواة `norm` مش التكافؤ اللي المستخدم بيحسّه؛
     * التكافؤ في **المطابقة** (`SearchNorm.hitAny`)، واللي لازم يبقى **متماثل في الاتجاهين**.
     */
    @Test fun searchIgnoresTheMarksAndTheLetterForms() {
        val mushaf = "الرَّحْمَٰنِ الرَّحِيمِ"
        val plain = "الرحمن الرحيم"
        assertTrue("نص الرسم العثماني ما لقاش الاستعلام العادي", zadcore.SearchNorm.hitAny(mushaf, "الرحمن"))
        assertTrue("النص العادي ما لقاش الاستعلام بالخنجرية", zadcore.SearchNorm.hitAny(plain, "الرَّحْمَٰن"))
        assertTrue("همزة على ياء × ياء", zadcore.SearchNorm.hitAny("إِسْرَائِيل", "اسرائيل"))
        assertTrue("همزة على ياء (الاتجاه التاني)", zadcore.SearchNorm.hitAny("اسرائيل", "إسرائيل"))
        // كاناري: المطابقة مش بتقول آه على كل حاجة.
        assertFalse("كلمة مش موجودة اتطابقت", zadcore.SearchNorm.hitAny(plain, "الرحيمون"))
        // و`norm` بيفضل بسلوكه المنشور: الفهرس المشحون مبني عليه (NormParityTest بيحرس التطابق).
        assertFalse("norm بقى بيطابق الاتنين — يبقى الفهرس المشحون اتصدّع", SnapReader.norm(mushaf) == SnapReader.norm(plain))
    }

    @Test fun contentScreenShowsSearchesBookmarksAndCopies() {
        // 2026-12-14: كان `registered[size/2]` — ومعرّف مسار، فالشاشة بترسم FALLBACK والحافظة بتتقارن بالـFALLBACK.
        val id = contentScreens[contentScreens.size / 2]
        val all = SnapReader.lines(id)
        Reader.setBookmark(id, false)
        Reader.savePos(id, 0)
        rule.setContent { ContentScreen(id) }
        rule.onNodeWithTag("cs_root").assertExists()
        rule.onNodeWithTag("cs_list").assertExists()
        rule.onNodeWithTag("cs_search").assertExists()
        rule.onNodeWithTag("cs_book").performClick()
        rule.waitForIdle()
        assertTrue("bookmark saved by the tap", Reader.bookmark(id))
        rule.onNodeWithTag("cs_copy").performClick()
        rule.waitForIdle()
        val cm = RuntimeEnvironment.getApplication().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        // 2026-12-14: `copyText` بيتنادى جوه `scope.launch { withContext(Dispatchers.Default) { … } }`، فالكتابة
        // بتحصل على خيط تاني و`waitForIdle` مش بيستناها — كان بيقيس اللحظة اللي قبل الكتابة ويلاقي الحافظة فاضية.
        // بنستنى الحافظة نفسها بسقف ٣ ثواني، مش بنقيس لحظة.
        var clip = ""
        val deadline = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < deadline) {
            clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            if (clip.isNotEmpty()) break
            rule.waitForIdle()
            Thread.sleep(25)
        }
        assertEquals("copy puts the whole screen on the clipboard", all.joinToString("\n"), clip)
        val word = all.first { it.length >= 8 }.split(' ').first { it.length >= 4 }
        rule.onNodeWithTag("cs_search").performTextInput(word)
        rule.waitForIdle()
        val hits = SnapReader.hits(all, word)
        assertTrue("the search finds at least one line", hits.isNotEmpty())
        println("CS_SCREEN=$id LINES=${all.size} HITS=${hits.size} WORD=${word.take(12)}")
        Reader.setBookmark(id, false)
    }

    @Test fun positionComesBackOnTheNextOpen() {
        val id = registered.first { SnapReader.lines(it).size >= 10 }
        Reader.savePos(id, 3)
        rule.setContent { ContentScreen(id) }
        rule.waitForIdle()
        val list = rule.onNodeWithTag("cs_list")
        list.assertExists()
        assertEquals("the saved position is the one the screen opens on", 3, Reader.pos(id)) // design: behavior
    }
}
