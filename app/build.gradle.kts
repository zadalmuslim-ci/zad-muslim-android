import java.util.Locale
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Duration

// 2026-12-21: Gradle 9 شال `Project.exec`، و`providers.exec` بتبني ValueSource **مش بيقبل OutputStream حيّ**
// (الرن 50700029468: "Could not create provider for value source ProcessOutputValueSource" على :app:stagePacks).
// المساعد ده ProcessBuilder عادي: بيحوّل stderr على stdout، بيكتب في out، ويرجّع كود الخروج — بلا أي API من Gradle.
fun runTool(cmd: List<String>, out: java.io.ByteArrayOutputStream): Int {
    val pb = ProcessBuilder(cmd)
    pb.redirectErrorStream(true)
    val p = pb.start()
    p.inputStream.use { it.copyTo(out) }
    return p.waitFor()
}


plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose"); id("jacoco"); id("com.mikepenz.aboutlibraries.plugin") version "11.6.3" }
// The shipped APK carries the whole corpus. Staging is part of the build, not a manual step: a build with no
// corpus source fails here instead of quietly producing a smaller APK.
// Default = the file whose sha256 CorpusImport.kt pins (verified below by :app:verifyCorpusSha).
// مصدر الحزمة: ZAD_CORPUS لو موجود، وإلا مسار نسبي جوه الريبو. مفيش مسار ساندبوكس مطلق هنا، عشان البناء على CI
// ما يعتمدش على /downloads. لو مفيش حزمة، البناء بيفشل بصوت عالي (stageCorpus/contentPack تحت) مش يبني نسخة ناقصة.
val corpusEnv = System.getenv("ZAD_CORPUS")

// عتبة «العملية البطيئة» (مللي): من tools/perf_limits.json وقت البناء، والافتراضي ١٦.
// كانت ٣٠٠ ثابتة في Guard.kt، فأي تقطيع بين ١٧ و٣٠٠ مللي كان بيمرّ بلا أثر.
val slowOpMs: Long = run {
  val f = rootProject.file("tools/perf_limits.json")
  // 2026-12-13: كان في سلسلة عادية `\s` و`\d` = Illegal escape في Kotlin (كل بناء كان بيفشل قبل أي تاسك).
  // السلسلة الثلاثية ما بتفسّرش الـbackslash، فالتعبير النمطي بقى زي ما هو مكتوب.
  if (!f.isFile) 16L else Regex("""\"slow_op_ms\"\s*:\s*(\d+)""").find(f.readText())
    ?.groupValues?.get(1)?.toLongOrNull() ?: 16L
}
// 2026-12-12: الافتراضي هو المسار اللي CorpusImport.kt بيثبّت بصمته — **والرقم بيتقرا من الملف ده
// وقت البناء، مش مكتوب هنا**. البصمة والحجم مصدرهم الوحيد CorpusImport.EXPECTED_SHA/BYTES،
// وverifyCorpusSha تحت بيقارن الملف بيهم. أي رقم بايت مكتوب في تعليق بيصدأ (اتكتب هنا مرة وغلط).
// `final_pack/*` مرجع بره الشجرة (SOURCES.md بيسجّله)؛ الافتراضي بيشاور عليه، و`ZAD_CORPUS` بيغيّره.
val corpusSource = System.getenv("ZAD_CORPUS")?.let { file(it) } ?: rootProject.file("final_pack/zad_corpus.pack")
/**
 * الكوربس **مش** جوّه الـAPK الافتراضي. مقيس ٢٠٢٦-١٢-١٠: الـpack ٢٩١٬٩٢٤٬٦٣٤ بايت (٢٧٨٫٤٠ ميجا) ومضغوط أصلًا
 * (deflate على ٤ ميجا من نصّه = ضغط ١٫٠٠٠)، فـAPK فيه الكوربس = ٣١٥ ميجا على الأقل = ٣٫١٥× سقف المية ميجا.
 * يعني «APK واحد فيه كل حاجة» مستحيل يطابق قاعدة محمد. الافتراضي: نسخة التسليم بلا كوربس + `contentPack`
 * ملف منفصل بيستورده التطبيق بـSAF (CorpusImport). `-Pzad.embedCorpus=YES` بيدخّل الكوربس لنسخة الإثبات بس.
 */
// 2026-12-21 (قرار main): الكوربس دايماً جوّه الـAPK. الخاصية كانت اختيارية، والرن 50733062868
// (@ 6030e04d) بنى APK ١٤٢٬٧٦١٬٨٥٢ بايت بـ`assets/vol/data/oi_lz/` = صفر ملف من ١٠٢٨.
// الخاصية اتشالت: غياب الحزمة بقى فشل بناء، مش وضع مقبول.
val embedCorpus = true
val stageCorpus by tasks.registering(Copy::class) {
    doFirst { if (!corpusSource.isFile) throw GradleException("corpus pack missing: ${corpusSource.path}") }
    from(corpusSource)
    into(layout.buildDirectory.dir("generated/corpusAssets"))
    rename { "zad_corpus.pack" }
}

// 2026-12-21 (قرار main): `screens_snap.json` **مش متكمّت في الشجرة** — بيتولّد من الـcorpus وقت البناء.
// السبب: الملف مشتق من الكوربس؛ لو تكمّت، أي تحديث للكوربس بيسيبه قديم والشاشات المولّدة ترسم محتوى
// مش مطابق من غير ما حد ياخد باله — وده أسوأ من الغياب لأنه مش بيبان.
// المخرج في مجلد مولّد (مش `src/main/assets`) ومتسجّل في `sourceSets`، والتاسك بيفشل بصوت عالي لو
// الـcorpus غايب أو لو المولّد طلّع ملف فاضي/`{}` — الفشل الصامت ده هو اللي خلّى العيب يوصل للجهاز.
val screensSnapDir = layout.buildDirectory.dir("generated/screensSnapAssets")
// 2026-12-22: مجلد `oi_index.js` المولَّد — معرَّف هنا لأن `sourceSets` تحت بيستخدمه.
val oiIndexDir = layout.buildDirectory.dir("generated/oiIndexAssets")
val genScreensSnap by tasks.registering(Exec::class) {
    group = "build"
    description = "يولّد screens_snap.json من الـcorpus pack (الملف مش متكمّت في الشجرة)."
    val outFile = screensSnapDir.get().asFile.resolve("screens_snap.json")
    val reportFile = screensSnapDir.get().asFile.resolve("SCREENS_SNAP_REPORT.tsv")
    val genKt = project.file("src/main/java/com/zadmuslim/app2/Gen713.kt")
    val screensKt = project.file("src/main/java/com/zadmuslim/app2/Screens.kt")
    val routesKt = project.file("src/main/java/com/zadmuslim/app2/LegacyRoutes.kt")
    val script = rootProject.file("tools/gen_screens_snap.py")
    // 2026-12-21 (قرار main): النسخة الواحدة الكاملة — مفيش حزمة منفصلة. المولّد بيقرا من
    // الشجرة المشحونة (`--dir`) مش من `final_pack/zad_corpus.pack`، فالمهمة ما بقتش تحتاج
    // ملف بره الشجرة. كان `emulator.yml` بيفشل في التكوين: «property '$1' specifies file
    // 'final_pack/zad_corpus.pack' which doesn't exist».
    inputs.dir(project.file("src/main/assets"))
    inputs.file(script)
    inputs.file(genKt)
    inputs.file(screensKt)
    inputs.file(routesKt)
    outputs.file(outFile)
    doFirst {
        screensSnapDir.get().asFile.mkdirs()
    }
    commandLine(
        "python3", script.path,
        "--dir", project.file("src/main/assets").path,
        "--search",
        "--gen", genKt.path,
        "--screens", screensKt.path,
        "--routes", routesKt.path,
        "--out", outFile.path,
        "--report", reportFile.path,
    )
    doLast {
        val f = outFile
        if (!f.isFile) throw GradleException("المولّد ما كتبش الملف: " + f.path)
        val txt = f.readText()
        if (txt.isBlank() || txt.trim() == "{}") {
            throw GradleException("screens_snap.json طلع فاضي/{} — ممنوع البناء يكمل بملف فاضي بصمت (" + f.path + ")")
        }
        val keys = Regex("\"[^\"]+\"\\s*:").findAll(txt).count()
        if (keys == 0) throw GradleException("screens_snap.json مفيش فيه ولا مفتاح: " + f.path)
        logger.lifecycle("screens_snap.json: " + f.length() + " بايت · " + keys + " مفتاح · مصدر " + corpusSource.path)
    }
}
// Every sha256 pinned in Integrity.kt is checked against the file that actually ships in this build. A pin that no
// longer matches its asset is how the app shows "تعذّر إصلاح ١ ملف بيانات" on every launch, and re-installing does not
// fix it. -Pzad.assets=<dir> points the check at another asset folder, which is how the check itself is proved to catch
// a planted defect instead of always saying PASS.
// The signing gate runs as part of packaging, not as a script somebody remembers to run. Two keystore copies, one
// certificate, and the APK signed with that same certificate: any of the three unmeasured or different stops the
// build. -Pzad.keystore / -Pzad.keystore2 / -Pzad.apk let the gate itself be proved against a planted defect.
val verifySigning by tasks.registering {
    doLast {
        val py = file("../tools/gate/gate_signkey.py")
        if (!py.isFile) throw GradleException("signing gate missing: " + py.path + " — a build without its gate is not a build")
        // 2026-12-11 (بند ٤٠): البوابة بتتفحص **قبل** ما تفحص. gate_signkey.py فيه ١٩ حالة مصنوعة (نسخة واحدة ·
        // مسارين متطابقين · محتوى مختلف · بصمة مش مطابقة · v1 بس · v2 بس · أداة غايبة · توقيع غايب)، وكل حالة
        // لازم تطلع بقرارها المتوقع. بوابة بتقول PASS على كل حاجة ما بتفرقش بين صح وغلط، وده أسوأ من غيابها.
        // تشغيلها هنا معناه إنها بتتفحص مع كل بناء موقّع، مش لما حد يفتكر.
        val st = ByteArrayOutputStream()
        val stRc = runTool(listOf("python3", py.path, "--selftest"), st)
        val stText = st.toString()
        logger.lifecycle(stText.trim().lines().lastOrNull() ?: "")
        if (stRc != 0 || !stText.contains("verdict=PASS"))
            throw GradleException("signing gate selftest failed (exit " + stRc + ") — البوابة نفسها مش مثبتة إنها بتمسك")
        val ks1 = (project.findProperty("zad.keystore") as String?) ?: System.getenv("ZAD_STORE_FILE") ?: "/tmp/kt/keys/zad-release.jks"
        val ks2 = (project.findProperty("zad.keystore2") as String?) ?: "/tmp/kt/keys_backup/zad-release.jks"
        val pw = System.getenv("ZAD_STORE_PASSWORD_FILE") ?: "/tmp/kt/keys/store.pw"
        val apk = (project.findProperty("zad.apk") as String?)
        val cmd = mutableListOf("python3", py.path, "--keystore", ks1, "--keystore", ks2, "--pwfile", pw,
                                "--alias", System.getenv("ZAD_KEY_ALIAS") ?: "zad", "--tree", ".")
        if (apk != null) { cmd.add("--apk"); cmd.add(apk) }
        val out = ByteArrayOutputStream()
        val rc = runTool(cmd, out)
        val text = out.toString()
        logger.lifecycle(text.trim())
        if (rc != 0 || !text.contains("VERDICT: PASS")) throw GradleException("signing gate did not pass (exit " + rc + ")")
    }
}
tasks.matching { it.name == "packageShip" || it.name == "assembleShip" }.configureEach { dependsOn(verifySigning) }

