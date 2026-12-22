/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * Every external file a test reads goes through here, so no test carries a machine path. Resolution order:
 * `-Dzad.ref=<dir>` → env `ZAD_REF` → `testdata/` under the module → `../testdata`. A file that cannot be found is a
 * FAILED test with the name it asked for, never a silent skip: a skipped test that was supposed to read a shipped
 * artifact is how a green run measured nothing.
 */
object TestPaths {
    val refRoot: File? by lazy {
        val cands = buildList {
            System.getProperty("zad.ref")?.let { add(File(it)) }
            System.getenv("ZAD_REF")?.let { add(File(it)) }
            add(File("testdata")); add(File("../testdata"))
            var d = File("").absoluteFile
            repeat(4) { add(File(d, "testdata")); d = d.parentFile ?: d }
        }
        cands.firstOrNull { it.isDirectory }
    }

    /** A file the test needs. Missing ⇒ IllegalStateException with the exact name, so the class fails loudly. */
    fun ref(rel: String): File {
        val root = refRoot
            ?: throw IllegalStateException("no reference root: pass -Dzad.ref=<dir> or set ZAD_REF (asked for '$rel')")
        val f = File(root, rel)
        if (!f.exists()) throw IllegalStateException("reference missing under ${root.path}: '$rel'")
        return f
    }

    /**
     * A file from the tree's own `app/src/main/assets` — the bytes that actually ship. Tests that check content must
     * read this, not a copy in a downloads folder: `gap252_new.pack` and the shipped `gap252.pack` differ (21,142,738
     * vs 21,142,817 bytes), so ten content tests were green on a pack that never reaches the APK.
     */
    fun asset(name: String): File {
        var d = File("").absoluteFile
        repeat(5) {
            // 2026-12-22: الملفات المولَّدة وقت البناء (`oi_index.js`) بقت في مجلد مولَّد مش في
            // الشجرة (شوف `build.gradle.kts` — `oiIndexDir`). الترتيب مقصود:
            //   (١) **المولَّد الأول** لأنه هو اللى بيتشحن فعلًا في الـAPK؛ التست لازم يقيس
            //       اللي بيوصل للمستخدم، مش مصدر الشجرة.
            //   (٢) بعديه الشجرة — عشان تشغيل تستات بدون بناء كامل يفضل شغّال، ولأن الملف
            //       المتتبَّع هو المرجع المبصوم (`Integrity.FILES`) اللى الشجرة بتقيسه.
            // مفيش حالة بترجع ملف من مكان غلط بصمت: لو الاتنين موجودين بيتاخد المولَّد، ولو
            // المولَّد مش موجود بيتاخد الشجرة، ولو الاتنين غايبين بيرمى بالاسم.
            for (gen in listOf("app/build/generated/oiIndexAssets/", "build/generated/oiIndexAssets/")) {
                val f = File(d, gen + name)
                if (f.isFile) return f
            }
            val f = File(d, "app/src/main/assets/" + name)
            if (f.isFile) return f
            val g = File(d, "src/main/assets/" + name)
            if (g.isFile) return g
            d = d.parentFile ?: d
        }
        throw IllegalStateException("asset not found in the tree: '$name'")
    }

    fun refOrNull(rel: String): File? = runCatching { ref(rel) }.getOrNull()

    /**
     * حزمة مرجعية بالاسم — المسار الوحيد [CorpusPath.named] (ZAD_CORPUS → final_pack → testdata).
     * مش موجودة ⇒ null + سطر UNMEASURED بالاسم؛ مش استثناء ومش skip صامت. المستدعي بيكمّل بـ
     * `?: throw AssertionError("no corpus pack: ...")` لما الحزمة شرط للقياس، أو بيرجع لما ممكن تكون غايبة.
     */
    fun packOrNull(name: String): File? {
        val f = CorpusPath.named(name)
        if (f != null) { Unmeasured.gate("pack:$name", f, "موجود في الشجرة"); return f }
        Unmeasured.gate("pack:$name", out("absent-packs/$name"), "مش في الشجرة ولا final_pack — اتطلب من TestPaths.packOrNull")
        return null
    }

    /**
     * ملف من الشجرة لو موجود؛ لو مش موجود: null + سطر UNMEASURED بالاسم والسبب.
     *
     * 2026-12-13: تسعة عشر تست كانوا بيفشلوا على `gap252.pack`، وحزمة اسمها كده مش بتتشحن في الـAPK
     * (assets فيها: fatawa_plain.pack · mushaf_pages.pack · oi_new6.pack). الفشل كان بيقول «الملف ناقص»
     * مش «إحنا بنقيس حاجة مش في المنتج».
     *
     * **مش ملف جديد:** التسجيل بيروح على [Unmeasured] (`build/test-out/unmeasured.txt`) — نفس الملف
     * اللي `tools/ci_summary.py` بيقراه ويعدّ منه UNMEASURED. أي ملف تاني بيفضل مكتوب ومش مقروء،
     * يعني «حاجة بتبان مقيسة وهي مش مقيسة».
     */
    fun optionalAsset(name: String): File? {
        val f = runCatching { asset(name) }.getOrNull()
        val tag = "asset:" + name
        if (f != null) {
            // موجود: لو كان متسجّل UNMEASURED، Unmeasured.gate بيرمي بالاسم — التسجيل القديم لازم يتشال.
            Unmeasured.gate(tag, f, "موجود في الشجرة")
            return f
        }
        Unmeasured.gate(tag, File(out("absent-assets"), name), "مش في الشجرة ولا في الـAPK — اتطلب من TestPaths.asset")
        return null
    }

    /**
     * 2026-12-13 (طلب main): المسار اللي البوابة بتقراه كان مكتوب في مكانين مختلفين —
     * `screens/render/coverage.tsv` في سطر ٨٩ و`screens/coverage.tsv` في سطر ١٩٦ من
     * `VisualCoverageTest`، والبوابة بتدوّر في `app/build/test-out/screens/render/`.
     * فملف واحد كان بيتكتب في مكان البوابة مش شايفاه. المسار بقى معرّف هنا مرة واحدة،
     * ونفس القيمة في `tools/gates.py` (`RENDER_DIR`).
     */
    const val RENDER = "screens/render"

    /** صورة/ملف جوّه مجلد الرسم اللي البوابة بتقراه. */
    fun render(name: String): File = out(RENDER + "/" + name)

    /** ملف التغطية — مكان واحد، يستخدمه الكاتب والبوابة. */
    fun coverage(): File = render("coverage.tsv")

    /**
     * ملف دليل بيتكتب في **الشجرة المتعقَّبة** مش في `build/`.
     * 2026-12-13 (قرار main): `build/` في .gitignore، فبوابة بتقرا `build/buttons_jvm.csv` عمرها ما
     * هتلاقيه (G463 فضلت MISSING). الدليل اللي بوابة بتقيسه لازم يعيش في الشجرة.
     */
    fun tracked(rel: String): File {
        var d: File? = File("").absoluteFile
        while (d != null) {
            if (File(d, "settings.gradle.kts").isFile) {
                val f = File(d, rel); f.parentFile?.mkdirs(); return f
            }
            d = d.parentFile
        }
        // مش لاقي جذر الشجرة (تشغيل من مكان غريب): منكتبش في مسار عشوائي — نفس المسار القديم.
        return out(rel)
    }

    /** Where a test writes evidence. Never the source tree, never a fixed machine path. */
    fun out(rel: String): File {
        val root = System.getProperty("zad.out")?.let { File(it) } ?: File("build/test-out")
        val f = File(root, rel); f.parentFile?.mkdirs(); return f
    }
}
