plugins {
  // بلجنات Android بلا رقم هنا: إصداراتها معلنة في settings.gradle.kts (pluginManagement.plugins)
  // عشان `:app` و`:benchmark` ياخدوا نفس نسخة AGP بالحرف.
  id("com.android.application") apply false
  id("com.android.test") apply false
  id("org.jetbrains.kotlin.android") version "2.0.21" apply false
  id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
  id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}

// ─────────────────────────────────────────────────────────────────────────────────────────────
// 2026-12-21 (قرار main): بوابة الجواب وبناء فهرس البحث بيحتاجوا مترجم Kotlin، وكان الحل في CI
// تنزيل `kotlin-compiler-2.1.0.zip` (~٨٠ ميجا) كل رن. المترجم موجود أصلًا في الكاش كـ
// `kotlin-compiler-embeddable` (نفس نسخة البلجن 2.0.21)، فبنعمل منه `kotlinc` وهمي ونمرّره للأدوات.
// كده: صفر تنزيل زيادة، ونفس المترجم اللي بيترجم المشروع هو اللي بيترجم الهارنس.
// ─────────────────────────────────────────────────────────────────────────────────────────────
val kotlincFromGradle by tasks.registering {
    group = "verification"
    description = "يكتب kotlinc من kotlin-compiler-embeddable اللي Gradle نزّله أصلًا"
    val cfg = configurations.detachedConfiguration(
        dependencies.create("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.0.21"),
        dependencies.create("org.jetbrains.kotlin:kotlin-stdlib:2.0.21"),
    )
    val outDir = layout.buildDirectory.dir("kotlinc")
    outputs.dir(outDir)
    doLast {
        val jars = cfg.files
        val embeddable = jars.first { it.name.startsWith("kotlin-compiler-embeddable") }
        val stdlib = jars.first { it.name.startsWith("kotlin-stdlib-2") }
        val bin = outDir.get().asFile.resolve("bin").apply { mkdirs() }
        val lib = outDir.get().asFile.resolve("lib").apply { mkdirs() }
        // gate_answer_guard.py بيدوّر على الـstdlib جنب الـkotlinc (lib/kotlin-stdlib.jar) عشان يمرّره للـclasspath.
        lib.resolve("kotlin-stdlib.jar").writeBytes(stdlib.readBytes())
        val w = bin.resolve("kotlinc")
        w.writeText(
            "#!/bin/sh\nexec java -cp '" + embeddable.absolutePath + ":" + stdlib.absolutePath +
                "' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \"\$@\"\n"
        )
        w.setExecutable(true)
        logger.lifecycle("kotlinc wrapper: " + w.absolutePath)
    }
}

val searchIndex by tasks.registering(Exec::class) {
    group = "verification"
    description = "يبني فهرس البحث من الشجرة ويكتب tools/index_meta.tsv من أرقام البناء"
    dependsOn(kotlincFromGradle)
    val tree = projectDir.absolutePath
    val wrapper = layout.buildDirectory.get().asFile.resolve("kotlinc/bin/kotlinc").absolutePath
    commandLine(
        "python3", "$tree/tools/search_index_build.py",
        "--tree", tree,
        "--work", "$tree/build/search_index",
        // في CI بنكتبه في build/ مش في tools/: ملف متتبَّع بيتغيّر وسط الرن بيكسر بوابة TREE_MANIFEST (G58).
        "--write-meta", "$tree/build/index_meta.tsv",
        "--kotlinc", wrapper,
    )
}

val answerGuard by tasks.registering(Exec::class) {
    group = "verification"
    description = "بوابة الجواب: التطبيق ما يجبش على سؤال مش في المكتبة (AnswerBench على zadcore.AnswerEngine)"
    dependsOn(searchIndex)
    val tree = projectDir.absolutePath
    val wrapper = layout.buildDirectory.get().asFile.resolve("kotlinc/bin/kotlinc").absolutePath
    commandLine(
        "python3", "$tree/tools/gate_answer_guard.py",
        "--tree", tree,
        "--index", "$tree/build/search_index/oi_search.idx",
        "--docs", "$tree/build/search_index/docs.tsv",
        "--offsets", "$tree/build/search_index/offsets.tsv",
        "--kotlinc", wrapper,
    )
}
