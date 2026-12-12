pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositories {
        // مستودع محلى جوه الشجرة: أى artifact مش موجود فى الكاش بيتحط هنا، فالبناء offline وقابل للتكرار.
        maven { url = uri(rootDir.resolve("tools/m2repo")); content { includeGroup("com.google.guava") } }
        google(); mavenCentral()
    }
}
rootProject.name = "zad2"
include(":app")
include(":zpk")
include(":core")
include(":cryptolab")
include(":content")
include(":benchmark")
