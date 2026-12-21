package com.zad.search

import java.text.Normalizer
import java.util.Locale

/**
 * بحث واحد للتطبيق: BM25 + قاموس عامية->فصحى + تصحيح إملائي. مفيش موديل، مفيش مكتبة خارجية.
 * الاستخدام:
 *   LexicalSearch.build(titles, lexiconJson)     // مرة واحدة عند فتح الفهرس
 *   LexicalSearch.search("ازاى اصلى الوتر", 10)   // في أي وقت، على أي thread
 * titles: نص العنوان + مرجع الكتاب/الصفحة (مش بيتحفظ هنا، بيرجع في Hit.ref)
 */
object LexicalSearch {

    data class Title(val text: String, val book: String, val page: Int)
    data class Hit(val title: Title, val score: Double, val index: Int)

    private class Doc(val text: String, val tokens: IntArray, val len: Int, val ref: Title)

    private var docs: Array<Doc> = emptyArray()
    private lateinit var postings: Map<Int, IntArray>      // token -> doc ids
    private lateinit var postFreq: Map<Int, IntArray>      // token -> tf (موازي لـ postings)
    private var df: IntArray = IntArray(0)
    private var avgdl = 0.0
    private lateinit var vocab: Set<String>
    private lateinit var neigh: Map<String, List<String>>  // حذف حرف -> كلمات
    private var lex: Map<String, List<String>> = emptyMap()
    private var tokenIds = HashMap<String, Int>()

    private const val K1 = 1.2
    private const val B = 0.75
    private const val EXPAND_W = 1.0
    private const val MAX_DF = 4000

    private val STOP = setOf(
        "من","في","على","الى","إلى","عن","مع","هذا","هذه","ذلك","التي","الذي","ما","لا","ان","انه",
        "كان","قد","ثم","او","و","هو","هي","انا","أنا","انت","أنت","احنا","هم","باب","كتاب","فصل","مساله",
        "حكم","ايه","ايش","ازاي","ليه","يعني","لو","ده","دي","كده","اعمل","افعل","نعمل","هعمل",
        "ابويا","ابي","امي","صاحبي","حرام","حلال","ينفع","جايز","قادر","اللي","اللى","مش","اوي","اوى","عليا"
    )

    // ---------- تطبيع ----------
    fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch in '\u064B'..'\u0652' || ch == '\u0670' || ch == '\u0640' -> {}
                ch == 'إ' || ch == 'أ' || ch == 'آ' -> sb.append('ا')
                ch == 'ى' -> sb.append('ي')
                ch == 'ة' -> sb.append('ه')
                ch == 'ؤ' -> sb.append('و')
                ch == 'ئ' -> sb.append('ي')
                ch == 'ء' -> sb.append(' ')
                Character.isLetterOrDigit(ch) -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    private val PREFIX = Regex("^(وال|بال|كال|فال|لل|ال|و|ف|ب|ك|ل)")
    private val SUFFIX = Regex("(ها|هم|هن|كم|كن|نا|ات|ون|ين|يه|ية)$")
    fun stem(w: String): String = SUFFIX.replace(PREFIX.replace(w, ""), "")

    private fun tokens(s: String): List<String> =
        norm(s).split(' ').filter { it.length > 1 && it !in STOP }.map { stem(it) }

    // ---------- بناء الفهرس ----------
    fun build(titles: List<Title>, lexiconJson: String) {
        lex = parseLexicon(lexiconJson)
        val idOf = HashMap<String, Int>()
        val docToks = ArrayList<IntArray>(titles.size)
        val docLens = ArrayList<Int>(titles.size)
        val dfCount = ArrayList<Int>()
        var total = 0
        for (t in titles) {
            val all = tokens(t.text).map { tok ->
                val id = idOf.getOrPut(tok) { idOf.size }
                if (id >= dfCount.size) dfCount.add(0)
                id
            }.toIntArray()
            docToks.add(all); docLens.add(all.size); total += all.size
            for (id in all.distinct()) dfCount[id]++
        }
        docs = Array(titles.size) { Doc(titles[it].text, docToks[it], docLens[it], titles[it]) }
        df = dfCount.toIntArray()
        avgdl = if (titles.isEmpty()) 1.0 else total.toDouble() / titles.size
        tokenIds = idOf
        vocab = idOf.keys
        // postings
        val p = HashMap<Int, ArrayList<Int>>(); val f = HashMap<Int, ArrayList<Int>>()
        for ((d, doc) in docs.withIndex()) {
            val tf = HashMap<Int, Int>()
            for (id in doc.tokens) tf[id] = (tf[id] ?: 0) + 1
            for ((id, c) in tf) { p.getOrPut(id) { ArrayList() }.add(d); f.getOrPut(id) { ArrayList() }.add(c) }
        }
        postings = p.mapValues { it.value.toIntArray() }
        postFreq = f.mapValues { it.value.toIntArray() }
        // تصحيح إملائي
        val n = HashMap<String, MutableList<String>>()
        for (w in vocab) {
            if (w.length in 3..12) for (i in w.indices) {
                val k = w.substring(0, i) + w.substring(i + 1)
                n.getOrPut(k) { ArrayList() }.add(w)
            }
        }
        neigh = n
    }

