plugins { id("org.jetbrains.kotlin.jvm"); application }
kotlin { jvmToolchain(17) }
application { mainClass.set("zadcore.P3CheckKt") }

// V73: the check harnesses run from sourceSets and are never shipped inside the jar.
// 2026-12-13 (عيب مقيس): الأنماط كانت `core/P*Check*` — والكلاسات بتطلع تحت `zadcore/` (اسم الپاكدج)،
// فالإقصاء ما كانش بيمسك حاجة وP3Check كان بيتشحن في الجار والـAPK. اتصلحت البادئة.
// P4/P5/P7 وDbg انتقلوا لـcore/src/test/kotlin/zadcore (source set مش بيتشحن) فمش محتاجين إقصاء.
tasks.named<Jar>("jar") { exclude("zadcore/P3Check*", "zadcore/P3CheckKt*", "zadcore/P4bCheck*", "zadcore/P6Check*") }

dependencies {
  testImplementation("junit:junit:4.13.2")
}
