plugins { id("org.jetbrains.kotlin.jvm") }

kotlin { jvmToolchain(17) }

// The one module that knows where content comes from. It has no Android dependency on purpose: the Android
// asset reader is a ByteSource the app registers, so every rule in here is testable on a plain JVM.
dependencies {
    implementation(project(":zpk"))
    testImplementation("junit:junit:4.13.2")
}
