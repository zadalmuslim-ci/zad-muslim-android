plugins { id("org.jetbrains.kotlin.jvm"); application }
kotlin { jvmToolchain(17) }
application { mainClass.set("zpk.VerifyKt") }
dependencies {
  implementation("org.tukaani:xz:1.9")
  testImplementation("junit:junit:4.13.2")
}

tasks.register<JavaExec>("bench") {
    group = "verification"
    description = "K1 random-access gate probe (JVM): open random pack entries, print open times."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("zpk.BenchKt")
}

tasks.register<JavaExec>("k1check") {
    group = "verification"
    description = "K1 gate: full sha256 verify of a pack + random-access open-time distribution (JVM)."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("zpk.K1CheckKt")
}

tasks.register<JavaExec>("biglist") {
    group = "verification"
    description = "Every pack entry at/above a size threshold with 3 open times (JVM)."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("zpk.BigListKt")
}

// V73: the check harnesses run from sourceSets and are never shipped inside the jar.
tasks.named<Jar>("jar") { exclude("zpk/Attack*", "zpk/Bench*", "zpk/BigList*", "zpk/K1Check*", "zpk/Verify*") }
