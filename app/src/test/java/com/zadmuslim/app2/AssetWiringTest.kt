/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **«الشاشة بترسم» مش «الشاشة بتشتغل».**
 *
 * كل باگ اتصاد في مسار الأماكن كان من نفس النوع: الواجهة موجودة، والوصلة بينها وبين البيانات أو الحالة
 * **مقطوعة** — وكلها بتعدّي الكومبايل وبتعدّي التستات، لأن التست بيختبر الحتة اللي شغالة مش الوصلة:
 * ١) `Assets.kmap` كان **مقروء ومش متحمّل** ⇒ الخريطة ما كانتش بتظهر أصلًا.
 * ٢) `clusters` كانت `val` محلي جوّه `pointerInput` ⇒ الدبابيس ما كانتش بتتضغط.
 * ٣) رسالة «محتاجة ملف knowledge_map.json» كانت بتشاور على ملف مش موجود في الأصول.
 * ٤) `Store.resume` كان بيتكتب ومش بيتقرأ ⇒ دوسة الآية كانت بتفتح أول السورة.
 *
 * التست ده بيمسك النوع الأول: **حقل أصل معرّف في [Assets] وما بيتحمّلش في أي مكان**.
 */
class AssetWiringTest {

    /** حقول الأصول: `@Volatile var <name>: String = ""` جوّه `object Assets`. */
    private fun declaredAssetFields(): Set<String> {
        val src = File("src/main/java/com/zadmuslim/app2/Books.kt").readText()
        val at = src.indexOf("object Assets {")
        assertTrue("object Assets موجود في Books.kt", at >= 0)
        val line = src.substring(at, minOf(src.length, at + 2000)).substringBefore('\n')
        return Regex("var (\\w+): String = \"\"").findAll(line).map { it.groupValues[1] }.toSet()
    }

    private fun mainSources(): List<File> =
        File("src/main/java").walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()

    /** كل الأسماء اللي بتتحط: `Assets.<name> = …` في أي ملف في الشجرة. */
    private fun assignedFields(): Set<String> {
        val out = HashSet<String>()
        for (f in mainSources()) {
            for (m in Regex("Assets\\.(\\w+)\\s*=[^=]").findAll(f.readText())) out.add(m.groupValues[1])
        }
        return out
    }

    @Test fun everyAssetFieldIsLoadedSomewhere() {
        val declared = declaredAssetFields()
        assertTrue("لقيت حقول الأصول: $declared", declared.size >= 10)
        val missing = declared - assignedFields()
        assertEquals(
            "أصول معرّفة وما بتتحمّلش في أي مكان (الشاشة اللي بتقراها بتبقى ميتة): " + missing.sorted(),
            emptySet<String>(),
            missing,
        )
    }

    @Test fun theMapAssetIsTheOneTheMessageNames() {
        // الرسالة كانت بتقول `knowledge_map.json` والأصل اسمه `world_map.js` — نص بيبعت المستخدم لملف مش موجود.
        val activity = File("src/main/java/com/zadmuslim/app2/MainActivity.kt").readText()
        assertTrue("الخريطة بتتحمّل من world_map.js", activity.contains("Assets.kmap = txtG(\"world_map.js\")"))
        assertTrue("الأماكن بتتحمّل من places_all.js", activity.contains("Assets.places = txtG(\"places_all.js\")"))
        assertTrue("أصل الخريطة موجود", File("src/main/assets/world_map.js").exists())
        assertTrue("أصل الأماكن موجود", File("src/main/assets/places_all.js").exists())
        val kbank = File("src/main/java/com/zadmuslim/app2/KBank.kt").readText()
        assertTrue("رسالة «محتاجة ملف» بتسمّي الأصل الحقيقي", kbank.contains("world_map.js"))
        assertTrue("وما بتسمّيش ملف مش موجود", !kbank.contains("knowledge_map.json"))
    }
}
