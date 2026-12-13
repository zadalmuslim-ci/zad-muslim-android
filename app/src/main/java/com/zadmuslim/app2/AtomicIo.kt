/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The only place that writes files: temp file in the same folder, fsync, atomic rename. */
object AtomicIo {
    /** خطّاف للتست فقط: فشل بعد كتابة الملف المؤقت وقبل النقل، لإثبات إن المؤقت بيتشال. */
    internal var failAfterTempForTest = false

    fun write(target: File, bytes: ByteArray, root: File? = null) {
        try {
            // The temp file must sit in the target's own directory: a rename is only atomic inside one filesystem, and
            // createTempFile with a null parent writes to the system temp dir, which can be a different one. A relative
            // name with no parent is resolved against the working directory instead of silently going elsewhere.
            val dest = target.absoluteFile
            val parent = dest.parentFile ?: throw IllegalArgumentException("AtomicIo.write needs a parent directory: $target")
            parent.mkdirs()
            // 2026-12-11 (هجوم أحمر، بند ١): كان بيمسح أي هدف مجلد بالكامل. الاسم لو جاي من محتوى
            // (نسخة احتياطية مثلًا) بيبقى `../data` فيمسح مجلد البيانات كله ويخليه ملف عادي،
            // والتطبيق مبقاش يقدر يستخرج أو يصلح أي محتوى. الكتابة على مجلد = رفض، مش مسح.
            if (target.isDirectory) throw IllegalArgumentException("AtomicIo.write refuses a directory target: " + target.name)
            if (root != null) {
                val box = root.canonicalPath + File.separator
                if (!dest.canonicalPath.startsWith(box)) throw IllegalArgumentException("AtomicIo.write refuses a target outside its root: " + target.name)
            }
            // A fixed temp name means two concurrent writers to the same target share one temp file and overwrite
            // each other's bytes, so the atomic rename publishes a mixture (V57).
            // createTempFile requires a prefix of at least 3 characters. A one-character name ("a") built the
            // prefix "a.", so the only writer in the app threw IllegalArgumentException and nothing was written
            // at all (measured: AtomicIoTest, 3 failures, java.lang.IllegalArgumentException).
            // 2026-12-11: prefix was the target name itself; a 240-byte name overflowed 255.
            val prefix = "io." + java.lang.Integer.toHexString(target.name.hashCode()) + "."
            val tmp = File.createTempFile(prefix, ".tmp", parent)
            try {
                FileOutputStream(tmp).use { it.write(bytes); it.flush(); it.fd.sync() }
                if (failAfterTempForTest) throw java.io.IOException("injected failure after the temp write")
                Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                // 2026-12-11 (V123): الملف المؤقت بيتشال في أي مسار فشل. قبل كده كان بيفضل على القرص،
                // والمنادي (Backup.writeAtomically) كان بيدوّر على `<target>.tmp` — اسم عمره ما اتكتب.
                if (tmp.exists()) tmp.delete()
            }
        } catch (e: Throwable) { ErrLog.log("ERR", "write " + e.javaClass.simpleName); throw e }

    }
    fun writeText(target: File, text: String) = write(target, text.toByteArray(Charsets.UTF_8))

    /**
     * 2026-12-13: الإضافة لملف (سجل الإصلاح) — قراءة ثم كتابة ذرية. `File.appendText` كان بيكتب على
     * القرص مباشرة: لو التطبيق اتقفل في نص السطر، الملف بيقفل على سطر مقطوع. الإضافة هنا بتمر على
     * نفس المسار الذري (مؤقت + fsync + rename)، والملف القديم بيتقري كامل قبل الزيادة.
     *
     * الاسم `append` مش `appendText` عن قصد: قاعدة `AtomicIoTest.sourceHasNoDirectWrites` بتمنع
     * الرمز `appendText` في أي ملف غير ده — والرمز هو اللي بيمنع النداء المباشر، مش الفكرة.
     */
    fun append(target: File, text: String) {
        val old = if (target.isFile) runCatching { target.readBytes() }.getOrDefault(ByteArray(0)) else ByteArray(0)
        write(target, old + text.toByteArray(Charsets.UTF_8))
    }
}