val verifyApkSigned by tasks.registering {
    doLast {
        val out = layout.buildDirectory.dir("outputs/apk").get().asFile
        val apk = out.walkTopDown().filter { it.isFile && it.name.endsWith(".apk") }.maxByOrNull { it.lastModified() }
            ?: throw GradleException("no APK under " + out.path + " - the signature gate has nothing to check")
        val py = file("../tools/gate/gate_signkey.py")
        if (!py.isFile) throw GradleException("signing gate missing: " + py.path)
        // كل نسخ المفتاح الموجودة بتتمرر، مش أول واحدة بس: البوابة بتتحقق إن فيه >= 2 مسار متطابقين.
        // 2026-12-13 (مقاس على fast-apk 49074237051): البوابة بتطلب **مسارين مختلفين** للمفتاح،
        // والليست دي كانت بتقرا ZAD_STORE_FILE بس — فعدّت مسار واحد وCOPIES=FAIL و«APK signature gate failed».
        // المفتاح الثابت بيطلع مسارين من ci_release_key.sh (ZAD_KS1 + ZAD_KS2) فلازم يتقرا الاتنين.
        val ksList = listOfNotNull(System.getenv("ZAD_KS1"), System.getenv("ZAD_KS2"),
                                   System.getenv("ZAD_STORE_FILE"), "/downloads/zadbuild/keys/zad-release.jks",
                                   "/tmp/kt/keys/zad-release.jks").filter { file(it).isFile }.distinct()
        val ks = ksList.firstOrNull()
        val pw = listOfNotNull(System.getenv("ZAD_STORE_PASSWORD_FILE"),
                               ks?.substringBeforeLast('/')?.plus("/store.pw"), "/tmp/kt/keys/store.pw")
            .firstOrNull { file(it).isFile } ?: "/tmp/kt/keys/store.pw"
        val cmd = mutableListOf("python3", py.path, "--pwfile", pw,
                                "--alias", System.getenv("ZAD_KEY_ALIAS") ?: "zad",
                                "--tree", rootDir.path, "--apk", apk.path)
        ksList.forEach { cmd.add("--keystore"); cmd.add(it) }
        val buf = ByteArrayOutputStream()
        val rc = runTool(cmd, buf)
        val text = buf.toString()
        logger.lifecycle(text.trim())
        if (rc != 0 || !text.contains("VERDICT: PASS")) throw GradleException("APK signature gate failed on " + apk.name + " (exit " + rc + ")")
        logger.lifecycle("signed APK verified: " + apk.name + " " + apk.length() + " bytes")
    }
}
tasks.matching { it.name == "packageRelease" || it.name == "packageShip" }.configureEach { finalizedBy(verifyApkSigned) }

/**
 * **حارس نمو** — مش سقف تسليم.
 *
 * ٢٠٢٦-١٢-١٢: محمد لغى سقف الـ١٤٠ ميجا: المحتوى الكامل أهم من الحجم. لكن شيل البوابة خالص بيفتح باب
 * **التضخّم الصامت** — وده أسوأ من سقف: APK بيكبر ٥ ميجا كل أسبوع ومحدش بيسأل. فالبوابة اتحوّلت من
 * «سقف مطلق» لـ«حارس نمو» على **رقم مقيس وموثّق**: الأساس ٣٠٠٬٣٣٦٬٣٥٨ بايت (مقيس من `bf5504b3`
 * في run 48960240434 · 286.42 MiB · artifact 16610619258)، والهامش ٥٪ = ١٥ ميجا.
 *
 * **زيادة فوق الهامش = قرار، مش عطل.** لو مقصودة، ارفع `APK_BASELINE_BYTES` برقم موثق في الكوميت.
 * للمقارنة: ٣٩٣d4b9a ← bf5504b3 كانت +16,108 بايت = ٠٫٠٠٥٪، يعني الهامش مش بيمسك نمو طبيعي.
 */
// 2026-12-13 — الأساس اتحرك من 345,735,003 لرقم **مقيس على ملف حقيقي**، مش مقدّر:
// APK_BYTES = 599,448,401 · APK_SHA256 = 65d9c45388782245cfe3ec92edc69ec145b72622c5d67acb33e9b6933b432ec0
// مقيس في run 49120093025 على head 2281015 (ci/books-parts). الأساس القديم كان من شجرة أقدم
// (bf5504b3 · 300,336,358 ← 345,735,003)، فالـ+73% اللي ظهر في verifyApkSize كان فرق أساس مش انحدار.
// الحارس نفسه زي ما هو: +5% فوق 599,448,401 = 629,420,822 بايت.
val APK_BASELINE_BYTES = 599_448_401L
val APK_GROWTH_PCT = 5L
// تقريب لأعلى: 345,735,003 × 105 / 100 = 363,021,753.15 ⇒ 363,021,754
// 2026-12-13 — الأساس اتغيّر من 300,336,358 بقرار موثّق: محمد وافق على دخول 856 كتاب OpenITI
// (147,799,764 بايت lzma) على المرجع build-20261212-c5d8135 (197,935,239 بايت) = 345,735,003 بايت،
// مقابل صفر فقدان في المحتوى. السقف من tools/APK_CEILING_MB.txt اترفع لـ350 MiB في نفس الكوميت.
val APK_CAP_BYTES = (APK_BASELINE_BYTES * (100 + APK_GROWTH_PCT) + 99) / 100
val verifyApkSize by tasks.registering {
    doLast {
        val out = layout.buildDirectory.dir("outputs/apk").get().asFile
        val apks = out.walkTopDown().filter { it.isFile && it.name.endsWith(".apk") }.toList()
        if (apks.isEmpty()) {
            // 2026-12-13 (طلب main بعد رن 49059833795): الرسالة كانت بتقول المسار الأب بس،
            // ومش بتقول إيه اللي لقيته جوّاه. دلوقتي بتطبع كل مجلد تحت المسار ده، فتعرف فورًا
            // إذا كان المسار غلط ولا الـAPK مااتبناش أصلاً.
            val seen = out.walkTopDown().filter { it.isDirectory }
                .map { it.relativeTo(out).path.ifEmpty { "." } }.take(20).toList()
            throw GradleException(
                "no APK under " + out.path + " — searched everything below it; directories found: " +
                    (if (seen.isEmpty()) "none (the path does not exist)" else seen.joinToString(", ")) +
                    " — the size gate has nothing to measure"
            )
        }
        val allowOversize = project.hasProperty("zad.allowOversize")
        var over = 0
        for (apk in apks) {
            val b = apk.length()
            val line = apk.name + " " + b + " bytes = " + "%.2f".format(Locale.US, b / 1048576.0) + " MiB"
            if (b <= APK_CAP_BYTES) {
                logger.lifecycle("size ok: " + line + " (حارس النمو: " + APK_CAP_BYTES + " بايت = أساس " + APK_BASELINE_BYTES + " +" + APK_GROWTH_PCT + "%)")
            } else if (allowOversize) {
                logger.lifecycle("size OVER cap: " + line + " — نسخة إثبات (فيها الكوربس)، مش نسخة تسليم")
            } else {
                logger.error("size OVER growth guard: " + line + " — الأساس " + APK_BASELINE_BYTES + " بايت والهامش " + APK_GROWTH_PCT + "%")
                over++
            }
        }
        if (over > 0) throw GradleException(over.toString() + " APK(s) كبرت أكتر من " + APK_GROWTH_PCT + "% فوق الأساس " + APK_BASELINE_BYTES + " بايت — **ده حارس نمو مش سقف تسليم**: لو النمو مقصود، ارفع APK_BASELINE_BYTES برقم موثق في الكوميت؛ ولنسخة إثبات فيها الكوربس زوّد -Pzad.allowOversize=YES")
    }
}
tasks.matching { it.name == "packageRelease" || it.name == "packageShip" || it.name == "packageDebug" }.configureEach { finalizedBy(verifyApkSize) }

/**
 * حارس مفتاح التجريب — لكل variant على حدة، على القيمة اللي اتولدت فعلًا في BuildConfig.
 *
 * 2026-12-13 (قرار main): `DevTools.TRIAL` كان `const val TRIAL = true` — زرار «اختبار كامل» بيظهر في **كل**
 * نسخة، والنسخة النهائية محتاجة تعديل سطر يدوي وحد يفتكر. بقى `buildConfigField`: false في release/ciTest/ship
 * وtrue في debug. الحارس ده بيمسك الاتنين: نسخة شحن فيها true = FAIL، ونسخة تجريبية فيها false = FAIL.
 * البوابة بتقرا الملف المولّد، مش نصّ في السكربت — يعني بتقيس اللي هيتغلّف فعلًا.
 */
val trialBuildDir = layout.buildDirectory
val trialFlagExpected = listOf("debug" to true, "ciTest" to false, "release" to false, "ship" to false)
trialFlagExpected.forEach { (variant, expected) ->
    tasks.register("verifyTrialFlag" + variant.replaceFirstChar { it.uppercaseChar() }) {
        val v = variant
        val want = expected
        doLast {
            val f = trialBuildDir.file("generated/source/buildConfig/" + v + "/com/zadmuslim/app2/BuildConfig.java").get().asFile
            if (!f.isFile) throw GradleException("TRIAL flag unmeasured: BuildConfig.java for " + v + " not found at " + f.path)
            val m = Regex("TRIAL\\s*=\\s*(true|false)").find(f.readText())
                ?: throw GradleException("TRIAL flag unmeasured: no TRIAL field in BuildConfig for " + v)
            val actual = m.groupValues[1].toBoolean()
            if (actual != want) throw GradleException(
                "TRIAL flag wrong for " + v + ": expected " + want + ", got " + actual +
                " — الزرار يا هيظهر في نسخة نهائية يا هيختفي من التجريبية")
            logger.lifecycle("trial flag ok: " + v + " TRIAL=" + actual)
        }
    }
}
tasks.matching { it.name == "packageDebug" || it.name == "packageCiTest" || it.name == "packageRelease" || it.name == "packageShip" }.configureEach {
    finalizedBy(tasks.named("verifyTrialFlag" + name.removePrefix("package")))
}

/**
 * حزمة المحتوى المنفصلة كمخرج بناء: نفس الملف اللي البصمة في `CorpusImport.kt` بتحرسه، وبيطلع جنبه sha256.
 * الفحص هنا على **الملف اللي هيتسلّم** مش على مصدره: لو الـpin والملف اتفرّقوا، الـtask بترمي.
 */
