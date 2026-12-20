/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * عقد التاجات: الشاشات الستة اتصمّمت من جديد، والتاجات اللي التستات القديمة بتدوّر عليها لازم تفضل موجودة.
 *
 * الاختبار بيقرا المصدر (مش الشجرة المركّبة) وبيتأكد إن كل تاج أساسى لسه مكتوب في ملفه:
 * الرئيسية · الإعدادات · القرآن · المصحف · المكتبة · أدوات. لو حد شال تاج بالغلط، الاختبار بيفشل قبل البناء.
 */
class ZadScreensTagsTest {
    /** كود بلا تعليقات وبلا سطور import: تعليق بيذكر نداء مش نداء، و`import ...clickable` مش نداء. */
    private fun code(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().filterNot { it.trimStart().startsWith("import ") }
            .joinToString("\n") { it.substringBefore("//") }

    /** عدّ ظهور نص في الكود — عدّ مش «موجود/مش موجود». */
    private fun count(hay: String, needle: String): Int = if (needle.isEmpty()) 0 else hay.split(needle).size - 1

    /** كاناري: تعليق أو سطر import فيه نفس النص لازم يرجّع صفر. */
    @Test fun canaryCommentsAndImportsAreNotCode() {
        val fake = "import a.b.clickable\n// ZadHaptic.fire(view, kind)\n/* TextButton( */\nfun x() { }\n"
        assertEquals("تعليق/import اتحسب كود", 0, count(code(fake), "ZadHaptic.fire(view, kind)"))
        assertEquals("import اتحسب نداء", 0, count(code(fake), ".clickable"))
        assertEquals("تعليق بلوك اتحسب نداء", 0, count(code(fake), "TextButton("))
        assertEquals("الكود الحقيقي ما اتحسبش", 1, count(code("fun x() { ZadHaptic.fire(view, kind) }"), "ZadHaptic.fire(view, kind)"))
    }


    private val root = File("src/main/java/com/zadmuslim/app2")

    private fun src(name: String): String {
        val f = File(root, name)
        assertTrue("الملف مش موجود: " + name, f.exists())
        return code(f.readText())
    }

    private fun mustHave(file: String, tags: List<String>) {
        val t = src(file)
        for (tag in tags) {
            assertTrue("التاج " + tag + " اختفى من " + file, t.contains("\"" + tag + "\""))
        }
    }

    @Test fun homeKeepsItsContract() {
        mustHave(
            "HomeScreen.kt",
            listOf(
                "home_scroller", "home_greet", "home_next_prayer", "home_next_name",
                "home_next_time", "home_date", "home_line", "home_sections",
            ),
        )
        val t = src("HomeScreen.kt")
        // كل قسم على الرئيسية لازم ياخد تاج home_<id> من نفس المعرّف.
        assertTrue("تاج home_<id> مش متبني من معرّف الشاشة", t.contains("\"home_\" + def.id") || t.contains("\"home_\" + defs["))
    }

    @Test fun settingsKeepsItsContract() {
        mustHave("SettingsV2.kt", listOf("settings_hub", "settings_title", "settings_"))
        val t = src("SettingsV2.kt")
        for (id in listOf("muezzin", "themes22", "selfcheck", "about", "guide", "licenses")) {
            assertTrue("صف الإعداد " + id + " اختفى", t.contains("\"" + id + "\""))
        }
        // الصفوف بقت من ZadRow، والتاج على الصف والأجزاء.
        assertTrue("الصفوف مش من المكوّن الموحّد", t.contains("ZadRow("))
        // مفتاح الاتجاه موجود للتجربة (بيتشال بعد ما صاحب التطبيق يختار).
        assertTrue("مفتاح الاتجاه مش موجود", t.contains("settings_dir_"))
    }

    @Test fun quranAndMushafKeepTheirContract() {
        mustHave(
            "QuranScreens.kt",
            listOf(
                "sname", "surah_missing", "bm_btn", "to_mushaf", "toast", "basmala",
                "prev", "next", "save_resume",
                "mtitle", "mprev", "mnext", "mjump", "mheader",
            ),
        )
        val t = src("QuranScreens.kt")
        assertTrue("تاج الآية ay_<n> اختفى", t.contains("\"ay_\${i + 1}\"") || t.contains("\"ay_\""))
        // 2026-12-13: كان بيأكّد على نص **مش موجود في الملف** (mv_ + v[0] + v[1]) فكان بيأكّد على حاجة
        // اتشالت. ورقة المصحف عقدة واحدة (mpage) ومفيش عقدة لكل آية، فالتأكيد بقى على اللي بيتحقق فعلًا.
        assertTrue("تاج ورقة المصحف mpage اختفى", t.contains("\"mpage\""))
        // نص الآية نفسه ما اتغيّرش: بيتعدّى زي ما هو لـZadPageAyah، والعلامة المصحفية بتتضاف في ayahLine.
        assertTrue("نص الآية اتغيّر", t.contains("ZadPageAyah(s.verses[i], i + 1"))
        assertTrue("علامة آخر الآية مش من ayahMark", src("ZadMushaf.kt").contains("fun ayahLine(verse: String, n: Int)"))
    }

    @Test fun mushafPageKeepsItsShape() {
        // الورقة: إطار مزدوج + رقم صفحة + خط تقدّم — كلهم توكنز، مفيش رقم في الشاشة.
        mustHave("ZadMushaf.kt", listOf("mushaf_page", "mfooter"))
        val m = src("ZadMushaf.kt")
        for (tok in listOf(
            "PAGE_RADIUS_DP", "PAGE_LINE_F", "PAGE_ORNA_STROKE_DP", "PAGE_CORNER_R_F",
            "PAGE_BAND_H_DP", "PAGE_FOOT_ORNA_DP", "PAGE_PROGRESS_DP",
        )) {
            assertTrue("التوكن " + tok + " مش مقروء في الورقة", m.contains(tok))
        }
        val q = src("QuranScreens.kt")
        for (tok in listOf("PAGE_INSET_DP", "PAGE_PAD_DP", "PAGE_JUMP_W_DP")) {
            assertTrue("التوكن " + tok + " مش مقروء في شاشة المصحف", q.contains(tok))
        }
        // الخط المصحفي والعدل وعلامة U+06DD — الركايز التلاتة اللي الشكل القديم ما كانش فيهم.
        assertTrue("خط المصحف مش مستخدم", m.contains("AppFont.Face.QURAN"))
        assertTrue("العدل مش مستخدم", m.contains("TextAlign.Justify"))
        assertTrue("علامة الآية مش U+06DD", m.contains("\\u06DD"))
        assertTrue("الإطار مش مرسوم", m.contains("drawBehind"))
        // عشر لوحات ألوان، وفتحة خط المجمع، وتبديل اللوحة صفحة بصفحة.
        assertTrue("لوحات الصفحة مش معرّفة", m.contains("MUSHAF_SKINS"))
        assertTrue("فتحة خط المجمع مش موجودة", m.contains("KFQPC_ASSET"))
        assertTrue("اللوحة مش بتتبدّل بالصفحة", m.contains("fun mushafSkin(page: Int)"))
        assertTrue("شاشة المصحف مش بتستخدم لوحة الصفحة", q.contains("mushafSkin(p0)"))
        // G33: صفر زجاج تحت النص في القارئين.
        for (f in listOf("QuranScreens.kt", "ZadMushaf.kt")) {
            val s = src(f)
            assertTrue("زجاج تحت نص شرعي في " + f, !s.contains("zadGlass") && !s.contains("GlassBackdrop"))
        }
    }

    @Test fun libraryAndToolsKeepTheirContract() {
        val lib = src("OiLib.kt")
        assertTrue("تاج فهرس المكتبة اختفى", lib.contains("\"\${tag}_cat_\$i\""))
        assertTrue("تاج الكتاب اختفى", lib.contains("\"\${tag}_book_\$i\""))
        assertTrue("تاج الخطأ اختفى", lib.contains("\"\${tag}_bad\""))
        // 2026-12-11: كان بيدوّر على "tools_" + في LegacyRoutes.kt — ملف الشاشة القديمة اللي اتشالت.
        val tools = src("SpecRegistry.kt")
        for (tag in listOf("tools_title", "tools_group", "tools_calc", "tools_datecalc", "tools_qibla", "tools_tasbih"))
            assertTrue("تاج أدوات اختفى: " + tag, count(tools, "\"" + tag + "\"") >= 1)
        assertTrue("شاشة الأدوات مش من المكوّن الموحّد", count(tools, "SpecRow(") >= 1 && count(tools, "SpecBlock.") >= 1)
    }

    @Test fun noHandWrittenSizeInTheSixScreens() {
        // الشاشات الستة بتقرا من السلّم: مفيش dp/sp مكتوب بالإيد جواها.
        for (f in listOf("HomeScreen.kt", "SettingsV2.kt", "QuranScreens.kt", "OiLib.kt", "ZadKit.kt", "ZadIdentity.kt")) {
            val t = src(f)
            val hits = Regex("[0-9.]+\\.(dp|sp)\\b").findAll(t).count() +
                Regex("\\b(dpx|spx)\\([0-9]").findAll(t).count()
            assertTrue("مقاس مكتوب بالإيد في " + f + " = " + hits, hits == 0)
        }
    }
}
