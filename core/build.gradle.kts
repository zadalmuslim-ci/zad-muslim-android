plugins { id("org.jetbrains.kotlin.jvm"); application }
kotlin { jvmToolchain(17) }
application { mainClass.set("zadcore.P3CheckKt") }

// V73: the check harnesses run from sourceSets and are never shipped inside the jar.
tasks.named<Jar>("jar") { exclude("core/P3Check*", "core/P4Check*", "core/P4bCheck*", "core/P5Check*", "core/P6Check*", "core/P7Check*") }

dependencies {
  testImplementation("junit:junit:4.13.2")
}
