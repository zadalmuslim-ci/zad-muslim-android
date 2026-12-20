/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * Where an asset actually lives — one answer, three callers.
 *
 * `AssetSource`, `Guard` and `assetText` each carried their own copy of this list, so a new asset
 * location had to be taught to three functions or one path silently stopped resolving. The order is
 * the one the tree has always used: the path itself, then `vol/<path>`, then `data/` stripped.
 * `preferVol` keeps the old `BookPack.assetLoader` contract, where a volume shipped under `vol/` wins.
 */
object AssetPaths {
    fun variants(path: String, preferVol: Boolean = false): List<String> {
        val v = ArrayList<String>(3)
        if (preferVol) { v.add("vol/$path"); v.add(path) } else { v.add(path); v.add("vol/$path") }
        if (path.startsWith("data/")) v.add(path.substring(5))
        return v
    }
}
