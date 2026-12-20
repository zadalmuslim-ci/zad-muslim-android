/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which key a volume file is asked for. Measured 2026-12-11: 12 single-volume books in the corpus store the
 *  bare key, so a reader that only tries `<key>1` leaves them unopenable. */
class OiVolumeKeyTest {
    private fun book(key: String, n: Int = 1, parts: List<String> = emptyList()) =
        OiBook(key = key, cat = "soul", name = key, note = "", flag = "", lic = "", n = n,
               idxGroup = null, parts = parts)

    @Test fun singleVolumeBookAcceptsTheBareKeyToo() {
        assertEquals(listOf("z1501", "z150"), OiPaths.dbKeys(book("z150"), 1))
    }

    @Test fun multiVolumeBookKeepsOnlyTheNumberedKey() {
        assertEquals(listOf("bid2"), OiPaths.dbKeys(book("bid", n = 20), 2))
        assertEquals(listOf("bid20"), OiPaths.dbKeys(book("bid", n = 20), 20))
    }

    @Test fun groupBookAsksForItsPartKey() {
        val b = book("oir_antara", n = 1, parts = listOf("oir_antara|سيرة عنترة"))
        assertEquals(listOf("oir_antara1"), OiPaths.dbKeys(b, 1))
    }

    @Test fun numberedKeyIsAlwaysFirst() {
        val keys = OiPaths.dbKeys(book("shifa"), 1)
        assertEquals("shifa1", keys.first())
    }
}
