/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.AskBook

/**
 * الكتالوج اللي نطاق «كتاب معيّن» بيشتغل عليه: الكتب اللي أجزاؤها مشحونة فعلاً في الأصول.
 *
 * 2026-12-12: كان بيشاور على `data/bid/bidNN.js` (٢٠ جزءًا) — ملفات اتشالت من الأصول في 4713371،
 * فالمسار ده كان بيقرا صفر جزء و`sectionsOf` بيرجّع فاضي. النسخة المشحونة المعتمدة هي `bidayan`
 * (٢١ جزءًا في `vol/data/oi_lz/` · ١١٬٧٩٨٬٤١٤ حرفًا)، ومفاتيحها `DB.oi["bidayanN"]` — نفس الشكل اللي
 * `zadcore.QAsk` بيقراه. أي كتاب جديد بيتضاف هنا بسطر، بشرط إن مساره في `Integrity` ومقروء بـ`BookPack`.
 */
object AskCatalog {
    @Volatile private var cache: List<AskBook>? = null

    fun all(): List<AskBook> {
        cache?.let { return it }
        val out = ArrayList<AskBook>()
        val vols = 21
        val paths = ArrayList<String>(vols)
        val keys = ArrayList<String>(vols)
        for (i in 1..vols) {
            val n = if (i < 10) "0" + i else "" + i
            paths.add("data/oi_lz/bidayan" + n + ".lzma")
            keys.add("bidayan" + i)
        }
        out.add(AskBook("البداية والنهاية", paths, keys, "ابن كثير"))
        cache = out
        return out
    }
}
