/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A missing search shard must not throw and must not disappear quietly: the caller gets an empty result and the log
 * carries one explicit line naming the shard. The manifest is allowed to list fewer shards than the catalogue expects.
 */
class KBankShardMissingTest {

    @Test fun shardNotInOrderIsEmptyAndNamedInTheLog() {
        val name = "no_such_shard_zzz"
        ErrLog.memory.clear()
        val rows = KBank.shard(name)
        assertEquals(0, rows.size)
        val line = ErrLog.snapshot().firstOrNull { it.contains("search shard missing: $name") }
        assertTrue("the log must name the shard, got: " + ErrLog.snapshot().takeLast(3), line != null)
    }

    @Test fun askingTwiceDoesNotThrow() {
        ErrLog.memory.clear()
        assertEquals(0, KBank.shard("").size)
        assertEquals(0, KBank.shard("also_absent").size)
        assertTrue(ErrLog.snapshot().any { it.contains("search shard missing: also_absent") })
    }
}
