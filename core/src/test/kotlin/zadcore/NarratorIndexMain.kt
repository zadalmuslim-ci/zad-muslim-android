/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

/**
 * أداة بناء فهرس الرواة — **في مجلد التست، مش في المصدر المشحون.**
 *
 * 2026-12-13 (G23): كانت `@JvmStatic fun main` جوّه `NarratorIndex` في `core/src/main`، فكانت بتتشحن في
 * جار `core` وبالتالي في الـAPK: كود أداة جوّه تطبيق المستخدم، بيتنفّذ بأمر من حد. نفس اللي اتعمل مع
 * P4Check · P5Check · P7Check لما انتقلوا لـ`core/src/test`. الوظيفة زي ما هي — المكان هو اللي اتغيّر.
 *
 * التشغيل: `./gradlew :core:testClasses` ثم
 * `java -cp core/build/classes/kotlin/test:... zadcore.NarratorIndexMainKt <مجلد الكوربس> <ملف الخرج>`
 */
fun main(args: Array<String>) {
    val dir = File(args[0])
    val out = File(args[1])
    val bytes = NarratorIndex.build(NarratorIndex.bookLabels(dir), NarratorIndex.entries(dir))
    out.writeBytes(bytes)
    val idx = NarratorIndex.read(bytes)
    println("NARRATOR_INDEX file=" + out.name + " bytes=" + bytes.size +
        " keys=" + idx.keyCount + " entries=" + idx.entryCount)
}
