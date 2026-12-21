/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import java.io.File

/**
 * طبقة الإصلاح الذاتي مدمجة في دورة حياة التطبيق (2026-12-10).
 *
 * قبل كده كانت الحتت متفرقة: `CrashGuard` بيسجّل العطل وبس، و`ScreenBarrier` بيحمي الـprobe،
 * و`DataStore` بيصلّح ملفات المحتوى. اللي مكانش موجود تلاتة:
 *  ١. مكان واحد يعرف نتيجة كل خطوة إصلاح — عشان الشاشة تعرض أرقام مقيسة بدل «تمام».
 *  ٢. العطل اللي بيقفل العملية كان بيتنسى: الإقلاع اللي بعده مكانش يعرف إن فيه عطل حصل،
 *     فالشاشة اللي وقعت كانت بتتفتح تاني وتوقع تاني. بقى فيه أثر على القرص.
 *  ٣. الشاشة الواقعة مكانت بتتعزل — بقت بتتعزل، والمستخدم بيفكّ العزل بنفسه.
 *
 * التنفيذ: [install] مرة واحدة في `onCreate` (معالج واحد + أثر)، [boot] أول `loadAll`
 * (بيقرا الأثر ويعزل)، و[step] بيلف خطوات الإصلاح الموجودة ويعدّها. كل رقم هنا من عدّاد.
 */
object SelfHeal {
    /** نتيجة الإقلاع. كل حقل مقيس من تشغيل حقيقي، ومفيش رقم مكتوب بالإيد. */
    class Report(
        val steps: Int,
        val repaired: Int,
        val failed: Int,
        val ms: Long,
        val crashSeen: String?,
        val quarantined: List<String>,
        val screenFalls: Int,
    )

    private const val MARKER = "crash.marker"
    private const val POISON = "poison.txt"
    private const val MAX_POISON = 24

    /** آخر إقلاع. `null` قبل أول `boot` — «غير مقيس» مش صفر. */
    @Volatile var last: Report? = null
    @Volatile private var installed = false
    @Volatile private var booted = false
    @Volatile private var dirRef: File? = null
    @Volatile private var stepCount = 0
    @Volatile private var stepFailed = 0

    private fun dir(ctx: Context): File = File(ctx.filesDir, "heal").also { it.mkdirs() }

