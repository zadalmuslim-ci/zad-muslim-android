/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تخطيطات الرئيسية — تست JVM نقي، بلا Robolectric وبلا Compose rule.
 *
 * بيقيس تلات حاجات:
 *  ١. كل سمة من الـ٤١ بتتحل لتخطيط معروف، والتخطيط المتوقّع لكل سمة مثبّت بالاسم (مش بس «مش null»).
 *     من غير التثبيت ده، أي نص اتغيّر بيرجع للاحتياطي (الشبكة ٣×٢) والتست يعدّي وهو مش شايف حاجة.
 *  ٢. العشرة تخطيطات كلهم معلنين فعلاً في الكتالوج، وعدد الأعمدة المتوقّع لكل واحد صح.
 *  ٣. `homePages` و`homeRows`: كل شاشة مرة واحدة، الترتيب محفوظ، ومفيش صفحة زيادة.
 */
class HomeLayoutTest {

    private fun defs(n: Int): List<ScreenDef> =
        (1..n).map { ScreenDef("s$it", "شاشة $it", { "" }, content = {}) }

    /**
     * التخطيط المتوقّع لكل سمة، مقروء من حقل `layout` بتاعها.
     * مفتاح الخريطة اسم السمة؛ التست بيفشل لو الكتالوج فيه سمة مش هنا، أو هنا سمة مش في الكتالوج.
     */
    private val expected: Map<String, HomeLayout> = mapOf(
        // ٢٢ سمة من Themes22.SPEC
        "مرجان" to HomeLayout.GRID_3X2,
        "جمر" to HomeLayout.LIST_ROWS,
        "كهرمان" to HomeLayout.HERO_STRIP,
        "دبس" to HomeLayout.CAROUSEL,
        "ليمون" to HomeLayout.BENTO,
        "طحلب" to HomeLayout.RADIAL,
        "ربيع" to HomeLayout.WIDE_CARDS,
        "سرخس" to HomeLayout.TIMELINE,
        "يشم" to HomeLayout.GRID_2X3_LARGE,
        "ملاكيت" to HomeLayout.COLLAPSIBLE,
        "تركواز" to HomeLayout.GRID_3X2,
        "لجّة" to HomeLayout.LIST_ROWS,
        "أفق" to HomeLayout.HERO_STRIP,
        "محيط" to HomeLayout.CAROUSEL,
        "غدير" to HomeLayout.BENTO,
        "ليل" to HomeLayout.RADIAL,
        "خزامى" to HomeLayout.WIDE_CARDS,
        "ليلك" to HomeLayout.TIMELINE,
        "زنبق" to HomeLayout.GRID_2X3_LARGE,
        "شفق" to HomeLayout.COLLAPSIBLE,
        "ورد" to HomeLayout.GRID_3X2,
        "جلّنار" to HomeLayout.LIST_ROWS,
        // ١٥ سمة من Themes41.EXTRA
        "فضة" to HomeLayout.TIMELINE,
        "برونز" to HomeLayout.GRID_3X2,
        "بلاتين" to HomeLayout.BENTO,
        "ذهب وردي" to HomeLayout.GRID_2X3_LARGE,
        "تيتانيوم" to HomeLayout.GRID_3X2,
        "فولاذ" to HomeLayout.BENTO,
        "كروم" to HomeLayout.GRID_2X3_LARGE,
        "نحاس أصفر" to HomeLayout.HERO_STRIP,
        "العتيق" to HomeLayout.GRID_3X2,
        "مخطوطة" to HomeLayout.WIDE_CARDS,
        "الحرم" to HomeLayout.GRID_3X2,
        "كسوة" to HomeLayout.LIST_ROWS,
        "النيل" to HomeLayout.HERO_STRIP,
        "الأزهر" to HomeLayout.WIDE_CARDS,
        "مصحف الليل" to HomeLayout.ORNATE,
        // ٤ سمات من Themes41.NEW4 (2026-12-13) — طلب المستخدم ٤١ سمة
        "الأوقات" to HomeLayout.HERO_STRIP,
        "الفسيفساء" to HomeLayout.BENTO,
        "الرخام والذهب" to HomeLayout.WIDE_CARDS,
        "الزجاج" to HomeLayout.GRID_2X3_LARGE,
    )

    @Test fun everyThemeResolvesToItsOwnLayout() {
        val all = Themes41.all()
        assertEquals("عدد السمات في الكتالوج", 41, all.size)
        assertEquals("الكتالوج والتوقّعات لازم يكونوا نفس الأسماء",
            expected.keys, all.map { it.name }.toSet())
        for (t in all) {
            val want = expected.getValue(t.name)
            val got = HomeLayout.of(t.layout)
            assertEquals("سمة ${t.name} بتعلن «${t.layout}»", want, got)
            assertEquals("ofTheme لازم تساوى of", got, HomeLayout.ofTheme(t))
        }
    }

    @Test fun theCatalogueDeclaresEveryLayout() {
        val declared = Themes41.all().map { HomeLayout.of(it.layout) }.toSet()
        // ١١ قيمة في enum مش ١٠: ORNATE («مدالية») كانت معلنة ومستخدمة بسمة واحدة (مصحف الليل)
        // والرقم القديم كان بيعدّها ناقصة. المقيس على الشجرة: ١١ قيمة · ١١ مستخدمة.
        assertEquals("كل التخطيطات لازم يكونوا معلنين في الـ٤١ سمة",
            HomeLayout.values().toSet(), declared)
        assertEquals("عدد التخطيطات", 11, HomeLayout.values().size)
        // ٤١ سمة و٢٩ نص مختلف — الرقم ده هو سبب الشغل كله، ولو اتغيّر لازم حد يعرف.
        assertEquals("عدد نصوص التخطيط المختلفة", 29, Themes41.all().map { it.layout }.toSet().size)
    }

