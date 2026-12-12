/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة تغطية النسخة الاحتياطية: **أي مفتاح بيتكتب في المخزن المشفّر لازم يكون له قرار في
 * [BackupSchema]** — يا بيتصدّر (قسم أو عائلة)، يا مستثنى بسبب مكتوب.
 *
 * **العيب اللي البوابة دي اتكتبت عشانه (مقيس 2026-12-12 على `1a16918`):** `BackupSchema.kt:4-12`
 * بيدّعي إن فيه بوابة في `tools/gates.py` بتفشل على أي مفتاح مش في الخريطة. **البوابة دي مكانتش
 * موجودة** (`grep BackupSchema tools/` بيرجّع `backup_compat.py` بس، وده بيقيس توافق الصيغة مش
 * التغطية). والنتيجة إن **١٢ حالة متخزّنة كانت برّه النسخة بالصمت**: سجل الصلوات · تقدّم المراجعة
 * المتباعدة · إعدادات الأذان لكل صلاة · مقاس النص · كبير وواضح · لون الورق · تباين وهامش المصحف ·
 * إطار الآية · المسجد · موضع دليل الحج · المسطرة · عرض الخريطة.
 *
 * **إذن صريح من المالك (2026-12-12):** «النسخة اللي ترجّع تطبيقًا ناقص إعداداته مصيدة».
 * فالبوابة بتمنع **أي مفتاح جديد** يفلت من غير قرار، والسقف ينزل لما الـ١٢ يتصلحوا.
 *
 * **الكاناري:** البوابة بتتقاس على نص فيه مفتاح مزروع — لازم تمسكه. بوابة بتعدّي على الشجرة
 * وهي مش شايفة حاجة أسوأ من مفيش بوابة.
 */
class BackupCoverageTest {

    private val dir = File("src/main/java/com/zadmuslim/app2")

    /** السقف المعلن: المفاتيح اللي لسه برّه النسخة. **لازم يوصل صفر** لما الـ١٢ يتصلحوا. */
    private val knownUncovered: Set<String> = setOf(
        // ١) كبير وواضح
        "big_clear",
        // ٢) سجل الصلوات (مفتاح لكل يوم)
        "PrayerTracker.kt:write",
        // ٣) تقدّم المراجعة المتباعدة
        "srs_ids",
        "HifzSrs.kt:review",
        "HifzSrs.kt:import",
        // ٤) إعدادات الأذان لكل صلاة (صامت + مدة التنبيه)
        "AdhanPrefs.kt:writeInt",
        // ٥) مقاس النص لكل نوع
        "ReadingPrefs.kt:setIndex",
        // ٦) لون الورق
        "papertone",
        // ٧) تباين وهامش المصفح
        "ms_tone",
        "ms_margin",
        // ٨) إطار مشاركة الآية
        "ayahframe",
        // ٩) المسجد المختار
        "masjid",
        // ١٠) موضع دليل الحج
        "HajjGuide.kt:setPosition",
        // ١١) مسطرة/حاسبة
        "rulercal",
        // ١٢) عرض الخريطة
        "mapview",
        // وقرارين في الخريطة نفسها: مفتاح التخزين «deeds» بيتصدّر باسم deeds_v1، ومسار الاستعادة
        // في BackupIo بيكتب مفاتيح جاية من ملف متحقَّق منه.
        "deeds",
        "BackupIo.kt:apply",
    )

    private fun text(f: File) = f.readText()

    /** كود بلا تعليقات: مفتاح جوّه تعليق مش كتابة. */
    private fun code(f: File): String = text(f).lines()
        .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
        .joinToString("\n")

    /** بلوك `val NAME ... = mapOf(...)` من ملف الخريطة. */
    private fun block(schema: String, name: String): String {
        val start = schema.indexOf("val " + name)
        if (start < 0) return ""
        val rest = schema.substring(start)
        val end = rest.indexOf("\n    /**", 1).let { if (it < 0) rest.length else it }
        return rest.substring(0, end)
    }

    private fun pairs(block: String): Map<String, String> =
        Regex("""\"([^\"]+)\"\s*to\s*(?:[A-Z_]+|\"[^\"]*\")""").findAll(block)
            .associate { it.groupValues[1] to "" }

    private class Schema(
        val keys: Set<String>,
        val families: Set<String>,
        val excluded: Set<String>,
        val dynamic: Set<String>,
    )

    private fun schema(): Schema {
        val s = text(File(dir, "BackupSchema.kt"))
        return Schema(
            keys = pairs(block(s, "KEY_SECTION")).keys,
            families = pairs(block(s, "KEY_FAMILIES")).keys,
            excluded = pairs(block(s, "EXCLUDED_KEYS")).keys,
            dynamic = pairs(block(s, "DYNAMIC_WRITE_SITES")).keys,
        )
    }

