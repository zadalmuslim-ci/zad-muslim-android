/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.ui

import androidx.compose.ui.unit.dp

/** One spacing scale for the whole app.
 *
 *  Screens use Pad.sN instead of a hand-written dp literal, so spacing stays consistent across
 *  screens and DesignRulesTest.handWrittenDpSpDoNotGrow can only fall. The ratchet baseline is
 *  never raised; this file is the single place a dp value may appear. */
object Pad {
    val s3 = 3.dp
    val s4 = 4.dp
    val s6 = 6.dp
    val s8 = 8.dp
    val s12 = 12.dp
    val s16 = 16.dp
}