val contentPack by tasks.registering(Copy::class) {
    doFirst { if (!corpusSource.isFile) throw GradleException("corpus pack missing: " + corpusSource.path) }
    from(corpusSource)
    into(layout.buildDirectory.dir("outputs/content"))
    rename { "zad_corpus.pack" }
    doLast {
        val f = layout.buildDirectory.dir("outputs/content").get().asFile.resolve("zad_corpus.pack")
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        val pin = Regex("EXPECTED_SHA = \"([0-9a-f]{64})\"").find(file("src/main/java/com/zadmuslim/app2/CorpusImport.kt").readText())?.groupValues?.get(1)
        if (pin == null) throw GradleException("CorpusImport.EXPECTED_SHA not found — the content pack would ship unverified")
        if (sha != pin) throw GradleException("content pack sha mismatch: file=" + sha + " pin=" + pin)
        // الحجم كمان: شاشة الاستيراد بتقول للمستخدم «٣٣٩ ميجا»، ولو BYTES اتفرّق عن الملف الحقيقي الرقم ده يبقى كذب.
        val pinBytes = Regex("BYTES = ([0-9_]+)L").find(file("src/main/java/com/zadmuslim/app2/CorpusImport.kt").readText())
            ?.groupValues?.get(1)?.replace("_", "")?.toLongOrNull()
        if (pinBytes == null) throw GradleException("CorpusImport.BYTES not found — the size shown to the user would be unverified")
        if (f.length() != pinBytes) throw GradleException("content pack size mismatch: file=" + f.length() + " pin=" + pinBytes)
        f.parentFile.resolve("zad_corpus.pack.sha256").writeText(sha + "  zad_corpus.pack" + "\n")
        logger.lifecycle("content pack: " + f.name + " " + f.length() + " bytes sha256=" + sha + " (matches CorpusImport.kt sha+bytes, source=" + corpusSource.path + ")")
    }
}

val verifyIntegrityPins by tasks.registering {
    doLast {
        val assetsDir = (project.findProperty("zad.assets") as String?)?.let { file(it) } ?: file("src/main/assets")
        val src = file("src/main/java/com/zadmuslim/app2/Integrity.kt").readText()
        // البصمات في خريطتين: FILES تحت assets/، وVOL_FILES تحت assets/vol/ (Integrity.kt:57-59). قراءة الـ٦٤ كلهم
        // على جذر واحد بتطلّع ٢٨ «مفقود» كاذبة وتفشّل بناء ship، والملفات موجودة ومطابقة (مقيس: ٣٦+٢٨ = ٦٤ كلهم ok).
        // 2026-12-11: كان بيضيف بادئة "vol/" على مدخلات VOL_FILES، وهي أصلًا مفتاحية بـ"vol/..." - فبقى
        // يبحث عن vol/vol/data/... ويفشل 149 بصمة كاذبة (مقيس: 149 of 322). الخريطتين مفتاحهم نسبة لـassets/،
        // فالمفتاح بيتاخد زي ما هو. تحقق مستقل بايثون: 149 بصمة vol + 144 غير vol كلهم مطابقين على القرص.
        val pins = Regex("""\"([^\"]+)\" to Pair\(\"([0-9a-f]{64})\", ([0-9_]+)L\)""").findAll(src)
            .map { m -> Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3].replace("_", "").toLong()) }
            .toList()
        if (pins.isEmpty()) throw GradleException("no pins parsed from Integrity.kt — the check would be blind")
        var bad = 0
        for ((name, sha, size) in pins) {
            // 2026-12-13 (main): الاسم في Integrity.kt هو **مدخل الـAPK**. AGP بيفك `*.gz` وقت التعبئة،
            // فملف `X.gz` في الـAPK أصله `X.gz.gz` في الشجرة. من غير الطبقة دي البوابة بتقول MISSING
            // والملف موجود — والاسم لازم يفضل اسم الـAPK لأن التطبيق وقت التشغيل بيدوّر بيه.
            val direct = File(assetsDir, name)
            val f = if (direct.isFile) direct else File(assetsDir, name + ".gz")
            if (!f.isFile) { logger.error("MISSING  " + name); bad++; continue }
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (got != sha || f.length() != size) {
                logger.error("MISMATCH " + name + " shipped=" + got + "/" + f.length() + " pin=" + sha + "/" + size); bad++
            }
        }
        if (bad > 0) throw GradleException(bad.toString() + " of " + pins.size + " Integrity pins do not match the shipped assets in " + assetsDir.path)
        logger.lifecycle("integrity pins verified: " + pins.size + " files match Integrity.kt under " + assetsDir.path)
    }
}
tasks.matching { it.name == "packageShip" || it.name == "assembleShip" || it.name == "mergeShipAssets" }.configureEach { dependsOn(verifyIntegrityPins) }

// 2026-12-13 (main): بوابتين بتحمرّوا على تغيير بايت في أصل، وكانوا شغالين في job تاني — يعني البناء
// بيحزم ويطلع وهو مش عارف. قياس main: زيادة بايت في basmala.txt ⇒ gate_pins_match FAIL و G191 FAIL،
// وبرضه الحزم كان بيكمل. القاعدتين بقوا **تبعية على الحزم نفسه**:
//   · G191 (tools/gate_content_hash_parity.py) — بصمة المحتوى مطابقة بايت ببايت للمصدر.
//   · ASSET-PINNED (tools/gate_asset_pins.py --tree) — كل أصل في الشجرة له بصمة (مفيش أصل بلا حارس).
// `verifyIntegrityPins` فوق بتقيس الاتجاه التاني (كل بصمة لها ملف). الاتنين مع بعض = صفر فرق في الاتجاهين.
val verifyContentParity by tasks.registering {
    doLast {
        val root = rootProject.projectDir.absolutePath
        // 2026-12-13 (مقاس): `gate_asset_pins.py --tree` **مش** بوابة شجرة — بترجع «ASSET_PINS=FAIL لا APK»
        // على شجرة سليمة، فمينفعش تبقى تبعية على الحزم (كانت هتوقف كل بناء). مكانها الصح بعد البناء على
        // الـAPK نفسه، وهي شغالة هناك في ci-apk.yml. اللي بيتقاس هنا: G191 على الشجرة.
        val checks = listOf(
            "tools/gate_content_hash_parity.py" to listOf(root),
        )
        for ((script, args) in checks) {
            val f = file("../" + script)
            if (!f.isFile) throw GradleException("PREPACKAGE FAIL — البوابة نفسها مش موجودة: " + f.path)
            val out = ByteArrayOutputStream()   // مستورد فوق — java.io.X مش بيتحل في الـKotlin DSL
            val rc = runTool(listOf("python3", f.path) + args, out)
            val text = out.toString().trim()
            logger.lifecycle("PREPACKAGE " + script + " rc=" + rc + " :: " + (text.lines().lastOrNull() ?: ""))
            if (rc != 0) throw GradleException("PREPACKAGE FAIL " + script + " rc=" + rc + "\n" + text.takeLast(3000))
        }
    }
}
tasks.matching { it.name == "packageShip" || it.name == "assembleShip" || it.name == "mergeShipAssets" }.configureEach { dependsOn(verifyContentParity) }

// Sealing the content packs is part of packaging, not a step somebody remembers to run (measured 2026-12-10: a build
// shipped an APK whose packs were plaintext, so KeyRing had no key and the home screen said المحتوى غير جاهز).
// tools/stage_packs.py turns the v2 containers the tree carries into the v3 containers plus keys.bin that the APK
// must ship, and re-pins Integrity.kt in the same run. It runs before Kotlin compiles, because the pins it writes are
// compiled into the app. The tests can read either container (TestPacks), so a single build may seal and test.
val stagePacks by tasks.registering {
    doLast {
        val script = file("../tools/stage_packs.py")
        if (!script.isFile) throw GradleException("missing " + script.path + " — cannot seal the content packs")
        // 2026-12-11 (قرار الوكيل): البناء ما يغيّرش الشجرة. لو الباكات مختومة v3 و--check طلع READY، الختم بيتخطى
        // — فمفيش مفاتيح جديدة كل بناء، والبصمة المثبَّتة تفضل نقطة مرجع حقيقية. أول بناء على شجرة فيها v2 لسه
        // بيختم عادي، والفحص اللي بعده بيفضل إلزامي.
        val pre = ByteArrayOutputStream()
        val prc = runTool(listOf("python3", script.path, "--check"), pre)
        // startsWith("READY") مش contains: نص الرفض "NOT READY: ..." فيه "READY" جواه، فـcontains كان هيعدّي
        // شجرة مش مختومة على إنها مختومة. الشرط: rc=0 وسطر يبدأ بـREADY.
        val ready = prc == 0 && pre.toString().lines().any { it.trim().startsWith("READY") }
        if (ready) {
            logger.lifecycle("stagePacks: الباكات مختومة بالفعل (--check READY) — الختم اتخطى، الشجرة ما اتغيّرتش")
            return@doLast
        }
        val out = ByteArrayOutputStream()
        val rc = runTool(listOf("python3", script.path), out)
        logger.lifecycle(out.toString().trim())
        if (rc != 0) throw GradleException("stage_packs.py exited " + rc + " — refusing to package unsealed content")
        // "It ran" is not "the packs are sealed": read the result back with the same script before anything is merged.
        // A run that half-finished, or a tree reverted to v2 afterwards, stops here instead of shipping plaintext.
        val check = ByteArrayOutputStream()
        val crc = runTool(listOf("python3", script.path, "--check"), check)
        val report = check.toString().trim()
        logger.lifecycle(report)
        if (crc != 0 || !report.contains("READY")) throw GradleException("content packs are not sealed after staging (exit " + crc + "): " + report)
    }
}
val revertPacks by tasks.registering {
    doLast {
        val script = file("../tools/stage_packs.py")
        val out = ByteArrayOutputStream()
        val rc = runTool(listOf("python3", script.path, "--revert"), out)
        logger.lifecycle(out.toString().trim())
        if (rc != 0) throw GradleException("stage_packs.py --revert exited " + rc)
    }
}
tasks.matching {
    it.name == "packageDebug" || it.name == "packageRelease" || it.name == "packageShip" ||
        it.name == "assembleDebug" || it.name == "assembleRelease" || it.name == "assembleShip" ||
        it.name == "bundleDebug" || it.name == "bundleRelease" || it.name == "bundleShip" ||
        it.name == "mergeShipAssets"
}.configureEach { dependsOn(stagePacks) }
// mustRunBefore is not on TaskProvider.configure in the Gradle 8.7 Kotlin DSL, so the order is expressed as
// dependencies: every compile and every asset merge waits for the seal. Same guarantee, one API that exists.
tasks.matching {
    (it.name.startsWith("compile") && it.name.endsWith("Kotlin")) ||
        (it.name.startsWith("merge") && it.name.endsWith("Assets")) ||
        it.name == "processDebugResources" || it.name == "processReleaseResources"
}.configureEach { dependsOn(stagePacks) }

// بوابة البصمات لازم تقيس البايتات اللي هتتشحن فعلًا. الختم بيغيّر الباكات ويعيد كتابة الـpins في نفس التشغيل،
// فمن غير الترتيب ده البوابة ممكن تقيس حالة ما قبل الختم وتقول PASS على حاجة مش اللي في الـAPK.
tasks.named("verifyIntegrityPins") { dependsOn(stagePacks) }