    private fun parseLexicon(json: String): Map<String, List<String>> {
        // JSON بسيط: {"كلمة":["مرادف","مرادف"], ...} — بدون مكتبة خارجية
        val out = HashMap<String, List<String>>()
        var i = 0
        fun skipWs() { while (i < json.length && json[i].isWhitespace()) i++ }
        fun readString(): String {
            val sb = StringBuilder()
            i++ // "
            while (i < json.length && json[i] != '"') {
                if (json[i] == '\\' && i + 1 < json.length) {
                    i++
                    val e = json[i]
                    if (e == 'n') sb.append('\n')
                    else if (e == 't') sb.append('\t')
                    else if (e == 'u') {
                        sb.append(json.substring(i + 1, i + 5).toInt(16).toChar())
                        i += 4
                    } else sb.append(e)
                } else sb.append(json[i])
                i++
            }
            i++ // "
            return sb.toString()
        }
        skipWs(); if (i < json.length && json[i] == '{') i++
        while (i < json.length) {
            skipWs(); if (i >= json.length || json[i] == '}') break
            if (json[i] == ',') { i++; continue }
            val k = readString(); skipWs(); i++ // :
            skipWs(); val vals = ArrayList<String>()
            if (i < json.length && json[i] == '[') {
                i++
                while (i < json.length && json[i] != ']') {
                    skipWs()
                    if (json[i] == '"') vals.add(readString()) else i++
                    skipWs(); if (i < json.length && json[i] == ',') i++
                }
                i++
            }
            out[k] = vals
            out[norm(k)] = vals
        }
        return out
    }

    private fun fix(t: String): String {
        if (t in vocab) return t
        val cand = HashSet<String>()
        for (k in delKeys(t)) neigh[k]?.let { cand.addAll(it) }
        var best: String? = null; var bestDf = -1
        for (c in cand) if (c.length == t.length && c.length >= 3) {
            val d = df.getOrElse(tokenIds[c] ?: -1) { 0 }
            if (d > bestDf) { bestDf = d; best = c }
        }
        return best ?: t
    }

    private fun delKeys(w: String): List<String> {
        val out = ArrayList<String>(w.length + 1)
        out.add(w)
        for (i in w.indices) out.add(w.substring(0, i) + w.substring(i + 1))
        return out
    }

    private fun terms(q: String): List<Pair<Int, Double>> {
        val out = ArrayList<Pair<Int, Double>>()
        for (raw in norm(q).split(' ')) {
            if (raw.length < 2 || raw in STOP) continue
            val st = fix(stem(raw))
            tokenIds[st]?.let { out.add(it to 1.0) }
            for (key in listOf(raw, stem(raw), st)) {
                val syn = lex[key] ?: continue
                for (m in syn) for (mt in tokens(m)) tokenIds[mt]?.let { out.add(it to EXPAND_W) }
            }
        }
        return out
    }

    fun search(query: String, limit: Int = 10): List<Hit> {
        val n = docs.size
        if (n == 0) return emptyList()
        val scores = HashMap<Int, Double>()
        for ((tid, w) in terms(query)) {
            val d = df.getOrElse(tid) { 0 }
            if (d == 0 || d > MAX_DF) continue
            val idf = Math.log(1.0 + (n - d + 0.5) / (d + 0.5))
            val docsFor = postings[tid] ?: continue
            // 2026-12-20: صفر tf لو المفتاح مش موجود — مفيش NPE في وش المستخدم أثناء الكتابة
            val tfs = postFreq[tid] ?: IntArray(docsFor.size)
            for (k in docsFor.indices) {
                val doc = docsFor[k]; val tf = tfs[k]
                val dl = docs[doc].len
                val denom = tf + K1 * (1 - B + B * dl / avgdl)
                scores[doc] = (scores[doc] ?: 0.0) + w * idf * tf * (K1 + 1) / denom
            }
        }
        val ranked = scores.entries.sortedWith(
            compareByDescending<Map.Entry<Int, Double>> { it.value }
                .thenBy { docs[it.key].len }
                .thenBy { it.key }
        )
        return ranked.take(limit).map { Hit(docs[it.key].ref, it.value, it.key) }
    }
}