    @Test fun columnCountsAreTheLayoutsOwn() {
        assertEquals(3, HomeLayout.GRID_3X2.columns)
        assertEquals(2, HomeLayout.GRID_2X3_LARGE.columns)
        assertEquals(3, HomeLayout.BENTO.columns)
        assertEquals(1, HomeLayout.WIDE_CARDS.columns)
        assertEquals(1, HomeLayout.TIMELINE.columns)
        assertEquals(4, HomeLayout.HERO_STRIP.columns)
        assertEquals(1, HomeLayout.LIST_ROWS.columns)
        assertEquals(2, HomeLayout.CAROUSEL.columns)
        assertEquals(1, HomeLayout.RADIAL.columns)
        assertEquals(1, HomeLayout.COLLAPSIBLE.columns)
        // «شبكة ٣×٢» يعني ٣ أعمدة × ٢ صفوف = ٦ في الشريحة، و«٢×٣» عمودين × ٣ صفوف = ٦ برضه.
        assertEquals(6, HomeLayout.GRID_3X2.pageSize)
        assertEquals(6, HomeLayout.GRID_2X3_LARGE.pageSize)
        for (l in HomeLayout.values()) {
            assertTrue("صفحة ${l.name} فاضية", l.pageSize >= 1)
            assertTrue("عمود ${l.name} مش منطقي", l.columns >= 1)
            assertTrue("ارتفاع بلاطة ${l.name} صغير", l.tileDp >= 48)
        }
    }

    @Test fun bentoFirstTileSpansTwoColumns() {
        assertEquals(2, HomeLayout.BENTO.spanOf(0))
        assertEquals(1, HomeLayout.BENTO.spanOf(1))
        // البنتو بس اللي بيقسّم بعرض مختلف؛ الباقي عمود لكل بلاطة.
        for (l in HomeLayout.values()) if (l != HomeLayout.BENTO) {
            assertEquals("${l.name} مش بنتو", 1, l.spanOf(0))
        }
        val page = homePages(defs(5), HomeLayout.BENTO).first()
        val rows = homeRows(page, HomeLayout.BENTO)
        assertEquals("شريحة البنتو صفين", 2, rows.size)
        assertEquals(2, rows[0].size)
        assertEquals(3, rows[1].size)
    }

    @Test fun homePagesKeepsEveryScreenExactlyOnce() {
        for (l in HomeLayout.values()) {
            for (n in listOf(0, 1, 5, 6, 7, 80)) {
                val src = defs(n)
                val pages = homePages(src, l)
                if (n == 0) {
                    assertTrue("${l.name}: صفحة لصفر شاشة", pages.isEmpty())
                    continue
                }
                assertEquals("${l.name}/$n: الشاشات ضاعت أو اتكررت", src, pages.flatten())
                assertEquals("${l.name}/$n: الترتيب اتغيّر", src.map { it.id }, pages.flatten().map { it.id })
                assertEquals("${l.name}/$n: عدد الصفحات", (n + l.pageSize - 1) / l.pageSize, pages.size)
                for (p in pages.dropLast(1)) {
                    assertEquals("${l.name}/$n: صفحة ناقصة", l.pageSize, p.size)
                }
                assertTrue("${l.name}/$n: صفحة فاضية", pages.all { it.isNotEmpty() })
                assertTrue("${l.name}/$n: صفحة أكبر من الحجم", pages.all { it.size <= l.pageSize })
            }
        }
    }

    @Test fun homeRowsKeepsEveryScreenExactlyOnce() {
        for (l in HomeLayout.values()) {
            for (n in listOf(1, 5, 6, 7, 80)) {
                val pages = homePages(defs(n), l)
                for ((i, page) in pages.withIndex()) {
                    val rows = homeRows(page, l)
                    assertEquals("${l.name}/$n صفحة$i: الصفوف ضاعت", page, rows.flatten())
                    assertTrue("${l.name}/$n صفحة$i: صف فاضي", rows.all { it.isNotEmpty() })
                    var indexInPage = 0
                    for (row in rows) {
                        var span = 0
                        for (unusedRow in row) { span += l.spanOf(indexInPage); indexInPage++ }
                        assertTrue("${l.name}/$n: صف أوسع من الأعمدة ($span > ${l.columns})", span <= l.columns)
                    }
                }
            }
        }
    }

    @Test fun unknownTextFallsBackInsteadOfCrashing() {
        // الاحتياطي معلن ومقصود: الرئيسية لازم ترسم حاجة. التثبيت بالاسم فوق هو اللي بيمنع
        // إن الاحتياطي يبقى ساتر على نص حقيقي.
        assertEquals(HomeLayout.GRID_3X2, HomeLayout.of(""))
        assertEquals(HomeLayout.GRID_3X2, HomeLayout.of("تخطيط جديد لسه مش متنفذ"))
        // والمسافات حوالين النص ما بتغيّرش النتيجة.
        assertEquals(HomeLayout.CAROUSEL, HomeLayout.of("  كاروسيل صفحات · شريط سفلي  "))
    }
}
