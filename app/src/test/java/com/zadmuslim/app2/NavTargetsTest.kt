/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة أهداف التنقّل (2026-12-12): كل هدف تنقّل في التطبيق لازم يقابل شاشة مسجّلة.
 *
 * **تصحيح 2026-12-12 (النسخة دي):** النسخة الأولى كانت بتقرا **طبقة تسجيل واحدة** من تلاتة
 * (`ScreenDef("…")` الحرفي في `Screens.kt` بس)، فكانت بتحمرّ على شجرة سليمة: `emergency` و`qibla`
 * و`adhkar` مسجّلين بطريقتين تانيين، والبوابة مش شايفاهم. **بوابة بتحمرّ على الفاضي أسوأ من مفيش
 * بوابة، لأنها بتعلّم الناس إن الأحمر معناه «متوقع».**
 *
 * الطبقات التلاتة اللي التسجيل بيحصل فيها فعلًا:
 *  ١. `ScreenDef("id", …)` الحرفي في `Screens.kt` — التسجيل المباشر.
 *  ٢. `ScreenSpec(id = "…")` في `SpecRegistry.kt` — الشاشات الموصوفة، وبتتسجّل بـ`SpecRegistry.of(id)`.
 *  ٣. `LegacyRoutes.destinations` — أسماء قديمة بتتحوّل لهدف مسجّل، وممكن تتحوّل مرتين (`a` ← `b` ← مسجّل).
 *
 * الهدف يتعبر سليم لو اتحلّ في أي طبقة. ويتعبر ميت لو مااتحلّش في ولا واحدة.
 *
 * **كانوارى (لازم يوقّعوا أحمر، وإلا البوابة مش شايفة حاجة):**
 *  - هدف مزروع مش موجود في أي طبقة ⇒ لازم يتلقط بالاسم.
 *  - هدف بيتحلّ في كل طبقة، وسلسلة تحويل، ودورة مقفولة (`a` ← `b` ← `a`) ⇒ لازم تتحلّ بلا تعليق.
 *  - وكل طبقة لازم ترجّع عدد أكبر من صفر، عشان ريجيكس اتكسر ما يعدّيش الشجرة بصفر يتيم.
 */
class NavTargetsTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private val sources: List<File> = dir.listFiles { f -> f.name.endsWith(".kt") }!!.toList()

    private fun text(f: File) = f.readText()

    /** كود بلا تعليقات: `ScreenDef("x")` جوّه تعليق مش تسجيل، ومايتحسبش شاشة موجودة. */
    private fun code(f: File): String =
        text(f).lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")

    private fun of(name: String) = code(File(dir, name))

    /** الطبقة ١: التسجيل الحرفي في `Screens.kt`. */
    private fun layerScreenDef(): Set<String> =
        Regex("""ScreenDef\("([A-Za-z0-9_]+)"""").findAll(of("Screens.kt")).map { it.groupValues[1] }.toSet()

    /** الطبقة ٢: الشاشات الموصوفة في `SpecRegistry.kt` (`ScreenSpec(id = "…")`). */
    private fun layerSpec(): Set<String> =
        Regex("""\bid\s*=\s*"([A-Za-z0-9_]+)"""").findAll(of("SpecRegistry.kt")).map { it.groupValues[1] }.toSet()

    /** الطبقة ٣: تحويلات `LegacyRoutes` (`"قديم" to "مسجّل"`). */
    private fun layerLegacy(): Map<String, String> =
        Regex("\"([A-Za-z0-9_]+)\"\\s+to\\s+\"([A-Za-z0-9_]+)\"").findAll(of("LegacyRoutes.kt"))
            .associate { it.groupValues[1] to it.groupValues[2] }

    /**
     * الطبقة ٤ (2026-12-22): `UDSpec("id"` في `UserData.kt`.
     *
     * الشاشات دي بتتحوّل لـ`ScreenDef` **وقت التشغيل** عبر `UserDataSpecs.defs()`
     * (`UserData.kt:224-226`) وبيدخلوا في `Registry.all()` (`Screens.kt:119`)، فمش موجودين
     * كـ`ScreenDef("...")` نصّي في `Screens.kt`. من غير الطبقة دي البوابة كانت بتعلن ٥ أهداف
     * «ميتة» — `goals · b3Prio · program · health · tracker` — وهي شغالة فعلًا: الضغط بيدخل
     * `MainActivity.kt:487` ⇒ `defs.firstOrNull { it.id == nt }` ⇒ `Registry.all()` فيه الشاشة.
     */
    private fun layerUserData(): Set<String> =
        Regex("""UDSpec\("([A-Za-z0-9_]+)"""").findAll(of("UserData.kt")).map { it.groupValues[1] }.toSet()

    /** الطبقات الأربعة معًا، والحلّ عبر السلسلة مع حماية من الدورة المقفولة. */
    class Layers(
        val screenDef: Set<String>,
        val spec: Set<String>,
        val legacy: Map<String, String>,
        val userData: Set<String> = emptySet(),
    ) {
        fun resolves(id: String, seen: Set<String> = emptySet()): Boolean {
            if (id in screenDef || id in spec || id in userData) return true
            val next = legacy[id] ?: return false
            if (id in seen) return false
            return resolves(next, seen + id)
        }
    }

    private fun layers() = Layers(layerScreenDef(), layerSpec(), layerLegacy(), layerUserData())

    /** كل أهداف التنقّل في الملفات، بالاسم والموضع. */
    private fun targets(files: List<File>): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        // 2026-12-12: النمط كان `[a-z0-9_]+`، فكل معرّف فيه حرف كبير كان بيتشال من الفحص بصمت:
        // appIcons · mushafPack · ayahNow · tafsirSadi · duaJami · corpusImport، والأهداف
        // tafsirList · hadithBooks · placeDetail · topicPage · unifiedSearch · التفاسير الخمسة.
        // القياس: ٣٠ هدف تحت الفحص بدل ٤٥، و«يتيم=٠» على الشجرة دي كان معناه إن الاتنين شغالين،
        // مش إن الخمسة عشر سليمين. بعد التوسيع: ٤٥ هدف · ٠ يتيم.
        val patterns = listOf(
            Regex("""\bgo\s*=\s*"([A-Za-z0-9_]+)""""),
            Regex("""\bNav\.go\(\s*"([A-Za-z0-9_]+)""""),
            Regex("""\bNav\.target\s*=\s*"([A-Za-z0-9_]+)""""),
            Regex("""\broute\s*=\s*"([A-Za-z0-9_]+)""""),
            // صفوف الإعدادات: `ZadSetting("id", …)` بتوّدي بـ`Nav.go(s.go, 1)`.
            Regex("""ZadSetting\("([A-Za-z0-9_]+)""""),
        )
        for (f in files) {
            code(f).lines().forEachIndexed { i, line ->
                for (p in patterns) for (m in p.findAll(line))
                    out.getOrPut(m.groupValues[1]) { mutableListOf() }.add("${f.name}:${i + 1}")
            }
        }
        return out
    }

    @Test fun everyNavigationTargetResolvesInOneOfTheThreeLayers() {
        val l = layers()
        // الطبقات مش فاضية: ريجيكس اتكسر مايعدّيش الشجرة بصفر يتيم ويقول «كله تمام».
        assertTrue("طبقة ScreenDef فاضية، الريجيكس مش شايف التسجيل المباشر", l.screenDef.isNotEmpty())
        assertTrue("طبقة SpecRegistry فاضية، الريجيكس مش شايف الشاشات الموصوفة", l.spec.isNotEmpty())
        assertTrue("طبقة LegacyRoutes فاضية، الريجيكس مش شايف التحويلات", l.legacy.isNotEmpty())
        assertTrue("طبقة UserData (UDSpec) فاضية، الريجيكس مش شايف الشاشات الموصوفة هناك", l.userData.isNotEmpty())

        val t = targets(sources)
        assertTrue("مفيش أهداف تنقّل اتقرت خالص", t.isNotEmpty())
        val orphans = t.filterKeys { !l.resolves(it) }
        assertEquals(
            "أهداف تنقّل بلا شاشة في أي طبقة: " + orphans.entries.joinToString(" · ") { "${it.key} ← ${it.value}" },
            0, orphans.size,
        )
        println(
            "NAV_LAYERS screenDef=${l.screenDef.size} spec=${l.spec.size} legacy=${l.legacy.size} userData=${l.userData.size} " +
                "targets=${t.size} orphans=0",
        )
    }

    @Test fun canaryADeadTargetIsCaught() {
        // هدف مزروع مش موجود في أي طبقة: نفس الفحص لازم يرجّعه بالاسم.
        val fake = File.createTempFile("navcanary", ".kt")
        fake.writeText("""fun x() { Nav.go("__orphan_canary__", 1) }""")
        try {
            val l = layers()
            val orphans = targets(listOf(fake)).filterKeys { !l.resolves(it) }
            assertTrue("الكاناري عدّى، البوابة مش شايفة الهدف الميت", orphans.containsKey("__orphan_canary__"))
        } finally { fake.delete() }
    }

    @Test fun canaryEveryLayerResolvesAndCyclesTerminate() {
        // الطبقات التلاتة + سلسلة تحويل + دورة مقفولة، بلا شجرة: الحلّ نفسه تحت الاختبار.
        val l = Layers(
            screenDef = setOf("direct"),
            spec = setOf("described"),
            legacy = mapOf("old" to "direct", "chain" to "old", "loopA" to "loopB", "loopB" to "loopA"),
        )
        assertTrue("الطبقة المباشرة مش بتتحلّ", l.resolves("direct"))
        assertTrue("طبقة المواصفات مش بتتحلّ", l.resolves("described"))
        assertTrue("تحويل واحد مش بيتحلّ", l.resolves("old"))
        assertTrue("سلسلة تحويل مش بتتحلّ", l.resolves("chain"))
        assertTrue("هدف مش موجود عدّى", !l.resolves("__nope__"))
        assertTrue("دورة مقفولة علّقت أو عدّت", !l.resolves("loopA"))
    }
}