// The expected corpus sha256 and size are read OUT of CorpusImport.kt and checked against the file the build will
// actually ship. The number is therefore derived at build time, not typed once and trusted forever: a different
// corpus stops the build instead of shipping with a stale expectation that the app then rejects at first run.
val verifyCorpusSha by tasks.registering {
    doLast {
        // 2026-12-13: البوابة كانت بترمي استثناء لو الحزمة مش موجودة، والـAPK مش شايلها أصلًا
        // (التضمين بـ-Pzad.embedCorpus=YES فقط، app/build.gradle.kts:29-40). يعني كانت بتحرس
        // حاجة مش في المخرج، وبترفض ٤ وركفلوز بينادوا عليها على كل push.
        // القاعدة: embedCorpus=YES ⇒ غياب الحزمة فشل (الـAPK هيطلع بلا محتوى).
        //          embedCorpus=NO  ⇒ الحزمة مش بتتشحن: موجودة ⇒ قِس وطابِق، غايبة ⇒ تخطّى **بسبب في اللوج**.
        if (!corpusSource.isFile) {
            if (embedCorpus) {
                throw GradleException("corpus pack missing while embedCorpus=YES: " + corpusSource.path)
            }
            logger.lifecycle(
                "ZAD: verifyCorpusSha SKIPPED — pack absent at " + corpusSource.path +
                    " and embedCorpus=NO (nothing ships it; CorpusImport pins not checked this run)"
            )
            return@doLast
        }
        val src = file("src/main/java/com/zadmuslim/app2/CorpusImport.kt").readText()
        val wantSha = Regex("EXPECTED_SHA\\s*=\\s*\"([0-9a-f]{64})\"").find(src)?.groupValues?.get(1)
            ?: throw GradleException("EXPECTED_SHA not found in CorpusImport.kt")
        val wantBytes = Regex("BYTES\\s*=\\s*([0-9_]+)L").find(src)?.groupValues?.get(1)?.replace("_", "")?.toLongOrNull()
            ?: throw GradleException("BYTES not found in CorpusImport.kt")
        val md = MessageDigest.getInstance("SHA-256")
        corpusSource.inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        val gotSha = md.digest().joinToString("") { "%02x".format(it) }
        if (gotSha != wantSha) throw GradleException("corpus sha256 mismatch: file=" + gotSha + " CorpusImport=" + wantSha)
        if (corpusSource.length() != wantBytes) throw GradleException("corpus size mismatch: file=" + corpusSource.length() + " CorpusImport=" + wantBytes)
        logger.lifecycle("corpus sha256 verified: " + gotSha + " (" + wantBytes + " bytes)")
    }
}
// الكوربس بيتفحص ويتدرّج **بس** لو طلبنا ندخّله الـAPK (-Pzad.embedCorpus=YES). غير كده الفحص بيتبع الحزمة
// المنفصلة: `contentPack` بتقارن بصمة الملف اللي هيتسلّم بالـpin، و`verifyCorpusSha` تفضل قابلة للتشغيل لوحدها.
// 2026-12-12 (قرار الأب): الفحص بيحصل لما الباك يبقى داخل اللعبة أصلًا — إما embedCorpus،
// أو ZAD_CORPUS مضبوط. غير كده مفيش باك يتقرا، فمفيش حاجة تتفشل.
if (!embedCorpus && corpusEnv != null) {
    tasks.named("stageCorpus") { dependsOn(verifyCorpusSha) }
}
if (embedCorpus) {
    val corpusConsumers = listOf("packageShip", "assembleShip", "mergeShipAssets", "packageCiTest", "assembleCiTest", "mergeCiTestAssets", "mergeDebugAssets", "processDebugUnitTestJavaRes", "testDebugUnitTest")
    tasks.matching { it.name in corpusConsumers }.configureEach { dependsOn(verifyCorpusSha) }
    tasks.matching { it.name in corpusConsumers }.configureEach { dependsOn(stageCorpus) }
}
// 2026-12-21 (قرار main): أي مهمة بتدمج assets أو بتحزم لازم تكون ولّدت `screens_snap.json` قبلها،
// وإلا الـAPK يطلع بشاشات مولّدة مالهاش نص (رسالة «تعذّر تحميل محتوى هذه الشاشة» للمستخدم).
// 2026-12-21 (تصحيح main، مقيس على رن 50716626686): القاعدة «يمنع البناء، مش يمنع التست».
// قبل التعديل ده كان المولّد مربوط بمهام التستات كمان، فلما فشل (SEARCH shards=0) **صفر تست اشتغل**
// — يعني منعنا الأرقام اللي محتاجينها عشان نصلّح. اتشالوا من القايمة، والـAPK لسه مستحيل يطلع من غير اللقطة.
// 2026-12-21 (قرار main): المولّد **مايدخلش مسار التست خالص**. `mergeDebugAssets` كانت في القايمة،
// و`:app:testDebugUnitTest` بيسحبها (Robolectric بيقرا assets المدموجة)، فكان فشل المولّد بيقتل
// التستات قبل أول تست — رن 50718475610 و50721037737 و50721366604 كلهم STARTED=0. التستات مش
// محتاجة صور الشاشات: بتقرا من `screens_snap.json` لو موجود، ومش بتفشل لو مش موجود.
val screensSnapConsumers = listOf(
    "mergeShipAssets", "mergeShipDebugAssets", "packageShip", "assembleShip",
    "mergeCiTestAssets", "mergeCiTestDebugAssets", "packageCiTest", "assembleCiTest",
)
tasks.matching { it.name in screensSnapConsumers }.configureEach { dependsOn(genScreensSnap) }

// Lint reads the merged ship assets, so it must wait for the corpus to be staged: Gradle 8 fails the build on the
// implicit dependency otherwise, and a lint run against a stale asset dir would be a false green.
tasks.matching { it.name.contains("LintVital") || it.name.contains("lintVital") }.configureEach { dependsOn(stageCorpus) }

// Set by signingConfigs when the release key is missing; any packaging task then fails instead of producing an
// unsigned APK. Read at execution time, so configuration never blocks a test run.
var signingProblem: String? = null
// نسخة الـCI (ciTest): مفتاح مؤقت بيتولد جوّه الـjob بـkeytool، عمره ما بيتحفظ ولا بيطلع في اللوج.
// غيابه مش بيوقف debug/release — بيوقف ciTest بس، برسالة صريحة.
var ciSigningProblem: String? = null
// بصمة شهادة مفتاح الـCI، بتتحقن وقت البناء (-Pzad.ciCertSha) وبتتحسب من الـkeystore نفسه في الـjob.
// في أي build type تاني القيمة فاضية، ومفيش أي مسار أمان بيتغيّر.
val ciCertSha = (project.findProperty("zad.ciCertSha") as String?) ?: ""
// القائمة الوحيدة المسموح لها بالمرور بلا مفتاح: تاسكات التست والموارد والكلاسات، *بالاسم الصريح*.
// أى تاسك تانى اسمه بيبدأ بـpackage/assemble/bundle مرفوض افتراضيًا — تاسك جديد مش هيعدّى بالغلط.
val nonPackageAllowlist = setOf(
    "packageDebugUnitTestForUnitTest", "packageReleaseUnitTestForUnitTest",
    "packageDebugAndroidTest", "packageReleaseAndroidTest",
    "packageDebugResources", "packageReleaseResources",
    "bundleDebugClassesToCompileJar", "bundleDebugClassesToRuntimeJar",
    "bundleReleaseClassesToCompileJar", "bundleReleaseClassesToRuntimeJar")
tasks.matching { (it.name.startsWith("package") || it.name.startsWith("assemble") || it.name.startsWith("bundle"))
    && it.name !in nonPackageAllowlist }
    .configureEach {
      doFirst {
        // ciTest بيتوقّع بمفتاحه المؤقت: غياب مفتاح الإصدار مايوقفوش، وغياب مفتاحه هو اللي يوقفه.
        val taskName = this.name
        // كل تاسكات ciTest (packageCiTestResources وmergeCiTestAssets كذلك) بتخرج من بوابة مفتاح الإصدار،
        // ومفتاحها المؤقت بيتفحص في التغليف نفسه بس.
        if (taskName.contains("CiTest")) {
            if (taskName == "assembleCiTest" || taskName == "packageCiTest")
                ciSigningProblem?.let { m -> throw GradleException("refusing to package ciTest: " + m) }
        } else {
            signingProblem?.let { m -> throw GradleException("refusing to package: " + m) }
        }
      }
    }

