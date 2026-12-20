/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import com.zad.search.LexicalSearch

/**
 * الطبقة اللفظية فوق البحث القديم — من غير ما تلمس البحث القديم.
 *
 * العقد (قرار main 2026-12-20): البحث الحالي يفضل شغال زي ما هو، واللفظي طبقة فوقه:
 * لو رجّع نتايج تتعرض، ولو رجّع صفر يرجع البحث القديم زي ما كان.
 *
 * **الفهرس بيتبني مرة واحدة** ([ensure] محروسة بـ[synchronized] وبـ[built])، والقايمة اللي بيتغذى عليها
 * من الشجرة نفسها: أسماء كتب المكتبة (`OiLib.searchNames` — الاسم وبدائله) + عناوين الشاشات
 * (`ZadIndex.titleRoutes`). مفيش قايمة موازية مكتوبة بإيد، ومفيش نص ديني بيتغيّر.
 */
object LexicalLayer {

    @Volatile private var built = false
    @Volatile private var fault: String? = null

    /** عدد مرات البناء فعلًا — التست بيقيس بيه إن الفهرس بيتبني مرة واحدة مش مع كل ضغطة. */
    @Volatile var buildCount: Int = 0
        private set

    @Volatile var titlesCount: Int = 0
        private set

    /** سبب فشل آخر بناء، أو `null`. الشاشة بتقوله بدل ما تسكت. */
    fun faultReason(): String? = fault

    /** أسماء المصادر المتاحة للفهرس — من الشجرة، ومتاحة للتست بلا أندرويد. */
    fun titles(lib: OiLib?, screens: List<Pair<String, String>>): List<LexicalSearch.Title> {
        val out = ArrayList<LexicalSearch.Title>()
        if (lib != null) for ((name, b) in lib.searchNames()) out.add(LexicalSearch.Title(name, b.key, 0))
        for ((id, title) in screens) if (title.isNotBlank()) out.add(LexicalSearch.Title(title, id, 0))
        return out
    }

    /** يبني الفهرس مرة واحدة بس. بيرجّع `true` لو الفهرس جاهز بعد النداء. */
    fun ensure(ctx: Context?): Boolean {
        if (built) return true
        synchronized(this) {
            if (built) return true
            // من الـassets مباشرة (AssetIo بيتعامل مع .xz والخام): مفيش نسخة في DataStore،
            // ومفيش قراءة تانية مع كل ضغطة — القاموس بيتقرا مرة واحدة هنا وخلاص.
            val lex = ctx?.let {
                runCatching {
                    AssetIo.openOrNull(it, LEXICON)?.use { s2 -> String(s2.readBytes(), Charsets.UTF_8) }
                }.getOrNull()
            }
            if (lex.isNullOrBlank()) {
                // الفهرس مش موجود: الطبقة بتتعطّل بهدوء والبحث القديم بيفضل شغال — مش «مفيش نتايج».
                fault = "قاموس البحث مش مقروء (" + LEXICON + ")"
                return false
            }
            val lib = runCatching { Oi.load(Assets.oi) }.getOrNull()
            val all = titles(lib, ZadIndex.titleRoutes())
            if (all.isEmpty()) {
                fault = "مفيش عناوين تتفهرس"
                return false
            }
            runCatching { LexicalSearch.build(all, lex) }.onFailure {
                fault = "بناء الفهرس فشل: " + (it.message ?: it.javaClass.simpleName)
                ErrLog.log("LEXICAL", "build failed: " + (it.message ?: it.javaClass.simpleName))
                return false
            }
            titlesCount = all.size
            buildCount++
            built = true
            fault = null
            return true
        }
    }

    /** نتايج الطبقة اللفظية، أو قايمة فاضية لو مش جاهزة/مفيش مطابقة. */
    fun search(q: String, limit: Int = 8): List<LexicalSearch.Hit> {
        if (!built || q.trim().length < 2) return emptyList()
        return runCatching { LexicalSearch.search(q, limit) }.onFailure {
            ErrLog.log("LEXICAL", "search failed: " + (it.message ?: it.javaClass.simpleName))
        }.getOrDefault(emptyList())
    }

    /** للاختبارات: يرجّع الطبقة لحالتها الأولى. */
    fun resetForTest() {
        synchronized(this) { built = false; fault = null; buildCount = 0; titlesCount = 0 }
    }

    const val LEXICON = "lexicon_ar_msa.json"
}