    /**
     * معالج واحد للاستثناءات غير الملتقطة. بيبني على `CrashGuard` الموجود (اللي بيسجّل) وبيزيد عليه
     * أثر على القرص + رقم الشاشة اللي كانت مفتوحة. التسليم للمعالج اللي قبله مقصود: إحنا بنصلّح
     * الإقلاع اللي بعد العطل، ومش بنحاول نكمل في عملية حالتها مش معروفة.
     */
    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val d = dir(ctx)
        dirRef = d
        val base = CrashGuard.install()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val screen = Guard.safe("heal-screen", null as String?) { Nav.target }
            val line = (t.name) + " " + e.javaClass.simpleName + ": " + (e.message ?: "").take(160) +
                (if (screen != null) " @screen=" + screen else "")
            CrashGuard.lastCrash = line
            Guard.safe("heal-marker", Unit) {
                val m = File(d, MARKER)
                AtomicIo.writeText(m, line + "\n" + (screen ?: "") + "\n" + System.currentTimeMillis())
                // الكتابة بتتحقق بعدها: ماركر مش مكتوب = الإقلاع الجاي مش هيعرف إن فيه عطل حصل.
                if (!m.isFile) ErrLog.log("HEAL", "crash marker write did not land")
            }
            base.uncaughtException(t, e)
        }
    }

    /**
     * أول الإقلاع: بيقرا أثر العطل، بيعزل الشاشة اللي وقعت، وبيرجّع تقرير. مرة واحدة لكل عملية.
     * مش بيعيد أي خطوة إصلاح تانية — دي بتتنفّذ في `loadAll` وبتتعدّ من [step].
     */
    fun boot(ctx: Context): Report {
        val prev = last
        if (booted && prev != null) return prev
        booted = true
        return pass(ctx)
    }

    /**
     * مسحة إصلاح جديدة كاملة — **مش** بتقرا التقرير المخزّن.
     * «التعزيز الأقصى» بيناديها: ضغطة المستخدم لازم تفحص فعلًا كل مرة، مش تعرض نتيجة قديمة وتقول «خلص».
     */
    fun rescan(ctx: Context): Report {
        booted = true
        return pass(ctx)
    }

    private fun pass(ctx: Context): Report {
        val t0 = System.nanoTime()
        val d = dir(ctx)
        dirRef = d
        var repaired = 0
        var failed = 0
        // 2026-12-11 (V125): الخطوة بتتحسب لما يبقى فيه ماركر أو تغيير فعلي على القرص. قبل كده كان العدد
        // بيبدأ بـ1 حتى لو مفيش ماركر ولا حاجة اتعملت، فالسطر يقول «خطوة إقلاع» على إقلاع نظيف.
        var steps = 0
        val m = File(d, MARKER)
        var crash: String? = null
        if (m.isFile) {
            steps++
            var screen: String? = null
            var readOk = false
            crash = Guard.safe("heal-read", null as String?) {
                val parts = SafeRead.text(m).split("\n")
                screen = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
                readOk = true
                parts.getOrNull(0)?.takeIf { it.isNotBlank() }
            }
            steps++
            val gone = Guard.safe("heal-marker-del", false) { m.delete() }
            if (gone) repaired++ else failed++
            // 2026-12-12: ماركر موجود وما اتقراش = خطوة فاشلة. قبل كده كانت خطوة بتتعدّ ومفيش لها نتيجة،
            // فالتقرير ينقصه فشل حقيقي.
            if (!readOk) failed++
            // 2026-12-11 (V118): العدّاد بيتقاس بالأثر مش بالنية. قبل كده `crash != null` كان كفاية يعدّه «إصلاح»
            // حتى لو كتابة العزل فشلت (مجلد مقفول · قرص ممتلئ)، فيقول للمستخدم رقم إصلاح مش موجود.
            // دلوقتي العزل بيتكتب وبعدها بيتقرا من القرص؛ لو الشاشة مش في القائمة دي، دي خطوة فاشلة مش إصلاح.
            val sc = screen
            if (sc != null) {
                steps++
                // poisonNow بتتحقق بنفسها بالقراءة بعد الكتابة وبترجّع النتيجة.
                if (poisonNow(d, sc)) { repaired++; ErrLog.log("HEAL", "screen quarantined after crash: " + sc) }
                else failed++
            }
        }
        val poisoned = poisonedNow(d)
        val rep = Report(
            steps = steps,
            repaired = repaired,
            failed = failed,
            ms = (System.nanoTime() - t0) / 1_000_000,
            crashSeen = crash,
            quarantined = poisoned,
            screenFalls = ScreenGuard.bodiesProtected,
        )
        last = rep
        if (crash != null) ErrLog.log("HEAL", "boot after crash: " + crash)
        return rep
    }

    /**
     * بيلف خطوة إصلاح موجودة: بيعدّها، ولو رمت بيسجّلها ويرجّع البديل بدل ما توقف التحميل كله.
     * نفس عقد `Guard.safe` بالظبط، وزيادة إن النتيجة بتتحسب في تقرير الإصلاح.
     */
    fun <T> step(name: String, fallback: T, f: () -> T): T {
        stepCount++
        return try {
            f()
        } catch (e: Throwable) {
            stepFailed++
            ErrLog.log("HEAL", name + " " + e.javaClass.simpleName + ": " + (e.message ?: "").take(160))
            fallback
        }
    }

    /** (الخطوات، الفاشلة) — بيقراها التقرير، ومفيش رقم بيتخمّن. */
    fun stepStats(): Pair<Int, Int> = stepCount to stepFailed

    private fun poisonedNow(d: File): List<String> {
        val f = File(d, POISON)
        if (!f.isFile) return emptyList()
        return Guard.safe("poison-read", emptyList<String>()) {
            SafeRead.text(f).lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
    }

    /** بيكتب العزل ويقراه تاني. `true` = الشاشة بقت معزولة فعلًا على القرص. */
    private fun poisonNow(d: File, id: String): Boolean {
        val wrote = Guard.safe("poison-write", false) {
            val all = (poisonedNow(d) + id).distinct().takeLast(MAX_POISON)
            AtomicIo.writeText(File(d, POISON), all.joinToString("\n") + "\n")
            true
        }
        return wrote && id in poisonedNow(d)
    }

    /** يعزل شاشة بره العطل (للتستات ولأي مسار تاني بيكتشف عطل متكرر). `true` = العزل اتكتب واتقرا. */
    fun poison(id: String): Boolean {
        val d = dirRef ?: return false
        return poisonNow(d, id)
    }

    /** true لو الشاشة معزولة: متترسمش، تتعرض شاشة بديلة فيها زرار فك العزل. */
    fun isPoisoned(id: String): Boolean {
        // 2026-12-12: قبل ما المجلد يتحدد، الرجوع لتقرير آخر إقلاع. الاتجاه الآمن: شاشة معزولة تفضل
        // معزولة، مش تتفتح على عمى.
        val d = dirRef ?: return last?.quarantined?.contains(id) == true
        return id in poisonedNow(d)
    }

    /**
     * فك عزل شاشة — بقرار المستخدم. `true` = العزل اتفكّ فعلًا: الكتابة اتحققت بالقراءة بعدها.
     * قبل 2026-12-12 كانت ترجّع Unit، فالمنادي مكانش يقدر يعرف إن الكتابة فشلت والشاشة فضلت معزولة.
     */
    fun clearPoison(id: String): Boolean {
        val d = dirRef ?: return false
        val wrote = Guard.safe("poison-clear", false) {
            val all = poisonedNow(d).filter { it != id }
            AtomicIo.writeText(File(d, POISON), if (all.isEmpty()) "" else all.joinToString("\n") + "\n")
            true
        }
        if (!wrote) return false
        return id !in poisonedNow(d)
    }

    /** سطر واحد للإعدادات: أرقام مقيسة من الإقلاع ده. `null` = مفيش إقلاع اتسجل بعد. */
    fun line(): String? {
        val r = last ?: return null
        val sb = StringBuilder()
        sb.append("الإصلاح الذاتي: ").append(r.steps).append(" خطوة إقلاع • ")
            .append(r.repaired).append(" إصلاح • ").append(r.failed).append(" فشل • ")
            .append(r.ms).append(" مللي ثانية")
        val st = stepStats()
        if (st.first > 0) sb.append(" • خطوات التشغيل: ").append(st.first - st.second).append('/').append(st.first)
        sb.append(" • شاشات معزولة: ").append(r.quarantined.size)
        if (r.screenFalls > 0) sb.append(" • شاشات وقعت: ").append(r.screenFalls)
        r.crashSeen?.let { sb.append("\nآخر عطل قبل الإقلاع: ").append(it.take(120)) }
        if (r.quarantined.isNotEmpty()) sb.append("\nمعزولة: ").append(r.quarantined.joinToString("، "))
        return sb.toString()
    }
}
