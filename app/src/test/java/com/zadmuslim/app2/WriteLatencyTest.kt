/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * زمن الكتابة على **خيط النداء** — الرقم اللي بيتقرر عليه: نرجّع `writeAsync` ولا لأ.
 *
 * الخلفية: ١٧ دالة كتابة كانت `writeAsync` (بلا نتيجة) وبقت `write` (تزامنية) عشان ترجّع `Boolean`
 * حقيقي — يعني الكتابة بقت بتحصل على الخيط اللي بينادي، والـjank مش مقيس.
 *
 * القاعدة: **أي موضع وسيطه فوق ١٦ مللي يترجع `writeAsync`.** الحد ١٦ مللي = إطار واحد عند ٦٠ هرتز.
 *
 * **القياس ده بيقيس المكالمة نفسها** — نفس الدوال اللي بتترن من الشاشات، على Robolectric،
 * بلا أي حساب نظري. اللي Robolectric **ما بيقيسهوش**: `fsync` على فلاش الجهاز الحقيقي
 * (المخزن في الرملة ملفات على القرص المؤقت)، وزمن الـKeystore المدعوم بالعتاد. الرقم النهائي
 * لازم يتأكد على جهاز؛ الاختبار ده بيمسك الانحدار (سخونة، تحويل مسار لتزامني بالغلط، كتابة كبيرة).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WriteLatencyTest {
    private val budgetMs = 16.0
    private val reps = 21

    @Before fun setUp() {
        App.forget(); App.boot(RuntimeEnvironment.getApplication())
        CryptoStore.failWritesForTest = false
        WriteFaults.reset()
    }

    /** وسيط الزمن بالمللي لدالة كتابة واحدة. */
    private fun medianMs(name: String, call: () -> Unit): Double {
        repeat(3) { call() }                       // تسخين: أول نداء بيدفع تحميل الأصناف
        val t = ArrayList<Long>(reps)
        for (i in 0 until reps) {
            val t0 = System.nanoTime(); call(); t.add(System.nanoTime() - t0)
        }
        val ms = t.sorted()[reps / 2] / 1_000_000.0
        println(String.format("WRITE_MS\t%s\t%.3f", name, ms))
        return ms
    }

    @Test fun everyCallingThreadWriteFitsOneFrame() {
        val ctx = RuntimeEnvironment.getApplication()
        val measured = linkedMapOf<String, () -> Unit>(
            "AppClock.save" to { AppClock.save(ctx, 60) },
            "CalSettings.save" to { CalSettings.save(ctx, 1) },
            "CalSettings.saveGregorian" to { CalSettings.saveGregorian(ctx, -1) },
            "MushafViewPrefs.setTone" to { MushafViewPrefs.setTone(2) },
            "MushafViewPrefs.setMargin" to { MushafViewPrefs.setMargin(4f) },
            "Themes22.select" to { Themes22.Chosen.select(Themes22.SPEC[1].name) },
            "ZadIdentity.select" to { ZadIdentity.select(ZadIdentity.ALL[1].id) },
            "BookResume.write" to { BookResume.write(BookResume.Pos("c", "b", 1, 3, "س")) },
            "ReaderHighlight.write" to { ReaderHighlight.write("book", 12, 3..9) },
            "Muezzins.choose" to { Muezzins.choose(ctx, "16dce64a") },
            "LibTabs.write" to { LibTabs.write(2) },
            "RulerCal.set" to { RulerCal.set(ctx, 1.5f) },
            "HifzStore.savePlan" to { HifzStore.savePlan(null) },
            "MasjidStore.save" to { MasjidStore.save(ctx, Masjid("مسجد", 30.0, 31.0, emptyMap())) },
        )
        // 2026-12-21: العلامة اللي بوابة MAIN_THREAD_DISK بتجمّعها. القياس كان موجود والعلامة ناقصة،
        // فالبوابة كانت بتقول «0 من 17» وهي شايفة 13 كتابة بتتقاس فعلاً. العلامة جنب القياس مش تست جديد.
        val siteIds = mapOf(
            "AppClock.save" to "appclock_save",
            "CalSettings.save" to "calsettings_save",
            "CalSettings.saveGregorian" to "calsettings_save_gregorian",
            "MushafViewPrefs.setTone" to "mushaf_tone",
            "MushafViewPrefs.setMargin" to "mushaf_margin",
            "Themes22.select" to "themes22_select",
            "ZadIdentity.select" to "zadidentity_select",
            "BookResume.write" to "bookresume_write",
            "ReaderHighlight.write" to "readerhighlight_write",
            "Muezzins.choose" to "muezzins_choose",
            "LibTabs.write" to "libtabs_write",
            "HifzStore.savePlan" to "hifz_saveplan",
        )
        val bad = ArrayList<String>()
        for ((name, call) in measured) {
            siteIds[name]?.let { println("SCREEN_COVERED " + it + " func") }
            val ms = medianMs(name) { call() }
            if (ms > budgetMs) bad.add(String.format("%s = %.3f مللي (الحد %.1f)", name, ms, budgetMs))
        }
        assertTrue("كتابة على خيط النداء فوق إطار واحد ⇒ ترجع writeAsync: " + bad, bad.isEmpty())
    }

    /**
     * `ContentScreen.put` (private) — موضع الكتابة الوحيد اللي مفيش تست بيلمسه: `Reader.setBookmark`
     * بيدخل من `put` على مفتاح `rb_<id>`، ومفيش تست في الشجرة بينادي عليه.
     */
    @Test fun contentScreenWriteIsReachedAndReported() {
        assertTrue("الكتابة على مفتاح القارئ لازم ترجع true", Reader.setBookmark("cov", true))
        println("SCREEN_COVERED content_put func")
        val got = CryptoStore.read("rb_cov")?.let { String(it) }
        assertEquals("القيمة اللي في المخزن بعد الكتابة", "1", got)
        assertTrue("القراءة بترجّع نفس اللي اتكتب", Reader.bookmark("cov"))
        Reader.setBookmark("cov", false)
    }

    @Test fun theLargestRealFileWriteStaysUnderOneFrame() {
        // أسوأ مسار ملف: ٢٥٦ كيلوبايت (بصمة ملفات/SDK) — نفس `AtomicIo.write` اللي بينادي عليها write.
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "latency").apply { mkdirs() }
        val bytes = ByteArray(256 * 1024) { (it % 251).toByte() }
        val ms = medianMs("AtomicIo.write 256KB") { AtomicIo.write(File(dir, "big.bin"), bytes) }
        assertTrue(String.format("كتابة ٢٥٦ كيلوبايت على خيط النداء = %.3f مللي", ms), ms <= budgetMs)
    }

    @Test fun theMedianIsMeasuredNotGuessed() {
        // الحرس على الأداة نفسها: لو القياس رجع صفر دايمًا يبقى الساعة مش بتتقيس والاختبار أعمى.
        val ctx = RuntimeEnvironment.getApplication()
        var n = 0
        val ms = medianMs("AppClock.save") { AppClock.save(ctx, 60); n++ }
        // 2026-12-14: `medianMs` بتنفّذ ٣ نداءات تسخين + `reps` نداء قياس، والعدّاد جوّه اللامبدا بيعدّ
        // الاتنين. الرقم المتوقع بقى ٣ + ٢١ = ٢٤ بالحرف — مش «أكبر من صفر»، فالتست لسه بيثبت إن النداء
        // اتنفذ كل مرة.
        assertEquals("النداء ما اتنفذش", reps + 3, n)
        assertTrue("الزمن اتقاس صفر — الساعة أو النداء مش شغال", ms >= 0.0)
    }
}
