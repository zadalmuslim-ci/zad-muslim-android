plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }

// 2026-12-13 (قرار main): كل هارنسات الفحص في core/src/test/kotlin/zadcore — صفر `fun main(` في المصدر
// المشحون، فمفيش mainClass ومفيش إقصاء في الجار: مفيش كلاس هارنس في main أصلًا.
// اللي كان قبل كده: `application { mainClass = zadcore.P3CheckKt }` + `exclude("core/P3Check*")` ببادئة غلط
// (الكلاسات بتطلع تحت `zadcore/`)، فالإقصاء كان no-op وP3Check كان بيتشحن في الجار والـAPK.
// الهارنسات المنقولة: P3Check · P4Check · P4bCheck · P5Check · P6Check · P7Check + Dbg.

/* 2026-12-13 (طلب main، إصلاح ١): `DisplayTextCategoryCoverageTest` بيقرا الكتالوج من
   `zad.assets` وإلا من مسار منسوب لجذر الريبو ("app/src/main/assets")، والـtest task بيشتغل من
   `core/` ⇒ المسار بيبقى core/app/src/main/assets = مش موجود، والتست بيسقط على «الكتالوج مش موجود».
   نفس اللي اتعمل في app/build.gradle.kts:622 بالحرف: بنحقن المسار المطلق بدل ما نغيّر مجلد العمل. */
tasks.withType<Test>().configureEach {
  systemProperty("zad.assets", rootProject.file("app/src/main/assets").absolutePath)
}

dependencies {
  testImplementation("junit:junit:4.13.2")
  // adhan-java 1.2.1 (MIT) — محرّك مواقيت مستقل بجانب بورت PrayTimes في PrayerCalc. الجار في
  // tools/m2repo (بصمته مثبتة في gate_adhan_java.py) فالبلد ما بتحتاجش نت وقت البناء.
  implementation("com.batoulapps.adhan:adhan:1.2.1")
}
