/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.AskBook

/**
 * الكتالوج اللي نطاق «كتاب معيّن» بيشتغل عليه: الكتب اللي ملفاتها JS صريح في الباك (البداية والنهاية،
 * ٢٠ جزءًا). أجزاء OpenITI المضغوطة في data/oi_lz (ملفات lzma) محتاجة مسار فك الضغط في BookPack قبل ما
 * تدخل، وأول ما تدخل بتتضاف هنا بسطر واحد. أي كتاب مش هنا بيرد عليه المحرك «مش قادر أحسب ده»، مش برقم مخترع.
 */
object AskCatalog {
    @Volatile private var cache: List<AskBook>? = null

    fun all(): List<AskBook> {
        cache?.let { return it }
        val out = ArrayList<AskBook>()
        val vols = 20
        val paths = ArrayList<String>(vols)
        val keys = ArrayList<String>(vols)
        for (i in 1..vols) {
            val n = if (i < 10) "0" + i else "" + i
            paths.add("data/bid/bid" + n + ".js")
            keys.add("bid[" + i + "]")
        }
        out.add(AskBook("البداية والنهاية", paths, keys, "ابن كثير"))
        cache = out
        return out
    }
}
