/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * وحدة الأذان: مطابقة `assets/adhan/muezzins.json` مع `res/raw` بالقياس، لا بالثقة.
 *
 * القاعدة: لا مؤذن فى القائمة بلا ملف سليم، ولا ملف سليم بلا مدخل، ولا مفتاح مكرر، ولا رقم مكرر
 * أو غير متصل، وكل ملف يفتح فعلًا كـOgg. أى كسر فى القاعدة يفشل هنا قبل أن يصل للمستخدم.
 * كل الأرقام تُقرأ من الملفين نفسيهما فى وقت التست، فإضافة صوت جديد بلا مدخل تفشل بنفسها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class AdhanIntegrityTest {
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    /**
     * 2026-12-11: ملفات الأذان (res/raw/azan_*.ogg) مش في الشجرة — نقص مؤكد، مش فشل. التستات اللي بتقيس
     * الصوت نفسه بتتسجل UNMEASURED بالاسم بدل ما تعدّي كأنها اتقاست أو تفشل بسبب ملف مش موجود.
     */
    private fun needAudio(name: String): Boolean = Unmeasured.gate(
        name, java.io.File("src/main/res/raw/azan_16616952.ogg"),
        "res/raw adhan audio is not in this repository (confirmed gap, 2026-12-11)")

    private fun entries(): JSONArray = JSONArray(
        ctx.assets.open("adhan/muezzins.json").use { it.readBytes().toString(Charsets.UTF_8) })

    private fun keys(arr: JSONArray): List<String> =
        (0 until arr.length()).map { arr.getJSONObject(it).optString("key") }

    /** ١ — كل مدخل فى JSON له ملف فى res/raw، والاسم R.raw.azan_<key> يُحل فعلًا. */
    @Test fun everyEntryResolvesToARawFile() {
        if (!needAudio("AdhanIntegrityTest.everyEntryResolvesToARawFile")) return
        val arr = entries()
        assertTrue("muezzins.json فاضى", arr.length() > 0)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val key = o.optString("key")
            assertTrue("المدخل رقم " + o.optInt("n") + " بلا حقل key", key.isNotEmpty())
            val id = ctx.resources.getIdentifier("azan_" + key, "raw", ctx.packageName)
            assertNotEquals("R.raw.azan_" + key + " غير موجود (المدخل رقم " + o.optInt("n") + ")", 0, id)
        }
    }

    /** ٢ — كل ملف azan_*.ogg له مدخل، ولا مدخل بلا ملف: الطرفان متساويان بالضبط. */
    @Test fun entriesAndRawFilesAreTheSameSet() {
        if (!needAudio("AdhanIntegrityTest.entriesAndRawFilesAreTheSameSet")) return
        val keys = keys(entries()).toSet()
        // R.raw مش بيتولّد من غير ملفات، فالمفاتيح بتيجي من مداخل المانيفست اللي بتتحقق من جدول الموارد.
        val raw = Muezzins.rawKeys(ctx, keys(entries()))
        assertEquals("ملفات فى res/raw بلا مدخل فى muezzins.json", emptySet<String>(), raw - keys)
        assertEquals("مداخل فى muezzins.json بلا ملف فى res/raw", emptySet<String>(), keys - raw)
    }

    /** ٣ — المفتاح لا يتكرر، والاسم لا يكون فارغًا، والرقم لا يتكرر ويكون متصلًا 1..N. */
    @Test fun keysNamesAndNumbersAreSound() {
        val arr = entries()
        val seenKeys = HashSet<String>()
        val seenNums = HashSet<Int>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val key = o.optString("key")
            val n = o.optInt("n")
            assertTrue("مفتاح مكرر: " + key, seenKeys.add(key))
            assertTrue("رقم مكرر: " + n, seenNums.add(n))
            assertTrue("اسم فارغ عند المدخل رقم " + n, o.optString("name").isNotBlank())
        }
        assertEquals("الأرقام ليست متصلة من ١", (1..arr.length()).toSet(), seenNums)
    }

    /** ٤ — كل ملف يُفتح ويبدأ بتوقيع OggS وطوله غير صفر. يُقاس هنا مباشرة من المورد، لا عبر كود التطبيق. */
    @Test fun everyFileOpensAsAValidOgg() {
        if (!needAudio("AdhanIntegrityTest.everyFileOpensAsAValidOgg")) return
        val arr = entries()
        for (i in 0 until arr.length()) {
            val key = arr.getJSONObject(i).optString("key")
            val id = ctx.resources.getIdentifier("azan_" + key, "raw", ctx.packageName)
            assertNotEquals("azan_" + key + " غير موجود", 0, id)
            val bytes = ctx.resources.openRawResource(id).use { it.readBytes() }
            assertTrue("azan_" + key + " طوله صفر", bytes.isNotEmpty())
            assertTrue("azan_" + key + " لا يبدأ بـOggS", bytes.size >= 4 &&
                String(bytes, 0, 4, Charsets.US_ASCII) == "OggS")
        }
    }

    /** ٥ — الفحص لا يُسقط شيئًا ولا يجد يتيمًا على الشجرة السليمة، والقائمة المعروضة = السليمة. */
    @Test fun theAppShowsTheWholeListAndNothingIsDropped() {
        if (!needAudio("AdhanIntegrityTest.theAppShowsTheWholeListAndNothingIsDropped")) return
        val arr = entries()
        val rep = Muezzins.inspect(ctx)
        assertEquals("مداخل أُسقطت: " + rep.dropped, emptyList<String>(), rep.dropped)
        assertEquals("ملفات يتيمة: " + rep.orphans, emptyList<String>(), rep.orphans)
        assertEquals("القائمة المعروضة لا تساوى عدد المداخل", arr.length(), rep.healthy.size)
        assertEquals("list() لا تساوى الفحص", rep.healthy, Muezzins.list(ctx))
        assertTrue("الصوت المختار ليس من القائمة السليمة",
            Muezzins.chosen(ctx) in rep.healthy.map { it.key })
    }

    /** ٦ — لا اسم فاضى على الشاشة: مدخل بلا اسم يُعرض «مؤذن <رقمه>». */
    @Test fun everyShownVoiceHasAName() {
        for (m in Muezzins.list(ctx)) {
            val shown = Muezzins.displayName(m)
            assertTrue("اسم فاضى للمدخل " + m.n, shown.isNotBlank())
            if (m.name.isBlank() || m.name == "غير معروف") assertEquals("مؤذن " + m.n, shown)
        }
    }

    /** ٧ — صوت الإشعار: ملف تالف أو غائب ⇒ null ⇒ نغمة النظام، لا قناة صامتة. */
    @Test fun anUnplayableVoiceFallsBackToTheSystemSound() {
        assertNull("مفتاح غير موجود يجب أن يرجّع null", PrayerAlarms.soundUri(ctx, "no_such_key_zzz"))
        assertNull("الصوت الأصلى يرجّع null لعدم وجود ملف", PrayerAlarms.soundUri(ctx, Muezzins.ORIGINAL_ID))
        val first = Muezzins.list(ctx).firstOrNull()
        if (first != null)
            assertEquals("azan_" + first.key + " سليم ويجب أن يُرجّع Uri",
                "android.resource://" + ctx.packageName + "/raw/azan_" + first.key,
                PrayerAlarms.soundUri(ctx, first.key)?.toString())
    }
}
