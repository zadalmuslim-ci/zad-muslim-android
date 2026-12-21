/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.IsnadParser
import zadcore.Takhrij
import zadcore.TakhrijDoc
import zadcore.TakhrijHit

/**
 * التخريج فوق الكتب الأحد عشر المشحونة في حزمة المحتوى (٥٢٬١٦٧ حديث).
 *
 * الطريقة: كتاب واحد في الذاكرة في المرة الواحدة. بنحمّل الكتاب، بنبني صفوفه، بنخرّج فيهم، وبنرميهم —
 * فمفيش نسخة تانية من الكوربس في الرام، والذاكرة بحجم أكبر كتاب مش بحجم المكتبة.
 *
 * كل رقم في النتيجة هو `HadithRow.num` زي ما هو في الملف. مفيش رقم بيتحسب ولا بيتقدَّر، ومفيش نتيجة
 * بتتولّد من تشابه ضعيف: الضعيف بيعدّ ويتبلّغ، ومش بيتعرض كأنه تخريج.
 */
object TakhrijIndex {

    class Book(val id: String, val label: String, val varName: String, val file: String)

    /** الكتب الأحد عشر بنفس المتغيرات اللي شاشات الحديث بتقراها، والعدد المقاس من الملفات نفسها. */
    /**
     * 2026-12-11: القايمة كانت ١١ كتابًا بمسارات `data/had_*.js` — وكلهم مش في الشجرة، فكل كتاب بيرجع
     * `null` وبيتعدّ «ناقص». اتشالوا بدل ما يفضلوا إحالات على ملفات مش موجودة.
     *
     * رجوعهم مش تحويل مسار: الكتب موجودة في حزمة المحتوى بمفاتيحها (`bk110` · `ms109` · `tm140` · `daud` ·
     * `nasi` · `maja` · `mwt` · `darm` · `olf` · `khuz` · `admuf`)، لكن ترقيم السجل في نسخة OpenITI مش موحّد
     * (بعض الكتب رقم الحديث في أول القسم وبعضها رقم صفحة). ربط `HadithRow.num` بترقيم OpenITI محتاج إثبات
     * على الكتاب نفسه — قبل كده أي رقم بيتحسب تخمين، والتخريج بيطبع أرقام.
     */
    val BOOKS: List<Book> = listOf(
        Book("bukhari", "صحيح البخاري", "HAD_BUKHARI", "data/had_bukhari.js"),
        Book("muslim", "صحيح مسلم", "HAD_MUSLIM", "data/had_muslim.js"),
        Book("ibnhibban", "صحيح ابن حبان", "HAD_IBNHIBBAN", "data/had_ibnhibban.js"),
        Book("nasai", "سنن النسائي", "HAD_NASAI", "data/had_nasai.js"),
        Book("abudawud", "سنن أبي داود", "HAD_ABUDAWUD", "data/had_abudawud.js"),
        Book("ibnmajah", "سنن ابن ماجه", "HAD_IBNMAJAH", "data/had_ibnmajah.js"),
        Book("tirmidhi", "سنن الترمذي", "HAD_TIRMIDHI", "data/had_tirmidhi.js"),
        // 2026-12-13 (قرار الوكيل: اسم واحد في مكان واحد): الاسم هنا هو الاسم اللي جوه الملف المشحون
        // نفسه (`window.HAD_DARIMI.name`) — «مسند الدارمي»، مش «سنن الدارمي» اللي في الكتالوج.
        // `BookLabelsMatchShippedNamesTest` بيمنع أي انحراف تاني بين الاتنين.
        Book("darimi", "مسند الدارمي", "HAD_DARIMI", "data/had_darimi.js"),
        Book("ibnkhuzaymah", "صحيح ابن خزيمة", "HAD_IBNKHUZAYMAH", "data/had_ibnkhuzaymah.js"),
        Book("malik", "موطأ مالك", "HAD_MALIK", "data/had_malik.js"),
        Book("adabmufrad", "الأدب المفرد", "HAD_ADABMUFRAD", "data/had_adabmufrad.js"),
    )

