/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/** Where a book's volume file lives. A "group" book (the folk epics) keeps one key per part
 *  ("oir_antara|سيرة عنترة") and its own files ("oir_antara01.lzma" + "oir_antara_idx.lzma"), so resolving the
 *  book's own key finds nothing. Top-level so the resolver can be proven by a plain unit test. */
object OiPaths {
    /** The part's own key: "oir_antara|سيرة عنترة" -> "oir_antara". A plain book keeps its own key. */
    fun partKey(book: OiBook, volId: Int): String =
        book.parts.getOrNull(volId - 1)?.substringBefore("|")?.trim()?.takeIf { it.isNotEmpty() } ?: book.key

    /** The part's display label from oi_books.json ("سيرة عنترة"), empty for a plain book. */
    fun partLabel(book: OiBook, volId: Int): String =
        book.parts.getOrNull(volId - 1)?.substringAfter("|", "")?.trim().orEmpty()

    /** The pack entry this volume is read from. A group book has ONE file per part, always numbered 01
     *  (oir_antara01, oir_baybars01, …): the part's own number, not the part's position in the group. */
    fun volumePath(book: OiBook, volId: Int): String =
        if (book.parts.isNotEmpty()) "data/oi_lz/${partKey(book, volId)}01.lzma"
        else "data/oi_lz/${book.key}${if (volId < 10) "0" else ""}$volId.lzma"

    /** The key the volume file stores its sections under: DB.oi["<partkey><volId>"] (unpadded id). */
    fun dbKey(book: OiBook, volId: Int): String =
        if (book.parts.isNotEmpty()) "${partKey(book, volId)}1" else "${book.key}$volId"

    /** The keys a volume file may store its sections under, numbered first. Twelve single-volume books in the
     *  shipped corpus store the bare key (`DB.oi["z150"]=`) while [dbKey] asks for `z1501`, so a reader that
     *  only tries the numbered key leaves all twelve unopenable. Measured 2026-12-11 on the tree: 12 of 14
     *  single-volume books carry the bare key, 2 carry the numbered one. Both are accepted, numbered first. */
    fun dbKeys(book: OiBook, volId: Int): List<String> {
        val numbered = dbKey(book, volId)
        if (maxOf(book.n, 1) > 1 || book.parts.isNotEmpty()) return listOf(numbered)
        val bare = partKey(book, volId)
        return if (bare == numbered) listOf(numbered) else listOf(numbered, bare)
    }

    /** المفتاح اللي الملف بيحمله **فعلًا**: `DB.oi["..."]` من بايتاته.

     *  2026-12-14: القارئ كان بيشترط مفتاح محسوب، والمشحون فيه ٢٠١ مجلد من ٧٥٤ مفتاحه مرقّم
     *  (`z04801`) والقارئ بيطلب `z0481` ⇒ `sectionsRaw` بترجع null ⇒ الكتاب ما بيفتحش أبدًا.
     *  هوية الملف اللي جوّاه، مش اللي إحنا حسبناه: المفتاح بيتقرا من الملف. */
    fun storedKey(js: String): String? =
        STORED_KEY.find(js)?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }

    private val STORED_KEY = Regex("DB\\.oi\\[\"([^\"]+)\"\\]")
}