    /**
     * بادئة المفتاح اللي بتبنيها دالة مساعدة زي `key(id)` أو `storeKey(kind)` في نفس الملف.
     * بتفكّ الحالة `PREFIX + id` كمان، وإلا دالة بتلف على ثابت كانت هتتحسب مجهولة وهي مغطّاة.
     */
    private fun helperPrefix(fileText: String, helper: String, consts: Map<String, String>): String? {
        val i = fileText.indexOf("fun " + helper + "(")
        if (i < 0) return null
        val body = fileText.substring(i, minOf(fileText.length, i + 400))
        Regex("""\"([a-zA-Z0-9_.:]*)\"\s*\+""").find(body)?.let { return it.groupValues[1] }
        Regex("""\"([a-zA-Z0-9_.:]+)\"""").find(body)?.let { return it.groupValues[1] }
        Regex("""=\s*([A-Za-z_]\w*)\s*\+""").find(body)?.let { return consts[it.groupValues[1]] }
        return null
    }

    /** المفاتيح المكتوبة ومش مغطّاة — من نص الشجرة زي ما هي. */
    private fun uncovered(sources: Map<String, String>): Set<String> {
        val sc = schema()
        val out = LinkedHashSet<String>()
        fun covered(k: String) = k in sc.keys || k in sc.excluded || k in sc.families ||
            sc.families.any { (it.endsWith(":") || it.endsWith("_")) && k.startsWith(it) }
        for ((name, raw) in sources) {
            val body = raw.lines()
                .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
                .joinToString("\n")
            val consts = Regex("""(?:const )?val (\w+)\s*(?::\s*String)?\s*=\s*\"([^\"]*)\"""")
                .findAll(body).associate { it.groupValues[1] to it.groupValues[2] }
            for (m in Regex("""CryptoStore\.write(?:Now|Async|Wait)?\(\s*([^,]+),""").findAll(body)) {
                val arg = m.groupValues[1].trim()
                if (arg.startsWith("\"")) {
                    val k = arg.trim('"')
                    if (!covered(k)) out.add(k)
                } else if (arg in consts) {
                    val k = consts.getValue(arg)
                    if (!covered(k)) out.add(k)
                } else {
                    val fns = Regex("""\n\s*(?:private |internal |public )?(?:suspend )?fun\s+(\w+)\s*\(""")
                        .findAll(body.substring(0, m.range.first)).map { it.groupValues[1] }.toList()
                    val fn = fns.lastOrNull() ?: "?"
                    val site = name + ":" + fn
                    if (site in sc.dynamic) continue
                    val helper = Regex("""^(\w+)\(""").find(arg)?.groupValues?.get(1)
                    val prefix = helper?.let { helperPrefix(body, it, consts) }
                    if (prefix != null && covered(prefix)) continue
                    out.add(site)
                }
            }
        }
        return out
    }

    private fun sources(): Map<String, String> =
        dir.listFiles { f -> f.name.endsWith(".kt") }!!.associate { it.name to text(it) }

    @Test fun everyStoredKeyHasADecisionInBackupSchema() {
        val found = uncovered(sources())
        val added = found - knownUncovered
        assertEquals(
            "مفاتيح بتتكتب في المخزن ومش في BackupSchema — يا تتضاف لقسم في النسخة، يا تتسجّل في " +
                "EXCLUDED_KEYS بسبب مكتوب: " + added.sorted(),
            0, added.size,
        )
    }

    @Test fun theCeilingOnlyFalls() {
        // لما الـ١٢ يتصلحوا، السطر ده هو اللي بيجبر السقف ينزل: مفتاح اتغطّى ولسه في القايمة = قايمة قديمة.
        val found = uncovered(sources())
        val stale = knownUncovered - found
        assertEquals("مفاتيح اتغطّت ولسه في قايمة السقف — شيلها: " + stale.sorted(), 0, stale.size)
        assertTrue("السقف لازم يوصل صفر في النهاية", knownUncovered.isNotEmpty())
    }

    /** كاناري: مفتاح مزروع لازم البوابة تمسكه. */
    @Test fun theGateCatchesAPlantedKey() {
        val planted = mapOf(
            "CanaryPlanted.kt" to """
                object CanaryPlanted {
                    fun save() { CryptoStore.writeNow("canary_unbacked_key", "1".toByteArray()) }
                }
            """.trimIndent(),
        )
        assertTrue("البوابة مش شايفة مفتاح مزروع", uncovered(planted).contains("canary_unbacked_key"))
        // وكاناري في الاتجاه التاني: مفتاح مغطّى مايتحسبش ناقص.
        val covered = mapOf(
            "CanaryCovered.kt" to """
                object CanaryCovered {
                    fun save() { CryptoStore.writeNow("theme", "x".toByteArray()) }
                }
            """.trimIndent(),
        )
        assertFalse("البوابة بتعدّ مفتاح مغطّى ناقص", uncovered(covered).contains("theme"))
    }
}
