/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import java.io.File

/**
 * سجل المهام اللي اتبدت ومخلصتش (2026-12-10).
 *
 * المشكلة: الشغل الطويل في التطبيق (تحميل المحتوى · فك الباكات · بناء الفهرس · الفحص الشامل) بيبدأ
 * وبيكمّل في خيط. لو العملية اتقتلت في النص (نظام قتل التطبيق · المستخدم عمله swipe · OOM)،
 * مفيش أي أثر بيقول إن الخطوة دي ما خلصتش — الإقلاع اللي بعده بيبدأ من الصفر ويحسب نفسه تمام،
 * والمستخدم يشوف «تمام» على شغل نصّه ضايع.
 *
 * الحل: كل مهمة بتتكتب **قبل** ما تبدأ، وبتتقفل **بعد** ما تخلص. المهمة اللي بتبدأ ومتقفلش
 * بتبان في المسح الدوري عند الإقلاع كـ«مهجورة» (بدأت في عملية سابقة ومخلصتش)، وبتتقفل بسجل فاشل
 * عشان ما تتكررش كل إقلاع، وبتتعرض في «فحص شامل».
 *
 * كل رقم هنا من عدّاد على ملف حقيقي — مفيش رقم بيتخمّن.
 */
object OpLedger {
    private const val FILE = "ops.tsv"
    private const val MAX_LINES = 400

    /** نتيجة المسح: مفتوحة في العملية دي · مهجورة من عملية سابقة · كل ما اتبدأ. */
    class Sweep(val open: Int, val abandoned: List<String>, val begun: Int, val ms: Long)

    @Volatile var lastSweep: Sweep? = null
    /** لحظة بداية العملية — كل بداية قبلها يبقى صاحبها عملية ماتت. */
    private val processStart = System.currentTimeMillis()

    private fun f(ctx: Context): File = File(ctx.filesDir, FILE)

    private fun line(kind: String, id: Long, name: String, ms: Long): String =
        kind + "\t" + id + "\t" + name.replace('\t', ' ').take(60) + "\t" + ms

    /** بداية مهمة. بترجّع المعرّف اللي بيتقفل بيه. الكتابة على القرص قبل الشغل، مش بعده. */
    fun begin(ctx: Context, name: String): Long {
        val id = System.nanoTime()
        if (!Guard.safe("ops-begin", false) { append(ctx, line("B", id, name, System.currentTimeMillis())) }) WriteFaults.fail("op-ledger")
        return id
    }

    /** نهاية مهمة. ok=false معناها فشلت مش إنها ما اتنفذتش. */
    fun end(ctx: Context, id: Long, ok: Boolean) {
        if (!Guard.safe("ops-end", false) { append(ctx, line("E", id, if (ok) "1" else "0", System.currentTimeMillis())) }) WriteFaults.fail("op-ledger")
    }

    /** بيلف شغل طويل: بيبدأ قبل وبيقفل بعد، ولو رمى بيقفل بفشل. */
    fun <T> tracked(ctx: Context, name: String, f: () -> T): T {
        val id = begin(ctx, name)
        var ok = false
        try {
            val r = f()
            ok = true
            return r
        } finally {
            end(ctx, id, ok)
        }
    }

    // قراءة-تعديل-كتابة على ملف واحد: خيط الإقلاع وخيط التحميل بيكتبوا في نفس اللحظة،
    // فآخر كاتب كان بيمسح سطور التاني (٨٠٪ من السطور ضاعت في محاكاة خيطين × ٥٠).
    @Synchronized
    private fun append(ctx: Context, l: String): Boolean {
        val file = f(ctx)
        val old = Guard.safe("ops-read", emptyList<String>()) {
            if (file.isFile) SafeRead.text(file).lines().filter { it.isNotBlank() } else emptyList()
        }
        val keep = if (old.size >= MAX_LINES) old.takeLast(MAX_LINES - 1) else old
        // 2026-12-13: سطر السجل بيتبلع لو الكتابة فشلت — والعملية تبقى بلا أثر.
        if (Guard.safe("ops-write", false) { AtomicIo.writeText(file, (keep + l).joinToString("\n") + "\n"); true }) return true
        WriteFaults.fail("op-ledger")
        return false
    }

    /** (معرّف → (الاسم، وقت البداية)) لكل بداية لسه مفتوحة، من الملف. */
    private fun openMap(ctx: Context): LinkedHashMap<Long, Pair<String, Long>> {
        val out = LinkedHashMap<Long, Pair<String, Long>>()
        val file = f(ctx)
        if (!file.isFile) return out
        for (l in SafeRead.text(file).lines()) {
            val p = l.split("\t")
            if (p.size < 4) continue
            val id = p[1].toLongOrNull() ?: continue
            val ms = p[3].toLongOrNull() ?: continue
            if (p[0] == "B") out[id] = p[2] to ms else out.remove(id)
        }
        return out
    }

    /**
     * المسح الدوري: بيقرا السجل، بيعتبر كل بداية قبل بداية العملية دي **مهجورة** (صاحبها مات في النص)،
     * بيقفلها بسجل فاشل عشان ما تتكررش، وبيرجّع الأرقام. بيتنادى مرة عند الإقلاع.
     */
    fun sweep(ctx: Context): Sweep {
        val t0 = System.nanoTime()
        val begun = Guard.safe("ops-count", 0) {
            val file = f(ctx)
            if (file.isFile) SafeRead.text(file).lines().count { it.startsWith("B\t") } else 0
        }
        val open = openMap(ctx)
        val abandoned = ArrayList<String>()
        for ((id, v) in open) {
            if (v.second < processStart) {
                abandoned.add(v.first)
                Guard.safe("ops-close", Unit) { append(ctx, line("E", id, "0", System.currentTimeMillis())) }
                ErrLog.log("OPS", "abandoned task from a previous process: " + v.first)
            }
        }
        val stillOpen = open.count { it.value.second >= processStart }
        val s = Sweep(stillOpen, abandoned, begun, (System.nanoTime() - t0) / 1_000_000)
        lastSweep = s
        return s
    }

    /** سطر الإعدادات. `null` = مفيش مسح اتسجل بعد (غير مقيس، مش صفر). */
    fun line(): String? {
        val s = lastSweep ?: return null
        val sb = StringBuilder()
        sb.append("المهام: بدأت ").append(s.begun).append(" · مفتوحة دلوقتي ").append(s.open)
            .append(" · مهجورة ").append(s.abandoned.size).append(" · المسح ").append(s.ms).append(" مللي ثانية")
        if (s.abandoned.isNotEmpty()) sb.append("\nمهام ما خلصتش: ").append(s.abandoned.take(4).joinToString("، "))
        return sb.toString()
    }
}
