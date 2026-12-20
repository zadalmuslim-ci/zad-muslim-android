/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import com.zadmuslim.content.Content
import com.zadmuslim.content.Entry
import com.zadmuslim.content.Origin
import com.zadmuslim.content.Report

/**
 * The one number that says the content is really there: how many of the 2814 content files the app can actually read.
 * The list is a derived asset (content_manifest.txt: "<sha256> <path>", generated from the corrected reference tree),
 * so the count is never hand-written. `count` checks reachability without decompressing; `verify` reads every file and
 * compares its sha256, which is the expensive proof and runs on demand from the self-check screen.
 */
object ContentCheck {
    class Result(val ok: Int, val total: Int, val missing: List<String>, val bad: List<String>, val inApk: Int, val inCorpus: Int)

    fun manifest(ctx: Context): List<Pair<String, String>> = Guard.safe("content_manifest", emptyList()) {
        val t = ctx.assets.open("content_manifest.txt").use { SafeRead.bytesOrNull(it, SafeRead.MAX_MANIFEST)?.toString(Charsets.UTF_8) } ?: return@safe emptyList()
        t.lineSequence().filter { it.length > 66 }.map { it.substring(0, 64) to it.substring(65) }.toList()
    }

    /** Where the path can be read from: "apk" (bundled assets/packs) or "corpus" (the imported file), or null. */
    fun where(ctx: Context, path: String): String? {
        ensure(ctx)
        return when (Content.where(path)) { Origin.APK -> "apk"; Origin.CORPUS -> "corpus"; null -> null }
    }

    /** Every lookup in this file goes through the one content door; the sources are installed on first use. */
    private fun ensure(ctx: Context) = ContentSources.install(ctx)

    private fun toResult(r: Report) = Result(r.ok, r.total, r.missing, r.bad, r.inApk, r.inCorpus)

    /** Reachability count (no decompression). */
    fun count(ctx: Context): Result {
        ensure(ctx)
        return toResult(Content.count(manifest(ctx).map { Entry(it.first, it.second) }))
    }

    /** Full proof: every file read and sha256-compared. Slow (decompresses the corpus); call it from the self-check. */
    fun verify(ctx: Context): Result {
        ensure(ctx)
        return toResult(Content.verify(manifest(ctx).map { Entry(it.first, it.second) }))
    }

    internal fun bytesForTest(ctx: Context, path: String): ByteArray? { ensure(ctx); return Content.bytes(path) }

    fun line(r: Result) = "المحتوى: ${r.ok} من ${r.total} مقروء (${r.inApk} داخل التطبيق · ${r.inCorpus} من ملف الكوربس)" +
        if (r.missing.isEmpty() && r.bad.isEmpty()) "" else " • ناقص ${r.missing.size} • ملفات غير سليمة ${r.bad.size}"
}
