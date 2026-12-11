/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import zadcore.Json

/** Snapshot template: the text lines of an original view as rendered by the original app (screens_snap.json). Static: no interaction, no state. */
object Snaps {
    var raw: String = "{}"
    private var cached: Pair<String, Map<*, *>>? = null
    /** Parsed once per distinct raw text; a broken raw text throws every time (the screen then shows its safe fallback). */
    val map: Map<*, *> get() { val c = cached; if (c != null && c.first === raw) return c.second; val m = Json(raw).parse() as Map<*, *>; cached = Pair(raw, m); return m }
}


fun genDefs(skip: Set<String>): List<ScreenDef> =
    GEN_ENTRIES.filter { it.id !in skip }.map { g -> ScreenDef(g.id, g.probe.takeIf { it.isNotBlank() && it != "undefined" } ?: "شاشة إضافية", { g.probe }) {
        val route = LegacyRoutes.destinations[g.id]
        if (route != null) RoutedLegacyScreen(g.id, route, g.probe) else ContentScreen(g.id)
    } }
