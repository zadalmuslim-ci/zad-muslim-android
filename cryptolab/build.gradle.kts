plugins { id("org.jetbrains.kotlin.jvm"); application }
kotlin { jvmToolchain(17) }
application { mainClass.set("cryptolab.MainKt") }
// Isolated lab: never a dependency of :app, never shipped in the APK.
tasks.named<JavaExec>("run") {
    workingDir = projectDir                      // vectors.txt lands in cryptolab/
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}

// V73: the cryptolab harness runs from sourceSets and is never shipped inside the jar.
tasks.named<Jar>("jar") { exclude("cryptolab/Main*") }
