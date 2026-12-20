/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * Where an asset actually lives — one answer, three callers.
 *
 * `AssetSource`, `Guard` and `assetText` each carried their own copy of this list, so a new asset
 * location had to be taught to three functions or one path silently stopped resolving. The order is
 * the one the tree has always used: the path itself, then `vol/<path>`, then `data/` stripped.
 * 2026-12-14: a bare name (`world_z0_3.js`) also resolves to `vol/data/<path>`, which is where the
 * volume pins key it; without it a bare name never found its own asset and repair reported it missing.
 * `preferVol` keeps the old `BookPack.assetLoader` contract, where a volume shipped under `vol/` wins.
 */
object AssetPaths {
    fun variants(path: String, preferVol: Boolean = false): List<String> {
        val v = ArrayList<String>(4)
        if (preferVol) { v.add("vol/$path"); v.add(path) } else { v.add(path); v.add("vol/$path") }
        if (path.startsWith("data/")) v.add(path.substring(5)) else v.add("vol/data/$path")
        return v
    }
}
