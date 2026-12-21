package com.zad.mawarith

/**
 * الطبقات الأربع لكل حكم: آية برقمها · حديث بكتابه ورقمه · مادة القانون · موقف الحنفية.
 * هذه هي المادة التي تعرضها الشاشة تحت كل نصيب.
 */
class Layer(
    val kind: SrcKind, val title: String, val text: String,
    val verified: Verified, val url: String,
    /** «من نصه المنشور» أو «منقول عن ناقل يذكر تخريجه» — يظهر للمستخدم كما هو. */
    val via: String
)

object Layers {

    /** طبقات حكم واحد. */
    fun forShare(s: Share): List<Layer> {
        val out = ArrayList<Layer>()
        val ayah = s.refs.mapNotNull { Sources.get(it) }.filter { it.kind == SrcKind.AYAH }
        val hadith = s.refs.mapNotNull { Sources.get(it) }.filter { it.kind == SrcKind.HADITH }
        val article = s.refs.mapNotNull { Sources.get(it) }.filter { it.kind == SrcKind.ARTICLE }
        val hanafi = s.refs.mapNotNull { Sources.get(it) }.filter { it.kind == SrcKind.HANAFI }

        if (ayah.isNotEmpty()) ayah.forEach { out.add(Layer(it.kind, it.title, it.text, it.verified, it.url, Sources.via(it))) }
        else out.add(Layer(SrcKind.AYAH, "لا آية خاصة بهذا الحكم",
            "هذا الحكم مبني على السنة أو على القانون لا على نص قرآني خاص به.", Verified.PRIMARY, "", "لا نص خاص"))

        if (hadith.isNotEmpty()) hadith.forEach { out.add(Layer(it.kind, it.title, it.text, it.verified, it.url, Sources.via(it))) }
        else out.add(Layer(SrcKind.HADITH, "لا حديث خاص بهذا الحكم",
            "الحكم مبني على نص القانون وعلى ما قرره الفقهاء في هذا الموضع.", Verified.PRIMARY, "", "لا نص خاص"))

        article.forEach { out.add(Layer(it.kind, it.title, it.text, it.verified, it.url, Sources.via(it))) }

        if (hanafi.isNotEmpty()) hanafi.forEach { out.add(Layer(it.kind, it.title, it.text, it.verified, it.url, Sources.via(it))) }
        else {
            val s2 = Sources.get(Sources.S_FURUD)
            if (s2 != null) out.add(Layer(s2.kind, s2.title, s2.text, s2.verified, s2.url, Sources.via(s2)))
        }
        return out
    }

    /** طبقات الحالة كلها (اتحاد مصادر كل الأحكام) — للعرض في صفحة تفاصيل المسألة. */
    fun forOutcome(o: Outcome): List<Layer> {
        val seen = HashSet<String>()
        val out = ArrayList<Layer>()
        for (s in o.shares) {
            for (l in forShare(s)) {
                val key = l.kind.name + "|" + l.title
                if (seen.add(key)) out.add(l)
            }
        }
        for (d in o.divergences) {
            for (code in d.refs) {
                val src = Sources.get(code) ?: continue
                val key = src.kind.name + "|" + src.title
                if (seen.add(key)) out.add(Layer(src.kind, src.title, src.text, src.verified, src.url, Sources.via(src)))
            }
        }
        return out
    }
}