    /**
     * 2026-12-12 (تدقيق الأيتام): ١٦ كتاب حديث **مشحون في الـAPK وصفر قارئ** — ١٠٢ م.ب محجوزة في الـAPK
     * ومش بتفتح. الأسماء والمتغيرات مقروءة من ترويسة كل ملف نفسه (`window.HAD_X={"name":…}`)، مش مكتوبة بالإيد.
     *
     * **بره محرك التخريج بقصد:** `BOOKS` هو اللي البحث بيلف عليه، ورقم الحديث فيه لازم يكون مُثبت على الكتاب
     * (شوف تعليق BOOKS فوق). دي قايمة **قراءة**: بتظهر في شاشة كتب الحديث وبتفتح بنفس قارئ `HadithScreen`،
     * ومش بتدخل قياس التخريج ولا سرعته.
     */
    val EXTRA: List<Book> = listOf(
        Book("abdurrazzaq", "مصنف عبد الرزاق", "HAD_ABDURRAZZAQ", "data/had_abdurrazzaq.js"),
        Book("abuyala", "مسند أبي يعلى", "HAD_ABUYALA", "data/had_abuyala.js"),
        Book("ahmad", "مسند أحمد", "HAD_AHMAD", "data/had_ahmad.js"),
        Book("bayhaqi", "السنن الكبرى للبيهقي", "HAD_BAYHAQI", "data/had_bayhaqi.js"),
        Book("bazzar", "مسند البزار", "HAD_BAZZAR", "data/had_bazzar.js"),
        Book("daraqutni", "سنن الدارقطني", "HAD_DARAQUTNI", "data/had_daraqutni.js"),
        Book("hakim", "المستدرك على الصحيحين", "HAD_HAKIM", "data/had_hakim.js"),
        Book("humaydi", "مسند الحميدي", "HAD_HUMAYDI", "data/had_humaydi.js"),
        Book("ibnabishaybah", "مصنف ابن أبي شيبة", "HAD_IBNABISHAYBAH", "data/had_ibnabishaybah.js"),
        Book("ibnjarud", "المنتقى لابن الجارود", "HAD_IBNJARUD", "data/had_ibnjarud.js"),
        Book("nasaikubra", "السنن الكبرى للنسائي", "HAD_NASAIKUBRA", "data/had_nasaikubra.js"),
        Book("tabaraniawsat", "المعجم الأوسط للطبراني", "HAD_TABARANIAWSAT", "data/had_tabaraniawsat.js"),
        Book("tabaranikabir", "المعجم الكبير للطبراني", "HAD_TABARANIKABIR", "data/had_tabaranikabir.js"),
        Book("tabaranisaghir", "المعجم الصغير للطبراني", "HAD_TABARANISAGHIR", "data/had_tabaranisaghir.js"),
        Book("tahawi", "شرح معاني الآثار", "HAD_TAHAWI", "data/had_tahawi.js"),
        Book("tayalisi", "مسند الطيالسي", "HAD_TAYALISI", "data/had_tayalisi.js"),
    )

    /** كل الكتب المعروضة في شاشة كتب الحديث: اللي البحث بيقيس عليها + اللي بتتقرا بس. */
    val READABLE: List<Book> = BOOKS + EXTRA

    /** نتيجة بحث واحد: المطابقات، وعدد الكتب اللي اتقرت فعلًا، والأحاديث اللي اتفحصت، والزمن المقيس. */
    class Run(
        val hits: List<TakhrijHit>,
        val weak: Int,
        val scanned: Int,
        val booksRead: Int,
        val booksMissing: Int,
        val millis: Long,
        val reason: String,
    ) {
        val bookCount: Int get() = hits.map { it.book }.distinct().size
        val reliable: Boolean get() = hits.isNotEmpty()
    }

    /**
     * تخريج سؤال في الكتب الأحد عشر.
     *
     * [isCancelled] بيتنادى بين كتاب وكتاب، فسؤال جديد بيلغي القديم بدل ما يكمّل لآخر المكتبة.
     */
    fun search(
        query: String,
        limit: Int = 120,
        isCancelled: () -> Boolean = { false },
        onProgress: (Int, String) -> Unit = { _, _ -> },
    ): Run {
        val t0 = System.currentTimeMillis()
        // سؤال قصير يتقال له «قصير» قبل ما نفتح أي كتاب: مفيش معنى نقرا ١١ كتابًا عشان نقول كلمتين مش كفاية.
        val probe = Takhrij.find(query, emptyList())
        if (probe.reason.startsWith("الجزء المكتوب قصير") || probe.reason == "اكتب حديثًا أو جزءًا منه") {
            return Run(emptyList(), 0, 0, 0, 0, System.currentTimeMillis() - t0, probe.reason)
        }
        val hits = ArrayList<TakhrijHit>(16)
        var weak = 0
        var scanned = 0
        var read = 0
        var missing = 0
        var reason = ""
        for ((i, b) in BOOKS.withIndex()) {
            if (isCancelled()) break
            onProgress(i + 1, b.label)
            val book = Hadiths.load(b.varName, b.file)
            if (book == null) { missing++; continue }
            read++
            val docs = ArrayList<TakhrijDoc>(book.hadiths.size)
            for (r in book.hadiths) {
                val kit = book.kits.getOrNull(r.kit) ?: ""
                val bab = book.babs.getOrNull(r.bab) ?: ""
                docs.add(TakhrijDoc(b.label, kit, bab, r.num, r.text, IsnadParser.matnOf(r.text)))
            }
            val one = Takhrij.find(query, docs, limit)
            scanned += one.scanned
            weak += one.weak
            if (one.reason.startsWith("الجزء المكتوب قصير") || one.reason == "اكتب حديثًا أو جزءًا منه") {
                reason = one.reason
                break
            }
            for (h in one.hits) {
                if (hits.none { it.book == h.book && it.num == h.num }) hits.add(h)
            }
            if (hits.size >= limit) break
        }
        hits.sortByDescending { it.strength }
        if (reason.isEmpty()) {
            reason = when {
                hits.isNotEmpty() -> ""
                weak > 0 -> "مفيش تطابق موثوق (" + weak + " تشابه ضعيف مش كفاية)"
                else -> "مفيش تطابق موثوق"
            }
        }
        return Run(hits, weak, scanned, read, missing, System.currentTimeMillis() - t0, reason)
    }

}
