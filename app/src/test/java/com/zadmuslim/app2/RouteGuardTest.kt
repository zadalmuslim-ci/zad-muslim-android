/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * كل طريق مسدود بيبدأ باسم صفحة مش موجود.
 *
 * `LegacyRoutes.kt` بتحوّل روابط قديمة لصفحات حالية، و`ZadChrome.kt` (الدوك) و`ZadDesign.kt` (أيقونة كل
 * صفحة) فيهم نفس الأسماء. لو اسم صفحة اتغيّر في `Gen713.kt` أو `Screens.kt` ومحدش عدّل الجداول دي، الرابط
 * بيفضل موجود في الكود وبيوصل لشاشة فاضية عند المستخدم. الكومبايلر مش بيشوف ده (كله سلاسل)، وبوابة الفتح
 * بتفتح الصفحات المسجّلة بس — مش الأسماء القديمة اللي بتشاور عليها.
 *
 * التست بيقرا الشجرة (نفس أسلوب `ReaderWiringTest`) وبيتأكد إن كل هدف مسجّل فعلًا.
 */
class RouteGuardTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private fun text(n: String) = File(dir, n).readText()

    private fun ids(re: Regex, file: String): Set<String> =
        re.findAll(text(file)).map { it.groupValues[1] }.toSet()

    /** الصفحات المسجّلة: جدول ٧١٣ + جدول الشاشات. */
    private fun registered(): Set<String> =
        ids(Regex("GenEntry\\(\"([^\"]+)\""), "Gen713.kt") +
            ids(Regex("ScreenDef\\(\"([^\"]+)\""), "Screens.kt") +
            // 2026-12-11: الصفحات المبنية من المواصفات بتتسجّل بـSpecRegistry.of(...) — كانت ناقصة من العدّ،
            // فكانت بتتحسب «مش مسجّلة» والتست بيحمرّ على كود سليم.
            ids(Regex("SpecRegistry\\.of\\(\"([^\"]+)\"\\)"), "Screens.kt")

    @Test fun everyLegacyAliasPointsAtARegisteredScreen() {
        val targets = ids(Regex("\"\\s*to\\s*\"([^\"]+)\""), "LegacyRoutes.kt")
        assertTrue("جدول الروابط القديمة فاضي — التعبير النمطى بقى مش لاقي حاجة", targets.isNotEmpty())
        assertEquals("روابط قديمة بتشاور على اسم مش مسجّل", emptyList<String>(), (targets - registered()).sorted())
    }

    /** مفاتيح الأيقونات بتخدم الأقسام كمان (`ZadIcons.section("boost")` في الإعدادات) — مش شاشات بس. */
    private fun sectionKeys(): Set<String> =
        (File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") } ?: emptyArray())
            .flatMap { f -> Regex("ZadIcons\\.section\\(\"([^\"]+)\"\\)").findAll(f.readText()).map { it.groupValues[1] } }
            .toSet()

    @Test fun everyDockEntryAndIconPointsAtARegisteredScreen() {
        val known = registered()
        val dock = ids(Regex("DockItem\\(\"([^\"]+)\""), "ZadChrome.kt")
        val icons = ids(Regex("\n\\s+\"([^\"]+)\"\\s*->\\s*R\\.drawable"), "ZadDesign.kt")
        assertTrue("الدوك فاضي — التعبير النمطى بقى مش لاقي حاجة", dock.isNotEmpty())
        assertTrue("جدول الأيقونات فاضي — التعبير النمطى بقى مش لاقي حاجة", icons.isNotEmpty())
        assertEquals("مدخلات دوك بتشاور على اسم مش مسجّل", emptyList<String>(), (dock - known).sorted())
        assertEquals("صفوف أيقونات بتشاور على اسم مش مسجّل", emptyList<String>(), (icons - known - sectionKeys()).sorted())
    }
}
