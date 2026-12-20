/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import java.io.File

/**
 * Security axis of the full check. Every item is a number or a yes/no taken from the running package,
 * never a description: debuggable, backup, exported components, cleartext, signature schemes, and whether the
 * content keys open only with the certificate this build was signed with.
 *
 * The static items (no Log.* in release code, no world-readable modes, no secrets in sources) are proven by
 * SecurityAuditStaticTest over the sources; this object reports what the installed package itself says.
 */
object SecurityAudit {
    class Phase(val found: Int, val fixed: Int, val remaining: List<String>)

    /** Files in app storage that any other app could read or write, and code files that must not exist there.
     *  Detection only: it reads the POSIX mode and never changes a file. */
    fun scanStorage(ctx: Context): List<File> {
        val bad = ArrayList<File>()
        // 2026-12-11 (V121): مجلد data هو مخزن المحتوى المتحقق منه (بصمات + إصلاح). أي حذف جوّه بيبقى تلف
        // بيدّعي إنه إصلاح، فممنوع: الفحص بيمشي على ملفات التطبيق برّه المجلد ده بس.
        val content = File(ctx.filesDir, "data").absolutePath + File.separator
        ctx.filesDir.walkTopDown().filter { it.isFile }.forEach { f ->
            if (f.absolutePath.startsWith(content)) return@forEach
            if (f.extension.lowercase() in setOf("dex", "jar", "apk", "odex", "vdex", "oat", "so")) { bad.add(f); return@forEach }
            Guard.safe("perm", Unit) {
                val perms = java.nio.file.Files.getPosixFilePermissions(f.toPath())
                if (java.nio.file.attribute.PosixFilePermission.OTHERS_READ in perms ||
                    java.nio.file.attribute.PosixFilePermission.OTHERS_WRITE in perms) bad.add(f)
            }
        }
        return bad
    }

    /** Fix what a running app can fix, then say what is left. Nothing here is silent: every fix is counted and logged. */
    fun repair(ctx: Context): Phase {
        val before = scanStorage(ctx)
        var fixed = 0
        for (f in before) {
            val size = f.length()
            val ok = Guard.safe("fix", false) {
                if (f.extension.lowercase() in setOf("dex", "jar", "apk", "odex", "vdex", "oat", "so")) f.delete()
                else { java.nio.file.Files.setPosixFilePermissions(f.toPath(),
                        java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); true }
            }
            // 2026-12-11 (V121): كل حذف بيتسجل باسمه وحجمه — الحذف مش حاجة تتخبّى في عدّاد.
            if (ok) { fixed++; ErrLog.log("SECFIX", "cleared " + f.name + " " + size + " bytes") }
        }
        val after = scanStorage(ctx)
        return Phase(before.size, fixed, after.map { it.name })
    }

    class Item(val name: String, val ok: Boolean, val value: String)

    fun run(ctx: Context): List<Item> = Guard.safe("sec-audit", emptyList()) {
        val pm = ctx.packageManager
        val app: ApplicationInfo = ctx.applicationInfo
        val pkg = ctx.packageName
        val debuggable = (app.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val allowBackup = (app.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        val cleartext = (app.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0

        @Suppress("DEPRECATION") val pi = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES or PackageManager.GET_RECEIVERS or PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_SIGNING_CERTIFICATES)
        // 2026-12-11: القاعدة بقت ExportedPolicy — المكوّن المكشوف لازم يكون محمى بصلاحية، إلا الـlauncher.
        // قبل كده كانت `exported <= 1` والبناء السليم فيه اتنين بالتصميم، فالفحص كان بيفشل على APK سليم.
        val comps = ArrayList<ExportedPolicy.Comp>()
        for (c in (pi.activities ?: emptyArray())) comps.add(ExportedPolicy.Comp("activity", c.name, c.exported, c.permission))
        for (c in (pi.receivers ?: emptyArray())) comps.add(ExportedPolicy.Comp("receiver", c.name, c.exported, c.permission))
        for (c in (pi.services ?: emptyArray())) comps.add(ExportedPolicy.Comp("service", c.name, c.exported, c.permission))
        for (c in (pi.providers ?: emptyArray())) comps.add(ExportedPolicy.Comp("provider", c.name, c.exported, c.readPermission ?: c.writePermission))
        val surface = ExportedPolicy.surface(comps)

        // 2026-12-11 (F20/F21): البند كان بيعدّ «خطط» مش توقيع: `signingCertificateHistory` تاريخ تدوير الشهادة،
        // وسطر `n += 0` كان ميت، فالبند ما كانش ينفع يفشل — تدليس. دلوقتى بيقرا بلوك توقيع الـAPK نفسه
        // (v2 = 0x7109871a، v3 = 0xf05368c0) وبيسمّى اللى لقاه، ولو مش قادر يقرا الملف بيقول «مش مقيس».
        val scheme = Guard.safe("sec-sig", null as ApkScheme.Found?) { ApkScheme.of(java.io.File(app.sourceDir)) }
        val pk = packKeyState()
        val storage = scanStorage(ctx).size
        listOf(
            Item("sec_storage_clean", storage == 0, "world_or_code_files=$storage"),
            Item("sec_debuggable", !debuggable, if (debuggable) "debuggable=true" else "debuggable=false"),
            Item("sec_allow_backup", !allowBackup, if (allowBackup) "allowBackup=true" else "allowBackup=false"),
            Item("sec_exported", surface.unguarded.isEmpty(), "exported=${surface.exported} unguarded=${surface.unguarded.size} [" + surface.names.joinToString("; ") + "]"),
            Item("sec_cleartext", !cleartext, if (cleartext) "cleartext=true" else "cleartext=false"),
            Item("sec_signature_scheme", scheme?.signedV2orV3 == true, scheme?.line() ?: "مش مقيس: مش قادر أقرا ملف الـAPK"),
            Item("sec_keys_sealed", packKeyOk(pk.first, pk.second, pk.third), "deks=${pk.third.size} sealed=${pk.first.sorted()} open=${pk.second.sorted()}"),
            // 2026-12-11 (F11): مفتاح الجهاز اتغيّر ⇒ الحالة القديمة اتحفظت في enc/stale. ده مش «نضيف» ولا «ضياع صامت».
            Item("sec_state", CryptoStore.stale.isEmpty(), "stale=" + CryptoStore.stale.size),
            // 2026-12-11 (F12): قراءة باك فشلت ⇒ المستخدم لازم يشوفها، مش المحتوى يختفى.
            Item("content_reads", com.zadmuslim.content.PackErrors.size() == 0, "failed_reads=" + com.zadmuslim.content.PackErrors.size())
        )
    }

    /** One line per item, for the report. */
    fun line(items: List<Item>): String = items.joinToString(" • ") { it.name + "=" + it.value }
}
