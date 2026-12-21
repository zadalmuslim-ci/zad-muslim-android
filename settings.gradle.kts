pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    // 2026-12-13: إصدارات بلجنات Android في مكان واحد. `:benchmark` بيطلب `com.android.test` بلا رقم
    // زي `:app` بالحرف، والرقم لازم يبقى نفس نسخة AGP اللي `:app` بتحلّها — AGP بيرفض موديولين بنسختين.
    plugins {
        id("com.android.application") version "8.5.2"
        id("com.android.test") version "8.5.2"
    }
}
dependencyResolutionManagement {
    repositories {
        // مستودع محلى جوه الشجرة: أى artifact مش موجود فى الكاش بيتحط هنا، فالبناء offline وقابل للتكرار.
        maven { url = uri(rootDir.resolve("tools/m2repo")); content { includeGroup("com.google.guava"); includeGroup("com.batoulapps.adhan") } }
        google(); mavenCentral()
        // 2026-12-21: Tesseract4Android (OCR أوفلاين) — مش على Maven Central، التوزيع الرسمي JitPack.
        // الاعتماد الوحيد اللي بيتجاب من برّه المستودع المحلي، ومثبّت برقم نسخة.
        maven { url = uri("https://jitpack.io"); content { includeGroup("cz.adaptech.tesseract4android") } }
    }
}
rootProject.name = "zad2"
include(":app")
include(":zpk")
include(":core")
include(":cryptolab")
include(":content")
include(":benchmark")