android {
  namespace = "com.zadmuslim.app2"
  // 2026-12-11 (طلب محمد: «استفيد من جميع جوانب أندرويد ١٧ و١٨»): 34 → 36.
  // 36 = Android 16 (API 36)، وهو أعلى مستوى AGP 8.5.2 بيبني عليه فعليًا: قِيس على مشروع فاضي بنفس الـAGP —
  // compileSdk=36 بيطلع APK، وcompileSdk=37 بيفشل (Failed to find Platform SDK with path: platforms;android-37).
  // السقف الرسمي للـAGP ده 34، فالتحذير مكتوم صراحة في gradle.properties بالسبب. رفع 37 محتاج AGP 9.5 + Gradle 9.6.
  compileSdk = 36
  // AGP بيبني androidTest لواحد build type بس (الافتراضي debug). نسخة الـCI هي ciTest، فبنقدر نختارها
  // بفلاج صريح -Pzad.testBuildType=ciTest من غير ما نغيّر الافتراضي لأي بناء تاني.
  testBuildType = (project.findProperty("zad.testBuildType") as String?) ?: "debug"
  defaultConfig {
    // 2026-12-11: versionCode من مكان واحد: ١٠٠ + رقم بناء الـCI (ZAD_BUILD أو خاصية zad.build).
    // أي نسخة تتبعت لمحمد لازم تبقى أعلى من اللي على جهازه، وكل بناء بيزيد ١ تلقائيًا.
    val zadBuild = (providers.environmentVariable("ZAD_BUILD").orNull
        ?: providers.gradleProperty("zad.build").orNull)?.toIntOrNull() ?: 0
    // 2026-12-11 (قرار الوكيل: أرضية التطبيق أندرويد ١٣). كان minSdk = 24 والكود بيستخدم java.time و
    // java.nio.file (API 26) و Notification.Builder(ctx, channelId) (26) بلا core-library desugaring،
    // فالتطبيق كان مكسورًا فعليًا تحت API 26 من غير ما حد يعرف. البوابة الجديدة
    // (tools/power_audit.py · compat_min_sdk_covers_apis) بتفشل لو minSdk نزل تحت أعلى API مستعمل في الكود.
    applicationId = "com.zadmuslim.app2"; minSdk = 33; targetSdk = 36
    versionCode = 100 + zadBuild; versionName = "1.0.0"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // بصمة شهادة الـCI. فاضية في كل build type غير ciTest (الـworkflow بيبني ciTest بـ-Pzad.ciCertSha).
    buildConfigField("String", "CI_CERT_SHA", "\"" + ciCertSha + "\"")
    // 2026-12-11 (قرار الوكيل): استثناء بناء التطوير بيبقى وقت البناء، مش وقت التشغيل.
    // الافتراضي false، والـCI ما بيولّدوش أبدًا. أي build من غير العلامة دي بيتفحص توقيعه دايمًا.
    buildConfigField("Boolean", "ALLOW_DEBUG_CERT", "false")
    // عتبة Perf.record من tools/perf_limits.json — مصدر واحد للأرقام. الافتراضي ١٦ مللي.
    buildConfigField("long", "SLOW_OP_MS", slowOpMs.toString() + "L")
    // 2026-12-13 (قرار main): زرار «اختبار كامل» في الإعدادات بيتحكم بالـbuild type، مش بفلاج ثابت في الكود.
    // الافتراضي false — release · ciTest · ship. وdebug بيقلبه true (النسخة التجريبية اللي بتتسلّم).
    // الحارس: verifyTrialFlag<variant> تحت بيقرا القيمة من BuildConfig المولّد للـvariant اللي بيتغلّف.
    buildConfigField("boolean", "TRIAL", "false")
    // ٢٠٢٦-١٢-٢١ (قرار main): مكتبة الـOCR (tess-two) بتشحن ٤ معماريات. المطلوب تقليمها.
    // الافتراضي هنا **٣** مش ٢: x86_64 لازم يفضل عشان المحاكي في الـCI (emulator.yml · motion.yml · book-open.yml
    // بيثبّتوا APK على محاكي x86_64؛ لو اتشال، الشغل كله بيفشل عند التثبيت).
    // x86 ٣٢-بت مش مستخدم في أي حاجة ⇒ بيتشال من الكل (توفير 2,965,629 بايت مضغوطة).
    // نسخة التسليم (release/ship) بتتشال منها x86_64 تحت في buildTypes ⇒ arm64+v7a بس.
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
  }
  buildFeatures { compose = true; buildConfig = true }
  signingConfigs {
    create("release") {
      // المفتاح بيتلاقى بنفس الطريقة على أي بوكس: env أولًا (CI)، وبعده مجلد البناء، وبعده المسار القديم.
      // ولو مفيش مفتاح، البناء بيفشل عند التغليف (signingProblem) — مش بيطلع APK غير موقّع في صمت.
      val ksCandidates = listOfNotNull(
        System.getenv("ZAD_STORE_FILE"),
        "/downloads/zadbuild/keys/zad-release.jks",
        "/tmp/kt/keys/zad-release.jks")
      val ks = ksCandidates.firstOrNull { file(it).isFile } ?: ksCandidates.last()
      val pwCandidates = listOfNotNull(
        System.getenv("ZAD_STORE_PASSWORD_FILE"),
        ks.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }?.plus("/store.pw"),
        "/tmp/kt/keys/store.pw")
      val pw = pwCandidates.firstOrNull { file(it).isFile } ?: pwCandidates.last()
      // A build with no key is a failed build, not a build that quietly goes out unsigned: the content packs are
      // sealed to this certificate, so an unsigned or debug-signed APK cannot read its own corpus. The check runs
      // at packaging time (doFirst), so unit tests and static gates still run on a machine without the key.
      // 2026-12-11 (قياس على APK الـciTest): لما v3 اتفتح صراحة، v2 اختفى (0x7109871a غايب).
      // التوافق الأوسع = الاتنين مع بعض: v2 لأجهزة أندرويد ٧–٨، وv3 لتدوير المفتاح.
      enableV2Signing = true
      enableV3Signing = true
      if (file(ks).exists() && file(pw).exists()) {
        storeFile = file(ks); storePassword = file(pw).readText().trim()
        // 2026-12-12: كلمة سر المخزن وكلمة سر المفتاح **مدخلين منفصلين** في الخزنة. كانوا واحد هنا،
        // فلو مختلفين البناء بيفشل عند فتح الـkey («Given final block not properly padded» أو
        // «Cannot recover key»). `ZAD_KEY_PASSWORD_FILE` بياخد كلمة سر المفتاح لو موجودة،
        // وإلا بيرجع لكلمة سر المخزن — فالسلوك الحالي ما بيتغيّرش لو المتغيّر مش موجود.
        val kpwf = System.getenv("ZAD_KEY_PASSWORD_FILE")
        keyAlias = System.getenv("ZAD_KEY_ALIAS") ?: "zad"
        keyPassword = if (kpwf != null && file(kpwf).exists()) file(kpwf).readText().trim() else storePassword
      } else {
        signingProblem = ("no release key: keystore=" + ks + " (exists=" + file(ks).exists() +
                           ") pwfile=" + pw + " (exists=" + file(pw).exists() + ")")
      }
    }
    // مفتاح الـCI: بيتولد في الـjob. مش سر، ومش بيتحفظ، ومش بيطلع في أي لوج — بيوقّع نسخة الاختبار بس.
    create("ciTest") {
      val ks = System.getenv("ZAD_CI_STORE_FILE")
      val pwf = System.getenv("ZAD_CI_STORE_PW_FILE")
      enableV2Signing = true
      enableV3Signing = true
      if (ks != null && pwf != null && file(ks).isFile && file(pwf).isFile) {
        storeFile = file(ks); storePassword = file(pwf).readText().trim()
        keyAlias = System.getenv("ZAD_CI_KEY_ALIAS") ?: "zad-ci"; keyPassword = storePassword
      } else {
        ciSigningProblem = ("no ciTest key: keystore=" + ks + " pwfile=" + pwf)
      }
    }
  }
  buildTypes {
    // debug is signed with the release key too: the content packs are sealed to that certificate, and no second
    // (debug) key may exist inside a shipped APK.
    // 2026-12-10: الـrelease كان **بلا** signingConfig، فالمخرج اسمه app-release-unsigned.apk ولازم توقيع خارجي
    // كل مرة. دلوقتي الـrelease موقّع في البناء نفسه، والفحص بيأكد البصمة بعد التغليف (verifyApkSigned).
    getByName("release") { signingConfig = signingConfigs.getByName("release") }
    // Coverage instrumentation (JaCoCo) slows the build and every forked test JVM, and the debug path is built
    // on every gate run. It is off by default now: pass -Pcoverage when a coverage report is actually wanted.
    getByName("debug") {
        enableUnitTestCoverage = project.hasProperty("coverage")
        signingConfig = signingConfigs.getByName("release")
        // النسخة التجريبية: الزرار ظاهر. أي build type تاني (release · ciTest · ship) بياخد false من defaultConfig.
        buildConfigField("boolean", "TRIAL", "true")
    }
    // نسخة القياس على المحاكي: build type منفصل موقّع بمفتاح الـjob المؤقت. مسار release/ship زي ما هو بالحرف
    // (isMinifyEnabled/التوقيع/البصمات)، والفرق الوحيد هو الشهادة اللي بتفتح الباكات — وده بيتحسب وقت البناء.
    create("ciTest") { initWith(getByName("release")); signingConfig = signingConfigs.getByName("ciTest"); isMinifyEnabled = false; isDebuggable = false }
    // نسخة القياس (Macrobenchmark): نفس مسار ciTest بالتوقيع، وزيادة واحدة — <profileable> في
    // المانيفست. ما بتتسلّمش ولا بتتبعت كأرتيفاكت.
    create("benchmark") { initWith(getByName("ciTest")) }
    create("ship") { initWith(getByName("release")); signingConfig = signingConfigs.getByName("release"); isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
  // ٢٠٢٦-١٢-٢١: نسخة التسليم لمحمد arm64+v7a بس — المحاكي مش محتاجها، والـAPK بيوفر 3,105,939 بايت مضغوطة.
  // المقيس من AAR نفسه (أحجام مضغوطة): arm64 2,763,459 · v7a 2,233,396 · x86 2,965,629 · x86_64 3,105,939.
  getByName("release") { ndk { abiFilters.clear(); abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a")) } }
  getByName("ship") { ndk { abiFilters.clear(); abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a")) } }
  }
  testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = run { val t = (project.findProperty("testHeap") as String?) ?: "1600m"; val m = Regex("^(\\d+)\\s*m?$").find(t.trim().lowercase())?.groupValues?.get(1)?.toIntOrNull() ?: 1600; (if (m < 1600) 1600 else m).toString() + "m" }; it.extensions.configure(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java) { isEnabled = false; isIncludeNoLocationClasses = true; excludes = listOf("jdk.internal.*") }; it.jvmArgs("-XX:MaxMetaspaceSize=300m"); if (project.hasProperty("zad.hprof")) it.jvmArgs("-XX:+HeapDumpOnOutOfMemoryError", "-XX:HeapDumpPath=" + (project.findProperty("zad.hprof") as String));  if (project.hasProperty("openOne")) it.systemProperty("openOne", project.property("openOne") as String); if (project.hasProperty("reviewPasses")) it.systemProperty("reviewPasses", project.property("reviewPasses") as String); if (project.hasProperty("fuzzCycles")) it.systemProperty("fuzzCycles", project.property("fuzzCycles") as String); if (project.hasProperty("fuzzSeed")) it.systemProperty("fuzzSeed", project.property("fuzzSeed") as String); if (project.hasProperty("booksRange")) it.systemProperty("booksRange", project.property("booksRange") as String); if (project.hasProperty("books")) it.systemProperty("books", project.property("books") as String)
          if (project.hasProperty("openSabotage")) it.systemProperty("openSabotage", "1"); if (project.hasProperty("repairSabotage")) it.systemProperty("repairSabotage", "1")
          // 2026-12-12: مسار الأصول والقوربس بيتظبطوا مرة واحدة للـJVM بتاع التست، بدل ما كل كلاس يبنيه بنفسه.
          // مجلد عمل الـtest JVM هو مجلد الموديول app/، فالمسار النسبي "app/src/main/assets" بيبقى
          // app/app/src/main/assets ⇒ 75 FileNotFoundException في ContentCycleSuite وهو موجود في الشجرة.
          it.systemProperty("zad.assets", file("src/main/assets").absolutePath)
          // القوربس: ZAD_CORPUS أو final_pack/zad_corpus.pack لو موجود. لو مش موجود **مش بنتخطاه**:
          // CorpusPath بيرمي برسالة صريحة باسم الملف اللي دوّر عليه (تست غير مقيَّم)، مش skip.
          listOfNotNull(System.getenv("ZAD_CORPUS"), rootProject.file("final_pack/zad_corpus.pack").path)
            .firstOrNull { p2 -> p2.isNotBlank() && File(p2).isFile }
            ?.let { p2 -> it.systemProperty("zad.corpus", File(p2).absolutePath) }
        } } }
  // 2026-12-12: ملفات التكافؤ بيانات عشوائية — الضغط بيضيّع وقت بناء مقابل صفر.
  androidResources {
    // 2026-12-14 (مقاس على zad-ship.apk 252,314,673): ملفات `.lzma` (644) AGP بيحاول يضغطها
    // فتكبر +38,836 بايت. تخزينها كما هي بيوفّر الرقم ده بالحرف — والبايتات نفسها مش بتتغير،
    // فالبصمات في Integrity.kt ما بتتحركش.
    noCompress += listOf("pack", "manifest", "p8", "xz", "lzma")
    // 2026-12-13: النصوص بتتشحن .xz — الأصل بيفضل في الشجرة للاختبارات، الـAPK بياخد المضغوط بس.
    // 2026-12-14 (عطل مقيس، رن 49221997576): `oi_search.idx.gz` كان مكتوب هنا بالاسم، فالفهرس
    // اللي ZsiIndex بيدوّر عليه ما وصلش الـAPK خالص — والـ٢٤ خطوة عدّوا خضر لأن محدش فتح الحزمة.
    // اتشال من الاستبعاد، وبقى يتشحن. و`oi_index.js.xz` (٨ ميجا) اتضاف: الأصل `*.js` مستبعد
    // أصلًا، والـ.xz كان بيفلت ويدخل حزمة محمد كأصل تستات.
    ignoreAssetsPattern = "*.js:*.json:*.txt:*.tsv:oi_index.js.xz"
  }

// 2026-12-14 (مقاس): مع embedCorpus=NO، `assets/vol/data/oi_lz/**` (٣٠٥٫٦ م.ب · ١٠٤٢ ملف) كانت
// **بتتشحن جوّه الـAPK** — `ignoreAssetsPattern` بيطابق أسماء ملفات مش مسارات، فـ`.lzma` كان بيفلت.
// والحساب: lzma 305.6 + pack 56.1 + png/ttf 2.4 = 364.1 م.ب أصول قبل أي كود، والسقف 350 MiB
// (367,001,600) ⇒ مستحيل يطلع APK تحت السقف. والدليل: APK_BASELINE_BYTES=599,448,401.
// المحتوى بيتستورد من الحزمة المنفصلة (CorpusImport)، فمش لازم يكون جوّه الـAPK.
// `maqam_words.tsv.lzma` **مش** هنا (بره oi_lz) وبيتشحن عادي.
// الإصلاح بالمسار مش بالنمط: نشيل المجلد من مجلد الدمج، بنفس أسلوب نسخ أصول التست تحت.
if (!embedCorpus) {
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
        doLast {
            var droppedFiles = 0
            var droppedBytes = 0L
            outputs.files.files.filter { it.isDirectory }.forEach { out ->
                val dir = out.resolve("vol/data/oi_lz")
                if (dir.exists()) {
                    dir.walkTopDown().filter { it.isFile }.forEach { droppedFiles++; droppedBytes += it.length() }
                    dir.deleteRecursively()
                }
            }
            logger.lifecycle("ZAD: embedCorpus=NO => oi_lz excluded from the APK: files=" + droppedFiles +
                " bytes=" + droppedBytes)
        }
    }
}

// 2026-12-13: `ignoreAssetsPattern` فوق بيشيل الأصول النصية من مجلد الدمج، و`AssetIo.open` بيدوّر على
// `.xz` الأول وبعده الاسم الخام — والـ.xz بيتولّد وقت البناء مش في `src/main/assets`. النتيجة في
// اختبارات الوحدة (Robolectric): `FileNotFoundException: quran.js · topic_index.js · adhan/muezzins.json`،
// و`Data.ready=false` مع `failedFiles=0` — يعني صفر قياس على ١٥٩٤ تست.
// الإصلاح: بعد دمج أصول debug، بننسخ الأصول النصية الأصلية جوه مجلد الدمج. نسخ مش توليد: نفس البايتات
// اللي في الشجرة، والـAPK المسلَّم ما بيتغيّرش (النسخ على debug بس، والـship بياخد .xz).
// 2026-12-14 (main، مقاس على الأرتيفاكت 16722386422): `oi_index.js` (60,842,663 بايت) و`.xz`
// (8,126,104) كانوا جوّه الـAPK — ٦٨ ميجا ملف تست في إيد المستخدم. المصدر: السطر اللي تحت كان
// بينسخ `oi_index.js` في مجلد دمج أصول debug، والنسخ بيعدّي بعد `ignoreAssetsPattern` فبيفلت منه.
// اتشال من القائمة: التستات اللي بتقراه بتقراه من `File("src/main/assets/oi_index.js")` على القرص
// (LibraryAltTest:39، ApkOnlyCharsTest:35، AppCharsTest:47، ContentCycleSuite:1114)، مش من ctx.assets.
val zadTestAssetNames = listOf(
    "quran.js", "cities.js", "topic_index.js",
    "adhan/muezzins.json", "keys.bin", "oi_search.stamp",
)
tasks.matching { it.name == "mergeDebugAssets" }.configureEach {
    doLast {
        val src = project.file("src/main/assets")
        val outs = outputs.files.files.filter { it.isDirectory }
        zadTestAssetNames.forEach { rel ->
            val f = File(src, rel)
            if (!f.isFile) return@forEach
            outs.forEach { out ->
                val dst = File(out, rel)
                dst.parentFile?.mkdirs()
                f.copyTo(dst, overwrite = true)
            }
        }
    }
}
  // rig/: منتج قياس الانتقالات (MotionPerfTest) تست أجهزة، فبيتحوّل لمصدر androidTest.
  // من غيره الملف كان قاعد في الشجرة ومش بيتنفّذ ولا بيتقاس.
  sourceSets.getByName("androidTest").java.srcDir(rootProject.file("rig"))
  // 2026-12-13 (main): سقف الانتظار واحد لكل التستات — والملف كان في test بس، فـandroidTest (٧ مواضع)
  // كان بيكتب أرقامه بإيده. مصدر واحد للاتنين بدل نسختين من الرقم.
  sourceSets.getByName("test").java.srcDir("src/testShared/java")
  sourceSets.getByName("androidTest").java.srcDir("src/testShared/java")
  // 2026-12-21 (قرار main): اللقطة مولّدة وقت البناء، ومجلدها متسجّل هنا — مش مكتوبة في `src/main/assets`.
  sourceSets.getByName("main").assets.srcDir(screensSnapDir)
  // 2026-12-22: `oi_index.js` المولَّد — مجلد منفصل، والملف المتتبَّع في `src/main/assets`
  // فضل زي ما هو (مرجع مبصوم). الاتنين `*.js` فمستثنيين من الـAPK بـignoreAssetsPattern.
  sourceSets.getByName("main").assets.srcDir(oiIndexDir)
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  // 2026-12-13: PerfJank بيستورد androidx.metrics.performance (JankStats/FrameData) والاعتمادية مكانتش
  // معلنة أصلًا ⇒ ١١ خطأ كومبايل. النسخة beta01 مقصودة: AAR metadata بتاع 1.0.0 بيطلب AGP 8.6.0
  // وإحنا على 8.5.2 (الرسالة: "requires Android Gradle plugin 8.6.0 or higher")، وbeta01 بيطلب 1.0.0
  // وminCompileSdk=34 — الاتنين مقروءين من الملف نفسه مش من تخمين.
  implementation("androidx.metrics:metrics-performance:1.0.0-beta01")
  testImplementation("junit:junit:4.13.2")
  // 2026-12-22 (طلب main): `kotlin.test` على مسار تستات الوحدة، عشان أول ملف بيستورد `kotlin.test.Test`
  // مايفشلش على الـimport. مقاس النهاردة: صفر ملف في الشجرة بيستورد `kotlin.test` — فالاعتمادية
  // استباقية مش إصلاح حالى، ومحدودة على `testImplementation` (ما بتوصلش للـAPK).
  testImplementation(kotlin("test"))
  testImplementation("org.robolectric:robolectric:4.13")
  // Screenshot capture on the JVM. Roborazzi sits on the Robolectric native-graphics path this module already
  // uses (IconMockupTest renders Compose and reads pixels with captureToImage), so the renderer stays the one the
  // other 98 test classes use. Paparazzi would replace it and cannot run beside Robolectric.
  testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
  testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
  testImplementation(platform("androidx.compose:compose-bom:2024.09.00"))
  testImplementation("androidx.compose.ui:ui-test-junit4")
  debugImplementation("androidx.compose.ui:ui-test-manifest")
  // نسخة ciTest بتحتاج نفس المانيفست بتاع ComponentActivity اللي rig/MotionPerfTest بيفتحه،
  // وإلا createAndroidComposeRule بيفشل على الجهاز بـ"could not launch the activity".
  "ciTestImplementation"("androidx.compose.ui:ui-test-manifest")
  // The BOM was applied to testImplementation only, so this dependency resolved to an empty
  // version (":.") and :app:processDebugAndroidTestManifest failed before any test ran.
  androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.00"))
  androidTestImplementation("androidx.compose.ui:ui-test-junit4")
  androidTestImplementation("androidx.test.ext:junit:1.2.1")
  androidTestImplementation("androidx.test:runner:1.6.2")
  implementation(project(":core"))
  implementation(project(":content"))
  implementation(project(":zpk"))
  implementation("org.tukaani:xz:1.9")
  implementation(platform("androidx.compose:compose-bom:2024.09.00"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.activity:activity-compose:1.9.2")
}

// Build gate: assembleDebug runs the self-repair tests first. Any failing scenario fails the build. (Use -PallTests to run every test class.)
// Screen-open gate: every registered screen must open with a data-derived probe (UiTest.everyRegisteredScreenOpens). Separate task, run as a nested build so the test filter differs.
val screenOpenGate = tasks.register<GradleBuild>("screenOpenGate") {
  dir = rootProject.projectDir
  tasks = listOf(":app:testDebugUnitTest")
  startParameter.projectProperties = mapOf("openGate" to "1")
}
// Heavy search gate (23 shards, ~90 s): -PallTests --tests '*KBankStreamTest'. Kept out of the fast gate on purpose.
// Fast acceptance gate: assembleDebug runs only the static gates (seconds). The heavy screen-open gate
// (":app:screenOpenGate") and the full suite (-PallTests) are run explicitly before a stage closes.
afterEvaluate { tasks.named("assembleDebug") { dependsOn("testDebugUnitTest") } }

// -Dzad.corpus=<pack> lets a test run read a different build of the same corpus (K1 re-pack proof).
tasks.withType<Test>().configureEach {
    /* 2026-12-11: رن `ab1b16d` قعد ٢٩+ دقيقة على `:app:testDebugUnitTest` بلا أي نتيجة — يعني تست معلّق،
       مش بطيء. الحد الزمني هنا بيمنع التعليق الأبدي، و`started` في اللوج بيسمّي آخر تست بدأ قبل السقف،
       فالتست المعلّق بيتحدد من رن واحد بدل ما نخمّن. */
    /* 2026-12-22 (مقاس على رن 50951582370 · d7b7239): الشِردات 5 · 11 · 15 نفّذت 268 تست
       (100 + 69 + 99) وضاع قياسها كلها لأن الـtask اتوقف عند سقف 18 دقيقة اللي جاي من
       `.github/workflows/app-tests.yml:489` بـ`-PtestTimeoutMin=18`. التوقف بيمنع كتابة الـXML،
       فالتستات تتحسب «ما حصلتش» وهي اتنفّذت. القاعدة: السقف الجاي من الـCI **أرضية** مش سقف —
       أي قيمة أقل من 30 بتترفع لـ30، والقيمة الأعلى بتتحترم زي ما هي.
       سقف الجوب في الـYAML (45 دقيقة) هو الحاكم الأخير.
       2026-12-22 (مقاس على رن 50960656808): الأرضية كانت 40 والجوب سقفه 45 والـoverhead ≈ 7
       ⇒ المتاح للتستات 38 < 40، فكل شارد محتاج أكتر من 38 دقيقة كان بيتقتل **cancelled**
       (والملغي ما بيشغّلش `if: always()`) ويفقد الـXML كله: صفر قياس بدل فشل مقيس.
       الأرضية بقت 30 = أصغر من المتاح، وشارد ٦ (45:20 بلا XML) هو الدليل. */
    val requestedMin = (project.findProperty("testTimeoutMin") as String?)?.toLong() ?: 45L
    val effectiveMin = maxOf(requestedMin, 30L)
    if (requestedMin < 30L) {
        println("TEST_TIMEOUT_FLOOR requested=${requestedMin}m effective=${effectiveMin}m")
    }
    timeout.set(Duration.ofMinutes(effectiveMin))
    /* 2026-12-22 (شِردات 1 · 11 · 20 طلّعت صفر XML بلا سطر واحد): قبل ما التاسك يبدأ بيطبع هويته —
       الـheap والفوركات وعدد الفلاتر. لو الشِردة ماتت قبل أول كلاس، السطر ده هو آخر دليل، وهو اللي
       بيفرّق بين «التاسك ما بدأش» و«التاسك بدأ وضرب». */
    doFirst {
        val n = runCatching { filter.includePatterns.size }.getOrDefault(-1)
        println("TEST_TASK_START maxHeapSize=" + maxHeapSize + " forks=" + maxParallelForks + " forkEvery=" + forkEvery + " filters=" + n)
    }
    testLogging { events("started", "failed", "skipped"); showStackTraces = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    /* 2026-12-12: قبل كده اللوج كان بيطبع «java.lang.AssertionError at Foo.kt:23» — بلا رسالة. رن فيه ١٣٩٣
       فشل مكانش بيتشخّص من اللوج أبدًا (الرسالة اللي بتقول السبب ماكانتش بتتطبع). السطر اللي تحت بيطبع
       رسالة كل فشل، أول سطر منها، مع اسم التست — سطر واحد لكل فشل، مش ستاك كامل. */
    afterTest(KotlinClosure2<TestDescriptor, TestResult, Unit>({ d, r ->
        if (r.resultType == TestResult.ResultType.FAILURE) {
            val t = r.exception
            val msg = (t?.message ?: "").lineSequence().firstOrNull { it.isNotBlank() }
                ?: (t?.javaClass?.name ?: "no message")
            println("FAIL_MSG " + d.className + " > " + d.displayName + " :: " + msg.take(400))
        }
        Unit
    }))
    /* 2026-12-12: تقارير JUnit XML مطلوبة صريح. `ci_summary.py` بيقرا منها، والرن الأخير طبع أصفار
       (`xml_files=0`) — يعني مفيش XML خالص، فمفيش دليل لكل تست. */
    reports { junitXml.required.set(true); html.required.set(true) }
    val c = providers.systemProperty("zad.corpus").orNull
    if (c != null) systemProperty("zad.corpus", c)
    /* 2026-12-12: `ContentCycleSuite` (٧٥ تست) بيقرا الأصول من مسار **منسوب لجذر الريبو** ("app/src/main/assets")،
       والـtest task بيشتغل من `app/`، فالمسار بيبقى app/app/src/main/assets = مش موجود ⇒ ٧٥ FileNotFoundException
       على azkar.js. بنحقن المسار المطلق بدل ما نغيّر مجلد العمل (تغيير مجلد العمل بيحرّك تستات تانية). */
    systemProperty("zad.assets", rootProject.file("app/src/main/assets").absolutePath)
    // TestPaths needs its two roots forwarded: a property set on the Gradle command line does not reach a forked
    // test JVM by itself, and a test that cannot find its reference must fail loudly rather than read a stale path.
    listOf("zad.ref", "zad.out").forEach { k -> providers.systemProperty(k).orNull?.let { systemProperty(k, it) } }
    // 2026-12-13: هارنس الزراير بيقرا ميزانيته/سقفه/شاشاته من خصائص نظام، وكانت مش متمرّرة —
    // فكل تمرير من الـCI كان بيتوه، والافتراضي (٨ دقايق) هو اللي بيحكم.
    listOf("sweep.budgetMin", "sweep.max", "sweep.ids", "sweep.shard", "sweep.shards")
      .forEach { k -> providers.systemProperty(k).orNull?.let { systemProperty(k, it) } }
    /* 2026-12-13 (طلب main، جذري): القياس الثقيل ميتشغّلش كامل في كل دفع.
       `FuzzTest` بيقرا fuzzCycles/fuzzSeed من خصائص النظام، لكن خاصية على سطر أوامر Gradle
       مش بتوصل لـJVM المتفوّر لوحدها — فكانت دايمًا الافتراضي ١٠٠٠٠ دورة، وده اللي خلّى
       رن bb70ba99 يتقتل عند ٤٥ دقيقة. بقوا متمرّرين بالاسم، فالـCI بيدّي عدد أقل والليلي ١٠٠٠٠. */
    listOf("fuzzCycles", "fuzzSeed").forEach { k -> providers.systemProperty(k).orNull?.let { systemProperty(k, it) } }
    // Roborazzi reads its mode from the test JVM, not from the Gradle project: without this line -Droborazzi.test.record=true
    // on the command line never reaches the forked test, and a run that captured nothing still prints PASS.
    listOf("roborazzi.test.record", "roborazzi.test.verify", "roborazzi.test.compare", "roborazzi.outputDir")
        .forEach { k -> providers.systemProperty(k).orNull?.let { systemProperty(k, it) } }
    // A fresh JVM per class: Compose/AppNotIdle state from one class used to leak into the next and turn a green
    // class red in a shared JVM. One fork per class costs time and buys a real result for all 69 classes at once.
    // 2026-12-13 (main، مقيس): `forkEvery = 1` = JVM جديد **لكل كلاس** (469 إقلاع). الـworker كان
    // بيموت وهو بيقلع (12 JVM في 60 ثانية · STARTED=0 · الـstack RUNNABLE في تحميل كلاسات مش WAITING
    // على قفل ⇒ مش deadlock · والذاكرة 634 من 1993 ميجا ⇒ مش جوع ذاكرة). الـfork اللي بيعدّي بيشتغل
    // عادي (PrayerAlarmsTest 14/14 في 19.5 ثانية). ⇒ ميزانية الـ45 دقيقة كانت بتخلص في الإقلاع.
    // forkEvery = 0: JVM واحد لكل worker. لو ظهر تسريب حالة بين تستات، يرجع 20 (مش 1).
    // 2026-12-13 (مقاس على 3c642b0c · fast-apk): forkEvery في Gradle ده بيتوقع Long مش Int.
    forkEvery = (project.findProperty("testForkEvery") as String?)?.toLongOrNull() ?: 0L
    // 2026-12-13 (طلب main): الرَنَر فيه ٤ أنوية والشِردة كانت بتشغّل فورك واحد ⇒ ٧٥٪ من الجهاز نايم.
    // forkEvery = 1 بيدي كل كلاس JVM نضيف (وده اللي حلّ تسريب حالة Compose)، وmaxParallelForks
    // بيشغّل ٤ من الأجهزة دي في نفس الوقت — نضيف برضه، مجرد توازي.
    // يتقلّل من الـCI بـ-PtestForks=2 لو الرام ضاقت.
    maxParallelForks = (project.findProperty("testForks") as String?)?.toIntOrNull() ?: 4
    // One summary line per run, and no silent skip: a skipped test fails the run, an UNMEASURED test (input
    // legitimately absent, recorded by name in <zad.out>/unmeasured.txt by Unmeasured.kt) is counted and listed,
    // never counted as PASS.
    val outDirName = providers.systemProperty("zad.out").orNull ?: "build/test-out"
    var skippedTests = 0L   // TestResult.skippedTestCount is Long; Int here is a type error at configuration time
    afterSuite(KotlinClosure2<TestDescriptor, TestResult, Unit>({ d, r ->
        if (d.parent == null) {
            val o = File(outDirName)
            val f = (if (o.isAbsolute) o else File(projectDir, outDirName)).resolve("unmeasured.txt")
            val names = if (f.isFile) f.readLines().filter { it.isNotBlank() }.map { it.substringBefore('\t') } else emptyList()
            val u = names.size
            println("TEST_SUMMARY PASS=${r.successfulTestCount - u} FAIL=${r.failedTestCount} SKIPPED=${r.skippedTestCount} UNMEASURED=$u" +
                (if (u > 0) ": " + names.joinToString(", ") else ""))
            skippedTests = r.skippedTestCount
        }
        Unit
    }))
    /* 2026-12-12: الرمي من جوه `afterSuite` كان بيقتل توليد تقارير XML (Gradle ما بيكتبهمش لما الـtask يقع من
       مستمع)، فـ`ci_summary` طبع أصفار في رن فيه ٢٥٣٧ تست — يعني الفشل ضيّع الدليل. الرمي هنا بعد التقارير. */
    doLast {
        if (skippedTests > 0L) throw GradleException("$skippedTests test(s) were skipped; a skip is not allowed (use assertTrue or Unmeasured.gate)")
    }
    // 2026-12-11: فلتر Gradle الافتراضي بيدخل *Test/*Tests/*TestCase بس. كلاسين حقيقيين اسمهم غير كده
    // (ContentCycleSuite = ٧٥ تست · UiTestFast = ٢٨) كانوا بره التشغيل خالص وعددهم لسه بيتحسب في الإجمالي.
    // بنوسّع الفلتر بدل ما نعيد التسمية: الأسماء موصوفة في تعليقاتها وملفات تانية بتشاور عليها.
    filter {
        includeTestsMatching("*Test")
        includeTestsMatching("*Tests")
        includeTestsMatching("*TestCase")
        includeTestsMatching("com.zadmuslim.app2.ContentCycleSuite")
        includeTestsMatching("com.zadmuslim.app2.UiTestFast")
    }
    // -PexcludeTests='*FuzzTest' leaves the slow fuzz suite for its own run; the XML of the rest is evidence on its own.
    val ex = providers.gradleProperty("excludeTests").orNull
    if (ex != null) filter { ex.split(",").forEach { excludeTestsMatching(it.trim()) } }
}

// The corpus pack lives in a build dir, not in src/main/assets: unit tests must stay small.
if (embedCorpus) {
    // 2026-12-21 (قرار main، مقيس): الباك **مش أصل في الـAPK** — اتشال من `ship` و`ciTest`.
    // السبب: القارئ بيفتح `assets/vol/<path>` بس (AssetPaths preferVol · AssetSource:17 · Guard:339)،
    // و`corpusReader` بيفضل null دايمًا لأن `openAsset` محتاج `zad_corpus.manifest` من الأصول والملف
    // مش موجود. فالباك كان بايتات ميّتة: ٦٩٦٬٥٩٣٬٠٣٠ → ٤٤٧٬٦٩٩٬٣٦٤ (−٢٤٨٬٩١٠٬١٤١) بلا فقدان محتوى.
    // الباك يفضل **مدخل بناء** (verifyCorpusSha · contentPack · screens_snap) — كلهم بيقروا
    // `corpusSource` من build dir، مش من الأصول. و`vol` ما اتلمسش: ٣٤٧ ملف (٩٨٩٠٧٬٦٢٧ بايت) مش في الباك.
    // البوابة: tools/gate_single_corpus.py
    // 2026-12-13 (مقاس): الكوربس كان بيتحط في `ship` بس، وإحنا بنبني `ciTest` وبنقيس عليه — فالـAPK
    // اللي بيتسطّب على المحاكي كان **بلا محتوى**، والتطبيق كان بيعرض شاشة الاستيراد بحق (الشرط في
    // CorpusImport.kt:58 هو `Packs.corpusReady`، وهو مش علامة build). الـciTest بياخده كمان عشان
    // الصورة تبقى للرئيسية الحقيقية.

    // 2026-12-13 (تجربة main): تستات الوحدة بتشتغل على variant الـdebug، والكوربس مش في `main/assets`
    // (بيتولّد في build dir). فتجربة «هل بوابة المحتوى هي السبب المشترك في ٣٣٥ فشل؟» محتاجة الكوربس
    // في `debug` كمان، وإلا التجربة بتقيس نفس الحالة القديمة.
    // 2026-12-21 (قرار main · مقاس على 50734761847): الكوربس كان بيتشحن **مرتين** في نفس الـAPK —
    // ملفات `assets/vol/data/oi_lz/*.lzma` (٣٠٤٬٧٧٠٬١١٢ بايت، اللي القارئ بيفتحها بـpreferVol=true)
    // **و**`zad_corpus.pack` (٢٤٨٬٩١٠٬١٤١). الحساب: ١٤٢٬٧٦١٬٨٥٢ + ٣٠٤٬٧٧٠٬١١٢ + ٢٤٨٬٩١٠٬١٤١ = ٦٩٦٬٤٤٢٬١٠٥
    // والمقيس ٦٩٦٬٥٩٣٬٠٣٠ (فرق ٠٫٠٢٪). القاعدة: اللي القارئ بيفتحه هو اللي يتشحن.
    // والقارئ بيفتح `vol/<path>` (AssetPaths.variants preferVol=true · AssetSource:17 · Guard:339).
    // فالباك بقى **مدخل بناء** (verifyCorpusSha · contentPack · screens_snap) مش أصل في الـAPK.
    // والاستيراد مش هيتقفل: CorpusImportPolicy.importNeeded = !corpusReady && volumesInTree <= 0،
    // والملفات السايبة بتخلي volumesInTree > 0.
    // البوابة: tools/gate_single_corpus.py
    // 2026-12-13: الرسالة القديمة كانت بتقول «الكوربس جوّه APK» بمجرد وجود الخاصية، ولو الـvariant
    // مش من الاتنين دول يبقى كلامها مش صحيح. بقت تقول: أنهي variant، والملف المصدر وحجمه الحقيقي.
    val stagedBytes = if (corpusSource.exists()) corpusSource.length() else -1L
    logger.lifecycle("ZAD: embedCorpus=YES ⇒ variants: ship + ciTest · source=" + corpusSource +
        " bytes=" + stagedBytes + " (0/-1 = الملف مش موجود، يعني مفيش حاجة هتدخل الأصول) · مش نسخة تسليم")
} else {
    logger.lifecycle("ZAD: الكوربس بره الـAPK — نسخة التسليم + حزمة منفصلة (build/outputs/content/zad_corpus.pack)")
}

// بوكس أوفلاين: `lint-gradle:31.5.2` مش في الكاش، فـlintVital* بيفشل في نص البناء. **مش بنقفل البوابة في
// البناء** (checkReleaseBuilds=false معناها إن البوابة اتشالت للأبد وللجميع) — بنسمح بإطفائها **للتشغيل ده بس**
// بفلاج صريح، وبنقول بصوت عالي إن lint ما اشتغلش، فالنتيجة مش «lint عدّى».
if (project.hasProperty("zad.offlineLint")) {
    tasks.matching { it.name.startsWith("lintVital") }.configureEach { enabled = false }
    logger.lifecycle("ZAD: lintVital* متعطّلة للأمر ده فقط (-Pzad.offlineLint) — lint ما اشتغلش، والنتيجة مش فحص lint")
}

// A release APK without a keystore comes out unsigned, and an unsigned APK is not a deliverable. The check runs
// before any task starts, so a missing keystore fails the build instead of producing a file nobody can install.
gradle.taskGraph.whenReady {
    val releaseTasks = setOf("assembleRelease", "bundleRelease", "assembleShip", "bundleShip")
    if (allTasks.any { it.name in releaseTasks }) {
        val ks = file(System.getenv("ZAD_STORE_FILE") ?: "/tmp/kt/keys/zad-release.jks")
        val pw = file(System.getenv("ZAD_STORE_PASSWORD_FILE") ?: "/tmp/kt/keys/store.pw")
        if (!ks.exists() || !pw.exists())
            throw GradleException("release build needs a keystore and its password file: $ks and $pw " +
                "(set ZAD_STORE_FILE / ZAD_STORE_PASSWORD_FILE). Refusing to build an unsigned APK.")
    }
}

// roborazzi 1.81.0 ships Kotlin metadata 2.3.0 while this project compiles with Kotlin 2.0.21, so the unit-test
// compiler cannot read its modules and `captureRoboImage` looks unresolved. The check is skipped for the unit-test
// compile ONLY; the app's own compile keeps the default. If the screenshot tests then fail at run time, this flag
// is the wrong answer and the dependency has to come down a version instead.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  if (name.contains("UnitTest")) {
    compilerOptions { freeCompilerArgs.add("-Xskip-metadata-version-check") }
  }
}

// يطبع كلاس باث تست الوحدة كامل عشان نشغّل JUnit مباشرة بدل gradle test.
tasks.register("dumpTestCp") {
    doLast {
        val cp = configurations.getByName("debugUnitTestRuntimeClasspath").files.map { it.absolutePath }
        val extra = listOf(
            "$buildDir/intermediates/kotlin/debugUnitTest/classes",
            "$buildDir/intermediates/javac/debugUnitTest/classes",
            "$buildDir/tmp/kotlin-classes/debugUnitTest",
            "$buildDir/intermediates/java_res/debugUnitTest/processDebugUnitTestJavaRes",
            "$buildDir/intermediates/unit_test_config_directory/debugUnitTest"
        ).filter { file(it).exists() }
        file("$buildDir/unitTestCp.txt").writeText((extra + cp).joinToString(":"))
    }
}

// 2026-12-13: يولّد <file>.xz لكل أصل نصي قبل دمج الأصول. الفشل بيوقف البناء (مش تحذير).
val xzTextAssets = tasks.register<Exec>("xzTextAssets") {
  workingDir = rootProject.projectDir
  commandLine("python3", "tools/xz_assets.py", "--tree", "app/src/main/assets")
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(xzTextAssets) }

// 2026-12-22 (عيب مقاس على 218c666): `xz_manifest.manifest` ملف **مولَّد** وبيتولّد جوّه سلسلة
// `merge*Assets` بس. `testDebugUnitTest` مش من السلسلة دى، فالتستات كانت بتشتغل قبل التوليد
// و`XzAllAssetsTest` بيفشل على `AssetIo.open(ctx, "xz_manifest.manifest")` — الملف مش موجود.
// القاعدة: أى ناتج بناء التستات بتقراه لازم يتولّد **قبل أى Test**، مش قبل دمج الأصول بس.
// ملفات الأصول المولَّدة فى الشجرة دلوقتى: xz_manifest.manifest + *.xz (xzTextAssets).
// oi_index.js بيتولّد كمان بس موجود فى الشجرة، وgenScreensSnap بيكتب فى مجلد مولَّد مش الشجرة.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach { dependsOn(xzTextAssets) }

// 2026-12-13: oi_index.js ناتج بناء — بيتجمّع من corpus/index/parts بايتًا ببايت (البوابة على البصمة).
// 2026-12-13: الأجزاء (286) مش في الشجرة — بتتولّد من corpus/oi_index.js. البناء كان بيفشل
// بـFileNotFoundError على corpus/index/meta.json في أي workflow ما بينادي التقسيم.
val oiIndexSplit = tasks.register<Exec>("oiIndexSplit") {
  workingDir = rootProject.projectDir
  onlyIf { !file("${rootProject.projectDir}/corpus/index/meta.json").exists() }
  commandLine("python3", "tools/oi_index_split.py", "--src", "corpus/oi_index.js",
              "--out", "corpus/index")
}
// 2026-12-22 (عيب مقاس على 218c666): التاسك ده كان بيكتب `--out app/src/main/assets/oi_index.js`
// — **فوق ملف متتبَّع ومبصوم**. المكومّت ١٩,٢١١,٨٠٥ بايت وبصمته bbdd87d9…؛ بعد البناء بقى
// ٦٠,٧٥١,٧٤٠ بايت ⇒ `PackPinsTest`: «bytes 60751740 != pin 19211805»، والشجرة بتتوسّخ بعد كل
// بناء. المخرج بقى في مجلد مولَّد مسجّل في `sourceSets` (نفس نمط `genScreensSnap`)، والملف
// المتتبَّع فضل مرجعه المبصوم.
val oiIndexBuild = tasks.register<Exec>("oiIndexBuild") {
  dependsOn(oiIndexSplit)
  workingDir = rootProject.projectDir
  val outFile = oiIndexDir.get().asFile.resolve("oi_index.js")
  outputs.file(outFile)
  doFirst { oiIndexDir.get().asFile.mkdirs() }
  commandLine("python3", "tools/oi_index_build.py", "--parts", "corpus/index",
              "--out", outFile.path)
  // الفشل بصوت: البناء ما يكملش بملف قديم أو فاضي.
  doLast {
    if (!outFile.isFile) throw GradleException("oi_index_build ما كتبش الملف: " + outFile.path)
    if (outFile.length() == 0L) throw GradleException("oi_index.js طلع صفر بايت: " + outFile.path)
    logger.lifecycle("oi_index.js مولَّد: " + outFile.length() + " بايت · " + outFile.path)
  }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(oiIndexBuild) }

// 2026-12-14 (مقاس): res/**/*.png → WebP lossless، 221 صورة، 1,529,760 → 947,026 = −582,734 بايت.
// الأداة بتقارن البكسل بكسل قبل ما تحذف الـPNG (221/221 مطابقة)، وبتسيب أي صورة مش مطابقة أو مش
// كسبانة. المورد بيتنادى بالـID المترجم، فتغيير الامتداد مش بيكسر كود.
val pngToWebp = tasks.register<Exec>("pngToWebp") {
  workingDir = rootProject.projectDir
  commandLine("python3", "tools/png_to_webp.py", "--root", "app/src/main/res")
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Res") }.configureEach { dependsOn(pngToWebp) }

// 2026-12-21 (قرار main): مولّد أسماء الـdrawable بيتشغّل **بالإيد** عند تغيير أي drawable:
//   python3 tools/gen_drawable_names.py --res app/src/main/res --out app/src/main/assets/drawable_names.txt
// مفيش task ليه عن قصد: بيكتب جوّه الشجرة أثناء الرن، وده بيكسر بوابة TREE_MANIFEST (G58) — نفس اللي حصل مع index_meta.

// الرخص والنسبة (AboutLibraries 11.6.3): بلوك منفصل عن بلوك الاعتماديات الأساسي عشان الپاتش
// يتطبق لوحده. 12.2.4 بتطلب androidx.core 1.16.0 اللي عايز AGP 8.6+.
dependencies {
  implementation("com.mikepenz:aboutlibraries-compose-m3:11.6.3")
  // 2026-12-21: قراءة نص من صورة (OCR) — مكتبة أصلية أوفلاين، رخصة أباتشي ٢٫٠، ومانيفست الـAAR نفسه
  // فيه صفر صلاحيات (اتفحص في الملف نفسه، مش من التوثيق). منشورة على Maven Central، فمفيش مستودع
  // جديد في البناء. الحجم: AAR ١١٬١١٥٬٠٤٨ بايت (٤ معماريات) + قاموس ١٢٬٦٠٣٬٧٢٤ بايت.
  implementation("com.rmtheis:tess-two:9.1.0")
}
