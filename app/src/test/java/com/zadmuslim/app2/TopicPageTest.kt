/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.Json
import zadcore.Quran
import java.io.File

/**
 * صفحة السورة — الـ١١٤ صفحة، متقاسة على **المحتوى المشحون نفسه** (مصحف + خرائط سور + تفاسير).
 *
 * القاعدة اللي كل تست هنا بيحرسها (أمر المالك ٢٠٢٦-١٢-١٢): **صفر اختراع**.
 * كل سطر في الصفحة لازم يكون: نص مصحف بالبايت · أو نص تفسير من كتاب مشحون بمصدره · أو اقتباس من
 * أول كلمات آية · أو إعلان غياب صريح ([TopicPage.NO_SOURCE]). مفيش صنف خامس.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TopicPageTest {

    companion object {
        private val quran: List<zadcore.Surah> by lazy {
            Quran.parse(File("src/main/assets/quran.js").readText())
        }

        /** كتب التفسير المشحونة في الأصول، بنفس المفاتيح اللي الكود بيقرا بيها. */
        private val books: Map<String, Map<String, String>> by lazy {
            TopicPage.BOOKS.associateWith { loadTafsir(it) }
        }

        private fun loadTafsir(id: String): Map<String, String> {
            val f = File("src/main/assets/vol/data/tafsir_$id.js")
            assertTrue("كتاب التفسير $id مش مشحون في الأصول: ${f.path}", f.isFile)
            val js = f.readText()
            val body = js.substringAfter("DB.tafsir_$id=").trimEnd().removeSuffix(";")
            val raw = Json(body).parse() as Map<*, *>
            val out = LinkedHashMap<String, String>(raw.size)
            for ((k, v) in raw) if (k is String && v is String) out[k] = v
            return out
        }

        private fun map(surah: Int): SurahMap.Surah =
            SurahMap.parse(File(String.format(java.util.Locale.ROOT, "src/main/assets/surah_maps/surah_map_%03d.json", surah)).readText())

        private fun page(surah: Int, withTafsir: Boolean = true): TopicPage.Page =
            TopicPage.build(
                quran[surah - 1],
                map(surah),
                tafsir = { b, s, a -> if (withTafsir) books[b]?.get("$s:$a") else null },
            )

        /** بصمة الصفحة: كل سطر بمرجعه. بتتقارن في تست الحتمية. */
        private fun signature(p: TopicPage.Page): String = p.branches.joinToString("|") {
            listOf(it.kind, it.title, it.from, it.to, it.ayah.n, it.source?.bookId ?: "-", it.source?.span ?: "-", (it.tafsir ?: "-").take(40)).joinToString("~")
        }
    }

    /** ١١٤/١١٤: كل سورة بتطلع صفحة فيها آياتها وتفسيرها و٤–٦ أفرع، وصفر صفحة فاضية. */
    @Test fun everyOneOfTheOneHundredFourteenSurahsHasAFullPage() {
        assertEquals("المصحف المشحون لازم يكون ١١٤ سورة", 114, quran.size)
        var branches = 0
        var sourced = 0
        for (s in 1..quran.size) {
            val p = page(s)
            assertFalse("السورة $s طلعت صفحة فاضية", p.empty)
            assertEquals("آيات السورة $s مش كاملة", quran[s - 1].verses.size, p.ayahs.size)
            assertTrue(
                "السورة $s: عدد الأفرع ${p.branches.size} بره ٤–٦",
                p.branches.size in TopicPage.MIN_BRANCHES..TopicPage.MAX_BRANCHES,
            )
            assertEquals("السورة $s: فرع بلا مصدر والكتب المشحونة بتغطي الآية", p.branches.size, p.sourcedBranches)
            branches += p.branches.size
            sourced += p.sourcedBranches
        }
        // الأرقام المطبوعة في التقرير: مجموع الأفرع على ١١٤ سورة.
        assertTrue("مجموع الأفرع صغير بشكل مستحيل: $branches", branches >= 114 * TopicPage.MIN_BRANCHES)
        assertEquals(branches, sourced)
    }

    /** كل آية في الصفحة **بال بايت** زي المصحف المشحون — مفيش تشكيل مضاف ولا حرف متغيّر. */
    @Test fun everyAyahInEveryPageIsByteIdenticalToTheShippedMushaf() {
        var checked = 0
        for (s in 1..quran.size) {
            val p = page(s)
            val shipped = quran[s - 1].verses
            for (a in p.ayahs) {
                assertEquals("السورة $s الآية ${a.n} مش مطابقة للمصحف", shipped[a.n - 1], a.text)
                checked++
            }
            for (b in p.branches) {
                assertEquals("فرع ${b.id} في السورة $s: نص الآية مش من المصحف", shipped[b.ayah.n - 1], b.ayah.text)
                // الفرع بيفتح على `src_ayah` (قاعدة خريطة السورة ٤)، واللي ممكن يكون جوّه النطاق مش أوله.
                assertTrue("فرع ${b.id}: الآية بره السورة", b.ayah.n in 1..shipped.size)
            }
        }
        assertTrue("مفيش آية اتقاست — العدّاد مش شايف حاجة", checked >= 6236)
    }

    /**
     * عنوان كل فرع **اقتباس**: يا إما جزء من نص آيته (أول كلماتها)، يا إما عنوان محور مشحون في خريطة السورة.
     * أي عنوان تالت = اختراع، والتست بيفشل بالاسم.
     */
    @Test fun everyBranchTitleIsQuotedFromShippedText() {
        for (s in 1..quran.size) {
            val m = map(s)
            val shippedTitles = m.blocks.flatMap { b -> b.topics.map { it.title } }.toSet()
            val p = page(s)
            for (b in p.branches) {
                val fromAyah = b.ayah.text.startsWith(b.title.removeSuffix("…"))
                // العنوان المشحون ممكن يكون مقصوصًا بـ«…»، فالمقارنة بالبادئة مش بالمساواة (نفس قاعدة البوابة).
                val cut = b.title.removeSuffix("…")
                val fromMap = shippedTitles.any { it.startsWith(cut) }
                val fromBookName = b.kind == TopicPage.KIND_COMPARE &&
                    b.source != null && b.title == Tafsir.title(b.source.bookId)
                assertTrue(
                    "السورة $s: عنوان «${b.title}» مش من نص مشحون (آية=${fromAyah} محور=${fromMap} كتاب=$fromBookName)",
                    fromAyah || fromMap || fromBookName,
                )
            }
        }
    }

    /** القاعدة اللي ما ينفعش تتكسر: مفيش مصدر ⇒ [TopicPage.NO_SOURCE]، مش نص بديل. */
    @Test fun whenTheShippedBooksHaveNoTextThePageSaysSoInsteadOfInventing() {
        for (s in listOf(1, 2, 108, 112, 114)) {
            // بلا خريطة وبلا كتب: مفيش أي مصدر ممكن، فالصفحة لازم تقولها.
            val p = TopicPage.build(quran[s - 1], null, tafsir = { _, _, _ -> null })
            assertTrue("السورة $s: صفحة بلا تفسير لازم تتعلّم إنها فاضية", p.empty)
            assertEquals("السورة $s: فرع بلا مصدر لازم يبقى صفر", 0, p.sourcedBranches)
            for (b in p.branches) {
                assertNull("السورة $s: فرع ${b.id} ادّعى مصدر مش موجود", b.source)
                assertNull("السورة $s: فرع ${b.id} فيه نص تفسير مش موجود", b.tafsir)
            }
            assertTrue("إعلان الغياب لازم يكون نصًا صريحًا", TopicPage.NO_SOURCE.isNotBlank())
        }
    }

    /** السور اللي آياتها أقل من ٤ (العصر · الكوثر · النصر) بتوصل ٤ أفرع بتفسير تانٍ، مش بتكرار. */
    @Test fun theThreeAyahSurahsReachFourBranchesWithASecondTafsir() {
        val tiny = quran.filter { it.verses.size < TopicPage.MIN_BRANCHES }.map { it.n }
        assertEquals("السور اللي آياتها أقل من ٤ اتغيرت — القاعدة محتاجة مراجعة", listOf(103, 108, 110), tiny)
        for (s in tiny) {
            val p = page(s)
            assertEquals("السورة $s لازم توصل ٤ أفرع", TopicPage.MIN_BRANCHES, p.branches.size)
            assertTrue("السورة $s: لازم يكون فيه فرع مقارنة", p.branches.any { it.kind == TopicPage.KIND_COMPARE })
            assertEquals("السورة $s: عناوين مكررة", p.branches.size, p.branches.map { it.title }.distinct().size)
        }
    }

    /** كل فرع معاه مصدره كامل: الكتاب والموضع، والموضع بيطابق السورة والآية. */
    @Test fun everySourcedBranchNamesItsBookAndItsSpan() {
        for (s in 1..quran.size) for (b in page(s).branches) {
            val src = b.source ?: continue
            assertTrue("فرع ${b.id}: اسم الكتاب فاضي", src.work.isNotBlank())
            assertTrue("فرع ${b.id}: الموضع فاضي", src.span.isNotBlank())
            assertTrue("فرع ${b.id}: الموضع «${src.span}» مش على شكل سورة:آية", Regex("""^\d+:\d+$""").matches(src.span))
            assertTrue("فرع ${b.id}: نص التفسير فاضي", !b.tafsir.isNullOrBlank())
            assertFalse("فرع ${b.id}: نص التفسير فيه علامة غياب", b.tafsir!!.contains(TopicPage.NO_SOURCE))
        }
    }

    /** نفس المدخل ⇒ نفس الصفحة بالحرف (مفيش عشوائية، مفيش ترتيب بيتغير). */
    @Test fun pagesAreDeterministic() {
        for (s in listOf(1, 2, 18, 36, 55, 67, 103, 108, 110, 114)) {
            assertEquals("السورة $s مش حتمية", signature(page(s)), signature(page(s)))
        }
    }

    /** قطع العنوان على حدّ كلمة: مفيش كلمة مقصوصة نصّين. */
    @Test fun theTitleQuoteCutsOnAWordBoundary() {
        assertEquals("أ ب ج د ه…", TopicPage.quote("أ ب ج د ه و ز", 5))
        assertEquals("أ ب", TopicPage.quote("أ ب", 5))
        assertEquals("أ ب", TopicPage.quote("  أ ب  ", 5))
        for (s in 1..quran.size) for (b in page(s).branches) {
            if (b.kind == TopicPage.KIND_AYAH) {
                val cut = b.title.removeSuffix("…")
                assertTrue("عنوان مقصوص نص كلمة: ${b.title}", b.ayah.text.startsWith(cut))
            }
        }
    }

    /** التوزيع على الأفرع: بيبدأ بأول عنصر وينتهي بآخر، وبيرتّب، وبلا تكرار. */
    @Test fun theSpreadKeepsTheEndsAndTheOrder() {
        val items = (1..20).toList()
        val got = TopicPage.spread(items, 6)
        assertEquals(6, got.size)
        assertEquals(1, got.first())
        assertEquals(20, got.last())
        assertEquals(got.sorted(), got)
        assertEquals(got.distinct(), got)
        assertEquals(items, TopicPage.spread(items, 25))
        assertEquals(listOf(1), TopicPage.spread(items, 1))
        assertEquals(emptyList<Int>(), TopicPage.spread(emptyList(), 3))
    }

    /** سطرا البطاقة: المعاينة اقتباس مقصوص من **أول** النص، والقاطع على حدّ كلمة. */
    @Test fun theCardShowsTheWholeAyahAndOnlyTheTafsirIsClipped() {
        for (s in listOf(1, 2, 18, 25, 36, 108, 114)) for (b in page(s).branches) {
            // الآية كاملة في البطاقة: مفيش قصّ لنص قرآني (قرار المالك 2026-12-12).
            assertFalse("سورة $s: نص الآية مقصوص", b.ayah.text.endsWith("…"))
            val pv = b.tafsirPreview
            val full = b.tafsir
            if (pv.isNotEmpty() && full != null) {
                val cut = pv.removeSuffix(" …")
                assertTrue("سورة $s: معاينة التفسير مش من أول النص", full.startsWith(cut))
                if (pv.endsWith(" …")) {
                    assertTrue("سورة $s: القص جوّه كلمة", cut.length < full.length && full[cut.length] == ' ')
                }
            }
        }
    }

    /** القص عند حدّ كلمة: مفيش كلمة مقصوصة نصّين، والمقصوص بيعلن نفسه بـ«…». */
    @Test fun theClipCutsOnAWordBoundary() {
        // القاطع « …» بمسافة قبله: «إلى…» كانت بتتقري كلمة مقطوعة، «إلى …» بتعلن القص.
        assertEquals("أ ب …", TopicPage.clip("أ ب ج د", 4))
        assertEquals("أ ب ج د", TopicPage.clip("أ ب ج د", 99))
        assertTrue("لازم يعلن القص", TopicPage.clip("أ ب ج د ه", 6).endsWith(" …"))
        assertEquals("", TopicPage.clip("", 10))
    }

    /**
     * مفتاح الفرع من **النطاق** (`سورة:من-إلى`) مش من `id` الموضوع.
     * السبب مقيس: `id` الموضوع موضعي (`t%d`) وعدد المواضيع اتغيّر ١٠٦٣ ← ٢٤٠٧، يعني `t12` في البقرة
     * بقى موضوعًا تاني — وربط الصفحة بيه بيفتح على موضوع غلط بصمت.
     */
    @Test fun branchKeysComeFromTheRangeNotFromTheTopicOrder() {
        for (s in listOf(2, 18, 25, 108)) {
            val p = page(s)
            for (b in p.branches) {
                assertTrue("مفتاح مش من النطاق: ${b.id}", b.id.startsWith("$s:"))
                assertFalse(
                    "مفتاح فيه id الموضوع الموضعي: ${b.id}",
                    Regex("""(^|[-:])t\d+([-:]|$)""").containsMatchIn(b.id),
                )
                assertEquals("مفتاح مكرر في السورة $s: ${b.id}", 1, p.branches.count { it.id == b.id })
            }
        }
        assertEquals("2:40-40", TopicPage.pageKey(2, 40, 40))
    }
}
