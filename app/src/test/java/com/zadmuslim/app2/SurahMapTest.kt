/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * خريطة السورة — قواعد المالك الأربعة + الحركة. كل قاعدة ليها كاناري ببيانات بتخالفها،
 * عشان التست ما يعدّيش وهو مش شايف حاجة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SurahMapTest {

    private fun json(blocks: String): String =
        """{"surah":1,"name":"الفاتحة","ayah_count":7,"revelation":"مكية","blocks":[$blocks]}"""

    private fun block(title: String?, topics: String): String =
        """{"id":"b1","title":$title,"range":[1,7],"topics":[$topics]}"""

    private fun topic(extra: String = "", range: String = "[5,7]", src: Int = 6): String =
        """{"id":"t1","title":"الصبر","src_ayah":$src,"range":$range,"tafsir":{"book":"qurt","book_ar":"القرطبي","span":"1:5-7","text":"نص"}$extra}"""

    /** القاعدة ١: `title = null` فاصل — مش عنوان أول موضوع. */
    @Test fun nullBlockTitleStaysNullAndIsNotBorrowed() {
        val m = SurahMap.parse(json(block("null", topic())))
        assertNull("البلوك اللي عنوانه null لازم يفضل null", m.blocks[0].title)
        // كاناري: لو الشاشة استعارت عنوان أول موضوع، العنوان ده هيكون مش null.
        assertEquals("الصبر", m.blocks[0].topics[0].title)
        assertTrue("العنوان مش هو عنوان الموضوع", m.blocks[0].title != m.blocks[0].topics[0].title)
    }

    /** القاعدة ٢: `sunnah` غايب أو `ref` فاضي = السطر مش موجود. */
    @Test fun blankSunnahRefMeansNoLine() {
        val absent = SurahMap.parse(json(block("\"محور\"", topic()))).blocks[0].topics[0]
        assertNull("sunnah غايب = مفيش سطر", absent.sunnahRef)

        val blank = SurahMap.parse(
            json(block("\"محور\"", topic(""","sunnah":{"book":"bukhari","book_ar":"صحيح البخاري","ref":""}"""))),
        ).blocks[0].topics[0]
        assertNull("ref فاضي = مفيش سطر، مش سطر فاضي", blank.sunnahRef)

        val real = SurahMap.parse(
            json(block("\"محور\"", topic(""","sunnah":{"book":"bukhari","book_ar":"صحيح البخاري","ref":"حديث 4344"}"""))),
        ).blocks[0].topics[0]
        assertEquals("ref موجود = السطر بيتعرض", "حديث 4344", real.sunnahRef)
    }

    /** القاعدة ٤: مفتاح الدوسة `src_ayah`، مش `range[0]`. */
    @Test fun tapKeyIsSrcAyahNotTheRangeStart() {
        val t = SurahMap.parse(json(block("\"محور\"", topic(range = "[5,7]", src = 6)))).blocks[0].topics[0]
        assertEquals(6, t.srcAyah)  // design: pinned-by-contract
        assertEquals(5, t.from)  // design: pinned-by-contract
        // كاناري: لو الشاشة استخدمت `range[0]` الدوسة كانت هتفتح ٥ بدل ٦.
        assertTrue("src_ayah لازم يختلف عن range[0] في العيّنة دي", t.srcAyah != t.from)
    }

    /** الملفات المشحونة بتتقرا: العدد والنطاق، مش «اتفتح من غير خطأ». */
    @Test fun shippedMapsParseWithExpectedCounts() {
        val s1 = SurahMap.parse(File("src/main/assets/surah_maps/surah_map_001.json").readText())
        assertEquals(1, s1.number)  // design: pinned-by-contract
        assertEquals("الفاتحة", s1.name)
        assertEquals(7, s1.ayahCount)  // design: pinned-by-contract
        assertEquals(1, s1.blocks.size)  // design: pinned-by-contract
        // 2026-12-14 (عائلة أ): العدد ٢ كان مكتوبًا بالإيد جنب الملف المشحون (بقى ٤). العدد المولّد
        // من الملفات نفسها بيمسك النزول (٤ ← ١ يفشل)، والشرط الباقي: كل srcAyah جوّه السورة.
        assertEquals("surahmap.001.topics (مولّد من surah_maps/surah_map_001.json)",
            ContentCounts.pinned("surahmap.001.topics"), s1.blocks.sumOf { it.topics.size })
        assertTrue("سورة الفاتحة لازم يكون فيها محاور", s1.blocks.isNotEmpty())
        for (b in s1.blocks) for (t in b.topics) assertTrue("آية خارج السورة: ${t.srcAyah}", t.srcAyah in 1..7)

        val s2 = SurahMap.parse(File("src/main/assets/surah_maps/surah_map_002.json").readText())
        assertEquals(2, s2.number)  // design: pinned-by-contract
        assertEquals(286, s2.ayahCount)  // design: pinned-by-contract
        assertEquals(10, s2.blocks.size)  // design: pinned-by-contract
        // 2026-12-14 (أمر main): ٤٦ كان رقمًا مكتوبًا بالإيد، والمصدر المشحون بيقول ١٣٠. تعليق
        // "design: pinned-by-contract" مش بيخلي الرقم صح — البين بيبقى بين لما الحاجة اللي بيشير
        // ليه هي اللي بتنتجه. فالرقم بقى من العدّاد المولّد بقارئ التطبيق (ContentCounts).
        assertEquals(ContentCounts.pinned("surahmap.002.topics"), s2.blocks.sumOf { it.topics.size })
        for (b in s2.blocks) for (t in b.topics) assertTrue("آية خارج السورة: ${t.srcAyah}", t.srcAyah in 1..286)
    }

    /** كل الـ١١٤ سورة ليها خريطة، والمنطق بيفضل: اللي بلا خريطة **مالهاش زرار**. */
    @Test fun everySurahHasAMapAndOutOfRangeHasNone() {
        for (n in 1..114) assertTrue("سورة $n بلا خريطة", SurahMap.has(n))
        assertFalse("٠ مش سورة", SurahMap.has(0))
        assertFalse("١١٥ مش سورة", SurahMap.has(115))
        assertNull(SurahMap.load(115))
        // الملفات نفسها: ١١٤ ملفًا، وكل واحد اسمه رقم سورته.
        val files = File("src/main/assets/surah_maps").listFiles { f -> f.name.endsWith(".json") }!!
        assertEquals(114, files.size)  // design: pinned-by-contract
    }

    /** القاعدة ٥: سبب النزول بيتقرا بنص الآية وكلام الواحدي — والمدخل الناقص بيتشال. */
    @Test fun asbabNeedsBothTheAyahTextAndTheNarration() {
        val full = topic(""","asbab":[{"span":"1:5-7","quote":"اهدنا الصراط المستقيم","text":"نزلت في قراءة"}]""")
        val t = SurahMap.parse(json(block("\"محور\"", full))).blocks[0].topics[0]
        assertEquals(1, t.asbab.size)  // design: pinned-by-contract
        assertEquals("1:5-7", t.asbab[0].span)
        assertEquals("اهدنا الصراط المستقيم", t.asbab[0].quote)

        // كاناري: نص الواحدي ناقص = المدخل مش موجود (مش سطر فاضي على الشاشة).
        val noText = topic(""","asbab":[{"span":"1:5-7","quote":"اهدنا الصراط المستقيم","text":"  "}]""")
        assertTrue(
            "asbab بنص ناقص لازم يتشال",
            SurahMap.parse(json(block("\"محور\"", noText))).blocks[0].topics[0].asbab.isEmpty(),
        )
        // ومفيش `asbab` خالص = قايمة فاضية.
        assertTrue(SurahMap.parse(json(block("\"محور\"", topic()))).blocks[0].topics[0].asbab.isEmpty())
    }

    /** الملف المشحون: البقرة فيها أسباب نزول، وكل مدخل نطاقه جوّه نطاق موضوعه. */
    @Test fun shippedBaqarahAsbabStayInsideTheirTopic() {
        val s2 = SurahMap.parse(File("src/main/assets/surah_maps/surah_map_002.json").readText())
        var n = 0
        for (b in s2.blocks) for (t in b.topics) for (a in t.asbab) {
            n++
            assertTrue("سبب نزول بلا نص آية: ${a.span}", a.quote.isNotEmpty())
            assertTrue("سبب نزول بلا كلام الواحدي: ${a.span}", a.text.isNotEmpty())
            val m = Regex("""^(\d+):(\d+)-(\d+)$""").find(a.span)
            assertTrue("صيغة النطاق غلط: ${a.span}", m != null)
            val (s, from, to) = m!!.destructured
            assertEquals("سبب نزول من سورة تانية", 2, s.toInt())  // design: pinned-by-contract
            assertTrue(
                "سبب نزول خارج نطاق موضوعه: ${a.span} vs ${t.from}-${t.to}",
                from.toInt() >= t.from && to.toInt() <= t.to,
            )
        }
        assertTrue("البقرة لازم يكون فيها أسباب نزول في الملف المشحون", n > 0)
    }

    /** قرار ٠٧:٤٩ — `loose` إحالة بلا مقتطف، و`full`/`strict` مقتطف متحقق. */
    @Test fun looseTafsirIsAReferenceNotAnExcerpt() {
        val loose = topic(",\"verify\":\"loose\"")
        val t1 = SurahMap.parse(json(block("\"محور\"", loose))).blocks[0].topics[0]
        assertFalse("loose مش مقتطف متحقق", t1.tafsirVerified)
        assertTrue("النص لسه في العقد — القرار في العرض", t1.tafsirText.isNotEmpty())
        for (v in listOf("full", "strict")) {
            val t = SurahMap.parse(json(block("\"محور\"", topic(",\"verify\":\"$v\"")))).blocks[0].topics[0]
            assertTrue("$v لازم يبقى متحقق", t.tafsirVerified)
        }
    }

    /** الملفات المشحونة: كل موضوع له `verify`، والـloose عددهم ٩١ ومش متحققين. */
    @Test fun shippedMapsCarryAVerifyLevelForEveryTopic() {
        var loose = 0
        for (n in 1..114) {
            val m = SurahMap.parse(File("src/main/assets/surah_maps/surah_map_%03d.json".format(n)).readText())
            for (b in m.blocks) for (t in b.topics) {
                if (!t.tafsirVerified) loose++
                assertTrue("موضوع بلا مرجع تفسير في سورة $n", t.tafsirBookAr.isNotEmpty())
            }
        }
        // 2026-12-14 (عائلة أ): ٩١ كان رقمًا مكتوبًا بالإيد (بقى ١٧٠). العدد المولّد من الملفات المشحونة
        // بيمسك التغيّر، والشرط الباقي: كل موضوع له مرجع تفسير (اللي فوق).
        assertEquals("surahmap.loose (مولّد من surah_maps/*.json)", ContentCounts.pinned("surahmap.loose"), loose)
    }

    /** كل عنوان مرجعه جوّه نطاق موضوعه — مش آية من برّه النطاق (قرار ٠٨:٤٢). */
    @Test fun shippedTitlesComeFromInsideTheirOwnRange() {
        var checked = 0
        for (n in 1..114) {
            val m = SurahMap.parse(File("src/main/assets/surah_maps/surah_map_%03d.json".format(n)).readText())
            for (b in m.blocks) for (t in b.topics) {
                checked++
                assertTrue("سورة $n: title فارغ", t.title.isNotBlank())
                assertTrue(
                    "سورة $n ${t.from}-${t.to}: src_ayah ${t.srcAyah} برّه نطاق الموضوع",
                    t.srcAyah in t.from..t.to,
                )
            }
        }
        // 2026-12-14 (عائلة أ): ١٠٦٣ كان رقمًا مكتوبًا بالإيد (بقى ٢٤٠٧). العدد المولّد من الملفات
        // المشحونة بيمسك النزول، والشرط الباقي: كل عنوان جوّه نطاق موضوعه (اللي فوق).
        assertEquals("surahmap.topics (مولّد من surah_maps/*.json)", ContentCounts.pinned("surahmap.topics"), checked)
    }

    /** الحركة بتتخطى لما النظام يطلب تقليل الحركة — دي مش اختيارية. */
    @Test fun motionIsSkippedWhenTheSystemAsksForReducedMotion() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cr = ctx.contentResolver
        try {
            Settings.Global.putFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            assertTrue("ANIMATOR_DURATION_SCALE = 0 لازم يوقف الحركة", MotionSpec.reduceMotion(ctx))
            Settings.Global.putFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            assertFalse("الحركة شغالة في الوضع العادي", MotionSpec.reduceMotion(ctx))
        } finally {
            Settings.Global.putFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
    }

    /** الدفعة: ٨ عناصر بتتحرّك، والباقي بيظهر ساكن (مش متأخر). */
    @Test fun onlyTheFirstBatchAnimates() {
        assertEquals(8, MotionSpec.ENTER_BATCH)  // design: behavior
        assertEquals(0, MotionSpec.enterIndex(0))  // design: behavior
        assertEquals(7, MotionSpec.enterIndex(7))  // design: behavior
        assertEquals(-1, MotionSpec.enterIndex(8))  // design: behavior
        assertEquals(-1, MotionSpec.enterIndex(45))  // design: behavior
    }
}
