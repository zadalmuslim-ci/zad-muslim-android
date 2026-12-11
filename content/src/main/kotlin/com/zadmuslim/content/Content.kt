package com.zadmuslim.content

/**
 * The single door to content. Sources are registered in priority order and the first one that has a path serves it,
 * which is the order the old per-screen lookups used: the bundled packs first, then the APK assets, then the imported
 * corpus. Everything else in the app asks this object, so one place decides where a file lives.
 */
object Content {
    private val sources = ArrayList<ByteSource>()

    val isEmpty: Boolean get() = synchronized(sources) { sources.isEmpty() }
    val size: Int get() = synchronized(sources) { sources.size }

    /** Registers a source. Only one corpus source can exist: a second import replaces the first instead of stacking. */
    fun register(s: ByteSource) {
        synchronized(sources) {
            if (s.origin == Origin.CORPUS) sources.removeAll { it.origin == Origin.CORPUS }
            if (sources.none { it === s }) sources.add(s)
        }
    }

    /** Test and re-init seam: after this there is no content source until one is registered again. */
    fun clear() { synchronized(sources) { sources.clear() } }

    fun has(path: String): Boolean = where(path) != null

    /**
     * 2026-12-11: مصدر بيقول «عندي» وقراءته بترجع `null` (فوق سقف الذاكرة، أو ملف تالف) كان بيقفل الطريق على
     * المصادر اللي بعده — فنسخة الكوربس اللي كانت هتشتغل مكانه كانت بتضيع. دلوقتي بنكمّل للمصدر اللي بعده.
     */
    fun bytes(path: String): ByteArray? {
        val snapshot = synchronized(sources) { sources.toList() }
        for (s in snapshot) {
            if (!s.has(path)) continue
            val b = try { s.bytes(path) } catch (t: Throwable) {
                // 2026-12-11: المصدر قال «عندي» والقراءة وقعت — ده مش صمت، ده سبب لازم يتسجل.
                PackErrors.note(path, t)
                null
            } ?: continue
            return b
        }
        return null
    }

    fun text(path: String): String? = bytes(path)?.toString(Charsets.UTF_8)

    fun where(path: String): Origin? {
        val snapshot = synchronized(sources) { sources.toList() }
        for (s in snapshot) if (s.has(path)) return s.origin
        return null
    }

    /** Reachability: is every path served by some source. No decompression, so it is safe to call at start-up. */
    fun count(entries: List<Entry>): Report {
        var ok = 0; var apk = 0; var corpus = 0
        val missing = ArrayList<String>()
        for (e in entries) when (where(e.path)) {
            Origin.APK -> { ok++; apk++ }
            Origin.CORPUS -> { ok++; corpus++ }
            null -> missing.add(e.path)
        }
        return Report(ok, entries.size, missing, emptyList(), apk, corpus)
    }

    /** Full proof: every path read and its sha256 compared with the manifest. Expensive, so it runs on demand. */
    fun verify(entries: List<Entry>): Report {
        var ok = 0; var apk = 0; var corpus = 0
        val missing = ArrayList<String>(); val bad = ArrayList<String>()
        for (e in entries) {
            val b = bytes(e.path)
            if (b == null) { missing.add(e.path); continue }
            if (Manifest.sha256(b) != e.sha) { bad.add(e.path); continue }
            ok++
            if (where(e.path) == Origin.CORPUS) corpus++ else apk++
        }
        return Report(ok, entries.size, missing, bad, apk, corpus)
    }
}
